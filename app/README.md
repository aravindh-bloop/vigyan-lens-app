# :app

**Owner:** SHARED

**What it does:** entry point (`VigyanLensApp`, `MainActivity`), navigation (`VigyanLensNavHost`)
and Hilt wiring. No feature logic lives here.

**Lifecycle:** `Application.onCreate` initialises nothing heavy (PERFORMANCE_RULES.md §3).

**Build:** arm64-v8a only; release = R8 full mode + resource shrinking; `benchmark` build type
for Macrobenchmark. `BuildConfig.SERVER_BASE_URL` points at our server (no keys in the app).
