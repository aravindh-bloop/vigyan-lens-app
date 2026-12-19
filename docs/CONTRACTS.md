# Contracts: the boundary between BRAIN and WORLD

Every module exposes its public interface in its `api/` package; implementations are `internal`
in `impl/`; a Fake for every interface lives in `core/testing`. Build against the interface + Fake,
never against the other side's implementation. Changing anything below needs both of us to agree
(log it in `DECISIONS.md`). Requests to the other side go in `REQUESTS.md`.

Package root: `in.synacle.vigyanlens` (Kotlin needs `` `in` `` in backticks in `package`/`import`).

| Interface | Module (`api/`) | What it is | Implements | Fake |
|---|---|---|---|---|
| `Outcome`, `AppError` | core/common | Errors are values; nothing throws across modules | SHARED | — |
| `AppDispatchers`, `DedicatedDispatcher`, `MonotonicClock` | core/common | Main/Default/IO + one single-thread dispatcher per ML model; injectable time | BRAIN | `TestAppDispatchers`, `TestClock`, `ManualClock` |
| `DeviceProfile`, `DeviceTier`, `DeviceProfileProvider` | core/common | HIGH/MID/LOW tier, RAM, ARCore, chosen LLM | BRAIN | `FakeDeviceProfileProvider` |
| `ThermalMonitor`, `ThermalState`, `ThermalStatus` | core/perf | Thermal status listener + headroom polling during heavy screens | BRAIN | `FakeThermalMonitor` |
| `PerformanceHints`, `HintSession` | core/perf | ADPF hint sessions (API 31+, else null); report actual work per frame/unit | BRAIN — WORLD uses it for the render thread | `FakePerformanceHints` |
| `QualityTier`, `QualityTierSource` | core/perf | HIGH/MEDIUM/LOW/CRITICAL with knobs: `targetFps`, `particleScale`, `depthAllowed`, `handTrackingHz`, `llmOnDeviceAllowed`, `arEffectsEnabled` | BRAIN (source) — WORLD reads it for rendering | `FakeQualityTierSource` |
| `CameraHub`, `Frame`, `FramePlane`, `CameraState` | platform/camera | The only camera owner; `frames(consumerId, size, maxHz)` keep-latest fan-out of YUV planes (no Bitmaps); `torch(on)` | BRAIN | `FakeCameraHub` (uniform-colour frames, default 72 bpm pulse) |
| `ArFrameSource` | platform/camera | While AR runs, the ARCore session feeds CameraHub so nobody opens a second stream | **WORLD** (ARCore session) | — |
| `SensorService`, `SensorSample`, `SensorType` | platform/sensors | `stream(type, rateHz)`; registered only while collected; pooled samples (copy if you keep them) | BRAIN | `FakeSensorService` (pendulum gyro, still accel, tilt) |
| `MicService`, `MicFrame` | platform/sensors | 16 kHz mono levels for breath detection; raw audio never stored or sent | BRAIN | `FakeMicService` |
| `TutorEngine`, `LlmModel`, `LlmLoadState`, `GenerationStats` | ai/llm | On-device LLM: `load`, `unload`, `generate(prompt, maxTokens): Flow<String>` (60/120 tokens), `generateStructured(prompt, jsonSchema, image?)` (JSON, ≤768 tokens), `cancel`; single-flight | BRAIN | `FakeTutorEngine` |
| `ModelManager`, `ModelStatus`, `LlmModels` | ai/llm | Opt-in, Wi-Fi-only, resumable, verified model downloads; the model catalogue | BRAIN | `FakeModelManager` |
| `PromptBuilder`, `TutorRequest`, `TutorPrompt` | ai/llm | Budgeted tutor prompts; numbers passed verbatim | BRAIN | — |
| `LessonIndex`, `LessonChunk`, `LessonHit` | ai/rag | Offline BM25 retrieval over our content for tutor grounding; interface ready for embeddings | BRAIN | `FakeLessonIndex` |
| `AiRouter`, `AiTask`, `Target`, `RouteDecision` | ai/router | On-device first: DEVICE / CLOUD / PREWRITTEN per task, with fallbacks, a log and `lastDecision` for the HUD | BRAIN | `FakeAiRouter` |
| `AiSettings` | ai/router | "Use cloud for better answers" (default off) | BRAIN (store); WORLD Settings toggle | `FakeAiSettings` |
| `CloudAi`, `CloudRequest`, `CloudPartial`, `CloudConfig` | ai/cloud | The only link to our server: `stream(request): Flow<CloudPartial>` (Text deltas, validated Json, Done), 8 s / 12 s timeouts, images downscaled, on-device cache | BRAIN | `FakeCloudAi` |
| `Speaker`, `SpeechInput`, `HeardSpeech` | platform/speech | en-IN TTS from the first complete sentence, instant skip/mute; on-device-first STT | BRAIN | `FakeSpeaker`, `FakeSpeechInput` |
| `HandTracker`, `Hands`, `Hand` | ai/vision | 21 landmarks per hand at 10–20 Hz, One-Euro smoothed | **WORLD** | `FakeHandTracker` + `SyntheticHands` (grab, pour, stir, lost, two hands) |
| `ObjectClassifier`, `Classification` | ai/vision | Show & Learn instant name | **WORLD** | `FakeObjectClassifier` |
| `ExperimentSpec`, `Phase`, `PhaseKind` (9), `QuizItem`, `SceneKeySpec` | domain/experiments | The JSON spec in `content/experiments/<id>.json` | BRAIN (specs) | — |
| `SpecValidator`, `SpecValidation`, `SpecError` | domain/experiments | Validates specs at load time and in CI | BRAIN | — |
| `LabController`, `LabUiState`, `LiveUi`, `GraphWindow` | domain/experiments | The lab as the UI sees it: state + actions; docs/UI_CONTRACT.md | BRAIN (`lab.LabViewModel`) — the UI developer consumes it | `FakeLabViewModel` |
| `LessonContent` (in `LabUiState.lesson`) and the spec teaching sections | domain/experiments | Pre-authored lesson pages (concepts, formulas, worked examples, ...) from `content/experiments/*.json` | BRAIN | `FakeLabViewModel` |
| `JourneyController`, `JourneyUiState`, `StageKind`, `RecordUi`, `FitUi` | domain/experiments | The 10-stage chapter hub, fit and lab record; docs/UI_CONTRACT.md | BRAIN (`journey.JourneyViewModel`) | `FakeJourneyViewModel` |
| `MeasurementFactory` | domain/experiments | Builds the measurement a spec names (real or demo signal) | BRAIN (feature/heroes) | — |
| `ExperimentRuntime`, `RuntimeState`, `TutorLine` | domain/experiments | Plays any spec through the 9 phases; emits `SceneState`; takes `StudentAction` | BRAIN | — |
| `Measurement`, `Reading`, `GateStatus`, `MeasurementResult` | domain/experiments | Sensor data in, result out (one per experiment) | BRAIN | — |
| `ArScene`, `SceneHost` | domain/experiments | `mount(host)`, `update(state, dtMs)`, `dispose()` per experiment | **WORLD** | `FakeArScene` (records states) |
| `SceneState`, `SceneKeys` | domain/experiments | Immutable key/value map (Float/Int/Boolean/String) from BRAIN to the scene | SHARED | — |
| `StudentAction` | domain/experiments | Grab, Release, Pour(amountMl), Stir, Tap, Tilt, Predict, AnswerQuiz, SetInput, Ask, Place, Next, Back, Retry | WORLD produces (hands/touch), BRAIN consumes | — |

