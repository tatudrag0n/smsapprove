package app.otponly;
import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import org.json.*;
/** Polls the relay for disclosure requests; approval is a notification the
 *  human taps. Auto-approve exists only as an opt-in switch
 *  (1h/4h/unlimited, default off) with a warning dialog on enable, a prominent
 *  resident-notification warning while active, and a loud notice plus
 *  audit entry for every auto-approved request.
 *
 *  Foreground service type is specialUse, not dataSync: Android 15+ caps
 *  dataSync FGS at 6 hours per 24 hours in the background and forbids
 *  starting it from BOOT_COMPLETED, which silently killed polling hours
 *  after launch ("connection drops"). No standard FGS type describes
 *  waiting for a user-consented SMS approval request with a short TTL,
 *  so specialUse with a declared subtype is the honest fit. */
public class PollService extends Service {
    private static final long POLL_INTERVAL_MS = 4_000;
    private static final long MAX_BACKOFF_MS = 60_000;
    private static final int NOTIFICATION_ID = 1;

    // Guards worker/running/generation. Generation is static so a worker
    // thread that outlives its Service instance (e.g. blocked in a network
    // call during onDestroy) cannot keep polling alongside the next
    // instance's worker: starting a new worker or destroying the owner
    // invalidates the old generation.
    private static final Object LOCK = new Object();
    private static int activeGeneration;
    private Thread worker;
    private volatile boolean running;
    private int generation;
    private String notifiedState = "";
    private boolean wasAuto;

    public static void kick(Context c) {
        try {
            c.startForegroundService(new Intent(c, PollService.class));
        } catch (Exception e) {
            // Do not swallow: a failed kick is exactly the "silently
            // disconnected" failure mode. Class name only, no secrets.
            try {
                new Store(c).audit(System.currentTimeMillis()
                    + " KICK-FAILED " + e.getClass().getSimpleName());
            } catch (Exception ignored) {}
        }
    }

    @Override public int onStartCommand(Intent i, int flags, int startId) {
        Notify.ensureChannel(this);
        notifiedState = ""; // initial text below overwrites any state text
        startForegroundCompat(notification("smsapprove 待機中",
            "エージェントの要求を待っています"));
        synchronized (LOCK) {
            if (worker == null || !worker.isAlive()) {
                running = true;
                generation = ++activeGeneration;
                final int gen = generation;
                worker = new Thread(() -> loop(gen), "smsapprove-poll");
                worker.start();
            }
        }
        return START_STICKY;
    }

