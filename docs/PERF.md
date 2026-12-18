# PERF — measured numbers only

Every row is a measurement on a named device and build. No estimates. Desktop or emulator numbers
are labelled as such. Anything not listed here is **untested on device**.

| Device | Build (commit) | Date | Metric | Value | How measured |
|---|---|---|---|---|---|
| (device-independent) | `dbf39492` release, R8 full + shrink, arm64-v8a, unsigned | 2026-12-18 | Release APK size | 24,861,878 bytes (23.71 MiB); budget 30 MB | `ls -l app-release-unsigned.apk`; LiteRT native libs = 22.9 MB of it |

Budgets to check against: `docs/PERFORMANCE_RULES.md` §1.
| Redmi Note 12 (SM6225, 5.5 GB, Android 15) | `5170e453` debug, CPU (XNNPACK) | 2026-12-18 | Gemma 4 E2B: load (cached / first, builds weight cache) | 2.6 s / 26.1 s | LLM Bench, agent-run via adb; `docs/bench/2026-12-18-redmi-note-12/` |
| Redmi Note 12 | `5170e453` debug, CPU | 2026-12-18 | Gemma 4 E2B: warm-up | 5.7 s | LLM Bench |
| Redmi Note 12 | `5170e453` debug, CPU | 2026-12-18 | Gemma 4 E2B: tutor TTFT median (EN / TA), budget 600 ms | 11.0 s / 11.3 s | LLM Bench, 5 EN + 3 TA prompts, ≤60 tokens |
| Redmi Note 12 | `5170e453` debug, CPU | 2026-12-18 | Gemma 4 E2B: decode speed median | 4.9 tok/s | LLM Bench |
| Redmi Note 12 | `5170e453` debug, CPU | 2026-12-18 | Gemma 4 E2B: peak PSS, budget 1.6 GB | 2,563 MB | `Debug.getPss()` every 250 ms |
| Redmi Note 12 | `5170e453` debug, CPU | 2026-12-18 | Gemma 4 E2B: image→parts JSON, TTFT / total | 48.7 s / 126.7 s | LLM Bench, fan.jpg (our synthetic image) |
| Redmi Note 12 | `5170e453` debug, CPU | 2026-12-18 | Gemma 4 E2B: JSON validity (3 image + 1 page) | 1 / 4 | page→concepts valid after enum-case normalisation; image replies used pixel boxes and hit the 384-token cap |
| Redmi Note 12 | `5170e453` debug, CPU | 2026-12-18 | Qwen3.5 0.8B: load (cached), warm-up | 73.0 s, 5.5 s | LLM Bench |
| Redmi Note 12 | `5170e453` debug, CPU | 2026-12-18 | Qwen3.5 0.8B: tutor TTFT median (EN / TA), decode | 6.1 s / 7.3 s, 5.8 tok/s | LLM Bench |
| Redmi Note 12 | `5170e453` debug, CPU | 2026-12-18 | Qwen3.5 0.8B: peak PSS | 2,320 MB | LLM Bench |
| Redmi Note 12 | `5170e453` debug, GPU (OpenCL) | 2026-12-18 | Qwen3.5 0.8B: GPU load, then crash | 416 s, then killed by HyperOS at 1.4 GB GPU memory (cap 629 MB) | logcat timestamps |
| Redmi Note 12 | `5170e453` debug | 2026-12-18 | App → local server (fake provider) via `adb reverse`: health / tutor first event / vision result | 58 ms / 60 ms / 69 ms | Cloud check (`--es cloud_check all`); plumbing only, no real provider |

All numbers above: thermal status NONE before and after each run. Untested on device: Qwen3.5 2B, Qwen3.5 2B VL, Gemma 3 1B (gated), any HIGH-tier phone, GPU on an 8 GB+ phone.
