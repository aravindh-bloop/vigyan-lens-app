# Decisions log

Numbered, append-only. Every decision, assumption about the WORLD half, deviation from
`MASTER.md` / `PERFORMANCE_RULES.md`, and new dependency (with size and reason) goes here.

| # | Date | Area | Decision | Why |
|---|---|---|---|---|
| D-001 | 2026-12-18 | git | Gallery imported at upstream `8f9a716b` as the first commit of an orphan `main`. Upstream history kept on remote `upstream` (local branch `upstream-main`). | Our history starts at the import, so every later commit is ours and readable by judges; upstream diffs stay possible. |
| D-002 | 2026-12-18 | docs | `docs/MASTER.md` is a text extraction of `docs/MASTER.pdf`; the PDF is authoritative. | The source was delivered as a PDF; agents need a greppable copy. |
| D-003 | 2026-12-18 | device | Development phone: Redmi Note 12 (`23027RAD4I`, Snapdragon 685 / SM6225, 5.5 GB usable RAM, Android 15 / API 35) → **MID tier** by MASTER's table. | Read via `adb getprop` and `/proc/meminfo`. |
| D-004 | 2026-12-18 | git | `origin` = github.com/aravindh-bloop/vigyan-lens-app (private, new). | Aravindh chose a fresh repo over force-pushing the old VIGYAN_LENS_V3. Make it public before judging if needed. |
| D-005 | 2026-12-18 | strip | Order changed from the brief: demo features were removed **before** the package rename. | Two Gallery code generators (protoc-kotlin, ML Kit schema compiler) do not escape the Kotlin keyword `in`; removing their users first made the rename a clean commit. |
| D-006 | 2026-12-18 | strip | The chat playground, prompt lab, agent runtime, skills, MCP, model-manager/home screens, notifications, ASR/TTS services and AICore runtime were removed in **one** commit. | They form one coupled cluster (chat UI ↔ agent runtime ↔ skills ↔ tools ↔ model-manager screens); splitting it would have meant editing code that was about to be deleted. The 10 self-contained demos each had their own commit. |
| D-007 | 2026-12-18 | modules | Kept Gallery code lives in an extra module `:third_party:gallery` (not in MASTER's list). Only `ai/llm` depends on it. | Keeps Google's code clearly separate (attribution, line counts) and enforces "no feature module imports Gallery classes". |
| D-008 | 2026-12-18 | package | Kotlin packages are `in.synacle.vigyanlens.*` (written with `` `in` `` in backticks). Reused Gallery code is `in.synacle.vigyanlens.gallery.*`. Generated protos use `vigyanlens.gallery.proto` / `vigyanlens.gallery.metrics`. Debug builds use applicationId suffix `.debug`. | `in` is a Kotlin keyword; protoc's Kotlin generator does not escape it. `.debug` lets a debug build sit next to a release build. |
| D-009 | 2026-12-18 | gallery | Removed from the kept Gallery code: Firebase Analytics (stubbed to a no-op), the MediaPipe-based EmbeddingGemma embedder (`services/semanticretrieval`), all protos except `LlmConfig` + metrics, all resources except the strings the kept code uses, all activities. | We send no analytics. The embedder pulls MediaPipe tasks-retrieval/text (large); ai/rag starts on BM25 (MASTER's fallback) and can re-add an embedder from upstream later. |
| D-010 | 2026-12-18 | build | AGP 9.1.1 (built-in Kotlin), Kotlin 2.2.21, Gradle 9.3.1, compileSdk 37, **minSdk 26**, Java/Kotlin 17, convention plugins in `build-logic/`. LiteRT-LM 0.21.0 declares minSdk 24, so minSdk 26 is possible (Gallery used 31). | Matches MASTER's hard constraints; versions inherited from Gallery so the LiteRT-LM runtime keeps working. |
| D-011 | 2026-12-18 | modules | `ai/vision` depends on `platform/camera` (for `Frame`). `core/testing` depends on every api module (it holds their Fakes). | ai and platform sit on the same layer; vision needs frames. Fakes need the interfaces they fake. |
| D-012 | 2026-12-18 | contracts | `SensorSample`, `MicFrame` and camera `Frame` are pooled / reused objects valid only inside the collector call. | Zero allocation per sample/frame (PERFORMANCE_RULES §4). Consumers copy what they keep. |
| D-013 | 2026-12-18 | contracts | `AppDispatchers.dedicated(name)` returns our own `DedicatedDispatcher` (dispatcher + close) instead of a coroutines `CloseableCoroutineDispatcher`. | Lets tests return a virtual-time dispatcher while production closes a real thread. |
| D-014 | 2026-12-18 | contracts | `LocalizedText` accepts a plain string (English only) or `{"en","ta"}`. Built-in specs must have Tamil (validator rule); planned lessons may be English only. | Planned lessons come from the cloud and may not have Tamil; heroes must work in Tamil offline. |
| D-015 | 2026-12-18 | contracts | `Phase.tutor` may contain `{placeholders}` filled by code from `MeasurementResult.values`. | Pre-written text can still quote the student's numbers with zero AI calls; the LLM never computes numbers. |
| D-016 | 2026-12-18 | assumption | WORLD's ARCore session will implement `ArFrameSource` and produce `StudentAction.Pour` amounts (REQUESTS R-001, R-002). | Needed for one-camera-owner and volume conservation. |

## Line counts (cloc, code lines, excluding blanks/comments)

| Snapshot | Kotlin | All languages | Measured |
|---|---|---|---|
| Gallery as imported (`8f9a716b`) | 145,120 | 160,130 | 2026-12-18 |
| Gallery code kept (`third_party/gallery`) | 8,383 | 8,590 (Kotlin + proto + XML) | 2026-12-18, after Phase 0 |
| Ours (everything else, excl. docs) | 1,526 | 2,050 (Kotlin + Gradle + XML) | 2026-12-18, after Phase 0 |

Gallery kept = 5.8 % of the imported Kotlin. "Ours" grows from here; re-run
`cloc --vcs=git third_party/gallery` vs `cloc --vcs=git --exclude-dir=third_party,docs .`.

## Dependencies added (size = AAR/JAR download size, rounded)

| Dependency | Module | Size | Reason |
|---|---|---|---|
| kotlinx-coroutines-core/android 1.10.2 | all | ~1.6 MB / ~0.1 MB | Coroutines + Flow everywhere (MASTER code rules). |
| kotlinx-serialization-json 1.9.0 | domain, ai/cloud, server | ~0.8 MB | Spec and server JSON; compile-time, no reflection. |
| Hilt 2.60.1 | all Android modules | ~0.2 MB runtime | DI (MASTER code rules); inherited from Gallery. |
| Compose BOM 2026.12.00, material3, navigation-compose | UI modules, app | inherited | UI toolkit; inherited from Gallery. |
| androidx.profileinstaller 1.4.1 | app | ~0.05 MB | Baseline Profiles for cold start (PERFORMANCE_RULES §3). |
| Ktor server 3.4.3 (netty, sse, content-negotiation, status-pages) + logback | server only | not in APK | Server (MASTER: Ktor). |
| Turbine 1.2.1, kotlinx-coroutines-test | tests only | not in APK | Flow tests. |
| androidx.benchmark macro 1.4.1, uiautomator | benchmark only | not in APK | Macrobenchmark. |
| LiteRT-LM 0.21.0, WorkManager, DataStore, Gson, Moshi, protobuf-lite, exifinterface | third_party/gallery | inherited | The reused Gallery runtime + downloader need them. |
