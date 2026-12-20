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
| Redmi Note 12 | `07637543` debug, CPU | 2026-12-18 | Gemma 4 E2B: tutor TTFT median after D-032 (old system prompt), budget MID 4 s | 5.3 s EN (was 11.0 s on `5170e453`) | LLM Bench `bench_kinds=TUTOR`; `gemma-4-e2b-cpu-tutor-prefix-reuse.csv`; different runtime path, so see the same-build A/B below |
| Redmi Note 12 | `d4d89ce8` debug, CPU | 2026-12-18 | Gemma 4 E2B A/B, prefix reuse **off / on**: tutor TTFT median (5 EN) | **10.3 s / 5.5 s** | Same build, same short prompt; `…-ab-reuse-off.csv` / `…-ab-reuse-on.csv` |
| Redmi Note 12 | `d4d89ce8` debug, CPU | 2026-12-18 | Gemma 4 E2B A/B off / on: warm-up, decode, peak PSS | 7.7 s / 18.3 s; 5.4 / 5.3 tok/s; 1,658 / 1,817 MB | same runs (text-only; PSS within the 2.8 GB MID budget) |
| Redmi Note 12 | `d4d89ce8` debug, CPU | 2026-12-18 | Gemma 3 1B int4: load, warm-up, tutor TTFT median (5 EN), decode, peak PSS | 7.0 s, 6.2 s, 4.2 s (3.2–7.4 s), 5.5 tok/s, 1,834 MB | LLM Bench; `gemma3-1b-cpu-tutor.csv`. Quality: 3/5 EN answers start "I'm not sure." with wrong science → rejected (D-035) |
| Redmi Note 12 | `187b20ef` debug, CPU | 2026-12-18 | Qwen3.5 2B int8 (text): load (first, builds cache), warm-up, tutor TTFT median (5 EN), decode, peak PSS | 99.1 s, 14.4 s, 4.5 s (3.9–5.6 s), 3.6 tok/s, **3,484 MB** | LLM Bench; `qwen3.5-2b-cpu-tutor.csv`. Over the 2.8 GB MID budget; one answer contradicted the data ("period doubled when the length doubled") → rejected for MID (D-035) |
| Redmi Note 12 → PC server (real providers) | server with D-034 models (pre-SSE-fix build), debug app | 2026-12-18 | Tutor via Groq `qwen/qwen3.8-27b`: first streamed token / total; budget 1.2 s first token | 513 ms / 540 ms | Cloud check over `adb reverse` (home Wi-Fi/USB, PC server) |
| Redmi Note 12 → PC server (real providers) | server with D-034 models (pre-SSE-fix build), debug app | 2026-12-18 | Show & Learn parts via Gemini `gemini-3.1-flash-lite`: validated result; budget 2 s first result, 12 s timeout | 5.94 s (one schema repair: first reply used pixel boxes) | Cloud check, synthetic `fan.jpg` only |
| Redmi Note 12 | `feat/brain-speech` debug | 2026-12-18 | Speech: offline en-IN TTS voices; speech recognition (on-device) | Google TTS, 4 offline en-IN voices (chose `en-in-x-enc-local`); recognition available, **on-device: yes** | `--es speech_check 1`, logcat `VL_SPEECH`; two sentences spoken end to end in 6.9 s (includes speaking time) |
| Redmi Note 12 | `feat/brain-pendulum` debug, demo signal | 2026-12-18 | Pendulum pipeline on the phone with the **demo gyro signal** (simulated swing, real app pipeline): T for 1.00 m / 0.25 m; theory 2.006 / 1.003 s | 2.0037 s (−0.12 %) / 0.9988 s (−0.42 %); ratio 2.007; g = 9.85 m/s²; all gates passed | `--es lab_debug phys-pendulum --ez lab_demo true --ez lab_autoplay true`, logcat `VL_DebugLab`/`VL_Pendulum`. **A real swing is untested on device** (Checkpoint E) |
| Redmi Note 12 | same | 2026-12-18 | Real system-prefix sizes (Gemma 4 E2B) and their prefill time at load | tutor 72 tokens / 4.8 s; structured 42 tokens / 7.3 s | `VL_LlmRuntime` (`Conversation.getTokenCount()`); tutor prefix within the 100-token budget |
| Redmi Note 12 | same | 2026-12-18 | Personalised lab lines, end to end per line (40-token cap): on device (Gemma 4 E2B CPU) / cloud (Groq) | device 16.3 s (33 tokens), 22.8 s (39 tokens) while the gyro pipeline ran; cloud 237–640 ms | `VL_ROUTER` reports. Device lines arrived after the scripted student had moved on, so the pre-written lines stayed (no waiting, A.3c) |

