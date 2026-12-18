# :domain:experiments

**Owner:** BRAIN

**What it does:** Defines the experiment spec, checks it, and plays any valid spec through the 9 phases. Content is data, so a new spec needs no new code.

**Public API (`api/`):**
- **Spec model:** `ExperimentSpec` (+ `Phase`, `PhaseKind`, `QuizItem`, `ResultSpec`, `SceneKeySpec`).
- **Validation:** `SpecValidator`.
- **Runtime:** `ExperimentRuntime` (`state`, `scene`, `start`, `onAction`, `stop`).
- **Measurement:** `Measurement` (+ `Reading`, `GateStatus`, `MeasurementResult`, `correctChoice`, `outcome`).
- **Student input:** `StudentAction`.
- **Scene:** `SceneState` / `SceneKeys`, `ArScene` (WORLD).
- **Lab record:** `LabRecord` / `LabRecordWriter`.

**Runtime rules (`DefaultExperimentRuntime`, D-044):**
- **Pre-written first:** each phase shows its spec line at once. `{placeholders}` are filled with code-formatted results (the spec's `results` decimals). A sentence whose number is not measured yet is left out, never shown with a guess.
- **Never wait on the LLM:**
  - Personalised lines (`personalize: true`) are generated in the background once a result exists. That is prefetch from MEASURE/VISUALIZE onward, in phase order.
  - They are capped at 40 tokens, routed by `AiRouter` (device → cloud → nothing), and swapped in only when complete.
  - A new result invalidates lines not yet shown.
- **No invented numbers:** `NumberGuard` rejects any AI line containing a number that is not measured, not in the spec's text, and not a small counting number (0–10). The next target in the chain is tried, then the pre-written line stays.
- **Sensors:** any phase with a `sensor` runs the `Measurement`, and only during that phase. Readings reach the UI at most 30 Hz.
- **Prediction:** judged in code via `Measurement.correctChoice(predictionId)`. COMPARE picks `explanations.correct` / `incorrect`; other phases pick `default` unless `Measurement.outcome()` names a key.
- **Quiz and lab record:** the quiz is scored in code. The lab record is written as `files/records/<id>-<time>.json` + `.pdf` and stays on the phone.
- **Follow-up questions (`Ask`):** streamed live from the routed target. With no AI available the tutor line is empty, and the lab UI (WORLD) shows its own "can't answer right now" text.
- **Model lifecycle:** the runtime holds the on-device model while it runs and preloads it at HOOK (D-033).

**Validation:** `DefaultSpecValidator` uses the shared schema (asset `schemas/experiment.schema.json`) + `ContentRules`, the same as `tools/validate-content`. `preBuild` runs the content validator, so a bad content file fails the build.

**Fakes:** `FakeMeasurement`, `FakeArScene` / `FakeSceneHost` in `core/testing`.

**Tests:**
- An invalid spec is rejected.
- All 9 phases play with instant pre-written lines.
- Sensors run only in measuring phases.
- Placeholder filling and dropping.
- The prediction is judged.
- A prefetched line is swapped in without blocking.
- An invented number is rejected and the fallback chain takes over.
- **Airplane mode end to end with zero AI calls**, ending in a lab record.
- Follow-up streaming, and the offline case.
- Inputs and actions reach the measurement.
