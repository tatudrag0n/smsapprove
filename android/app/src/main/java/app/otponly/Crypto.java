
package app.otponly;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.json.JSONObject;
/** AES-256-GCM, AAD = request id. Relay sees ciphertext only. */
public final class Crypto {
    public static JSONObject encrypt(String keyB64Url, JSONObject plain, String aad) throws Exception {
        byte[] key = Base64.decode(keyB64Url, Base64.URL_SAFE | Base64.NO_WRAP);
        if (key.length != 32) throw new IllegalArgumentException("pairing key must be 32 bytes");
        byte[] iv = new byte[12];
        new SecureRandom().nextBytes(iv);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        c.updateAAD(aad.getBytes(StandardCharsets.UTF_8));
        byte[] ct = c.doFinal(plain.toString().getBytes(StandardCharsets.UTF_8));
        JSONObject out = new JSONObject();
        out.put("iv", Base64.encodeToString(iv, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING));
        out.put("ciphertext", Base64.encodeToString(ct, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING));
        return out;
    }
}
