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
| `QualityTier`, `QualityTierSource` | core/perf | HIGH/MEDIUM/LOW/CRITICAL with knobs: `targetFps`, `particleScale`, `depthAllowed`, `handTrackingHz`, `llmOnDeviceAllowed`, `arEffectsEnabled` | BRAIN (source) — WORLD reads it for rendering | `FakeQualityTierSource` |
| `CameraHub`, `Frame`, `FramePlane`, `CameraState` | platform/camera | The only camera owner; `frames(consumerId, size, maxHz)` keep-latest fan-out of YUV planes (no Bitmaps); `torch(on)` | BRAIN | `FakeCameraHub` (uniform-colour frames, default 72 bpm pulse) |
| `ArFrameSource` | platform/camera | While AR runs, the ARCore session feeds CameraHub so nobody opens a second stream | **WORLD** (ARCore session) | — |
| `SensorService`, `SensorSample`, `SensorType` | platform/sensors | `stream(type, rateHz)`; registered only while collected; pooled samples (copy if you keep them) | BRAIN | `FakeSensorService` (pendulum gyro, still accel, tilt) |
| `MicService`, `MicFrame` | platform/sensors | 16 kHz mono levels for breath detection; raw audio never stored or sent | BRAIN | `FakeMicService` |
| `TutorEngine`, `LlmModel`, `LlmLoadState`, `GenerationStats` | ai/llm | On-device LLM: `load`, `unload`, `generate(prompt, maxTokens): Flow<String>`, `cancel`; single-flight, 60/120 tokens | BRAIN | `FakeTutorEngine` |
| `AiRouter`, `AiTask`, `Target`, `RouteDecision` | ai/router | DEVICE / CLOUD / PREWRITTEN per task, with fallbacks and a log | BRAIN | `FakeAiRouter` |
| `HandTracker`, `Hands`, `Hand` | ai/vision | 21 landmarks per hand at 10–20 Hz, One-Euro smoothed | **WORLD** | `FakeHandTracker` + `SyntheticHands` (grab, pour, stir, lost, two hands) |
| `ObjectClassifier`, `Classification` | ai/vision | Show & Learn instant name | **WORLD** | `FakeObjectClassifier` |
| `ExperimentSpec`, `Phase`, `PhaseKind` (9), `QuizItem`, `LocalizedText`, `SceneKeySpec` | domain/experiments | The JSON spec in `content/experiments/<id>.json` | BRAIN (specs) | — |
| `SpecValidator`, `SpecValidation`, `SpecError` | domain/experiments | Validates specs at load time and in CI | BRAIN | — |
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

## Generic AR kit scene ids (for planned lessons)

Listed here in Phase 4, when the planner lands; WORLD provides the matching AR kit scenes.
