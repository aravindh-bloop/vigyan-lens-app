# VIGYAN LENS

A native Android science lab and AI tutor for Class 6–8 students: AR experiments driven by the
phone's sensors, taught by an AI tutor that runs on the phone, with the cloud only for heavy jobs.
English and Tamil. Built for the iQOO Builders Cup by a two-person team.

- Product and architecture: [`docs/MASTER.md`](docs/MASTER.md) (authoritative PDF: `docs/MASTER.pdf`)
- Binding performance budgets: [`docs/PERFORMANCE_RULES.md`](docs/PERFORMANCE_RULES.md)
- Interfaces between the two halves: [`docs/CONTRACTS.md`](docs/CONTRACTS.md)
- Every decision and deviation: [`docs/DECISIONS.md`](docs/DECISIONS.md)
- Measured numbers only: [`docs/PERF.md`](docs/PERF.md)

## Base and our work

- **Base:** [Google AI Edge Gallery](https://github.com/google-ai-edge/gallery) (Apache-2.0),
  imported at upstream commit `8f9a716b`. We reuse only its **model download manager** (progress,
  resume, cache) and its **LiteRT-LM runtime** (on-device LLM inference, token streaming, cancel,
  image input). That code lives, reduced to 58 files, in `third_party/gallery` and is used only
  by `ai/llm`. See `NOTICE` and `docs/GALLERY_NOTES.md`.
- **Ours:** everything else — the experiment engine and 9-phase runtime, sensor and camera
  pipelines and DSP, the four hero experiments, AR scenes, hand tracking integration, Show & Learn,
  scan-plan-teach, the AI router, on-device RAG, speech, thermal/quality tiers, the Ktor server and
  all UI. Gallery-vs-ours line counts are tracked in `docs/DECISIONS.md`.

## Modules

```
app/                      entry point, navigation, DI wiring
core/common designsystem perf testing
platform/camera sensors ar assets speech
ai/llm vision rag cloud router
domain/experiments        spec, validator, 9-phase runtime, Measurement + ArScene contracts
feature/home lab heroes showlearn scan
server/                   Ktor backend: holds all keys, AI proxy, cache, cost log
benchmark/                Macrobenchmark + Baseline Profiles
third_party/gallery/      reused Gallery code (Apache-2.0)
content/                  experiment specs, lessons, Tamil text (JSON)
docs/                     MASTER, PERFORMANCE_RULES, CONTRACTS, DECISIONS, PERF, REQUESTS
```

Dependency direction: feature → domain → ai / platform → core.

## Build and run

Requirements: JDK 21, Android SDK with platform 37.

```
./gradlew assembleDebug                 # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest :server:test
./gradlew lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
./gradlew :server:run                   # local server on :8080
```

No API keys are ever in the app or the repo; the server reads them from environment variables.
On-device models are downloaded on demand, never bundled.

## License

Apache License 2.0 — see `LICENSE` and `NOTICE`.