    private void startForegroundCompat(Notification n) {
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                startForeground(NOTIFICATION_ID, n,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
                return;
            } catch (Exception e) {
                // Older releases may not recognise the specialUse type
                // (added in Android 14); fall back rather than die.
                new Store(this).audit(System.currentTimeMillis()
                    + " FGS-TYPE-FALLBACK " + e.getClass().getSimpleName());
            }
        }
        startForeground(NOTIFICATION_ID, n);
    }

    /** Safety net: if the platform ever times this FGS out, record it and
     *  stop within the grace period instead of being force-killed. */
    @Override public void onTimeout(int startId, int fgsType) {
        Store store = new Store(this);
        store.recordPollError("FGS timeout (type=" + fgsType + ")",
            System.currentTimeMillis());
        store.audit(System.currentTimeMillis() + " FGS-TIMEOUT type=" + fgsType);
        stopSelf(startId);
    }

    private void loop(int gen) {
        Store store = new Store(this);
        RelayClient relay = new RelayClient(store);
        int consecutiveFailures = 0;
        while (running && gen == activeGeneration) {
            long delay = POLL_INTERVAL_MS;
            if (!store.configured()) {
                updateNotification("unconfigured", "smsapprove 未設定",
                    "アプリを開いてペアリングしてください");
            } else {
                try {
                    JSONArray pending = relay.pending();
                    long now = System.currentTimeMillis();
                    store.recordPollSuccess(now);
                    consecutiveFailures = 0;
                    boolean auto = store.autoApproveActive(now);
                    if (wasAuto && !auto) {
                        // Expiry: requests seen while auto-approving must
                        // surface as manual approval notifications again.
                        store.clearSeen();
                        store.audit(now + " AUTO-APPROVE-EXPIRED");
                    }
                    wasAuto = auto;
                    // Key includes the displayed minute, so the resident
                    // notification refreshes at most once a minute while
                    // healthy and immediately on any state transition.
                    if (auto) {
                        boolean unlimited = store.autoApproveUnlimited();
                        updateNotification("auto:" + (unlimited ? "unlimited" : store.autoApproveUntil())
                                + ":" + (now / 60_000),
                            "⚠ smsapprove 自動承認ON",
                            "要求を自動で許可します（"
                                + (unlimited ? "制限なし・手動OFFまで" : hhmm(store.autoApproveUntil()) + "まで")
                                + "・最終確認 " + hhmm(now) + "）");
                    } else {
                        updateNotification("ok:" + (now / 60_000),
                            "smsapprove 待機中",
                            "エージェントの要求を待っています（最終確認 " + hhmm(now) + "）");
                    }
                    for (int i = 0; i < pending.length(); i++) {
                        JSONObject r = pending.getJSONObject(i);
                        String id = r.getString("id");
                        if (store.seenRequest(id)) continue;
                        JSONObject found = store.find(r.optString("sender_hint", ""));
                        String purpose = r.optString("purpose", "verification code");
                        String hint = r.optString("sender_hint", "");
                        if (auto && found != null) {
                            store.markSeen(id);
                            JSONObject plain = new JSONObject();
                            plain.put("code", found.getString("code"));
                            plain.put("sender", found.getString("sender"));
                            plain.put("received_at", found.getLong("at"));
                            relay.fulfill(id, Crypto.encrypt(store.pairingKey(), plain, id));
                            store.audit(now + " AUTO-ALLOW " + id.substring(0, 8)
                                + " " + purpose.substring(0, Math.min(40, purpose.length())));
                            Notify.autoApproved(this, purpose,
                                found.optString("sender"),
                                store.autoApproveUnlimited() ? -1 : store.autoApproveUntil());
                            continue;
                        }
                        // Only bother the human when a matching code exists or
                        // may still arrive: notify now, Allow re-checks.
                        // While auto-approve is on but no code has arrived
                        // yet, stay silent: SmsReceiver clears seen flags
                        // when the SMS lands and the next poll auto-approves.
                        store.markSeen(id);
                        if (auto) continue;
                        String sender = found != null ? found.optString("sender") : "(到着待ち)";
                        Notify.approval(this, id, purpose, hint, sender);
                    }
                } catch (Exception e) {
                    if (!running || gen != activeGeneration) return;
                    consecutiveFailures++;
                    String safe = safeError(e);
                    store.recordPollError(safe, System.currentTimeMillis());
                    if (consecutiveFailures == 1)
                        store.audit(System.currentTimeMillis() + " POLL-FAILED " + safe);
                    updateNotification("error:" + safe,
                        "smsapprove 再接続試行中",
                        "リレーに接続できません（" + safe + "）。自動で再試行します");
                    delay = Math.min(MAX_BACKOFF_MS,
                        POLL_INTERVAL_MS << Math.min(consecutiveFailures, 4));
                }
            }
            try { Thread.sleep(delay); }
            catch (InterruptedException e) { return; }
        }
    }

    /** Error label safe to show/store: HTTP status or exception class only.
     *  Exception messages can embed URLs or server bodies; tokens and keys
     *  must never reach the notification, audit log, or preferences. */
    static String safeError(Exception e) {
        String m = e.getMessage();
        if (m != null && m.matches("relay [0-9]{3}")) return m;
        return e.getClass().getSimpleName();
    }

    private Notification notification(String title, String text) {
        return new Notification.Builder(this, Notify.STATUS_CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .build();
    }

    private void updateNotification(String state, String title, String text) {
        if (state.equals(notifiedState)) return;
        notifiedState = state;
        try {
            getSystemService(NotificationManager.class)
                .notify(NOTIFICATION_ID, notification(title, text));
        } catch (Exception ignored) {}
    }

    private static String hhmm(long at) {
        return new SimpleDateFormat("HH:mm", Locale.JAPAN).format(new Date(at));
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onDestroy() {
        Thread t;
        synchronized (LOCK) {
            running = false;
            if (generation == activeGeneration) activeGeneration++;
            t = worker;
            worker = null;
        }
        if (t != null) t.interrupt();
        super.onDestroy();
    }
}
