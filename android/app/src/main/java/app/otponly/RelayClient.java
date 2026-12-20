
package app.otponly;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import org.json.*;
public final class RelayClient {
    private final Store store;
    public RelayClient(Store s) { store = s; }
    private String call(String method, String path, JSONObject body) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(store.relay() + path).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(8000); c.setReadTimeout(8000);
        c.setRequestProperty("Authorization", "Bearer " + store.deviceToken());
        if (body != null) {
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            try (OutputStream os = c.getOutputStream()) {
                os.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }
        }
        int status = c.getResponseCode();
        InputStream in = status < 400 ? c.getInputStream() : c.getErrorStream();
        String text = in == null ? "" : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        if (status >= 400) throw new IOException("relay " + status + " " + text);
        return text;
    }
    public JSONArray pending() throws Exception {
        return new JSONObject(call("GET", "/v1/requests/pending", null)).getJSONArray("requests");
    }
    public void fulfill(String id, JSONObject payload) throws Exception {
        call("POST", "/v1/requests/" + id + "/fulfill", payload);
    }
    public void deny(String id) throws Exception {
        call("POST", "/v1/requests/" + id + "/deny", new JSONObject());
    }
}
