// Cloudflare Worker entry. Secrets: AGENT_TOKEN, DEVICE_TOKEN.
// State lives in a single Durable Object: plain in-memory state would be
// split across Worker isolates and requests would randomly 404
// (observed in production verification, 2026-12-20).
import { createRelay } from "../src/relay.mjs";

export class RelayDO {
  constructor(state, env) {
    this.handler = createRelay({ agentToken: env.AGENT_TOKEN, deviceToken: env.DEVICE_TOKEN });
  }
  fetch(req) { return this.handler(req); }
}

export default {
  fetch(req, env) {
    const stub = env.RELAY.get(env.RELAY.idFromName("global"));
    return stub.fetch(req);
  },
};
