
package app.otponly;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.*;
public class MainActivity extends Activity {
    private Store store;
    private TextView status;
    private TextView audit;
    private Switch autoSwitch;
    private TextView autoWarning;
    private boolean syncingSwitch;
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        android.net.Uri data = getIntent() == null ? null : getIntent().getData();
        if (data != null && "pair".equals(data.getHost())) {
            String relay = data.getQueryParameter("relay");
            String token = data.getQueryParameter("device_token");
            String key = data.getQueryParameter("pairing_key");
            if (relay != null && token != null && key != null) store.saveConfig(relay, token, key);
        }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = 48; root.setPadding(pad, pad, pad, pad);
        TextView title = new TextView(this);
        title.setText("smsapprove\nエージェントが認証コードを要求したら通知で許可/拒否します。\n本文は端末外に出ません。");
        title.setTextSize(16);
        root.addView(title);
        EditText paste = field(root, "ペアリング文字列を貼り付け (smsapprove://pair?...)", "");
        paste.setOnFocusChangeListener((v, has) -> {
            if (!has) return;
            try {
                android.net.Uri u = android.net.Uri.parse(paste.getText().toString().trim());
                if ("pair".equals(u.getHost())) {
                    store.saveConfig(u.getQueryParameter("relay"),
                        u.getQueryParameter("device_token"), u.getQueryParameter("pairing_key"));
                    recreate();
                }
            } catch (Exception ignored) {}
        });
        EditText relay = field(root, "Relay URL (https://...)", store.relay());
        EditText token = field(root, "Device token", store.deviceToken());
        EditText key = field(root, "Pairing key (base64url, 32 bytes)", store.pairingKey());
        Button save = new Button(this);
        save.setText("保存して待機開始");
        root.addView(save);
        autoSwitch = new Switch(this);
        autoSwitch.setText("自動承認（時間制限付き）");
        autoSwitch.setTextSize(16);
        root.addView(autoSwitch);
        autoWarning = new TextView(this);
        autoWarning.setTextColor(0xFFB00020);
        autoWarning.setTextSize(15);
        root.addView(autoWarning);
        autoSwitch.setOnCheckedChangeListener((v, checked) -> {
            if (syncingSwitch) return;
            if (checked) confirmAutoApprove();
            else {
                store.setAutoApproveUntil(0);
                store.audit(System.currentTimeMillis() + " AUTO-APPROVE-OFF");
                refreshStatus();
            }
        });
        status = new TextView(this);
        root.addView(status);
        audit = new TextView(this);
        root.addView(audit);
        refreshStatus();
        save.setOnClickListener(v -> {
            store.saveConfig(relay.getText().toString(), token.getText().toString(), key.getText().toString());
            requestPermissions(new String[]{
                "android.permission.RECEIVE_SMS", "android.permission.POST_NOTIFICATIONS"}, 1);
            PollService.kick(this);
            try {
                android.os.PowerManager pm = getSystemService(android.os.PowerManager.class);
                if (!pm.isIgnoringBatteryOptimizations(getPackageName()))
                    startActivity(new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        android.net.Uri.parse("package:" + getPackageName())));
            } catch (Exception ignored) {}
            refreshStatus();
        });
        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);
        if (store.configured()) PollService.kick(this);
    }
    /** Enabling auto-approve always goes through this warning and a
     *  duration choice; there is no permanent-on state. */
    private void confirmAutoApprove() {
        new android.app.AlertDialog.Builder(this)
            .setTitle("⚠ 自動承認を有効にしますか")
            .setMessage("有効な間、エージェントからの認証コード要求は"
                + "あなたのタップなしで自動的に許可され、コードが渡ります。\n\n"
                + "・要求の目的や送信元を確認する機会がなくなります\n"
                + "・自動承認のたびに通知と監査ログには残ります\n"
                + "・銀行・決済系SMSの遮断はそのまま効きます\n"
                + "・時間が過ぎると自動でOFFに戻ります\n\n"
                + "心当たりのない要求が来たら、すぐにOFFにしてください。")
            .setPositiveButton("1時間だけ有効", (d, w) -> enableAutoApprove(1))
            .setNeutralButton("4時間だけ有効", (d, w) -> enableAutoApprove(4))
            .setNegativeButton("やめる", (d, w) -> refreshStatus())
            .setOnCancelListener(d -> refreshStatus())
            .show();
    }
    private void enableAutoApprove(int hours) {
        long until = System.currentTimeMillis() + hours * 3_600_000L;
        store.setAutoApproveUntil(until);
        store.audit(System.currentTimeMillis() + " AUTO-APPROVE-ON " + hours + "h");
        PollService.kick(this);
        refreshStatus();
    }
    @Override protected void onResume() {
        super.onResume();
        refreshStatus();
    }
    /** Connection diagnostics: makes a silently dead poller visible.
     *  Error labels are pre-sanitised in PollService (no secrets). */
    private void refreshStatus() {
        if (store == null || status == null) return;
        boolean batteryExempt = false;
        try {
            android.os.PowerManager pm = getSystemService(android.os.PowerManager.class);
            batteryExempt = pm.isIgnoringBatteryOptimizations(getPackageName());
        } catch (Exception ignored) {}
        long okAt = store.lastPollSuccessAt();
        long errAt = store.lastPollErrorAt();
        String err = store.lastPollError();
        status.setText("接続状態:\n"
            + "最終ポーリング成功: " + (okAt == 0 ? "なし" : formatTime(okAt)) + "\n"
            + "直近エラー: " + (err.isEmpty() ? "なし"
                : err + (errAt == 0 ? "" : "（" + formatTime(errAt) + "）")) + "\n"
            + "電池最適化の除外: " + (batteryExempt ? "済み" : "未設定（切断の原因になります）"));
        long now = System.currentTimeMillis();
        boolean auto = store.autoApproveActive(now);
        if (autoSwitch != null) {
            syncingSwitch = true;
            autoSwitch.setChecked(auto);
            syncingSwitch = false;
        }
        if (autoWarning != null) {
            autoWarning.setText(auto
                ? "⚠ 自動承認ON: " + formatTime(store.autoApproveUntil())
                    + " まで、要求はタップなしで許可されます"
                : "");
        }
        if (audit != null) audit.setText("監査ログ(内容なし):\n" + store.auditLog());
    }
    private static String formatTime(long at) {
        return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.JAPAN)
            .format(new java.util.Date(at));
    }
    private EditText field(LinearLayout root, String hint, String value) {
        EditText e = new EditText(this);
        e.setHint(hint); e.setText(value); e.setSingleLine(true);
        root.addView(e);
        return e;
    }
}