All numbers above: thermal status NONE before and after each run. Untested on device: Qwen3.5 2B, Qwen3.5 2B VL, Gemma 3 1B (gated), any HIGH-tier phone, GPU on an 8 GB+ phone.

## OnePlus Nord CE 3 Lite basic pass (2026-12-19)

Basic parameters only, as asked; the full performance pass still waits until the app is complete. **Build:** `ac835ce2`, **debug APK** (not release, not minified, so startup and frame numbers are pessimistic). **Device:** OnePlus Nord CE 3 Lite (CPH2467), Android 15, Snapdragon 695 (SM6375), 7.2 GB RAM (MemTotal 7,562,712 kB), 1080x2400, up to 120 Hz panel. **Conditions:** on battery over wireless adb (no USB charging), Android thermal status 0 (normal) before and after, battery 31.7 to 32.6 C, 70-71 %. Measured with `adb shell am start -W` and `dumpsys gfxinfo` / `meminfo`.

| Parameter | Result | Notes |
|---|---|---|
| Cold start, `am start -W` TotalTime, 5 runs | 2079, 2056, 2194, 1863, 1796 ms (median 2056 ms) | process killed before each run; debug build |
| Memory (PSS) on Home and in the chapter hub | Home: parts only (Java heap 25 MB, native heap 10 MB, graphics 47 MB; total not captured). Chapter hub: `TOTAL PSS` 168.9 MB (RSS 283.7 MB) | |
| Memory (PSS) on the AR screen (camera + 2 pendulums) | 238.5 MB (RSS 355.7 MB) | no LLM loaded |
| Chapter hub scrolling, 790 frames | 12 ms median, 17 ms p90, 20 ms p95, 36 ms p99; janky 5.44 % (Android's current rule) | scripted swipes; debug build |
| AR screen, 20 s, 1205 frames | 23 ms median, 28 ms p90, 29 ms p95, 32 ms p99; janky 0.08 % | CameraX preview + Canvas overlay + game rotation vector; hand tracking off |
| Heat | status 0 throughout; battery 31.7 C before, 32.6 C after the AR run | short run, not sustained |
| On-device AI (Gemma 4 E2B, CPU) | first answer 22.6 s including model load (38 tokens); next answer 9.9 s (42 tokens) | measured earlier today, D-068; loaded model uses about 1.5 GB (earlier measurement) |
| Installed size | debug APK 67.8 MB | the 2.48 GB model is sideloaded, not in the APK |

**Not measured here (untested on device):** sustained heat, battery drain per hour, the AR screen with hand tracking on (earlier logs showed about 4 results per second at 150 to 190 ms latency while the phone reported thermal SEVERE on USB charging), release-build startup, low-memory behaviour, Show and Learn, PDF export time.

## Hand tracking (chemistry Measure)

| Device | Build | Date | What | Result | How |
|---|---|---|---|---|---|
| Redmi Note 7 Pro (violet, MIUI, Android 10) | uncommitted debug (D-077/D-078), MediaPipe tasks-vision 1.2.0, GPU requested with CPU fallback, 20 Hz cap, 320 px copy | 2026-12-20 | Chemistry Measure hand tracking: model load / per-result latency median, p95, max / delivered rate median / hand present | load ok, no fallback logged; 40 / 52 / 78 ms; 11.1 Hz; 251 of 437 results | logcat `VigyanHands` latencyMs (submit to result), ~40 s session with the user's real hand on the rear camera; user confirmed camera + cursor visible. Thermal status 0 after run (CPU 49-52 C, battery 33.8 C). Gesture accuracy (pinch/pour/drop success rate) **not yet measured** |
