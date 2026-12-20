package app.otponly;
import android.content.*;
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (new Store(c).configured()) PollService.kick(c);
    }
}
