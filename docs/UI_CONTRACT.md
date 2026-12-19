# UI contract: building lab screens without reading Brain code

Everything a lab screen needs is in **one file**:
`domain/experiments/src/main/kotlin/in/synacle/vigyanlens/domain/experiments/api/Lab.kt`.
(`LabController`, `LabUiState`, `LiveUi`, and the small types they use.) You never touch the
runtime, router, sensors, AI model, speech engine or server. If you need something that is not in
`LabUiState`, ask for it in `docs/REQUESTS.md`; do not work around it.

## Getting a controller

```kotlin
// Real: sensors, on-device tutor, speech, PDF. Hilt scopes it to the nav entry / screen.
val lab: LabController = hiltViewModel<LabViewModel>()          // domain.experiments.lab.LabViewModel

// Fake: no sensors, plays a simulated Pendulum end to end. For emulator + screenshots + previews.
val lab: LabController = viewModel { FakeLabViewModel() }        // core.testing.FakeLabViewModel

LaunchedEffect(Unit) { lab.start("phys-pendulum") }              // idempotent
```

**Design every screen as a stateless composable** `LabScreen(state: LabUiState, live: LiveUi?, actions: ...)` plus a thin
route composable that collects the flows and forwards the actions. Then previews, screenshot tests and the
emulator all use the same screen with a `FakeLabViewModel`.

`FakeLabViewModel` options:

| Parameter | What it does |
|---|---|
| `initialPhase = PhaseKind.ANALYZE` | Opens directly at that phase (with a result, prediction, etc. already in place). Use it for one screenshot per phase. |
| `swing = FakeSwing.TOO_WIDE` / `TWISTING` | The swing starts bad: a check shows ✗ with its fix text until `retry()`. |
| `aiDelayMs` | When the personalised line is swapped in (default 3 s). |
| `speed` | Simulation speed (1 = real time). |
| `fake.actions` | Every action your UI called, as strings, for UI tests. |
| `fake.stop()` | Stops the simulation (tests). |

**Every number in the Fake is made up** (a perfect 1.00 m pendulum). Never present it as a measurement.
On a debug build with a real phone you can still run the real thing with a simulated gyro:
`adb shell am start -S -n in.synacle.vigyanlens.debug/in.synacle.vigyanlens.MainActivity --es lab_debug phys-pendulum --ez lab_demo true`.

## Flows

| Flow | Changes | What it is for |
|---|---|---|
| `state: StateFlow<LabUiState>` | only when something visible changes | The whole screen. |
| `live: StateFlow<LiveUi>` | ~15 Hz while `state.measuring` | The graph (`graph: GraphWindow`) and the latest value. Collect it **only in the composable that draws the graph**, or the whole screen recomposes 15 times a second. |
| `scene: StateFlow<SceneState>` | per phase / live | For the AR scene (WORLD). Not for normal UI. |

Collect with `collectAsStateWithLifecycle()` (never `collectAsState`), so sensors and work stop when the screen is not visible.

## `LabUiState`: what each field means

