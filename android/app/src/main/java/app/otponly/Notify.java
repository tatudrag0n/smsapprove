
package app.otponly;
import android.app.*;
import android.content.*;
import android.os.Build;
public final class Notify {
    public static final String CHANNEL = "otponly";
    public static void ensureChannel(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) == null)
            nm.createNotificationChannel(new NotificationChannel(
                CHANNEL, "otponly approval", NotificationManager.IMPORTANCE_HIGH));
    }
    public static void approval(Context c, String requestId, String purpose, String hint, String sender) {
        ensureChannel(c);
        Intent allow = new Intent(c, ActionReceiver.class).setAction("ALLOW")
            .putExtra("id", requestId).putExtra("hint", hint);
        Intent deny = new Intent(c, ActionReceiver.class).setAction("DENY").putExtra("id", requestId);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        Notification n = new Notification.Builder(c, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("エージェントが認証コードを要求")
            .setContentText(purpose + " / 送信元: " + sender)
            .setStyle(new Notification.BigTextStyle().bigText(
                "目的: " + purpose + "\n送信元: " + sender
                + "\n許可すると抽出されたコードだけが暗号化されて渡ります。本文は渡りません。"))
            .addAction(new Notification.Action.Builder(null, "許可",
                PendingIntent.getBroadcast(c, requestId.hashCode(), allow, flags)).build())
            .addAction(new Notification.Action.Builder(null, "拒否",
                PendingIntent.getBroadcast(c, requestId.hashCode() + 1, deny, flags)).build())
            .setAutoCancel(true)
            .build();
        c.getSystemService(NotificationManager.class).notify(requestId.hashCode(), n);
    }
    public static void cancel(Context c, String requestId) {
        c.getSystemService(NotificationManager.class).cancel(requestId.hashCode());
    }
}
