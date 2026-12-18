# VIGYAN LENS — Performance & On-Device AI Rule Book

Binding rules for every agent and developer working on this repo. Read before writing code.
"MUST" = no exceptions without a DECISIONS.md entry explaining why. Every budget below is checked by a test or a benchmark, not by opinion.

Target device: iQOO 16 (flagship). Floor device: a 4 GB RAM mid-range Android phone — the app must still work there (cloud-routed AI, reduced effects).

---

## 0. Golden rules

1. **Nothing heavy runs unless the student can see or hear its result right now.** Every camera, sensor, model, render loop and network call is tied to a visible screen's lifecycle and stops when that screen leaves.
2. **Never block the main thread.** No I/O, model load, inference, JSON parsing >1 ms, or bitmap work on it. Ever.
3. **Never make the student wait for something you could have prepared earlier.** Prefetch, preload, pre-generate, cache.
4. **Degrade, never fail.** Every feature has a cheaper fallback, chosen automatically.
5. **Measure, don't guess.** No performance claim in docs, UI or pitch without a measured number from the real phone. Unmeasured = "untested on device".

---

## 1. Hard budgets (enforced in CI / benchmarks)

| Metric | Budget |
|---|---|
| Base APK (no models) | ≤ 30 MB |
| Cold start → first interactive frame | ≤ 800 ms on iQOO 16 |
| Open a built-in experiment | ≤ 300 ms (assets cached) |
| AR / UI frame time | p95 ≤ 16.6 ms on target (60 fps), never > 33 ms (30 fps floor) |
| Jank | < 1% janky frames per Macrobenchmark run |
| Main-thread long tasks | none > 16 ms during an experiment |
| App RAM (PSS), no LLM loaded | ≤ 400 MB |
| App RAM with LLM loaded | HIGH ≤ 1.6 GB target; **MID ≤ 2.8 GB** (D-035) |
| On-device LLM time to first token (model loaded) | **HIGH ≤ 1 s**; **MID ≤ 4 s, hidden by prefetch** (no screen ever waits on it); LOW: no on-device LLM (D-035) |
| On-device LLM reply length | ≤ 60 tokens default, hard cap 120; **in-experiment tutor lines ≤ 40** |

Reference devices: MID = Redmi Note 12 (SM6225, 5.5 GB, Android 15), measured in `docs/PERF.md`.
HIGH = a flagship (iQOO), to be re-benchmarked before the finale.
| Hand tracking inference | ≤ 20 ms per frame, run at ≤ 20 Hz |
| Cloud call (tutor step) | first streamed token ≤ 1.2 s; total timeout 8 s |
| Cloud call (vision / page scan) | first result ≤ 2 s; timeout 12 s |
| Battery | ≤ 8% per 15-minute session on target |
| Thermal | no sustained status ≥ SEVERE during a 15-minute session |
| Idle (app open, nothing happening) | ~0% GPU, camera/mic/sensors off |

A pull request that breaks a budget is not merged until fixed or the budget change is justified in DECISIONS.md.

---

## 2. App size & delivery

- **MUST NOT** bundle any ML model, large 3D asset, audio or video in the base APK.
- Models and AR asset packs are delivered **on demand** (Play Asset Delivery on-demand packs or own server) and **cached** on device. Each pack has a manifest: id, version, per-file size, SHA-256. Verify the hash before use; delete partial downloads.
- The on-device LLM is an **opt-in download** ("Enable offline tutor"): Wi-Fi only by default, resumable, progress shown, removable in Settings, never auto-downloaded on mobile data.
- Small models (hand tracking, classifier) download on the first visit to a feature that needs them, ideally prefetched while the student is on the experiment intro screen.
- Enable R8 full mode, resource shrinking, and split APKs by ABI. Ship arm64-v8a only unless a requirement says otherwise.
- 3D assets: GLB with meshopt/Draco geometry compression, KTX2 (Basis) textures, max 1024² textures, max ~20k triangles per object, shared materials. No uncompressed PNG/JPG textures in packs.
- No unused libraries. Every new dependency needs a size and justification line in DECISIONS.md.

