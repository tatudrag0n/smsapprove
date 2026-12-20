
// AES-256-GCM. The relay only ever sees ciphertext; the pairing key
// exists on the phone and in the agent's MCP server, never on the relay.
const enc = new TextEncoder(), dec = new TextDecoder();
export const b64url = (buf) =>
  Buffer.from(buf).toString("base64url");
export const unb64url = (s) => new Uint8Array(Buffer.from(s, "base64url"));

async function importKey(keyB64) {
  const raw = unb64url(keyB64);
  if (raw.length !== 32) throw new Error("pairing key must be 32 bytes, base64url");
  return crypto.subtle.importKey("raw", raw, "AES-GCM", false, ["encrypt", "decrypt"]);
}
export async function encryptJson(keyB64, obj, aad) {
  const key = await importKey(keyB64);
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const ct = await crypto.subtle.encrypt(
    { name: "AES-GCM", iv, additionalData: enc.encode(aad) }, key, enc.encode(JSON.stringify(obj)));
  return { iv: b64url(iv), ciphertext: b64url(ct) };
}
export async function decryptJson(keyB64, { iv, ciphertext }, aad) {
  const key = await importKey(keyB64);
  const pt = await crypto.subtle.decrypt(
    { name: "AES-GCM", iv: unb64url(iv), additionalData: enc.encode(aad) }, key, unb64url(ciphertext));
  return JSON.parse(dec.decode(pt));
}
export function generatePairingKey() {
  return b64url(crypto.getRandomValues(new Uint8Array(32)));
}
