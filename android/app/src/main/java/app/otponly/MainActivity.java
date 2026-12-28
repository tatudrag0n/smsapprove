package app.otponly;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
public class MainActivity extends Activity {
    private static final int INK = 0xFF18181B;
    private static final int MUTED = 0xFF52525B;
    private static final int LINE = 0xFFE4E4E7;
    private static final int CARD = 0xFFFAFAFA;
    private static final int DANGER = 0xFFB00020;
    private static final int OK = 0xFF0E7C5B;
    private Store store;
    private TextView status;
    private TextView audit;
    private Switch autoSwitch;
    private TextView autoWarning;
    private LinearLayout autoCard;
    private boolean syncingSwitch;

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private GradientDrawable box(int fill, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setStroke(dp(1), stroke);
        d.setCornerRadius(0); // square corners, by design
        return d;
    }
    private LinearLayout card(LinearLayout root, String heading) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(box(CARD, LINE));
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(14);
        c.setLayoutParams(lp);
        TextView h = new TextView(this);
        h.setText(heading);
        h.setTextSize(13);
        h.setTextColor(MUTED);
        h.setTypeface(Typeface.DEFAULT_BOLD);
        h.setLetterSpacing(0.08f);
        c.addView(h);
        root.addView(c);
        return c;
    }
    private TextView text(LinearLayout parent, String s, float size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(6);
        t.setLayoutParams(lp);
        parent.addView(t);
        return t;
    }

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
        root.setBackgroundColor(Color.WHITE);
        root.setPadding(dp(20), dp(28), dp(20), dp(28));

        TextView title = new TextView(this);
        title.setText("smsapprove");
        title.setTextSize(30);
        title.setTextColor(INK);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);
        text(root, "エージェントが認証コードを要求したら、通知で許可/拒否します。SMS本文は端末外に出ません。", 14, MUTED);

        LinearLayout statusCard = card(root, "接続状態");
        status = text(statusCard, "", 14, INK);

        autoCard = card(root, "自動承認");
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(8);
        row.setLayoutParams(rowLp);
        TextView autoLabel = new TextView(this);
        autoLabel.setText("要求を自動で許可する");
        autoLabel.setTextSize(16);
        autoLabel.setTextColor(INK);
        autoLabel.setLayoutParams(new LinearLayout.LayoutParams(0,
            LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(autoLabel);
        autoSwitch = new Switch(this);
        row.addView(autoSwitch);
        autoCard.addView(row);
        autoWarning = text(autoCard, "", 14, DANGER);
        autoWarning.setTypeface(Typeface.DEFAULT_BOLD);
        text(autoCard, "ONの間はタップなしでコードが渡ります。1時間・4時間・制限なしから選べます。自動承認のたびに通知と監査ログに残り、銀行・決済系SMSの遮断はそのまま効きます。", 13, MUTED);
        autoSwitch.setOnCheckedChangeListener((v, checked) -> {
            if (syncingSwitch) return;
            if (checked) confirmAutoApprove();
            else {
                store.setAutoApprove(0, false);
                store.audit(System.currentTimeMillis() + " AUTO-APPROVE-OFF");
                refreshStatus();
            }
        });

        LinearLayout pairCard = card(root, "ペアリング");
        EditText paste = field(pairCard, "ペアリング文字列を貼り付け (smsapprove://pair?...)", "", false);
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
        EditText relay = field(pairCard, "Relay URL (https://...)", store.relay(), false);
        EditText token = field(pairCard, "Device token", store.deviceToken(), true);
        EditText key = field(pairCard, "Pairing key (base64url, 32 bytes)", store.pairingKey(), true);
        Button save = new Button(this);
        save.setText("保存して待機開始");
        save.setTextColor(Color.WHITE);
        save.setBackground(box(INK, INK));
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(52));
        saveLp.topMargin = dp(14);
        save.setLayoutParams(saveLp);
        pairCard.addView(save);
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

        LinearLayout auditCard = card(root, "監査ログ（内容なし）");
        audit = text(auditCard, "", 11, MUTED);
        audit.setTypeface(Typeface.MONOSPACE);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.WHITE);
        scroll.addView(root);
        setContentView(scroll);
        refreshStatus();
        if (store.configured()) PollService.kick(this);
    }

    /** Enabling auto-approve always goes through this warning and a
     *  duration choice. Unlimited needs a second, stronger confirmation. */
    private void confirmAutoApprove() {
        new android.app.AlertDialog.Builder(this)
            .setTitle("⚠ 自動承認を有効にしますか")
            .setMessage("有効な間、エージェントからの認証コード要求は"
                + "あなたのタップなしで自動的に許可され、コードが渡ります。\n\n"
                + "・要求の目的や送信元を確認する機会がなくなります\n"
                + "・自動承認のたびに通知と監査ログには残ります\n"
                + "・銀行・決済系SMSの遮断はそのまま効きます\n\n"
                + "有効にする長さを選んでください。")
            .setItems(new String[]{"1時間だけ有効", "4時間だけ有効", "制限なし（手動でOFFにするまで）"},
                (d, which) -> {
                    if (which == 0) enableAutoApprove(1);
                    else if (which == 1) enableAutoApprove(4);
                    else confirmUnlimited();
                })
            .setNegativeButton("やめる", (d, w) -> refreshStatus())
            .setOnCancelListener(d -> refreshStatus())
            .show();
    }
    private void confirmUnlimited() {
        new android.app.AlertDialog.Builder(this)
            .setTitle("⚠ 制限なしで有効にしますか")
            .setMessage("自動ではOFFに戻りません。切り忘れると、"
                + "心当たりのない要求でもコードが渡り続けます。\n\n"
                + "ONの間は常駐通知とこの画面に警告が出続け、"
                + "自動承認のたびに通知が鳴ります。")
            .setPositiveButton("制限なしで有効にする", (d, w) -> {
                store.setAutoApprove(0, true);
                store.audit(System.currentTimeMillis() + " AUTO-APPROVE-ON unlimited");
                PollService.kick(this);
                refreshStatus();
            })
            .setNegativeButton("やめる", (d, w) -> refreshStatus())
            .setOnCancelListener(d -> refreshStatus())
            .show();
    }
    private void enableAutoApprove(int hours) {
        long until = System.currentTimeMillis() + hours * 3_600_000L;
        store.setAutoApprove(until, false);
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
        status.setText("最終ポーリング成功: " + (okAt == 0 ? "なし" : formatTime(okAt)) + "\n"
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
        if (autoCard != null) autoCard.setBackground(box(auto ? 0xFFFFF1F2 : CARD, auto ? DANGER : LINE));
        if (autoWarning != null) {
            autoWarning.setVisibility(auto ? View.VISIBLE : View.GONE);
            autoWarning.setText(auto
                ? (store.autoApproveUnlimited()
                    ? "⚠ 自動承認ON（制限なし）: 手動でOFFにするまで、要求はタップなしで許可されます"
                    : "⚠ 自動承認ON: " + formatTime(store.autoApproveUntil())
                        + " まで、要求はタップなしで許可されます")
                : "");
        }
        if (audit != null) audit.setText(store.auditLog());
    }
    private static String formatTime(long at) {
        return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.JAPAN)
            .format(new java.util.Date(at));
    }
    private EditText field(LinearLayout parent, String hint, String value, boolean secret) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setSingleLine(true);
        e.setTextSize(14);
        e.setTextColor(INK);
        e.setBackground(box(Color.WHITE, LINE));
        e.setPadding(dp(12), dp(10), dp(12), dp(10));
        if (secret) e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        e.setLayoutParams(lp);
        parent.addView(e);
        return e;
    }
}