---

## 3. Startup

- Ship **Baseline Profiles** and verify the gain with Macrobenchmark.
- Nothing ML, AR or network is initialised in `Application.onCreate`. Use App Startup / lazy init.
- First screen renders from local data only. Network work starts after first frame.
- No synchronous disk reads before first frame; preload small JSON on a background dispatcher.
- Measure cold, warm and hot start on every release build.

---

## 4. Threading & concurrency

- Kotlin coroutines everywhere. Dispatchers: `Main` (UI only), `Default` (CPU: signal processing, parsing), `IO` (disk/network), plus **one dedicated single-thread dispatcher per ML model** (models are not thread-safe; never share an interpreter across threads).
- Camera frame analysis runs on its own executor with **backpressure = keep only latest frame** (drop, never queue).
- Every coroutine is scoped to a lifecycle (ViewModel / screen scope). No `GlobalScope`. Cancellation must stop work within one frame.
- No `runBlocking` outside tests.
- Hot paths (per-frame, per-sample) allocate nothing: reuse buffers, preallocate arrays, use primitive arrays, no boxing, no lambdas capturing per frame, no string formatting per frame.

---

## 5. Camera

- **One owner of the camera** at any time (ARCore session when AR is on, otherwise CameraX). Everything else consumes frames from that owner — never open a second camera stream.
- Analysis resolution: the smallest that works (e.g. hands 256–320 px short side, pulse 64×48 ROI, classifier model input size). Preview resolution separate and capped at 1080p.
- Use YUV directly; convert only the region you need. Do not create a `Bitmap` per frame.
- Camera off the moment the screen using it is not visible. Torch off immediately after the pulse measurement.

---

## 6. Sensors & microphone

- Register sensors only during the measurement phase that needs them; unregister on phase exit, pause, or screen off.
- Sample at the lowest rate that meets accuracy (pendulum gyro ~50 Hz; breathing accelerometer ~25 Hz; magnetometer ~20 Hz). Use sensor batching (`maxReportLatency`) where real-time isn't needed.
- Signal processing (filters, FFT, peak detection) in preallocated ring buffers; FFT size fixed per experiment; heavy DSP in C++ (NDK) only if Kotlin profiling shows > 2 ms per window.
- Microphone: `AudioRecord` at 16 kHz mono for breath/sound unless pitch work needs 44.1 kHz. Raw audio is never stored or sent off the device.

---

## 7. Rendering & AR

- **ARCore** only while an AR screen is visible. Disable plane detection after the bench is placed. Depth API on only for experiments that need occlusion (hands + beaker). Light estimation: ambient intensity mode unless HDR is visibly needed.
- Render with Filament (SceneView). Target 60 fps on iQOO 16, adaptive drop to 30 fps under thermal pressure.
- **Render on demand**: if nothing moved and no animation is running, do not render a new frame.
- Draw-call budget ≤ 100 per frame; triangles ≤ 300k visible; use instancing for particles, bubbles, molecules.
- Particles: hard caps per effect (e.g. CaCO₃ cloud 1,500 → 600 → 250 by quality tier); GPU-side animation via material parameters, not per-particle CPU updates where possible.
- Max 3 custom materials per scene; no full-screen post-processing on the default quality tier.
- Transparent objects sorted once per layout change, not per frame.
- Dispose all entities, materials, textures and AR anchors on screen exit; verify counts return to baseline.

---

## 8. On-device AI — general

