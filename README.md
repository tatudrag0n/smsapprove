# smsapprove

**SMS verification codes for your AI agent — with consent, and nothing else.**

Your agent asks. Your phone shows what is being asked and why. You tap
**Allow**. Only the extracted code leaves the phone, end-to-end encrypted,
through a relay you host yourself. The SMS body never leaves the device,
the relay never sees plaintext, and nothing is stored after one reveal.

```
agent ──MCP──▶ smsapprove-mcp ──▶ relay (your Cloudflare Worker, ciphertext only)
                                  ▲  ▲
                     request      │  │  approved ciphertext
                                  ▼  │
                              Android app ──▶ you tap Allow
```

## Why not just forward all SMS to a webhook?

Because that is how SMS-stealing malware behaves, and because an SMS inbox
contains bank alerts and password-reset codes. Existing forwarders
(android_income_sms_gateway_webhook, android-sms-gateway, Holocron) move
every message. PocketOTP proved the MCP shape but its relay is closed
source, account-based, and stores codes in plaintext for 15 minutes.

smsapprove inverts the flow:

| | forwarders | PocketOTP | smsapprove |
|---|---|---|---|
| What leaves the phone | every SMS body | extracted codes, automatically | extracted code, **only after you approve that request** |
| Relay | yours / none | hosted, closed source | **yours, fully open source** |
| Relay sees | plaintext | plaintext (15 min) | **ciphertext only (AES-256-GCM)** |
| Account | no | email + plan limits | **none** |
| Reveal | stored | stored 15 min | **one-time, then deleted** |
| Bank/payment SMS | forwarded | blocklisted | blocklisted on-device, never extracted |

## Security model in one paragraph

Approval happens **outside the model's context**: there is no MCP tool that
approves, so a prompt-injected agent cannot grant itself access. Extraction
happens on-device; financial keywords block extraction entirely. Requests
expire in ≤5 minutes, fulfilled payloads in ≤60 seconds, and a payload is
deleted on first read. The pairing key exists only on the phone and in the
MCP server. See [docs/THREAT_MODEL.md](docs/THREAT_MODEL.md) — including the
honest residual risk: once a code enters a hosted model's context, that
provider may log it. **Do not use this for banking 2FA.**

An opt-in **auto-approve switch** (default off) can waive the tap for
1 hour, 4 hours, or without a time limit until switched off manually.
Enabling it requires a warning confirmation (unlimited requires a
second, stronger one); while active, the resident notification and the
app screen show a prominent warning with the expiry, every
auto-approval posts a loud notice with purpose/sender and an audit-log
entry, and the financial-SMS block still applies. Leave it off unless
you are actively expecting requests you would approve anyway.

## Status

v0.1 MVP: relay + MCP server + Android app (sideload APK; Google Play
restricts `RECEIVE_SMS` to default SMS handlers, so Play distribution is
out of scope by design).

## Quick start

[![Deploy to Cloudflare](https://deploy.workers.cloudflare.com/button)](https://deploy.workers.cloudflare.com/?url=https://github.com/tatudrag0n/smsapprove/tree/main/relay)

1. Deploy the relay with the button above (it prompts for the
   `AGENT_TOKEN` / `DEVICE_TOKEN` secrets — generate long random values,
   e.g. `openssl rand -hex 32`), or manually: `cd relay`,
   set the same secrets with `wrangler secret put`, `wrangler deploy`.
2. Generate a pairing key: `node -e "import('./src/crypto.mjs').then(m=>console.log(m.generatePairingKey()))"`
3. Install the Android app, enter relay URL + device token + pairing key,
   grant SMS + notification permission.
4. Point your MCP client at `mcp/server.mjs` with env
   `SMSAPPROVE_RELAY`, `SMSAPPROVE_AGENT_TOKEN`, `SMSAPPROVE_PAIRING_KEY`.
5. Agent calls `sms_wait_for_code({purpose: "Hark login"})`; you tap Allow.

## Let your AI agent set it up

Copy-paste this prompt to your coding agent (Claude Code, Codex, etc.)
and it should do the setup end to end, asking you only for the phone
taps and logins only you can do:

```text
smsapprove（github.com/tatudrag0n/smsapprove）をセットアップして。READMEを読んで、リレーのデプロイからMCP登録、テスト要求で私がスマホで許可してコードが届く確認まで全部やって。私の操作が要るのはスマホのタップとログインだけに絞って。トークンとキーはチャットやログに出さないこと。自動承認はOFFのまま。課金が発生する操作はしないこと。
```

## Android foreground service type

The polling service runs as a `specialUse` foreground service (subtype
declared in the manifest), not `dataSync`. No standard FGS type describes
waiting for a user-consented approval request that expires within a short
TTL, and Android 15+ caps `dataSync` at 6 hours per 24 hours in the
background and forbids starting it from `BOOT_COMPLETED` — in practice the
poller silently died hours after launch. `specialUse` has no such cap.
The app also needs a battery-optimization exemption (it prompts on first
save); without it, Doze/OEM power management can still kill polling. The
resident notification and the main screen show the last successful poll
and the most recent error, so a dead connection is visible instead of
silent.

## 日本語

AIエージェントにSMS認証コードを渡すための、同意ファーストなOSS。
エージェントが要求し、スマホに「何のために・どの送信元か」が表示され、
本人が許可したときだけ、端末内で抽出されたコードがE2E暗号化されて
自分のリレー経由で渡る。本文は端末外に出ない。銀行系SMSは抽出自体を
ブロックする。リレーも含め全てOSS・アカウント不要。

## License

MIT
