
package app.otponly;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.*;
public class MainActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Store store = new Store(this);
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
        TextView status = new TextView(this);
        root.addView(status);
        TextView audit = new TextView(this);
        audit.setText("監査ログ(内容なし):\n" + store.auditLog());
        root.addView(audit);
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
            status.setText("保存しました。待機中です。");
        });
        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);
        if (store.configured()) PollService.kick(this);
    }
    private EditText field(LinearLayout root, String hint, String value) {
        EditText e = new EditText(this);
        e.setHint(hint); e.setText(value); e.setSingleLine(true);
        root.addView(e);
        return e;
    }
}
