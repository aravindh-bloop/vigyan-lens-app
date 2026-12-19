# Chemistry chapter: plan (same shape as the Pendulum chapter)

Status: **plan, not built.** Written 2026-12-19 from the code on `main` (`a59853db`). Read `docs/CONTENT_GUIDE.md`, `content/templates/README.md` and `CLAUDE.md` first. Rules that matter most here: English only (D-037), no invented numbers, content is data only, a shared contract changes only with both people agreeing and a line in `docs/DECISIONS.md`.

## 1. The goal in one paragraph

A student opens **Chemistry → "Hot or cold: how fast does it fizz?"**, and walks the same 10 stages as the Pendulum (Learn, Predict, Set up, Measure, See your prediction, Discover the law, Explore, Why, Quiz, Lab record). Their phone times the fizz of a tablet in water at three temperatures (it listens, no tapping), they plot the rate against temperature, the tutor (on-device Gemma) explains using their own numbers, and they share a PDF lab record. The AR page draws two glass beakers on the camera (copper = what the phone measured, blue = their guess) fizzing at the two speeds, and a hand pinch can drop the tablet in.

## 2. Why this experiment

| Need | How it meets it |
|---|---|
| Same journey as Pendulum: 3 trials, a graph, a law, a result number | 3 water temperatures, rate = 1/t against temperature, "how many times faster" result |
| The phone really measures something | The microphone hears the fizzing start and stop, like the gyroscope feels the swings |
| Class 6-8 and safe | Plain effervescent tablet, cold / room / warm (not hot) water, no flames, no real chemicals handled beyond that |
| Teaches a science idea, not just a fact | Rate of reaction, fair test (change one thing, keep the rest the same), particles move faster when warm |
| Fits the AR plan (camera + 2D overlay + hand) | Beaker, bubbles, tablet drop and stir are all 2D drawing + hand input |

Alternative if the friend prefers: finish **Lime Water** (`content/experiments/chem-limewater.json`, already in the repo, 9-phase). It has no numeric measurement (a breath count by touch), so it cannot fill Discover and Record the way Pendulum does. Plan: build the fizz chapter first; keep Lime Water as an Explore card and the hand-pour/stir AR demo (section 6).

## 3. What already exists and what is pendulum-only

Reusable as is (do not rebuild):

| Piece | Where |
|---|---|
| Spec schema, templates, validator | `content/schemas/experiment.schema.json`, `content/templates/chemistry.json`, `tools/validate-content/validate.sh` |
| Teaching sections (concepts, formulas, worked examples, misconceptions, real life, practice, glossary, takeaways, safety) | same JSON, validated |
| Chapter hub, swipe Learn cards, Quiz, Explore, Why page with tutor bubbles and ask box | `feature/lab/.../ChapterHub.kt`, `ChapterPages.kt` |
| Tutor: router, BM25 over the lesson, NumberGuard, prompt | `domain/experiments/.../journey/JourneyTutor.kt`, `impl/TutorLines.kt`, `ai/llm/.../DefaultPromptBuilder.kt`, `ai/rag` |
| Graph drawing and PDF | `RecordGraph.kt` (`GraphSpec`, `AxisGraph`), `RecordPdf.kt` |
| Camera + 2D overlay AR, hand tracking, gyro anchoring | `platform/ar/.../ui/PendulumArScreen.kt`, `overlay/GyroAnchor.kt`, `api/HandsPort.kt`, app `VisionHandsPort.kt` |
| Progress saving, Redo ("measure again"), date, sharing | `JourneyViewModel`, `JourneyStore`, FileProvider `records/` |

**Pendulum-only today (this is the real work):**

| Piece | Why it does not fit chemistry | File |
|---|---|---|
| `TrialUi` has `lengthCm`, `sqrtLength`, `periodSquared` | Chemistry trials are temperature and time | `domain/experiments/api/Journey.kt` |
| `LengthSweep.fit` fits T = k√L and computes g | Chemistry fits rate against temperature (a straight line) | `journey/JourneyEngine.kt` |
| `FitUi`, `GraphPoint`, `PredictionUi` (period of a given length, formula T = 2π√(L/g)) | There is no formula for the tablet; prediction is a direction and a "how long" guess | `api/Journey.kt` |
| Measure page: hang, pull, swing (gyro + accelerometer) | Needs a "drop the tablet, listen, finish" page | `ChapterPages.kt` (HangPanel / PullPanel / SwingPanel), `feature/heroes/.../PendulumMeasurement.kt` |
| `PendulumSim`, `ArGuide` (set-up pictures), `PendulumArScreen` art | Need beaker art and a fizz overlay | `feature/lab/.../PendulumSim.kt`, `ArGuide.kt`, `platform/ar/.../PendulumArt.kt` |
| Spec fields `trial_lengths_cm`, `predictions.period.lengthM` | Physics-specific names | `ExperimentSpec.kt`, schema |