- Runtime: LiteRT / MediaPipe Tasks. Prefer **NPU** (vendor delegate) → **GPU** → **CPU (XNNPACK)**, chosen at first run by a quick benchmark and cached per device + model version.
- Models are **int8 or int4 quantised** unless accuracy tests show a regression.
- **Warm up** every model once after load (one dummy inference) on a background thread, before the student needs it.
- Load a model when the student enters a screen that will need it within ~10 s (e.g. **preload on the experiment intro**), not at app start.
- **Keep the LLM loaded while any lab/tutor screen is open** (`TutorEngine.hold()` bound to the screen). **Unload** when the student leaves the lab screens (3 s grace after the last hold closes), on `onTrimMemory(RUNNING_LOW+)`, or when thermal status ≥ SEVERE — the last two even while a screen holds it. Other models: unload when their screen is gone for > 30 s (D-033).
- **Never initialise the GPU backend** when available memory is below the model's GPU need (1.2 × file size + 512 MB; Android has no GPU-memory API and phone GPUs share RAM) (D-036).
- Never run two large models' inference simultaneously. Hand tracking and the LLM may be loaded together only on devices with ≥ 8 GB RAM.
- Run inference at the lowest useful rate: hands 15–20 Hz with interpolation for 60 fps rendering; classifier once per stable frame (when the camera stops moving), not continuously.
- Smooth noisy outputs (One-Euro filter for landmarks) instead of increasing inference rate.

## 9. On-device LLM (offline tutor)

- Model: ~1B parameters, int4, chosen by measured quality on our lesson eval set. Never ship a model we haven't measured on the target phone.
- **Narrow jobs only**: phase narration, hints, explaining the student's measured numbers, short grounded Q&A. Page scanning, chapter planning and vision go to the cloud.
- **Grounding**: every prompt includes the current experiment, phase, the student's measured values (computed in code) and retrieved lesson snippets from the on-device index. The LLM never computes numbers — code does, and passes results in.
- **Short context**: system prompt ≤ **100** tokens; per-experiment context as a compact structured block (`EXP:` / `DATA (exact):` / `NOTES:` / `Q:`); retrieved context ≤ 500 tokens; total prompt ≤ 1,000 tokens. The fixed system prefix is **prefilled once per model load and reused** (LiteRT-LM `prefillPrefaceOnInit` + `Conversation.clone()`, D-032).
- **Never wait on the LLM**: the pre-written line shows instantly; the personalised line is generated in the background (prefetch during MEASURE/VISUALIZE) and swapped in only when ready. No spinner ever waits on an LLM call.
- **Short output**: default max 60 tokens; stop sequences set; 2–3 sentences per reply.
- **Always stream** tokens to the UI; start TTS on the first complete sentence, not after the whole reply.
- **Pre-generate during idle time**: while the student is doing phase N (measuring, watching AR), generate the narration/hint for phase N+1 in the background, at low priority, and cancel it if the student leaves.
- One generation at a time; a new request cancels the old one.
- Pause generation and fall back to pre-written text if thermal status ≥ SEVERE or battery ≤ 15% and not charging.

## 10. Edge–cloud router

- One `AiRouter` decides where each task runs. Inputs: task type, connectivity, measured latency, battery, thermal headroom, model availability, RAM.
- Default routing:
  - Built-in experiment content → **pre-written, zero AI calls**.
  - Narration / hints / short Q&A → **on-device LLM** if downloaded and device healthy, else cloud, else pre-written fallback.
  - Page/PDF scan, chapter planning, Show & Learn parts/X-ray → **cloud**.
  - Object name (Show & Learn first result) → **on-device classifier**, refined by cloud.
- Every path has a timeout and a fallback; the student never sees a spinner longer than 2 s without partial content.
- Log every routing decision (task, target, latency, tokens, cost) for the perf report.

## 11. Cloud calls

- All API keys live **only on the server**. The app talks only to our server.
- Requests are **small**: images downscaled to ≤ 768 px long side, JPEG q≈70; text prompts trimmed.
- **Stream** responses; render partial results (object name → parts → details).
- **Strict JSON** outputs validated against a schema; invalid → one repair retry → fallback.
- **Cache** by content hash (page image, object class + crop hash, chapter text) on device and server. Cached hits must return in < 100 ms.
- **Prefetch** the next phase's cloud content while the student works on the current one.
- One in-flight request per feature; cancel superseded requests.
- Provider failover (credits model → Groq → Gemini → scripted fallback) on timeout or error.
- Server enforces per-session rate limits and a global spend cap; logs tokens and cost per lesson.
- Use HTTP/2 or HTTP/3, gzip/brotli, keep-alive connections; warm the connection when an AI-capable screen opens.

