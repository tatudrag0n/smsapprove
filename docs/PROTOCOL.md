# Protocol v1

All bodies JSON. `Authorization: Bearer <token>`; agent and device tokens
are different secrets.

| Method | Path | Who | Meaning |
|---|---|---|---|
| POST | /v1/requests | agent | create disclosure request {purpose, sender_hint, ttl_s≤300} |
| GET | /v1/requests/pending | device | list pending requests |
| POST | /v1/requests/:id/fulfill | device | submit {iv, ciphertext} after human approval |
| POST | /v1/requests/:id/deny | device | human denied |
| GET | /v1/requests/:id | agent | status; fulfilled payload returned once, then deleted |
| GET | /healthz | anyone | liveness |

Ciphertext: AES-256-GCM, 12-byte random IV, AAD = request id,
plaintext = `{"code","sender","received_at"}`. Key = 32-byte pairing key,
base64url, present only on phone + MCP server.

Expiry: request ≤300s; fulfilled payload ≤60s and one-time reveal.
Relay storage is in-memory inside a single Durable Object (plain Worker
in-memory state is split across isolates and requests randomly 404 —
verified in production). A DO restart drops pending requests and the
agent simply re-asks.
