
package app.otponly;
import android.app.*;
import android.content.*;
import android.os.*;
import org.json.*;
/** Polls the relay for disclosure requests; approval is a notification the
 *  human taps. There is deliberately no auto-approve path in v0.1. */
public class PollService extends Service {
    private volatile boolean running;
    public static void kick(Context c) {
        try { c.startForegroundService(new Intent(c, PollService.class)); } catch (Exception ignored) {}
    }
    @Override public int onStartCommand(Intent i, int flags, int startId) {
        Notify.ensureChannel(this);
        Notification n = new Notification.Builder(this, Notify.CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("smsapprove 待機中")
            .setContentText("エージェントの要求を待っています").build();
        startForeground(1, n);
        if (!running) { running = true; new Thread(this::loop).start(); }
        return START_STICKY;
    }
    private void loop() {
        Store store = new Store(this);
        RelayClient relay = new RelayClient(store);
        while (running) {
            try {
                if (store.configured()) {
                    JSONArray pending = relay.pending();
                    for (int i = 0; i < pending.length(); i++) {
                        JSONObject r = pending.getJSONObject(i);
                        String id = r.getString("id");
                        if (store.seenRequest(id)) continue;
                        JSONObject found = store.find(r.optString("sender_hint", ""));
                        // Only bother the human when a matching code exists or
                        // may still arrive: notify now, Allow re-checks.
                        store.markSeen(id);
                        String purpose = r.optString("purpose", "verification code");
                        String hint = r.optString("sender_hint", "");
                        String sender = found != null ? found.optString("sender") : "(到着待ち)";
                        Notify.approval(this, id, purpose, hint, sender);
                    }
                }
            } catch (Exception ignored) {}
            try { Thread.sleep(4000); } catch (InterruptedException e) { return; }
        }
    }
    @Override public IBinder onBind(Intent i) { return null; }
    @Override public void onDestroy() { running = false; }
}
