# VIGYAN LENS

A native Android science lab and AI tutor for Class 6–8 students: AR experiments driven by the
phone's sensors, taught by an AI tutor that runs on the phone, with the cloud only for heavy jobs.
English only. Built for the iQOO Builders Cup.

<p align="center">
  <img src="docs/img/showlearn-ask.jpg" width="190" alt="Show & Learn: point at a fan and ask by text or voice">
  <img src="docs/img/showlearn-teach.jpg" width="190" alt="Show & Learn: AR lesson with part labels and a motor cut-away">
  <img src="docs/img/settings.jpg" width="190" alt="Settings">
  <img src="docs/img/offline-tutor.jpg" width="190" alt="Offline AI tutor download screen">
</p>

## Install (Android, arm64, Android 8+)

Download `vigyan-lens-0.1.0.apk` from the [latest release](../../releases/latest), allow "install unknown apps" for your browser or
file manager, open the file and install. Camera and microphone permissions are asked only when a feature needs them.
The APK is 73 MB and already includes the hand-tracking and object-spotting models, so it works offline for everything except the
optional AI tutor model (2.5 GB). Get that one from Home → Settings → **Offline AI tutor** on Wi-Fi; without it the tutor answers
from the lesson text, labelled "From your lesson". Answers come from our server (Groq, with Gemini as backup) when the phone is online, and from the on-device model or the lesson text when it is not. The first online answer after a quiet period can take up to a minute while the free server wakes.

## What you can do

- **Pendulum, Lime Water, Pulse, Clinometer:** guided experiments (predict, measure with the phone's sensors or camera, analyse, explain, quiz), each with a tutor you can ask.
- **Pendulum AR and Lime Water AR:** the camera with a 2D overlay anchored by the gyroscope; grab the bob with a pinch (MediaPipe hands) or a finger.
- **Show & Learn:** point at a fan. The phone recognises it on the device, a small bar with a mic lets you ask by text or voice, and the lesson
  builds in AR: labelled parts, spinning blades with airflow, a motor cut-away, five read-aloud steps and a quick check.
- **Offline-first AI tutor:** on-device LLM (LiteRT-LM) first, cloud only when configured, lesson text as the final fallback, so a student is never left without an answer.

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
content/                  experiment specs, lessons, Show & Learn packs (JSON)
docs/                     MASTER, PERFORMANCE_RULES, CONTRACTS, DECISIONS, PERF, REQUESTS
```

Dependency direction: feature → domain → ai / platform → core.

## Build and run

Requirements: JDK 21, Android SDK with platform 37.

```
./gradlew assembleRelease               # app/build/outputs/apk/release/app-release.apk (R8-minified)
./gradlew assembleDebug                 # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest :server:test
./gradlew lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
./gradlew :server:run                   # local server on :8080
```

No API keys are ever in the app or the repo; the server reads them from environment variables.
The two small vision models (hand tracking 7.8 MB, object spotter 18.6 MB) are fetched at build time, SHA-256 checked, and packaged in the APK;
the large language model is downloaded by the user on demand, never bundled.

Release signing: put `storeFile`, `storePassword`, `keyAlias`, `keyPassword` in `~/.vigyan-release/keystore.properties` (or point
`VIGYAN_KEYSTORE_PROPERTIES` at a file). Without it the release build is signed with the debug key, so anyone can still build it.

## License

Apache License 2.0 — see `LICENSE` and `NOTICE`.
