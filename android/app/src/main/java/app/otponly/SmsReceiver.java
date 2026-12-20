
package app.otponly;
import android.content.*;
import android.provider.Telephony;
import android.telephony.SmsMessage;
public class SmsReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent intent) {
        StringBuilder body = new StringBuilder();
        String sender = "";
        for (SmsMessage m : Telephony.Sms.Intents.getMessagesFromIntent(intent)) {
            body.append(m.getMessageBody());
            sender = m.getOriginatingAddress() == null ? "" : m.getOriginatingAddress();
        }
        String code = Extract.code(body.toString());
        if (code == null) return;               // not an OTP / blocked: drop, store nothing
        Store store = new Store(c);
        store.addCode(code, sender);
        store.clearSeen(); // re-notify waiting requests now that a code exists     // code only, body discarded
        PollService.kick(c);                    // a request may already be waiting
    }
}
