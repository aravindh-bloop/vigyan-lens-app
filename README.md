# VIGYAN LENS

**A pocket science lab and AI tutor for Class 6–8. Point the phone, run the experiment, ask anything. It works online and offline.**

[![CI](https://github.com/aravindh-bloop/vigyan-lens-app/actions/workflows/ci.yml/badge.svg)](https://github.com/aravindh-bloop/vigyan-lens-app/actions/workflows/ci.yml)
![Platform](https://img.shields.io/badge/platform-Android%208%2B-3DDC84)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF)
![License](https://img.shields.io/badge/license-Apache--2.0-blue)

<p align="center">
  <img src="docs/img/showlearn-ask.jpg" width="200" alt="Show & Learn: point at a fan and ask by text or voice">
  <img src="docs/img/showlearn-teach.jpg" width="200" alt="Show & Learn: AR lesson with part labels and a motor cut-away">
  <img src="docs/img/settings.jpg" width="200" alt="Settings">
  <img src="docs/img/offline-tutor.jpg" width="200" alt="Offline AI tutor">
</p>

**[⬇ Download the APK (73 MB)](https://github.com/aravindh-bloop/vigyan-lens-app/releases/latest/download/vigyan-lens-0.1.0.apk)** · [Release page and checksum](https://github.com/aravindh-bloop/vigyan-lens-app/releases/latest) · Built for the **iQOO Builders Cup 2026**

---

## The problem

Most Class 6–8 students meet science as text. Labs are scarce, and a tutor who answers *your* question is rarer still. Phones are
everywhere, but cloud AI fails exactly where students are: weak or no internet, and shared data plans.

## The solution

VIGYAN LENS turns the phone's own sensors and camera into lab equipment, and puts an AI tutor behind every screen.

| | |
|---|---|
| **Run real experiments** | Swing a pendulum and the gyroscope measures its period. Blow into lime water and the camera watches it turn milky. Code computes the result; the AI never does the maths. |
| **See it in AR** | The camera is the background, a 2D overlay is anchored by the gyroscope, and a hand pinch (or a finger) grabs the pendulum bob. No ARCore needed, so it runs on far more phones. |
| **Show & Learn** | Point at a fan. The phone recognises it on the device, a small bar with a mic lets you ask by text or voice, and the lesson builds over the real fan: labelled parts, spinning blades with airflow, a motor cut-away, five read-aloud steps, a quick check. |
| **Ask anything** | The tutor answers the student's own question in two simple sentences. Online it uses our server; offline it uses a model on the phone; with neither it shows the matching passage of the lesson. A student is never left without an answer. |

## Features

- **Two full chapters:** *Simple Pendulum* (physics) and *Lime Water* (chemistry), each with a nine-phase flow: hook → predict → setup → measure → visualize → analyze → compare → explain → quiz, plus an AR experience.
- **Two more experiments** (*Pulse Lab* and *Clinometer*) ship as validated content specs that run through the same engine, showing that a new experiment is a JSON file, not new code.
- **Show & Learn (fan):** on-device object recognition, voice or text question, AR teaching with a motor x-ray, tap-a-label facts and a quiz.
- **Hand tracking:** MediaPipe hand landmarks drive a forgiving pinch-to-grab; touch always works as well.
- **Speech:** on-device speech recognition for questions and text-to-speech that reads steps aloud.
- **Thermal and battery aware:** the app lowers frame rates, pauses hand tracking, or unloads the model as the phone heats up, instead of getting slow or crashing.
- **English only,** written for Class 6–8 reading level.

## How the AI tutor decides (the router)

Every AI request goes through one pure, unit-tested policy. Pre-written content never calls a model.

| Situation | Answer comes from |
|---|---|
| Online, server reachable (default) | **Cloud:** Groq `qwen/qwen3.8-27b`, with Gemini `gemini-3.1-flash-lite` as backup |
| Offline, or "Use online AI" switched off | **On-device LLM** (Gemma 4 E2B via LiteRT-LM), loaded on demand |
| Phone too hot (critical) or battery ≤ 15 % | Skip the model, use the lesson text |
| No model and no network | **Lesson text**, labelled "From your lesson" |

Safeguards: answers are grounded in the lesson notes, numbers that are not in the lesson are rejected, and the maths for every measurement is ordinary
tested code. API keys never ship in the app; they live only on our server.

## Architecture

```mermaid
flowchart TB
  subgraph UI["feature/*  (Compose)"]
    home[home] --- lab[lab] --- heroes[heroes] --- showlearn[showlearn] --- scan[scan]
  end
  subgraph DOM["domain/*"]
    exp["experiments: spec, validator, 9-phase runtime"]
    sl["showlearn: lessons, object tutor, view model"]
  end
  subgraph AI["ai/*"]
    router["router (pure policy)"] --> llm["llm: on-device"]
    router --> cloud["cloud client"]
    vision["vision: hands, object spotter"]
    rag["rag: lesson search"]
  end
  subgraph PLAT["platform/*"]
    ar["ar: camera + overlay + gyro anchor"]
    sensors --- camera --- speech
  end
  UI --> DOM --> AI
  DOM --> PLAT
  cloud -->|HTTPS| server["server (Ktor on Render): keys, cache, rate limit, spend cap"]
  server --> groq[Groq] & gemini[Gemini]
```

Dependency direction is strictly `feature → domain → ai / platform → core`. Each module exposes an `api/` interface, hides its
implementation in `impl/`, has a fake for tests and a one-page README.

| Module | What it does |
|---|---|
| `app` | Entry point, navigation, dependency injection, settings |
| `core/*` | Shared types, design system, device profile and thermal tiers, test fakes |
| `platform/ar` | Camera preview, Compose overlay, gyroscope anchoring, frame routing |
| `platform/sensors, camera, speech, assets` | Sensor pipelines and signal processing, camera frames, STT and TTS |
| `ai/router` | The routing policy above |
| `ai/llm, cloud, rag, vision` | On-device model runtime and downloads, server client, lesson search, hand and object models |
| `domain/experiments` | Experiment spec, validator, nine-phase runtime, tutor lines |
| `domain/showlearn` | Object lessons, grounded object tutor, Show & Learn state machine |
| `feature/*` | The screens |
| `server` | Ktor backend: AI proxy, response cache, rate limiter, cost log |
| `content` | Experiments and lessons as JSON plus schemas; no code needed to add one |
| `tools/validate-content` | Validates every content file; runs in CI |
| `benchmark` | Macrobenchmark and baseline profile |

## Quality

- **300+ unit tests** across 58 test files: routing combinations, signal processing, spec validation, the tutor, the Show & Learn state machine, object voting, the server.
- **CI on every push:** content validation, debug build, all unit tests (including the server), and Android lint. See the badge above.
- **Content is validated data:** the engine loads any experiment or lesson that passes the JSON schema check.
- **Errors are values,** not exceptions; no global coroutine scopes; sensors, camera, microphone and models are started and stopped with the screen that shows them.
- **82 logged design decisions** with the reason for each, in [`docs/DECISIONS.md`](docs/DECISIONS.md), including the ones that were reversed.
- **Release build is R8-minified and signed,** and was smoke-tested on a real phone (this caught a MediaPipe crash that only appears in release builds).

## Measured performance

Measured on a **OnePlus Nord CE 3 Lite** (a mid-range phone) with `adb`, debug build unless noted. Full table with build, date and method in [`docs/PERF.md`](docs/PERF.md). Anything not measured is marked *untested on device*.

| What | Result |
|---|---|
| AR screen frame time (camera + overlay, 1,205 frames) | 23 ms median, 29 ms p95, 0.08 % janky |
| App memory on the AR screen | 238 MB (no language model loaded) |
| Online answer, end to end on the phone (release build) | 1.7 s |
| Server tutor reply (Groq, through our server) | 215 ms median |
| On-device answer, Gemma 4 E2B on CPU | first answer about 23 s including model load, next about 10 s |
| Object recognition (fan spotter) | 55 ms per frame, about 4 per second |
| Cold start (debug build, median of 5) | 2.1 s |
| Heat during a short AR session | thermal status normal, battery 31.7 → 32.6 °C |

Honest limits: sustained heat, battery drain per hour and a full release-build performance pass are still to be measured. On-device answers are slow on this
phone class, which is why online is the default and the on-device model is the offline fallback.

## Install and try it

**Phone (Android 8+, 64-bit ARM):** download the APK above, allow *install unknown apps* for your browser or file manager, open it. Camera and
microphone permissions are requested only when a feature needs them.

1. **Pendulum:** Home → Physics shelf → *Simple Pendulum* → follow the nine phases, then open the AR view.
2. **Lime Water:** Home → Chemistry shelf → *Lime Water*.
3. **Show & Learn:** Home → *Show & Learn*, point at a fan (or tap *This is a fan, teach me*), ask a question by typing or with the mic.
4. **Offline tutor (optional):** Settings → *Offline AI tutor* → Download (2.5 GB, Wi-Fi). Toggle *Use online AI when connected* to force on-device answers.

The first online answer after a quiet spell can take up to a minute while the free server wakes; the app answers from the lesson text meanwhile.

## Build from source

Requirements: JDK 21, Android SDK platform 37.

```bash
./gradlew assembleDebug                  # debug APK
./gradlew assembleRelease                # signed if ~/.vigyan-release/keystore.properties exists, otherwise debug-signed
./gradlew testDebugUnitTest :server:test # all unit tests
./gradlew lintDebug                      # Android lint
./gradlew :tools:validate-content:run    # validate every experiment and lesson
./gradlew :server:run                    # local server on :8080 (see server/.env.example)
```

The two small vision models (hand tracking 7.8 MB, object spotter 18.6 MB) are downloaded by Gradle at build time, SHA-256 checked, and packaged in the APK.
The 2.5 GB language model is never bundled; the user downloads it. To point a build at your own server, set `vigyan.serverUrl` in `gradle.properties`.

**Deploy the server:** `render.yaml` is a Render Blueprint. Create it from this repo and enter `GROQ_API_KEY` and `GEMINI_API_KEY` when asked. Keys are never in the repo.

## Privacy and safety

- No account, no tracking, no ads. Camera frames used for recognition stay in memory and are never saved or uploaded.
- When the offline tutor is used, questions never leave the phone.
- Online questions go to our server, which forwards the text to the AI provider; the server logs only task, model, timings and cost (no prompts, images or user identifiers) and caches answers to repeated questions.
- Large downloads are opt-in, Wi-Fi only by default, resumable and checksum-verified.

## Roadmap and known limits

- Show & Learn teaches **one object, the fan**; the pack format and tutor are built to take more, and the recognition model already knows many objects.
- Fan recognition has been verified on the phone for the scan and teach flow, but not yet tuned on many real fans; a manual button covers a miss.
- Some older screens still keep text in code instead of resource files.
- Performance work still to do: release-build benchmarks, sustained-heat and battery runs.
- Licence review of the two bundled vision models is pending before any store release.

## Documentation

[`docs/MASTER.md`](docs/MASTER.md) product and architecture · [`docs/PERFORMANCE_RULES.md`](docs/PERFORMANCE_RULES.md) budgets ·
[`docs/CONTRACTS.md`](docs/CONTRACTS.md) module interfaces · [`docs/DECISIONS.md`](docs/DECISIONS.md) every decision ·
[`docs/PERF.md`](docs/PERF.md) measurements · [`docs/CONTENT_GUIDE.md`](docs/CONTENT_GUIDE.md) add an experiment without code ·
[`docs/SHOWLEARN_PLAN.md`](docs/SHOWLEARN_PLAN.md) Show & Learn design

## Third-party code

About 33,500 lines of Kotlin in this repository are our own. The on-device language-model runtime and the model download manager reuse
Apache-2.0 code from Google AI Edge Gallery, kept in `third_party/gallery` and used by a single module (`ai/llm`); see [`NOTICE`](NOTICE).
MediaPipe, CameraX, Jetpack Compose, Hilt and Ktor are used as libraries.

## License

Apache License 2.0. See [`LICENSE`](LICENSE) and [`NOTICE`](NOTICE).
