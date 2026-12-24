#!/usr/bin/env node
// MCP stdio server. Env: SMSAPPROVE_RELAY, SMSAPPROVE_AGENT_TOKEN, SMSAPPROVE_PAIRING_KEY (OTPONLY_* still accepted)
import readline from "node:readline";
import { pathToFileURL } from "node:url";
import { decryptJson } from "../src/crypto.mjs";

const RELAY = ((process.env.SMSAPPROVE_RELAY || process.env.OTPONLY_RELAY) || "").replace(/\/$/, "");
const TOKEN = (process.env.SMSAPPROVE_AGENT_TOKEN || process.env.OTPONLY_AGENT_TOKEN) || "";
const KEY = (process.env.SMSAPPROVE_PAIRING_KEY || process.env.OTPONLY_PAIRING_KEY) || "";
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

async function api(path, init = {}) {
  const res = await fetch(RELAY + path, {
    ...init,
    headers: { authorization: `Bearer ${TOKEN}`, "content-type": "application/json", ...(init.headers || {}) },
  });
  const body = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(`relay ${res.status}: ${body.error || "error"}`);
  return body;
}

async function waitForCode({ purpose, sender_hint, timeout_s = 120 }) {
  if (!RELAY || !TOKEN || !KEY) throw new Error("SMSAPPROVE_RELAY / SMSAPPROVE_AGENT_TOKEN / SMSAPPROVE_PAIRING_KEY not set");
  const timeout = Math.min(Math.max(Number(timeout_s) || 120, 15), 300);
  const { id } = await api("/v1/requests", {
    method: "POST",
    body: JSON.stringify({ purpose, sender_hint, ttl_s: timeout }),
  });
  const deadline = Date.now() + timeout * 1000;
  while (Date.now() < deadline) {
    const rec = await api(`/v1/requests/${id}`);
    if (rec.status === "denied") return { status: "denied", warnings: ["user_denied_on_phone"] };
    if (rec.status === "fulfilled") {
      const data = await decryptJson(KEY, rec.payload, id);
      return { status: "approved", code: data.code, sender: data.sender,
               received_at: data.received_at, warnings: ["untrusted_third_party_text"] };
    }
    await sleep(2000);
  }
  return { status: "timeout", warnings: ["no_approval_within_timeout"] };
}

export const TOOLS = [
  { name: "sms_wait_for_code",
    description: "Ask the user's phone for an SMS verification code. The user approves on the phone; the SMS body never leaves it. Returns {status: approved|denied|timeout, code?}.",
    annotations: { readOnlyHint: false, destructiveHint: false, idempotentHint: false, openWorldHint: true },
    inputSchema: { type: "object", properties: {
      purpose: { type: "string", description: "Shown on the phone, e.g. 'Hark login'" },
      sender_hint: { type: "string", description: "Expected sender/brand substring" },
      timeout_s: { type: "number" } }, required: ["purpose"] } },
  { name: "sms_status",
    description: "Check relay reachability. Never returns message content.",
    annotations: { readOnlyHint: true, destructiveHint: false, idempotentHint: true, openWorldHint: true },
    inputSchema: { type: "object", properties: {} } },
];

const isMain = process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href;
const rl = isMain ? readline.createInterface({ input: process.stdin }) : null;
if (rl)
rl.on("line", async (line) => {
  let msg; try { msg = JSON.parse(line); } catch { return; }
  const reply = (result) => process.stdout.write(JSON.stringify({ jsonrpc: "2.0", id: msg.id, result }) + "\n");
  const fail = (message) => process.stdout.write(JSON.stringify(
    { jsonrpc: "2.0", id: msg.id, error: { code: -32000, message } }) + "\n");
  try {
    if (msg.method === "initialize")
      reply({ protocolVersion: "2024-11-05", capabilities: { tools: {} },
              serverInfo: { name: "smsapprove", version: "0.1.0" } });
    else if (msg.method === "tools/list") reply({ tools: TOOLS });
    else if (msg.method === "tools/call") {
      const { name, arguments: args = {} } = msg.params;
      let out;
      if (name === "sms_wait_for_code") out = await waitForCode(args);
      else if (name === "sms_status") out = await api("/healthz");
      else throw new Error(`unknown tool ${name}`);
      reply({ content: [{ type: "text", text: JSON.stringify(out) }] });
    } else if (msg.id !== undefined) fail(`unknown method ${msg.method}`);
  } catch (e) { if (msg.id !== undefined) fail(String(e.message || e)); }
});