## Data flow in the lab

```
sensors/camera/mic --> Measurement (BRAIN) --> Reading, MeasurementResult
                                         \--> SceneState (live keys)
ExperimentRuntime (BRAIN): phase + measurement scene --> SceneState --> ArScene.update (WORLD)
hands / touch (WORLD) --> StudentAction --> ExperimentRuntime --> Measurement.onAction
ExperimentRuntime --> AiRouter --> TutorEngine | CloudAi | pre-written --> TutorLine (UI)
```

## SceneState keys per experiment

Common keys (`SceneKeys`): `phase` (string, current phase JSON name), `bench` (string, bench
layout), `measuring` (bool), `showPrediction` (bool).

Per-experiment keys are declared in each spec's `sceneKeys` and listed here when the spec lands
(Phase 3): `phys-pendulum`, `bio-pulse`, `math-clinometer`, `chem-limewater`.

### `phys-pendulum` (`PendulumScene`; BRAIN: `PendulumMeasurement`)

| Key | Type | Meaning |
|---|---|---|
| `phase`, `bench`, `measuring`, `showPrediction` | common | `bench` per phase: `intro`, `predict`, `setup`, `measuring`, `graph`, `result`, `compare`, `apply`, `record` |
| `angleDeg` | float | Live swing angle from the gyro, degrees (display-smoothed), ~15 Hz while measuring |
| `swingCount` | int | Full swings timed so far in this trial |
| `periodS` | float | Latest time for one swing, s (0 until measured) |
| `lengthM` | float | String length the student typed, m |
| `trial` | int | 1 = long string (MEASURE), 2 = short string (APPLY) |
| `gate` | string | `""` when good, else `notSwinging`, `tooFewSwings`, `tooWide`, `twisting` (show the hint) |

StudentActions the pendulum uses:
- `SetInput("length", metres)`: from the lab UI's length field, in SETUP and APPLY.
- `Predict(i)`: in PREDICT.
- `Retry`: restarts the current trial.
- `Next` / `Back` / `AnswerQuiz` / `Ask`.

No hand actions are needed.

## Generic AR kit scene ids (for planned lessons)

Listed here in Phase 4, when the planner lands; WORLD provides the matching AR kit scenes.

## Shared JSON schemas (`content/schemas/`)

One source of truth, read by the app (validation, constrained decoding), the server (validation of
provider output) and the Gradle spec check. Change them only through a `contract:` PR.

| File | Used for | Produced by | Consumed by |
|---|---|---|---|
| `experiment.schema.json` | Experiment specs (`content/experiments/*.json`, planned lessons) | BRAIN | runtime (BRAIN), lab UI (WORLD) |
| `showlearn-parts.schema.json` | Show & Learn first result: object + ≤8 labelled parts with normalised boxes | on-device LLM (or cloud) via BRAIN | WORLD anchored labels |
| `showlearn-pack.schema.json` | Pre-made offline pack for a common object (`content/showlearn/<id>.json`): parts, bounded x-ray, steps, links, quiz | CONTENT (checked by `tools/validate-content`) | Show & Learn service (BRAIN), renderer (WORLD) |
| `showlearn-details.schema.json` | X-ray scene (≤12 flat shapes, bounded positions/sizes, motion enum), 3–5 how-it-works steps, links, ≤3 quiz | on-device LLM (or cloud) via BRAIN | WORLD X-ray / how-it-works renderer |
| `concepts.schema.json` | Page/topic → subject + ≤8 concept tags | on-device OCR + LLM (or cloud) | BRAIN matcher |
| `lesson-plan.schema.json` | Compact 9-phase plan (short fields + generic scene id) that code expands into an `ExperimentSpec` | on-device LLM (or cloud) | BRAIN runtime |

Generic AR kit scene ids (planned lessons): `kit-bench`, `kit-particles`, `kit-forces`,
`kit-circuit`, `kit-graph`, `kit-diagram` (WORLD builds them; see REQUESTS).
