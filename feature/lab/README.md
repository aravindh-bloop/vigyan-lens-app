# :feature:lab

**Owner:** WORLD (UI) / BRAIN (lab record export)

**What it does:** The experiment player screen. Draws one `LabUiState` for whichever phase the
lab is in and calls back into a `LabController`. No experiment logic, no number formatting and no
invented numbers live here — `docs/UI_CONTRACT.md` is the spec.

**Public API (`api/`):** `src/main/kotlin/.../feature/lab/api/` (package marker only; the screen
takes `domain.experiments.api.LabController` and `LabUiState` directly).

**Implementation (`impl/`):**
- `LabRoute(experimentId, lab)` — thin route: starts the experiment, collects `state` with
  `collectAsStateWithLifecycle()`, forwards actions.
- `LabScreen(state, live, lab)` — stateless. Header + phase progress, tutor bubble (crossfades to
  the AI line, never a spinner), steps, answer choices, number input, live graph, checks, results,
  quiz, saved card, and a Back/Retry/Next bar that honours `nextEnabled` / `nextBlockedReason`.
- `GraphCard` is the **only** place `live` is collected, so the ~15 Hz updates recompose the graph
  and nothing else. The screen keeps itself on only while `state.measuring`.

**Debug:** `src/debug/.../preview/LabPreviewActivity` opens straight at any phase with
`FakeLabViewModel` (no sensors) for screenshots:

```
adb shell am start -n in.synacle.vigyanlens.debug/in.synacle.vigyanlens.feature.lab.preview.LabPreviewActivity \
  --ei phase 5 --ei swing 1
```

`phase` = `PhaseKind` ordinal, `swing` = `FakeSwing` ordinal, `aiDelayMs` = when the personalised
line swaps in. Every number the fake produces is made up.

**Wiring:** Home → Physics shelf → `Routes.LAB` (D-051).

**Lifecycle:** Hilt scopes `LabViewModel` to the nav entry; leaving the screen clears the
controller (sensors, model hold, speech). No own state survives navigation.

**Budgets:** see `docs/PERFORMANCE_RULES.md`.

## Chemistry bench

`MilkMeasurePage` prepares a fresh `LimeBenchState` for each trial: pour to the
fixed mark, insert a delivery tube, position the cross card, then start the gas
test. Taps and drags have equivalent labelled buttons. `LimeWorkbench` draws the
apparatus, short gas bursts and settling/resuspension. Camera is optional; a
permission-free virtual background is the default. Leaving/backgrounding stops
the trial; restarting resets the unsaved observation. Saved trials remain visible
in the notebook and can be redone. Clarity is explicitly a teaching simulation,
not a camera/microphone measurement. See D-071 and R-008 for limitations.

Validation: `gradlew.bat :feature:lab:testDebugUnitTest :feature:lab:lintDebug`.

## Reset lab session

Every chapter stage and the legacy experiment player show **Reset lab session**.
Confirmation stops active inputs/speech and uses the existing controller restart
action. The chapter returns to its hub with fresh stage-local UI and cleared
saved trials, predictions, quiz answers and completion ticks for that experiment.
Other chapters and previously exported files are untouched. Cancel/dismiss keeps
the session. See D-072; `ResetLabSessionTest` checks cleanup ordering and isolation.

## Direct chemistry touch controls

The workbench now uses `LimeTouchState` for shared drawing/hit-test coordinates:
drag the beaker rim, drag and hold the flask at the green pour socket, drop the
red tube and cross card into the beaker, and drag within the liquid to stir.
The flask tilts automatically at the socket, pours incrementally to the fixed
mark and stops on release/misalignment/background. Tap **CO₂ +** while a trial is
running, or use the existing gas button. **Show me** demonstrates apparatus setup
only; it does not invent saved experiment results. This is a 2D virtual workbench,
not hand tracking or a physical fluid simulator. See D-073.

### Camera hand mode (D-074)

The chemistry Measure route now supplies the app's `VisionHandsPort`. Camera
permission is requested on entry; **Use my hand / Use touch** selects input mode.
One rear-camera stream feeds both the square preview and the existing MediaPipe
tracker. Show one open hand, pinch over an apparatus to grab, move it, and open
to release. Align the flask above the beaker and rotate the wrist at least 18°
from the grab pose to pour. Pinch/release CO₂ + to start a prepared test and then
add individual gas inputs. Tracking loss releases the object, stops flow and
requires open-hand rearming. Tracker stops on background, camera-off or exit.

**Required:** provision the official task into app-private
`files/vision/hand_landmarker.task` following `ai/vision/README.md`. There is no
production first-use model download yet; unavailable tracking is reported in UI.
This integration has deterministic tests, not real-device acceptance. It must
still be checked with actual hands, varying light, viewport rotations, loss,
permission denial, thermal pressure and repeated enter/exit. The debug touch
harness below deliberately has no real tracker.

### Gesture coach (D-075)

Hand mode displays an expandable visual coach with six animated example hand
poses: open, pinch, move, wrist rotation, release and stir. It suggests a lesson
for the current apparatus/tracking state; Previous/Next lets students browse,
Replay repeats the finite example, and Follow my current task restores automatic
suggestions. The illustration never controls the bench or marks a gesture as
successfully performed. Animations stop when hidden/backgrounded and after two
demonstrations. Actual visual usability still needs a device check.

Debug-only apparatus harness (no camera/mic or saved progress):

```
adb shell am start -n in.synacle.vigyanlens.debug/in.synacle.vigyanlens.feature.lab.preview.LimeBenchPreviewActivity
```