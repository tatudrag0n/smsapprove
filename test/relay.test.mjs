
import test from "node:test";
import assert from "node:assert";
import { createRelay } from "../src/relay.mjs";
import { encryptJson, decryptJson, generatePairingKey } from "../src/crypto.mjs";

const handle = createRelay({ agentToken: "agent-t", deviceToken: "device-t" });
const req = (path, token, init = {}) => new Request("http://relay" + path, {
  ...init, headers: { authorization: `Bearer ${token}`, "content-type": "application/json" } });

test("full flow: request -> approve -> one-time reveal -> gone", async () => {
  const key = generatePairingKey();
  let res = await handle(req("/v1/requests", "agent-t",
    { method: "POST", body: JSON.stringify({ purpose: "Hark login", sender_hint: "Hark" }) }));
  assert.equal(res.status, 201);
  const { id } = await res.json();

  res = await handle(req("/v1/requests/pending", "device-t"));
  const pending = await res.json();
  assert.equal(pending.requests[0].purpose, "Hark login");

  const payload = await encryptJson(key, { code: "524896", sender: "Hark", received_at: 1 }, id);
  res = await handle(req(`/v1/requests/${id}/fulfill`, "device-t",
    { method: "POST", body: JSON.stringify(payload) }));
  assert.equal(res.status, 200);

  res = await handle(req(`/v1/requests/${id}`, "agent-t"));
  const rec = await res.json();
  assert.equal(rec.status, "fulfilled");
  assert.ok(!JSON.stringify(rec).includes("524896"), "relay must not expose plaintext");
  const data = await decryptJson(key, rec.payload, id);
  assert.equal(data.code, "524896");

  res = await handle(req(`/v1/requests/${id}`, "agent-t"));
  assert.equal(res.status, 404, "second reveal must be gone");
});

test("agent cannot approve its own request", async () => {
  let res = await handle(req("/v1/requests", "agent-t", { method: "POST", body: "{}" }));
  const { id } = await res.json();
  res = await handle(req(`/v1/requests/${id}/fulfill`, "agent-t",
    { method: "POST", body: JSON.stringify({ ciphertext: "x", iv: "y" }) }));
  assert.equal(res.status, 401);
});

test("deny flow", async () => {
  let res = await handle(req("/v1/requests", "agent-t", { method: "POST", body: "{}" }));
  const { id } = await res.json();
  await handle(req(`/v1/requests/${id}/deny`, "device-t", { method: "POST" }));
  res = await handle(req(`/v1/requests/${id}`, "agent-t"));
  assert.equal((await res.json()).status, "denied");
});

test("wrong AAD fails decryption", async () => {
  const key = generatePairingKey();
  const payload = await encryptJson(key, { code: "111222" }, "request-a");
  await assert.rejects(() => decryptJson(key, payload, "request-b"));
});
