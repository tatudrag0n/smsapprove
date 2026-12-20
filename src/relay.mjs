
// Dumb mailbox relay. Stores disclosure requests and ciphertext only.
// No accounts, no plaintext, no logs of content. One-time reveal:
// a fulfilled payload is deleted the first time the agent reads it.
import { sanitizeUntrusted } from "./extract.mjs";

export function createRelay({ agentToken, deviceToken, now = () => Date.now() }) {
  if (!agentToken || !deviceToken || agentToken === deviceToken)
    throw new Error("agentToken and deviceToken must be set and different");
  const requests = new Map(); // id -> record
  const sweep = () => {
    const t = now();
    for (const [id, r] of requests) if (r.expiresAt < t) requests.delete(id);
  };
  const json = (status, obj) =>
    new Response(JSON.stringify(obj), { status, headers: { "content-type": "application/json" } });
  const auth = (req, token) => req.headers.get("authorization") === `Bearer ${token}`;

  return async function handle(req) {
    sweep();
    const url = new URL(req.url);
    const path = url.pathname;
    if (path === "/healthz") return json(200, { ok: true });

    if (req.method === "POST" && path === "/v1/requests") {
      if (!auth(req, agentToken)) return json(401, { error: "unauthorized" });
      const body = await req.json().catch(() => ({}));
      const ttl = Math.min(Math.max(Number(body.ttl_s) || 120, 15), 300);
      const id = crypto.randomUUID();
      const rec = {
        id, status: "pending",
        purpose: sanitizeUntrusted(body.purpose || "verification code"),
        senderHint: sanitizeUntrusted(body.sender_hint || ""),
        createdAt: now(), expiresAt: now() + ttl * 1000, payload: null,
      };
      requests.set(id, rec);
      return json(201, { id, status: rec.status, expires_at: new Date(rec.expiresAt).toISOString() });
    }

    if (req.method === "GET" && path === "/v1/requests/pending") {
      if (!auth(req, deviceToken)) return json(401, { error: "unauthorized" });
      const pending = [...requests.values()].filter((r) => r.status === "pending")
        .map(({ id, purpose, senderHint, createdAt, expiresAt }) =>
          ({ id, purpose, sender_hint: senderHint, created_at: createdAt, expires_at: expiresAt }));
      return json(200, { requests: pending });
    }

    const m = path.match(/^\/v1\/requests\/([0-9a-f-]{36})(\/(fulfill|deny))?$/);
    if (m) {
      const rec = requests.get(m[1]);
      if (!rec) return json(404, { error: "not_found_or_expired" });
      if (req.method === "POST" && m[3] === "fulfill") {
        if (!auth(req, deviceToken)) return json(401, { error: "unauthorized" });
        if (rec.status !== "pending") return json(409, { error: `already_${rec.status}` });
        const body = await req.json().catch(() => ({}));
        if (!body.ciphertext || !body.iv) return json(400, { error: "ciphertext_and_iv_required" });
        rec.status = "fulfilled";
        rec.payload = { ciphertext: String(body.ciphertext).slice(0, 4096), iv: String(body.iv).slice(0, 64) };
        rec.expiresAt = Math.min(rec.expiresAt, now() + 60_000); // reveal window
        return json(200, { id: rec.id, status: rec.status });
      }
      if (req.method === "POST" && m[3] === "deny") {
        if (!auth(req, deviceToken)) return json(401, { error: "unauthorized" });
        if (rec.status !== "pending") return json(409, { error: `already_${rec.status}` });
        rec.status = "denied";
        return json(200, { id: rec.id, status: rec.status });
      }
      if (req.method === "GET" && !m[3]) {
        if (!auth(req, agentToken)) return json(401, { error: "unauthorized" });
        const out = { id: rec.id, status: rec.status };
        if (rec.status === "fulfilled") {
          out.payload = rec.payload;
          requests.delete(rec.id); // one-time reveal
        }
        return json(200, out);
      }
    }
    return json(404, { error: "not_found" });
  };
}
