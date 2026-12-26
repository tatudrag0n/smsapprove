package app.otponly;
import android.content.*;
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        // exported=true, so other apps can send explicit intents here.
        // BOOT_COMPLETED and MY_PACKAGE_REPLACED are protected broadcasts
        // only the system can send; anything else is ignored. The latter
        // restarts polling after an update install without the user
        // having to open the app first.
        String action = i.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) return;
        if (new Store(c).configured()) PollService.kick(c);
    }
}
