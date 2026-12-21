
package app.otponly;
import android.content.*;
import org.json.JSONObject;
public class ActionReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent intent) {
        String id = intent.getStringExtra("id");
        String action = intent.getAction();
        Notify.cancel(c, id);
        PendingResult pending = goAsync();
        act(c, id, action, intent.getStringExtra("hint"), pending::finish);
    }
    /** Shared by notification actions and the overlay card. */
    public static void act(Context c, String id, String action, String hint, Runnable done) {
        new Thread(() -> {
            Store store = new Store(c);
            RelayClient relay = new RelayClient(store);
            try {
                if ("ALLOW".equals(action)) {
                    JSONObject found = store.find(hint);
                    if (found == null) {
                        // Code has not arrived yet. Keep the request pending;
                        // SmsReceiver clears seen flags and re-notifies.
                        store.clearSeen();
                        store.audit(System.currentTimeMillis() + " ALLOW-BEFORE-CODE " + id.substring(0, 8));
                        return;
                    }
                    JSONObject plain = new JSONObject();
                    plain.put("code", found.getString("code"));
                    plain.put("sender", found.getString("sender"));
                    plain.put("received_at", found.getLong("at"));
                    relay.fulfill(id, Crypto.encrypt(store.pairingKey(), plain, id));
                    store.audit(System.currentTimeMillis() + " ALLOW " + id.substring(0, 8));
                } else {
                    relay.deny(id);
                    store.audit(System.currentTimeMillis() + " DENY " + id.substring(0, 8));
                }
            } catch (Exception e) {
                store.audit(System.currentTimeMillis() + " ERROR " + e.getMessage());
            } finally { if (done != null) done.run(); }
        }).start();
    }
}
