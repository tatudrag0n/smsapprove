
package app.otponly;
import java.util.regex.*;
/** Mirror of src/extract.mjs. Body never leaves the device. */
public final class Extract {
    private static final Pattern[] BLOCKED = {
        Pattern.compile("残高|暗証番号|振込|入金|出金|利用明細|カード利用|請求金額"),
        Pattern.compile("\\b(balance|overdraft|wire transfer|bank statement)\\b", Pattern.CASE_INSENSITIVE),
    };
    private static final Pattern[] PATTERNS = {
        Pattern.compile("(?:認証コード|確認コード|ワンタイムパスワード|コード|code|otp|passcode|pin)[^0-9]{0,16}?([0-9]{4,8})\\b", Pattern.CASE_INSENSITIVE),
        Pattern.compile("\\b([0-9]{4,8})\\b[^\\n]{0,24}(?:認証コード|確認コード|code|otp)", Pattern.CASE_INSENSITIVE),
        Pattern.compile("\\b([0-9]{3})[- ]([0-9]{3})\\b"),
        Pattern.compile("【[^】]*】[^0-9]{0,20}([0-9]{4,8})\\b"),
    };
    public static String code(String body) {
        if (body == null) return null;
        for (Pattern b : BLOCKED) if (b.matcher(body).find()) return null;
        StringBuilder sb = new StringBuilder();
        for (char c : body.toCharArray())
            sb.append(c >= '０' && c <= '９' ? (char) (c - 0xfee0) : c);
        String text = sb.toString();
        for (Pattern p : PATTERNS) {
            Matcher m = p.matcher(text);
            if (!m.find()) continue;
            String code = m.groupCount() >= 2 && m.group(2) != null ? m.group(1) + m.group(2) : m.group(1);
            if (code.matches("(\\d)\\1+")) continue;
            if (code.matches("(19|20)\\d{2}")) continue;
            return code;
        }
        return null;
    }
}