## 12. Memory

- Bitmaps: decode at display size, reuse via pools, never hold full-resolution camera frames.
- Respond to `onTrimMemory`: unload LLM first, then classifier, then drop asset caches.
- No leaks: LeakCanary in debug builds; a leak test opens and closes every experiment 30× and asserts memory returns to baseline.
- Large buffers (audio, landmarks, frames) are preallocated once per screen and released on exit.

## 13. Thermal & battery

- Register a thermal status listener and poll thermal headroom (`PowerManager.getThermalHeadroom`) every few seconds during heavy screens.
- Use **ADPF** performance hint sessions for the render and inference threads, reporting actual work durations.
- Quality tiers, switched automatically and smoothly:
  - **High**: 60 fps, full particles, depth on, hands 20 Hz.
  - **Medium** (headroom > 0.7 or status MODERATE): 30–45 fps, particles × 0.5, hands 15 Hz.
  - **Low** (status SEVERE): 30 fps, particles × 0.2, no depth, hands 10 Hz, LLM → cloud/pre-written.
  - **Critical**: stop AR rendering effects, show static diagram + text; keep the lesson usable.
- Screen-on wake lock only during active measurement; release immediately after.
- No background work when the app is not in the foreground. No periodic polling.

## 14. Network & offline

- Offline-first: built-in experiments, sensors, AR (cached packs), quiz, lab record, TTS and the downloaded LLM work in airplane mode.
- Show a clear offline badge; features needing the cloud say so and offer the offline alternative.
- All downloads resumable; never re-download what's cached and hash-valid.

## 15. UI

- Jetpack Compose: stable/immutable state classes, `remember`/`derivedStateOf` for derived values, `key` in lists, no recomposition per sensor sample (throttle UI updates to ≤ 30 Hz; the renderer can read at full rate).
- Skeleton/partial UI within 100 ms of any action; never a blank screen.
- Animations ≤ 300 ms, run on the render thread.
- Text-to-speech starts on the first sentence; can be skipped/muted instantly.

## 16. Observability & verification (required deliverables)

- **Debug HUD** (debug builds + hidden toggle): fps, frame ms p95, inference ms per model, active sensors/camera, RAM, thermal status, battery drain rate, current router target.
- **Macrobenchmark** tests: cold start, open each hero experiment, 60 s of each AR scene (frame timing).
- **Perfetto** trace captured for each hero experiment per release.
- `scripts/perf-report.sh`: adb batterystats, meminfo, gfxinfo, thermal for a 15-minute scripted session; outputs a table.
- `PERF.md`: only measured numbers, with device, build, date. Desktop/emulator numbers labelled as such.
- **Demo mode** with scripted sensor/hand/mic inputs for every experiment, used by tests and for recording.

## 17. Before every merge — checklist

- [ ] No new main-thread work; StrictMode clean in debug.
- [ ] No per-frame allocations in the touched hot path.
- [ ] Every new sensor/camera/model/loop has start + stop tied to lifecycle.
- [ ] Every new AI call has a timeout, a cache key, a fallback and is streamed.
- [ ] APK size delta reported; new dependency justified.
- [ ] Unit tests green; leak test green; benchmark budgets green (or DECISIONS.md entry).
- [ ] Docs updated (DECISIONS.md, PERF.md if numbers changed).

## 18. Things that are forbidden

- Bundling models in the APK.
- A second camera stream.
- Sensors, camera, mic, AR or inference running on a screen that is not visible.
- The LLM doing arithmetic, measurement or unit conversion.
- Blocking spinners longer than 2 s with no partial content.
- API keys in the app.
- Uncompressed textures, unbounded particle counts, unbounded LLM output.
- Any performance number in docs or the pitch that wasn't measured.
