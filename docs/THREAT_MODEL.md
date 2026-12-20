# Threat model

## Assets
SMS bodies (never leave the phone), verification codes, pairing key,
agent/device tokens.

## Adversaries
1. **Prompt-injected agent** — SMS text or web content tries to make the
   agent exfiltrate codes. Mitigation: approval is on the phone, outside
   model context; no approve tool exists in MCP; purpose + sender hint are
   shown to the human; output is typed JSON with an untrusted-text warning.
2. **Compromised / curious relay** — sees only AES-256-GCM ciphertext,
   request purpose, timing. No accounts, no plaintext logs. Payload deleted
   on first read, ≤60s reveal window.
3. **Stolen agent token** — can create requests (phone shows them; human
   can deny) but cannot approve or decrypt without the pairing key.
4. **Stolen device token** — can list pending requests and submit
   ciphertext, but cannot read codes (no pairing key, no SMS access).
5. **Malicious SMS sender** — body is never forwarded; extraction is
   pattern-based; financial keywords block extraction; sender is shown.

## Residual risks (stated plainly)
- A code delivered to a hosted LLM may be retained in provider logs.
  Prefer local models; never use for banking/financial 2FA.
- OTP itself is a control that assumes a human carries the code between
  channels. This tool deliberately relaxes that for your own accounts.
- Android sideloading: verify the APK signing certificate fingerprint.
- RCS messages do not fire `SMS_RECEIVED`; notification-listener capture
  is a planned second path, not in v0.1.

## Non-goals
Sending SMS, reading inbox history, forwarding all messages, Play Store
distribution, iOS (third-party SMS reading is impossible there).
