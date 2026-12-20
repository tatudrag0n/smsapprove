# Prior art (checked 2026-12-20)

- **PocketOTP** (pocketotp.com): Android app Apache-2.0, MCP
  `wait_for_code`, approval only for *sending*, codes stored plaintext on
  hosted relay 15 min, email account, paid tiers. Self-hosted relay
  "planned". <- closest competitor; our gap is fully-OSS + E2E + approval
  for *reading*.
- **SMS8** (sms8.io): MCP send/read/OTP via paired phone, hosted, API key.
- **mcp-adb-sms**: MCP over USB ADB; local only, no approval UI.
- **android-sms-gateway** (capcom6), **android_income_sms_gateway_webhook**
  (bogkonstantin), **Holocron**, **OpenSMS**: forward SMS bodies to
  webhooks/APIs. No consent-per-request, no MCP, plaintext.
- **roshi-google-messages-mcp**: local Google Messages archive/search;
  redacts OTPs (opposite goal).
- Google Play SMS policy: `RECEIVE_SMS` effectively requires default SMS
  handler status; sideload/F-Droid/Obtainium is the distribution path.