| Field | Draw it as | Notes |
|---|---|---|
| `status` | `LOADING` spinner (under ~1 s); `READY`; `ERROR` = cannot continue, show `error.message` and a "Try again" button calling `restart()` | |
| `title`, `summary` | Header | English, ready to show |
| `phaseIndex`, `phaseCount`, `phaseLabel` | "Predict (2/9)" and a progress bar | |
| `tutorLine` | The tutor bubble text | Always use this one for the bubble |
| `prewrittenLine` | (inside `tutorLine`) | Shown instantly, never waits for AI |
| `aiLine`, `aiSource` | Swap into the bubble when non-null (fade) | `DEVICE` works offline, `CLOUD` only online. **No spinner for it, ever.** `aiLine == ""` with `askedQuestion != null` and not streaming means "I can't answer that right now" (show your own text) |
| `aiStreaming`, `askedQuestion` | Show the student's question and the answer growing | Only after `ask(...)` |
| `prompt`, `explanation` | Optional: question vs explanation styling | `prewrittenLine = prompt + explanation` |
| `steps` | Numbered list | |
| `choices`, `selectedChoice` | Answer buttons | |
| `predictionCorrect`, `correctChoice` | From COMPARE on: mark the guess and the right answer | Null before COMPARE |
| `inputs`, `inputsEditable` | A number field per `InputFieldUi` (`label`, `unit`, `value`, `min`, `max`) | Call `setLength(m)`; the controller validates and may put a message in `error` |
| `measuring` | Keep the screen on, show the graph and checks | |
| `checks` | A row per `CheckUi`: ✓/✗ + `label` + `detail`; when `!passed` also show `fix` | `blocking` checks gate the Next button |
| `showGraph` | Show the graph from `live.graph` | |
| `results` | A row per `ResultUi`: `label`, `value`, `unit` | **Formatted by code. Do not reformat, round or compute.** |
| `resultTrusted`, `resultNotes` | `false` / notes: a "take care with these numbers" banner | |
| `quiz` | Questions with options; after answering, mark `correct` and show `explain` | `score`, `allAnswered` |
| `finished`, `labRecordPath` | "Saved" screen; the PDF is at `labRecordPath` | |
| `canGoBack`, `canRetry` | Enable Back / Retry | |
| `nextEnabled`, `nextBlockedReason` | Enable Next; when disabled show the reason as helper text | Rules live in the controller |
| `isLastPhase` | The primary button is "Finish" and calls `finish()` | |
| `speechMuted` | Mute button state | |
| `error` | A dismissible banner (`dismissError()`); `retryable` says if "Try again" makes sense | |

## Lesson content: `LabUiState.lesson` (pre-written teaching pages)

`state.lesson: LessonContent?` carries the full lesson for the experiment, the same in every phase (draw it once,
it never changes while the lab runs). It is `null` for lessons without teaching sections. Every field is final English;
**never rewrite, round or recompute any of it** (worked-example numbers were re-computed by the validator).

| Field | Item fields | Draw it as |
|---|---|---|
| `concepts` (3-6) | `title`, `simpleExplanation`, `analogy`, `diagramHint`, `keyTerms` | One card per idea. Short text, then the analogy in a different style. Key terms tappable to the glossary. |
| `formulas` | `name`, `display` (pretty, use it; falls back to `expression`), `symbols[{symbol, meaning, unit}]`, `origin`, `whenItApplies`, `limits` | A formula card: the big formula, a legend of symbols with units, then "where it comes from" and "when it works / where it stops". |
| `workedExamples` (2-3) | `problem`, `steps[]`, `answer`, `unit` | Problem, then the steps one by one, then the answer highlighted. |
| `misconceptions` | `wrongIdea`, `whyStudentsThinkIt`, `whyWrong`, `quickTest` | "Many students think..." card with a cross, then why it is wrong, then a "try it" box. |
| `realLife` | `where`, `howItConnects` | Small cards with a title and one sentence. |
| `practice` (6-8) | `difficulty` (easy/medium/hard), `question`, `hint`, `answer`, `explanation` | Practice list grouped by difficulty; hint behind a tap, answer and explanation behind a second tap. Practice is not scored. |
| `glossary` | `term`, `meaning` | A searchable list, also opened from key terms. |
| `takeaways` (4-6) | strings | "Remember" list at the end. |
| `safety` | strings | A safety box before the setup phase, if not empty. |
| `reviewStatus` | `"draft"` or `"reviewed"` | A small "draft" tag while it is `"draft"`. |

Subject journeys (which pages, in which order) are in `content/templates/<subject>.json` (`journey`). The 9 phases and the
quiz/record are unchanged. `FakeLabViewModel` fills `lesson` with a short made-up Pendulum lesson so you can build the pages
without the content file; the real content is `content/experiments/phys-pendulum.json`.

## The chapter hub and its 10 stages: `JourneyController` (new)

