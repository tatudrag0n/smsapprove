
// On-device OTP extraction. The SMS body never leaves the phone;
// only the extracted code (after human approval) does.
const BLOCKED = [
  /残高|暗証番号|振込|入金|出金|利用明細|カード利用|請求金額/,
  /\b(balance|overdraft|wire transfer|bank statement)\b/i,
];
const PATTERNS = [
  // "認証コードは 123456 です" / "code is 123456" / "123456 is your code"
  /(?:認証コード|確認コード|ワンタイムパスワード|コード|code|otp|passcode|pin)[^0-9]{0,16}?([0-9]{4,8})\b/i,
  /\b([0-9]{4,8})\b[^\n]{0,24}(?:認証コード|確認コード|code|otp)/i,
  /\b([0-9]{3})[- ]([0-9]{3})\b/,           // 123-456
  /【[^】]*】[^\d]{0,20}([0-9]{4,8})\b/,      // 【サービス名】123456
];
export function isBlocked(body) {
  return BLOCKED.some((re) => re.test(body));
}
export function extractCode(body) {
  if (!body || isBlocked(body)) return null;
  const text = body.replace(/[０-９]/g, (c) => String.fromCharCode(c.charCodeAt(0) - 0xfee0));
  for (const re of PATTERNS) {
    const m = text.match(re);
    if (!m) continue;
    const code = m[2] ? m[1] + m[2] : m[1];
    if (/^(\d)\1+$/.test(code)) continue;      // 000000, 111111
    if (/^(19|20)\d{2}$/.test(code)) continue; // years
    return code;
  }
  return null;
}
export function sanitizeUntrusted(s) {
  return String(s ?? "")
    .replace(/[\u0000-\u001f\u007f-\u009f\u200b-\u200f\u202a-\u202e\ufeff]/g, "")
    .slice(0, 200);
}