## 4. The experiment (science and numbers policy)

* **Question:** does the temperature of the water change how fast an effervescent tablet dissolves (fizzes out)?
* **Variable changed:** water temperature. **Kept the same (the fair test):** same kind of tablet, same size piece, same amount of water (for example 100 mL), same glass.
* **3 trials (Pendulum uses 3 lengths):** cold (from the fridge or cold tap), room, warm (hand-warm to warm tap water, never boiling). The student reads each temperature from a kitchen thermometer and types it in, because a phone cannot measure water temperature.
* **Measured by the phone:** the time `t` from the tablet touching the water until the fizzing stops (microphone, section 5).
* **Computed by code:** rate = 1 / t (per second; show "per 100 s" in the UI to keep numbers friendly), the best-fit line of rate against temperature, and the result "the warm water was N times as fast as the cold water" (N from the student's own data).
* **The law the student discovers:** warmer water gives a faster reaction. It is **not** a neat formula like T = 2π√(L/g), so Discover shows the student's line and says "about", and the Why page explains: warm particles move faster, bump into each other harder and more often. Do not print a rule like "doubles every 10 °C" unless the friend has verified it against the data and the textbook for the class level.
* **Numbers policy:** CLAUDE.md says no invented numbers. The friend must **time real tablets** (several runs per temperature) and record them in `docs/PERF.md`-style notes (device, tablet, volume, date) before any expected range appears anywhere. Until then specs use `{placeholders}` only (see `CONTENT_GUIDE.md`, "Numbers: never invent them").
* **Safety (goes in `safety`):** use only the tablet and water; adult supervision for the warm water; no boiling water; do not drink the solution; keep the phone away from splashes (use a zip bag or measure from beside the glass); wipe spills.

## 5. How the phone measures it (BRAIN: Aravindh, or ask Claude to build)

A new `FizzMeasurement` in `feature/heroes/` (parallel to `pendulum/measure/PendulumMeasurement.kt`), registered in `HeroesModule`.

1. **Mic capture** through the existing platform pieces (`RECORD_AUDIO` is already declared in `platform/sensors` and `platform/speech`; add a small `AudioLevelSource` interface in `platform/sensors/api` with a Fake in `core/testing`). Lifecycle-bound `start()/stop()`; the mic is released when the screen goes.
2. **Features, not audio storage:** compute loudness in a fizz band (roughly 2-8 kHz) about 10 times a second. Audio is never recorded, saved or sent; say so on the Set-up page and in the privacy notes.
3. **Armed measure (like Hang → Pull → Swing):** `QUIET` (learn the room noise for 2 s) → `READY` ("drop the tablet now") → `FIZZ` (level above 3x the room noise = start) → `DONE` (level under about a quarter of the peak for 1.5 s = stop). Report `t` plus the quality: `GOOD`, `TOO_NOISY` (room too loud), `NO_FIZZ` (never started), `TOO_SHORT`. Thresholds are design values until tuned on real tablets (label them "untested" as the pendulum thresholds were).
4. **Always a fallback:** a big manual stopwatch (Start when the tablet drops, Stop when the fizzing stops). The student can switch to it if the room is noisy. Same trial result type.
5. **Redo:** reuse "Measure this again" and "Keep the old reading" exactly as Pendulum does (`JourneyProgress.redoIndex`).
6. **Pure, tested code:** a `FizzAnalyzer` (levels in, `t` and quality out) with unit tests on synthetic level traces (quiet, one clean fizz, noisy room, two bursts, never starts). The Pendulum equivalent is `PendulumAnalyzer.kt` and its tests.

## 6. AR page (WORLD): camera + 2D overlay, as decided on 2026-12-19 (D-065)

Same architecture as `PendulumArScreen`: CameraX preview behind, Compose Canvas on top, gyro-anchored (`GyroAnchor`), touch plus optional hand pinch (`HandsPort`).

* **Art (`FizzArt.kt`, like `PendulumArt.kt`):** two glass beakers with a water level, soft shadows and highlights; tablet drawn as a white disc with a fine ring; a bubble particle system (pre-allocated arrays, no per-frame allocation, per `PERFORMANCE_RULES`); fizz intensity falls off as the tablet shrinks; labels "Measured 40 s" (copper) and "Your guess 55 s" (blue) in the same style as the pendulum labels.
* **Ghost:** both beakers start together; each fizzes out at its own time, so a wrong guess finishes early or late. "Swing again" becomes "Drop again".
* **Hands:** pinch the tablet and drop it into a beaker (reuse the Pendulum grab logic and forgiving radius). New gesture: **stir** = the pinch point moving in a circle around the beaker (accumulate angle; add to `ai/vision` `GestureRecognizer` with tests). Stir speeds up the bubbles a little and is a good Explore card ("does stirring change the rate?").
* **Lime Water here:** pour (tilt the hand over the beaker) and stir turns clear water milky white; this is the hand-tracking showcase the plan names. Keep it as an Explore card or a second AR scene after the fizz chapter ships.
* Hand tracking stays off until the student turns it on, and respects thermal state (D-066).

## 7. The contract change (do this first, together)

The Journey contract is pendulum-shaped, so a chemistry chapter needs it generalised. Two ways:

| Option | What | Verdict |
|---|---|---|
| A. Copy the journey for chemistry (`ChemJourneyViewModel`, `ChemChapterPages`) | Fast to start, no risk to Pendulum | Duplicates about 1,500 lines (Engine, VM, Pages); every fix is done twice. Not recommended |
| B. Generalise the trial/fit/prediction types behind an `ExperimentKind` | One journey, two kinds; Hub, Learn, Explore, Why, Quiz, Record, tutor, PDF, redo are shared | **Recommended.** About a day or two of careful refactor, covered by the existing `JourneyEngineTest` / `JourneyViewModelTest` |

Sketch for B (agree it in `DECISIONS.md` before coding; it touches the shared `api/Journey.kt`):

* `ExperimentKind` (domain): `inputName/unit` (string length cm | water temperature °C), `outputName/unit` (swing time s | fizz time s), `trialCount`, `fit(trials) -> FitUi` (sqrt law with g | line through the data), `expected(input) -> value?` (pendulum formula | null), `predictionQuestions`, `resultSentence`.
* `TrialUi` becomes `{no, inputLabel, inputValue, outputValue, outputUncertainty?, extra: List<Pair<label,value>>}`; pendulum fills `extra` with √L and T².
* `StageKind` stays the same 10 names; the Hub reads title/subtitle from the spec's `journey`.
* Spec/schema: replace `trial_lengths_cm` with `trial_inputs {label, unit, values[]}` (keep `trial_lengths_cm` as a backward-compatible alias for one release), and let `predictions` carry `direction` and an optional `value` guess (the pendulum's `period` block stays valid).
* The tutor's `JourneyTutor.run` builds its DATA block from `ExperimentKind` instead of the hard-coded "Trial n: string length / swing time / g from graph".
* `ChapterPages`: the Measure page is picked by `ExperimentKind` (`SwingMeasurePage` | `FizzMeasurePage`); the Set-up page picks `ArGuide` pictures per spec `setup_guide` (add a `picture` key); `PendulumSim` becomes one of several `LearnSim`s keyed by spec.

## 8. Content (CONTENT role: `feat/content-*` branch, JSON only)

File: `content/experiments/chem-fizz-rate.json` (id `chem-fizz-rate`, subject `chemistry`, classLevel 7 and 8). Start by copying `content/templates/chemistry.json` `skeleton` and `content/experiments/phys-pendulum.json` for the physics-style journey fields. Write every part below; counts follow `content/templates/README.md`:

| Section | Count | Notes for this chapter |
|---|---|---|
| `journey` | exactly 10 | Learn, Predict, Set up, Measure, See your prediction, Discover the law, Explore, Why, Quiz, Lab record. Titles/subtitles in the Pendulum voice ("Your phone listens: it times the fizz") |
| `concepts` | 3-8 | what a reaction is, why gas bubbles mean something is happening, particles move faster when warm, rate = how quickly, fair test |
| `formulas` | 1-4 | `rate = 1 / t` with symbols and units; maybe "percent faster" |
| `worked_examples` | 2-3 | numbers are given in the problem and recomputed by the validator (`calc`) |
| `misconceptions` | 2-5 | "hot water has more tablet in it", "bubbles mean it is boiling", "stirring adds more reaction" |
| `real_life` | 2-5 | sugar in tea, cooking, fridge keeps food fresh, antacid |
| `practice` | 6-8 | about 3 easy, 3 medium, 1-2 hard, each with hint and explanation |
| `quiz` | 3-5 | the chapter shows four |
| `glossary` | 4-30 | every technical word used (reaction, rate, particle, dissolve, fair test, ...) |
| `takeaways` | 4-6 | one-liners |
| `safety` | 2-6 | section 4 |
| `predictions` | direction + value | direction: warmer water is faster / slower / same; value: a guess of the fizz time at the warm temperature relative to cold |
| `setup_guide` | 3-6 | glass and 100 mL water, thermometer reading, tablet ready, phone beside the glass (mic towards it), drop and wait |
| `explore` | 5-7 | stirring, bigger pieces vs powder (surface area), amount of water, why warm dissolves sugar faster, real life, particle picture |
| `record` | aim, apparatus, theory, procedure[], precautions[], sources_of_error[] | sources of error: thermometer reading, tablet piece size, water cooling while timing, room noise |
| `textbook`, `why` | per Pendulum | the Learn page and the Why page text, with `periodClose / periodHigh / periodLow`-style variants chosen by code |
| `review` | `status: draft` | until a teacher checks every unit and number |

Run `tools/validate-content/validate.sh` before every push (CI runs it). The recorded real timings go in a separate note, not in the lesson text.

## 9. Build order, owners and "done" for each step

| # | Step | Owner | Done when |
|---|---|---|---|
| 0 | Decide: this experiment, and option B for the contract; log D-0xx; add anything BRAIN must supply to `docs/REQUESTS.md` | Aravindh + friend | Entry merged |
| 1 | Time 5+ real tablets at 3 temperatures; write the table (device, tablet, volume, date) | friend | Notes committed; typical ranges known |
| 2 | Content JSON v1 (`chem-fizz-rate.json`), validator green | friend (CONTENT) | `validate.sh` passes; Hub shows the chapter with Learn, Explore, Why, Quiz, Record working on placeholders |
| 3 | Generalise the journey (`ExperimentKind`, `TrialUi`, schema alias); Pendulum behaves exactly as before | Aravindh / Claude (BRAIN) | All existing tests green; Pendulum unchanged on the phone |
| 4 | `FizzAnalyzer` + `FizzMeasurement` + audio level source + Fakes; manual stopwatch fallback | Aravindh / Claude (BRAIN) | Unit tests on synthetic traces; on a real tablet it reports `t` within about 1 s of a stopwatch (record the measured error) |
| 5 | Fizz Measure page, Set-up pictures, Learn sim (bubbles speed against temperature) | friend (WORLD) | Full 3-trial run on a phone; redo works |
| 6 | Discover graph (rate against temperature) and Record (table, graph, result, PDF) | friend (WORLD) with `AxisGraph` | PDF matches the on-screen record; scales and units correct |
| 7 | AR page: beakers, bubbles, ghost, tablet drop by touch, then hand pinch and stir | friend (WORLD) | Demo on phone; two fizz speeds visible; grab works with a real hand |
| 8 | Tutor grounding: DATA from `ExperimentKind`, misconception notes retrieved, 5 test questions answered sensibly | Aravindh / Claude | Answers stay on the question (see D-069 for how the pendulum prompt was fixed) |
| 9 | Real-device pass: heat and battery, mic permission flow, noisy room, quality gates tuned | both | Numbers in `docs/PERF.md` with device and date; nothing claimed untested |

## 10. Tests to write

* **Unit (JVM):** `FizzAnalyzerTest` (clean, noisy, no fizz, too short, double burst), `ExperimentKind` fits (line through 3 points, rate and "N times faster"), JourneyEngine redo for chemistry, content validation, `GyroAnchor`-style pure maths for any new overlay geometry, hand `stir` gesture (circle in, stir out).
* **Contract:** `FakeJourneyViewModel` updated; Pendulum tests unchanged.
* **On device (record in PERF.md):** a full 3-trial run, a noisy room, the manual fallback, redo, PDF share, AR with hand off and on.
* **Tutor questions to try:** "why does warm water fizz faster?", "isn't it because there is more tablet?", "does stirring matter?", "why is my third reading slower?", "what is a fair test?".

## 11. Risks and open decisions

1. **Fizz sounds are quiet.** A phone mic may not hear a quarter-tablet in a noisy room; hence the manual stopwatch from day one and an honest `TOO_NOISY` message.
2. **Splashes and phones.** Put the phone beside the glass, not over it; add a picture to the Set-up guide.
3. **Temperature accuracy.** Students read a kitchen thermometer; typing errors are possible, so show a sanity range and let them redo.
4. **Tablet availability and cost** in the school setting (vitamin C or antacid tablets are cheap, but confirm). Fallback experiment: dissolving sugar cubes at three temperatures (slower, quieter, so use the manual stopwatch).
5. **Contract refactor risk** to Pendulum: keep the safety net of its existing tests and test it on the phone before merging.
6. **Which teammate owns which step** is a suggestion; `CLAUDE.md` ownership applies (CONTENT is data only, WORLD owns `platform/ar`, `ai/vision`, `feature/lab` UI, BRAIN owns `domain/experiments`, `feature/heroes/*/measure`, sensors).
7. **Mic privacy:** no audio is stored or sent; add a line to the Set-up page and the privacy notes before release.
