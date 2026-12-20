// End-to-end demo without a phone: relay + MCP server + simulated device approval.
import { createServer } from "node:http";
import { spawn } from "node:child_process";
import { createRelay } from "../src/relay.mjs";
import { encryptJson, generatePairingKey } from "../src/crypto.mjs";

const key = generatePairingKey();
const handle = createRelay({ agentToken: "agent-demo", deviceToken: "device-demo" });
const server = createServer(async (req, res) => {
  const chunks = []; for await (const c of req) chunks.push(c);
  const r = await handle(new Request("http://localhost" + req.url, {
    method: req.method, headers: req.headers,
    body: ["GET","HEAD"].includes(req.method) ? undefined : Buffer.concat(chunks),
  }));
  res.writeHead(r.status, Object.fromEntries(r.headers));
  res.end(await r.text());
});
await new Promise((r) => server.listen(0, r));
const relay = `http://127.0.0.1:${server.address().port}`;
console.log("relay:", relay);

const mcp = spawn("node", ["mcp/server.mjs"], { env: { ...process.env,
  OTPONLY_RELAY: relay, OTPONLY_AGENT_TOKEN: "agent-demo", OTPONLY_PAIRING_KEY: key } });
let buf = "";
const answer = new Promise((resolve) => mcp.stdout.on("data", (d) => {
  buf += d; const line = buf.split("\n").find((l) => l.includes('"id":2'));
  if (line) resolve(JSON.parse(line));
}));
mcp.stdin.write(JSON.stringify({ jsonrpc: "2.0", id: 1, method: "initialize", params: {} }) + "\n");
mcp.stdin.write(JSON.stringify({ jsonrpc: "2.0", id: 2, method: "tools/call",
  params: { name: "sms_wait_for_code", arguments: { purpose: "Demo login", sender_hint: "Demo" } } }) + "\n");

// simulated phone: poll pending, "tap Allow", upload ciphertext only
for (;;) {
  const res = await fetch(relay + "/v1/requests/pending", { headers: { authorization: "Bearer device-demo" } });
  const { requests } = await res.json();
  if (requests.length) {
    const id = requests[0].id;
    console.log("phone sees request:", requests[0].purpose, "-> Allow tapped");
    const payload = await encryptJson(key, { code: "524896", sender: "Demo", received_at: Date.now() }, id);
    await fetch(`${relay}/v1/requests/${id}/fulfill`, { method: "POST",
      headers: { authorization: "Bearer device-demo", "content-type": "application/json" },
      body: JSON.stringify(payload) });
    break;
  }
  await new Promise((r) => setTimeout(r, 300));
}
const out = await answer;
console.log("agent received:", out.result.content[0].text);
mcp.kill(); server.close();
