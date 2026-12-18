# PERF — measured numbers only

Every row is a measurement on a named device and build. No estimates. Desktop or emulator numbers
are labelled as such. Anything not listed here is **untested on device**.

| Device | Build (commit) | Date | Metric | Value | How measured |
|---|---|---|---|---|---|
| (device-independent) | `dbf39492` release, R8 full + shrink, arm64-v8a, unsigned | 2026-12-18 | Release APK size | 24,861,878 bytes (23.71 MiB); budget 30 MB | `ls -l app-release-unsigned.apk`; LiteRT native libs = 22.9 MB of it |

Budgets to check against: `docs/PERFORMANCE_RULES.md` §1.
