
package app.otponly;
import android.app.*;
import android.content.*;
import android.os.Build;
import android.widget.RemoteViews;
import android.graphics.drawable.Icon;
public final class Notify {
    public static final String CHANNEL = "otponly";
    /** Persistent status notification lives on its own low-importance
     *  channel: it updates every minute with the last-check time, and on
     *  the high-importance approval channel each update would alert. */
    public static final String STATUS_CHANNEL = "otponly_status";
    public static void ensureChannel(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) == null)
            nm.createNotificationChannel(new NotificationChannel(
                CHANNEL, "smsapprove approval", NotificationManager.IMPORTANCE_HIGH));
        if (nm.getNotificationChannel(STATUS_CHANNEL) == null) {
            NotificationChannel status = new NotificationChannel(
                STATUS_CHANNEL, "smsapprove status", NotificationManager.IMPORTANCE_LOW);
            status.setSound(null, null);
            status.enableVibration(false);
            nm.createNotificationChannel(status);
        }
    }
    public static void approval(Context c, String requestId, String purpose, String hint, String sender) {
        ensureChannel(c);
        Intent allow = new Intent(c, ActionReceiver.class).setAction("ALLOW")
            .putExtra("id", requestId).putExtra("hint", hint);
        Intent deny = new Intent(c, ActionReceiver.class).setAction("DENY").putExtra("id", requestId);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        PendingIntent allowPi = PendingIntent.getBroadcast(c, requestId.hashCode(), allow, flags);
        PendingIntent denyPi = PendingIntent.getBroadcast(c, requestId.hashCode() + 1, deny, flags);
        RemoteViews view = new RemoteViews(c.getPackageName(), R.layout.notification_approval);
        view.setTextViewText(R.id.body, "目的: " + purpose + " / 送信元: " + sender
            + "\n許可するとコードだけが暗号化されて渡ります。本文は渡りません。");
        view.setOnClickPendingIntent(R.id.allow, allowPi);
        view.setOnClickPendingIntent(R.id.deny, denyPi);
        Notification n = new Notification.Builder(c, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("エージェントが認証コードを要求")
            .setContentText(purpose + " / 送信元: " + sender)
            .setStyle(new Notification.DecoratedCustomViewStyle())
            .setCustomContentView(view)
            .setCustomBigContentView(view)
            .setCustomHeadsUpContentView(view)
            .addAction(new Notification.Action.Builder(
                Icon.createWithResource(c, android.R.drawable.ic_menu_send), "許可", allowPi).build())
            .addAction(new Notification.Action.Builder(
                Icon.createWithResource(c, android.R.drawable.ic_menu_close_clear_cancel), "拒否", denyPi).build())
            .setCategory(Notification.CATEGORY_MESSAGE)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .build();
        c.getSystemService(NotificationManager.class).notify(requestId.hashCode(), n);
    }
    /** Loud notice after an auto-approval: the human did not tap, so this
     *  is the moment they learn a code was handed over, and to whom. */
    public static void autoApproved(Context c, String purpose, String sender, long until) {
        ensureChannel(c);
        Intent open = new Intent(c, MainActivity.class)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPi = PendingIntent.getActivity(c, 7919, open,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String untilText = until < 0 ? "手動でOFFにするまで"
            : new java.text.SimpleDateFormat("HH:mm", java.util.Locale.JAPAN)
                .format(new java.util.Date(until)) + "まで";
        Notification n = new Notification.Builder(c, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("⚠ 自動承認しました")
            .setContentText(purpose + " / 送信元: " + sender
                + "（自動承認は" + untilText + "有効。タップで設定を開く）")
            .setStyle(new Notification.BigTextStyle().bigText(
                "目的: " + purpose + "\n送信元: " + sender
                + "\n自動承認は" + untilText + "有効です。心当たりがなければタップして今すぐOFFにしてください。"))
            .setContentIntent(openPi)
            .setCategory(Notification.CATEGORY_MESSAGE)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .build();
        c.getSystemService(NotificationManager.class)
            .notify((int) (System.currentTimeMillis() & 0x3fffffff), n);
    }
    public static void cancel(Context c, String requestId) {
        c.getSystemService(NotificationManager.class).cancel(requestId.hashCode());
    }
}
