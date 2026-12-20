# Contributing

- `node --test test/*.test.mjs` must pass.
- Security invariants are not negotiable: SMS body never leaves the device,
  approval happens outside model context, relay sees ciphertext only,
  one-time reveal. PRs that weaken these will be declined.
- Android: `android/build.sh` (needs a signing key in `signing/`, see README).
