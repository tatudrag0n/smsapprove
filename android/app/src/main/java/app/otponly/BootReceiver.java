package app.otponly;
import android.content.*;
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        // exported=true, so other apps can send explicit intents here.
        // BOOT_COMPLETED is a protected broadcast only the system can send.
        if (!Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())) return;
        if (new Store(c).configured()) PollService.kick(c);
    }
}