Opening a chapter (Physics, then Simple Pendulum) shows a **hub**, as in the reference app: a chapter tag, the title, a summary, chips
(`15 min`, `Motion sensor`, `AR`), a progress bar, the list of 10 stages, and a big **Continue: <stage>** button. Get it with
`hiltViewModel<JourneyViewModel>()`, start it with `open("phys-pendulum")`, collect `state: StateFlow<JourneyUiState>`. Test it with
`FakeJourneyViewModel(doneStages = 0..10, badTrials = false)`. All logic (unlocking, verdicts, the fit, record text) is in code.

**Hub:** `chapter`, `title`, `summary`, `chips`, `progress` (0..1), `stages[]` (`kind`, `number`, `title`, `subtitle`, `status`), `continueLabel`, `current`.
Stage circle: `DONE` = green tick, `CURRENT` = yellow with its number and a highlighted row, `AVAILABLE` = openable (done earlier), `LOCKED` = grey and not tappable.
The Continue button calls `openStage(state.current)`; when `current == null` all 10 are done and the label is "Review the chapter".

| # | `StageKind` | What the page shows | Actions (all in the controller) |
|---|---|---|---|
| 1 | `LEARN` | `lesson`: concept cards, the formula card, glossary. No AR. Opening ticks it. | `openStage(LEARN)` |
| 2 | `PREDICT` | `prediction.direction` (3 choices) then the number question for `trialLengthsCm[0]`. After answering: `correct`, `explain`; after the guess: `periodVerdict` (`CLOSE` / `TOO_HIGH` / `TOO_LOW`), `expectedS`, `periodExplain`. Never show the answers before the student answers. | `answerDirection(i)`, `guessPeriod(s)`, then `completeStage(PREDICT)` |
| 3 | `SETUP` | `setupGuide[]` as steps (title, text, tip). The AR walkthrough over the camera is the AR owner's screen; this text is its script. | `completeStage(SETUP)` |
| 4 | `MEASURE` | `trialLengthsCm`, `nextTrialLengthCm`, `trials[]` as dots and result cards. The sensor run is `LabController` (MEASURE phase); **each finished trial is submitted here**. | `submitTrial(lengthM, periodS, swings, uncertaintyS)`, `completeStage(MEASURE)` after 3 |
| 5 | `GHOST` | The Prediction Ghost in AR (the AR owner's screen): measured pendulum vs the student's guess. Uses `prediction.periodGuessS` and the trials. | `completeStage(GHOST)` |
| 6 | `DISCOVER` | `fit`: the graph of T against √L (`points`, `lineEnd` from the origin), `slope`, `rSquared`, `g`, `errorPercent`. **If `fit.warning != null` show it prominently** and do not celebrate the g. Opening ticks it. | `openStage(DISCOVER)` |
| 7 | `EXPLORE` | `explore[]` as tabs: `idea`, `fact`, `tryIt`, "go deeper" = `goDeeper` (a worked example). Live simulations per tab are WORLD's. | `completeStage(EXPLORE)` |
| 8 | `WHY` | The tutor explains using the student's prediction and trials (the tutor call is `LabController.ask`; the right/wrong verdict is already in `prediction`). | `openStage(WHY)` |
| 9 | `QUIZ` | The lab's quiz (`LabUiState.quiz`). | `completeStage(QUIZ)` |
| 10 | `RECORD` | `record`: school-style practical record: aim, apparatus, theory, procedure, observation table (`observations`), `predictionLine`, graph (`graph`), calculation lines, result, precautions and sources of error. `date` is the **real date**. `plainText` is for Share; the PDF is written by `LabController.finish()`. | `openStage(RECORD)` |

`startAgain()` clears the trials, guesses and ticks. Progress is saved by the controller and comes back next visit.
The numbers in `trials`, `fit` and `record` are formatted by code (periods as `1.452 ± 0.028`); never reformat or recompute them. A bad measurement
(for example three nearly equal periods for three different lengths, which the reference app printed as `r² = 0.000, g = 7.02`) gives a `fit.warning` and the result text carries a "Note:".

## `LabController` actions

`start(id, demo)`, `next()`, `back()`, `retry()`, `setLength(metres)`, `answerPrediction(choice)`,
`answerQuiz(question, choice)`, `finish()`, `ask(text)`, `toggleMute()`, `skipSpeech()`, `restart()`,
`dismissError()`. They return at once, never block, and are **ignored when not allowed** (for example
`next()` while `nextEnabled` is false), so you cannot break the flow, but you should still disable the button.

## One example per phase

| # | `phase` | State you will see | Draw | Student does |
|---|---|---|---|---|
| 1 | `HOOK` | `tutorLine` = the hook, `nextEnabled = true` | Bubble, big Next | `next()` |
| 2 | `PREDICT` | `choices` (4), `selectedChoice = null`, `nextEnabled = false`, `nextBlockedReason = "Pick an answer first."` | Choice buttons; helper text under a disabled Next | `answerPrediction(i)`, then `next()` |
| 3 | `SETUP` | `steps` (4), `inputs = [String length (m)]`, `inputsEditable`, `nextEnabled = false` until a length is set | Numbered steps, number field | `setLength(1.0)`, `next()` |
| 4 | `MEASURE` | `measuring = true`, `showGraph = true`, `checks` (swinging, enough swings, swing size, steady), `live.graph` | Graph, check list with fixes, Retry; Next is enabled when all `blocking` checks pass | Swings the phone; `retry()` if a check fails; `next()` |
| 5 | `VISUALIZE` | `measuring = false`, `results` present | Result summary, the wave (AR scene) | `next()` |
| 6 | `ANALYZE` | `prewrittenLine` with the real numbers; later `aiLine` (`DEVICE`) | Bubble swaps text when `aiLine` arrives; results list | `ask("...")` or `next()` |
| 7 | `COMPARE` | `predictionCorrect`, `correctChoice`, explanation line | Mark the guess green/red and the right choice | `next()` |
| 8 | `APPLY` | `steps`, an input to change the length, `measuring = true` for the second trial | Same as MEASURE | `setLength(0.25)`, swings, `next()` |
| 9 | `QUIZ_RECORD` | `quiz` (4 questions), `isLastPhase = true`, `nextEnabled = false` until all are answered | Questions; after each answer mark `correct` + show `explain`; primary button "Finish" | `answerQuiz(q, i)`, `finish()`; then `finished = true` and `labRecordPath` is set |

## Rules

1. **No logic in the UI.** Do not decide what is enabled, what a number is, what a check means, or what text to show: it is all in the state. If you find yourself writing an `if` about the experiment, the controller is missing a field.
2. **No blocking calls.** Every action returns at once. Never `runBlocking`, never wait for the AI. The pre-written line is always there; the AI line arrives when it is ready.
3. **Never format or compute measurements.** `ResultUi.value` is final text.
4. **Collect lifecycle-aware** (`collectAsStateWithLifecycle`). Collect `live` only where the graph is drawn.
5. **Keep the screen on while `measuring`** (`FLAG_KEEP_SCREEN_ON` or `keepScreenOn`), and only then.
6. **Strings:** all student-visible text in `LabUiState` is already English and final. Your own labels (button names, headings) go in resources. English only (D-037).
7. **Offline works.** Nothing in the lab needs internet; `aiSource` may be `DEVICE` or `CLOUD`. Do not show an "offline" error for the lab.
8. **Errors:** show `error.message` as given; do not parse it.
9. **Back navigation:** leaving the screen clears the controller (sensors, model hold, speech stop). Use `back()` for the in-lab Back button, not system back.
10. Do not import anything from `domain.experiments.impl`, `ai.*`, `platform.*` or `feature.heroes`. The API package and `lab.LabViewModel` are enough.

## Permissions and hardware

The Pendulum needs no runtime permission (gyroscope is not permission-gated). Speech output needs none.
The microphone (Lime Water) and camera (Pulse) are frozen for Round 2.

## Changing this contract

`Lab.kt` changes only through a `contract:` commit that both the UI developer and Brain agree to. Adding a
field with a default value is safe; renaming or removing is not.
