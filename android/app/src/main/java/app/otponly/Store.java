
package app.otponly;
import android.content.*;
import org.json.*;
/** Config + short-lived extracted codes (15 min). Bodies are never stored. */
public final class Store {
    // Shared across instances: audit/codes are read-modify-write and are
    // touched from the poll thread, receivers, and the activity alike.
    private static final Object LOCK = new Object();
    private final SharedPreferences p;
    public Store(Context c) { p = c.getSharedPreferences("otponly", Context.MODE_PRIVATE); }
    public String relay() { return p.getString("relay", ""); }
    public String deviceToken() { return p.getString("deviceToken", ""); }
    public String pairingKey() { return p.getString("pairingKey", ""); }
    public boolean configured() { return !relay().isEmpty() && !deviceToken().isEmpty() && !pairingKey().isEmpty(); }
    public void saveConfig(String relay, String token, String key) {
        // Strip trailing slashes by hand: relay can arrive via deep link, and
        // a regex like "/+$" backtracks quadratically on long slash runs.
        int end = relay.length();
        while (end > 0 && relay.charAt(end - 1) == '/') end--;
        p.edit().putString("relay", relay.substring(0, end))
                .putString("deviceToken", token.trim())
                .putString("pairingKey", key.trim()).apply();
    }
    public void addCode(String code, String sender) {
      synchronized (LOCK) {
        try {
            JSONArray a = codes();
            JSONObject o = new JSONObject();
            o.put("code", code); o.put("sender", sender); o.put("at", System.currentTimeMillis());
            a.put(o);
            while (a.length() > 5) a.remove(0);
            p.edit().putString("codes", a.toString()).apply();
        } catch (Exception ignored) {}
      }
    }
    public JSONArray codes() {
      synchronized (LOCK) {
        try {
            JSONArray a = new JSONArray(p.getString("codes", "[]"));
            JSONArray fresh = new JSONArray();
            long cutoff = System.currentTimeMillis() - 15 * 60_000L;
            for (int i = 0; i < a.length(); i++)
                if (a.getJSONObject(i).getLong("at") > cutoff) fresh.put(a.getJSONObject(i));
            return fresh;
        } catch (Exception e) { return new JSONArray(); }
      }
    }
    /** Latest code whose sender contains hint (empty hint = any), or null. */
    public JSONObject find(String hint) {
        JSONArray a = codes();
        for (int i = a.length() - 1; i >= 0; i--) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            if (hint == null || hint.isEmpty()
                || o.optString("sender").toLowerCase().contains(hint.toLowerCase())) return o;
        }
        // Sender IDs are often numeric short codes, so a brand hint rarely
        // matches. The human sees the sender and decides; hint only ranks.
        return a.length() > 0 ? a.optJSONObject(a.length() - 1) : null;
    }
    public void clearSeen() {
        SharedPreferences.Editor e = p.edit();
        for (String k : p.getAll().keySet()) if (k.startsWith("seen:")) e.remove(k);
        e.apply();
    }
    public boolean seenRequest(String id) { return p.getBoolean("seen:" + id, false); }
    public void markSeen(String id) { p.edit().putBoolean("seen:" + id, true).apply(); }
    public void audit(String line) {
      synchronized (LOCK) {
        String log = p.getString("audit", "");
        String[] lines = (line + "\n" + log).split("\n");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(lines.length, 50); i++) sb.append(lines[i]).append("\n");
        p.edit().putString("audit", sb.toString()).apply();
      }
    }
    public String auditLog() { return p.getString("audit", ""); }
    // Connection diagnostics for the resident notification / MainActivity.
    // Callers pass pre-sanitised error labels (HTTP status or exception
    // class); never store tokens, keys, URLs, or response bodies here.
    public void recordPollSuccess(long at) {
        p.edit().putLong("lastPollSuccessAt", at).apply();
    }
    public void recordPollError(String safeError, long at) {
        p.edit().putString("lastPollError", safeError)
                .putLong("lastPollErrorAt", at).apply();
    }
    // Auto-approve is opt-in: time-boxed (1h/4h) or unlimited until the
    // user switches it off. Default off. Unlimited keeps the resident
    // warning notification up the whole time it is active.
    public long autoApproveUntil() { return p.getLong("autoApproveUntil", 0); }
    public boolean autoApproveUnlimited() { return p.getBoolean("autoApproveUnlimited", false); }
    public void setAutoApprove(long until, boolean unlimited) {
        p.edit().putLong("autoApproveUntil", until)
                .putBoolean("autoApproveUnlimited", unlimited).apply();
    }
    public boolean autoApproveActive(long now) {
        return autoApproveUnlimited() || autoApproveUntil() > now;
    }
    public long lastPollSuccessAt() { return p.getLong("lastPollSuccessAt", 0); }
    public String lastPollError() { return p.getString("lastPollError", ""); }
    public long lastPollErrorAt() { return p.getLong("lastPollErrorAt", 0); }
}
