# Gallery notes — what we reuse and where it lives

Base: `google-ai-edge/gallery` pinned at commit `8f9a716bf518fd67a0dc288293e71fbc55cdb625`
(app version 1.0.25, LiteRT-LM Android 0.21.0). Paths below are relative to
`Android/src/app/src/main/java/com/google/ai/edge/gallery/` in that commit.

**Where they live now:** the same relative paths under
`third_party/gallery/src/main/java/in/synacle/vigyanlens/gallery/` (package
`in.synacle.vigyanlens.gallery`). Removed since import: everything under `ui/` except
`ui/llmchat/LlmChatModelHelper.kt`, `agent/`, `skills/`, `tools/`, `mcp/`, `services/`,
`runtime/aicore/`, notifications, Firebase. Only `ai/llm` may depend on `:third_party:gallery`.

## Project / Gradle
| What | Where in Gallery |
|---|---|
| Gradle root | `Android/src/settings.gradle.kts` (single `:app` module) |
| Version catalog | `Android/src/gradle/libs.versions.toml` (AGP 9.1.1, Kotlin 2.2.21, Gradle 9.3.1, compileSdk 37.1, minSdk 31, Hilt 2.60.1, KSP) |
| App module | `Android/src/app/build.gradle.kts` — protobuf-lite DataStore, Hilt, Firebase (disabled without `google-services.json`), MediaPipe tasks, ML Kit GenAI, CameraX, Media3, MCP SDK |
| ~190k lines Kotlin in one module | everything under `com.google.ai.edge.gallery` |

## Model download
| Piece | File | Notes |
|---|---|---|
| Model catalogue | `model_allowlists/<appVersion>.json` (repo root), fetched at runtime from `raw.githubusercontent.com/.../model_allowlists/<ver>.json`; local override `/data/local/tmp/model_allowlist_test.json` | Parsed by `data/ModelAllowlist.kt` → `data/Model.kt` |
| Download URL | `data/ModelAllowlist.kt:168` | `https://huggingface.co/<modelId>/resolve/<commitHash>/<modelFile>?download=true` unless `url` is given |
| Strategy interface | `data/ModelDownloader.kt` (`ModelDownloader`, keyed by `RuntimeType` via Dagger multibinding) | |
| LiteRT-LM file downloader | `data/LiteRtLmModelDownloader.kt` → `data/DownloadRepository.kt` (`DefaultDownloadRepository`) | Enqueues WorkManager unique work, observes `WorkInfo` progress, posts notifications |
| Worker | `worker/DownloadWorker.kt` | `HttpURLConnection`, **resume via `Range: bytes=<n>-`** on a partial `.tmp` file, progress (bytes, rate, ETA) via `setProgress`, unzip support (`DownloadZipExtractor`), slow-connection detection (`DownloadSlowConnectionDetector`), network monitor (`DownloadNetworkMonitor`) |
| Storage layout | `data/DownloadStorageManager.kt`, `Model.getPath()` (`data/Model.kt:313`) | `<externalFilesDir>/<normalizedName>/<commitHash>/<modelFile>` |
| Status | `data/ModelDownloadStatus.kt` | NOT_DOWNLOADED / PARTIALLY_DOWNLOADED / IN_PROGRESS / SUCCEEDED / FAILED |
| Missing | — | **No SHA-256 check** (only size); **no Wi-Fi-only constraint**. Our `ModelManager` adds both. |

## LiteRT-LM inference
| Piece | File | Notes |
|---|---|---|
| Runtime interface | `runtime/LlmModelHelper.kt` | callback API: `initialize/loadModel`, `resetConversation`, `runInference(resultListener)`, `stopResponse`, `cleanUp` |
| LiteRT-LM implementation | `ui/llmchat/LlmChatModelHelper.kt` (singleton `object`) | `Engine(EngineConfig(modelPath, backend, visionBackend, audioBackend, maxNumTokens, cacheDir))` → `engine.initialize()` → `engine.createConversation(ConversationConfig(samplerConfig, systemInstruction, tools, initialMessages))` |
| Backends | same file, `loadEngine()` | `Backend.CPU()`, `Backend.GPU()`, `Backend.NPU(nativeLibraryDir)`; vision backend must be GPU and audio CPU for Gemma 3n |
| Sampler | `createConversation()` | `SamplerConfig(topK, topP, temperature)`; null on NPU |
| Instance holder | `LlmModelInstance(engine, conversation)` stored on `Model.instance` | `conversationLock` serialises cancel/close (a cancel racing a close crashes natively) |

## Token streaming and cancel
| Piece | Where | Notes |
|---|---|---|
| Streaming | `LlmChatModelHelper.runInference()` → `conversation.sendMessageAsync(Contents, MessageCallback, extraContext, maxOutputToken)` | `MessageCallback.onMessage(Message)` per chunk (`message.toString()` = text delta; thinking in `message.channels["thought"]`), `onDone()`, `onError(Throwable)` |
| Max output tokens | `EXTRA_CONTEXT_MAX_OUTPUT_TOKENS` (`runtime/LlmModelHelper.kt`) → `maxOutputToken` arg | per-call cap — we use this for the 60/120 budget |
| Cancel | `stopResponse()` → `conversation.cancelProcess()` | engine then calls `onError(CancellationException)` |
| KV cache / system prefix | `ConversationConfig.systemInstruction` | system prompt lives in the conversation; reused across turns until `resetConversation` |
| Metrics | `common/metrics/MetricsTracker.kt`, `LitertlmInferenceMetricsTracker.kt`, `MemoryMonitor.kt` | TTFT / decode speed / memory per turn |
| Benchmark | `ui/benchmark/LlmBenchmarkRunner.kt`, `BenchmarkViewModel.kt` | prefill/decode tokens/s; reference for our LLM Bench |

## Image input
| Piece | Where | Notes |
|---|---|---|
| Image to model | `runInference(images: List<Bitmap>)` → `Content.ImageBytes(ImageUtils.encodeTga(bitmap))` | images first, then `Content.Text` |
| Encoder | `common/ImageUtils.kt:33` `encodeTga()` | handles hardware bitmaps by copying |
| Enabling vision | `EngineConfig.visionBackend` non-null at load (`supportImage = true`) | model must have `llmSupportImage` |

## What we wrap (our side)
- `ai/llm` `LiteRtTutorEngine` reuses the engine/conversation/cancel pattern above behind `TutorEngine`.
- `ai/llm` `ModelManager` reuses the WorkManager + `Range` resume download pattern, adds SHA-256 + Wi-Fi-only.
- No feature module imports Gallery classes or `com.google.ai.edge.litertlm.*` directly.
