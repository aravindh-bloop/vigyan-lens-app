# Chemistry chapter: Lime Water turns milky (plan, same shape as the Pendulum chapter)

Status: **plan, not built.** Written 2026-12-19 from the code on `main`. Read `docs/CONTENT_GUIDE.md`, `content/templates/README.md` and `CLAUDE.md` first. Rules that matter most: English only (D-037), no invented numbers, content is data only, a shared contract changes only when both people agree and it is logged in `docs/DECISIONS.md`.

## 1. The goal in one paragraph

A student opens **Chemistry → "Lime Water: catching carbon dioxide"** and walks the same 10 stages as the Pendulum (Learn, Predict, Set up, Measure, See your prediction, Discover, Explore, Why, Quiz, Lab record). They blow into clear lime water through a straw and watch it turn milky: the carbon dioxide in the breath reacts with calcium hydroxide and makes a white solid, a **precipitate** of calcium carbonate. The phone watches the glass with the camera and **measures how fast it turns milky**, in three trials with three different gases. The tutor (on-device Gemma) explains using their own numbers, and they share a PDF lab record. The AR page puts two glass tubes on the camera, copper = what the phone measured and blue = the student's guess, and hand pinch/tilt pours and stirs the lime water.

The repo already has a draft: `content/experiments/chem-limewater.json` (Class 6-7, 9 phases, touch "breath count" only, `review.status: draft`). This plan upgrades it to the full Pendulum-style chapter. Its worked examples are placeholders ("5+0") and must be rewritten (section 8).

## 2. The science (what the student learns)

* **The test:** lime water (calcium hydroxide, Ca(OH)₂, dissolved in water) is a test for carbon dioxide. CO₂ turns it milky.
* **The reaction:** Ca(OH)₂ + CO₂ → CaCO₃ + H₂O. Calcium carbonate is a **white solid that does not dissolve** (a precipitate), so it floats as tiny specks and makes the water look milky. Leave the glass still and it **settles** at the bottom as a white layer (the same stuff as chalk and limestone).
* **Chemical change, not physical:** a new substance forms (the specks cannot be un-mixed by stirring).
* **Fair test:** same glass, same amount of lime water, same straw. Only the gas changes.
* **Go deeper (Explore, Class 8 level):** keep blowing for a long time and the milk slowly clears again, because extra CO₂ turns the solid into something that dissolves (calcium hydrogencarbonate). Check this against the class textbook before it goes in.

## 3. The three trials (Pendulum uses 3 string lengths)

The student changes **only the gas** that goes into 3 fresh glasses of lime water:

| Trial | Gas into the lime water | What we expect (direction only; no numbers until measured) |
|---|---|---|
| 1 | Plain air from a hand pump or a fan (a control; no breath) | Stays clear or changes very slowly |
| 2 | Normal breath through a straw, at rest | Turns milky |
| 3 | Breath after a short exercise (20 jumps, then straight into the straw) | Turns milky sooner than at rest |

Optional trial for the AR/Explore page only: gas from baking soda + vinegar (an adult sets it up). It is more CO₂ and turns milky fastest; do not put it in the 3 timed trials, to keep the student's job simple and safe.

**Prediction questions (Predict stage):** (1) direction: "Which gas will turn the lime water milky fastest?" (3-4 choices); (2) a guess: "How many breaths will it take at rest?" (a number slider). Code compares the guess with the measurement and says close / too high / too low, exactly like the pendulum.

**Numbers policy:** no expected breath counts or times are written anywhere until the friend has run the experiment many times and recorded the results (device, glass, volume, straw, date) in a note. Lesson text uses `{placeholders}` only (`CONTENT_GUIDE.md`, "Numbers: never invent them").

## 4. How the phone measures it (BRAIN: Aravindh, or ask Claude to build)

Two measurements, one result per trial: **breaths until the glass turns milky**.

**4.1 Milkiness from the camera (the "disappearing cross" method).**
A printed or hand-drawn thick black cross on white card is placed **behind** the glass. The back camera looks through the lime water at the cross.

* The analyser looks at a small box around the cross and computes **contrast** = how dark the cross is compared with the white card beside it, both measured in the same frame (so auto-exposure and room light cancel out).
* **Clarity = contrast now / contrast at the start** (0-100%). As precipitate forms, the cross fades; **"milky" = clarity under a threshold** (a design value, label it "untested" until tuned on real glasses, as the pendulum thresholds were).
* Pure code: `MilkAnalyzer` (frames or contrast samples in; clarity and a `MILKY` event out) with unit tests on synthetic image traces: clear, slowly clouding, sudden light change, hand in front, cross out of the box.
* Reuses the CameraX preview + `ImageAnalysis` pattern (and the YUV → upright converter that `git log` still has in commit `4d1a62fe`, file `platform/ar/.../ball/BallCamera.kt`, removed later). Lock auto-exposure and white balance through Camera2 interop where the phone allows it. The student first taps **"I see the cross"** and drags the box if the phone cannot find it.
* If the camera cannot see the cross (dark room, glare), say so and fall back to 4.3.

**4.2 Counting breaths by sound.**
The microphone detects each blow (a burst of low-frequency noise, about half a second to two seconds long) and counts it. No audio is saved, recorded or sent; the app keeps only a loudness number about 10 times a second. Say so on the Set-up page and in the privacy notes. `RECORD_AUDIO` is already declared in `platform/sensors`. A new `AudioLevelSource` interface goes in `platform/sensors/api` with a Fake in `core/testing`; `BreathCounter` is pure code with tests (one breath, two close breaths, a cough, talking, a long steady blow).

**4.3 Always a manual fallback.** Big buttons: **"+1 breath"** and **"It is milky now"**. Same trial result type; the page says "counted by hand" so the record is honest. The existing `chem-limewater` spec already uses touch to count breaths.

**4.4 Flow (like Hang → Pull → Swing):** `READY` (cross found, clarity 100%) → `BLOWING` (breaths counted, clarity shown as a live ring) → `MILKY` (clarity under the threshold; the app says "Stop! how many breaths?") → result. Trial outputs: `breaths`, and the **clarity curve** (clarity after each breath) for the graph. Quality flags: `TOO_DARK`, `CROSS_LOST`, `NO_CHANGE` (never turned milky within, say, 40 breaths: that is a valid result for Trial 1!), `HAND_IN_WAY`. "Measure this again" and "Keep the old reading" work like the pendulum (`JourneyProgress.redoIndex`).

## 5. The 10 stages for Lime Water

Same `StageKind` names, same Hub. (The old chemistry template has a 12-step list; this chapter follows the Pendulum's exactly-10 journey, as you asked, and maps the old steps in.)

| # | Stage | Content | Old template step it covers |
|---|---|---|---|
| 1 | **Learn** ("Learn from the textbook") | The page, the idea, the word equation, swipe cards with a small animation of CO₂ meeting lime water | Hook, Concept |
| 2 | **Predict** | The two questions in section 3 | Predict |
| 3 | **Set up, with AR** | Step by step with pictures: card with a cross, glass with lime water, straw, phone against a stand, safety first; AR guide overlay to line up the cross | Virtual setup, Safety |
| 4 | **Measure** | Sensor-armed: finds the cross, counts breaths, watches clarity; three trials; redo | Reaction (observe) |
| 5 | **See your prediction** (ghost, AR) | Two glass tubes on the camera: copper fills with milk at the measured pace, blue at the guessed pace; a wrong guess clouds early or late | Particle view |
| 6 | **Discover** ("Discover the law") | Graph of clarity against breaths for the 3 gases (3 curves), plus "breaths to milky" for each; the balanced equation with an atom-count check | Equation and balancing |
| 7 | **Explore** | Settling of the precipitate, limestone and chalk, stirring, the milk clearing again (go deeper), egg shells, real life; sims | Properties and uses |
| 8 | **Why?** | Tutor explains with the student's own numbers; ask box (see section 10) | (new) |
| 9 | **Quiz** | 4 questions, one at a time | Quiz |
| 10 | **Lab record** | Aim, apparatus, theory, procedure, observations table (gas, breaths), the curves, result, precautions, sources of error; PDF and text share | Record |

Hub titles and subtitles are written in the Pendulum voice, for example Measure: "Your phone watches the glass: it counts breaths and sees the milk."

## 6. AR (WORLD): camera + 2D overlay, as decided on 2026-12-19 (D-065)

Same architecture as `PendulumArScreen`: CameraX preview behind, Compose Canvas on top, gyro-anchored (`GyroAnchor`), touch plus optional hand pinch (`HandsPort`, `VisionHandsPort`).

* **Art (`LimeArt.kt`, like `PendulumArt.kt`):** two glass test tubes (or beakers) with a water line, highlights and soft shadows. Copper label = measured, blue label = guess, same style as the pendulum labels. **Milk** is drawn as a white translucent fill that rises in opacity with clarity; **precipitate specks** are a pre-allocated particle system (no per-frame allocation); when the tube is still, the specks sink and form a white layer at the bottom (the settling card).
* **Ghost:** both tubes start clear together; each turns milky at its own pace, so the student sees how far off the guess was. "Swing again" becomes "Blow again".
* **Hand pour and stir (the MediaPipe showcase):** pinch the lime-water jug and **tilt your hand** to pour into the tube (reuse the Pendulum grab logic with the forgiving radius; add a tilt value from `GestureSample.roll`, it already exists); **stir** = the pinch point moving in a circle in the tube (accumulate angle; add to `ai/vision` `GestureRecognizer` with unit tests). Blowing into the straw in AR can use the real mic via `BreathCounter`, so the student's real breath fills the virtual tube.
* Hand tracking stays off until the student turns it on and respects thermal state (D-066). Without a hand, touch does everything.

## 7. The contract change (do this first, together)

The Journey contract is pendulum-shaped: `TrialUi` has `lengthCm / sqrtLength / periodSquared`, `LengthSweep.fit` fits T = k√L and computes g, `FitUi`/`GraphPoint`/`PredictionUi` are about periods and string length, and the Measure page is hang/pull/swing (`domain/experiments/api/Journey.kt`, `journey/JourneyEngine.kt`, `feature/lab/.../ChapterPages.kt`).

| Option | What | Verdict |
|---|---|---|
| A. Copy the journey for chemistry | Fast start, no risk to Pendulum | Duplicates about 1,500 lines (Engine, VM, Pages); every fix twice. Not recommended |
| B. Generalise behind an `ExperimentKind` | One journey, two kinds; Hub, Learn, Explore, Why, Quiz, Record, tutor, PDF, redo shared | **Recommended.** Covered by the existing `JourneyEngineTest` / `JourneyViewModelTest` |

Sketch for B (agree and log it in `DECISIONS.md` before coding; it touches the shared `api/Journey.kt`):

* `ExperimentKind` (domain): `trialCount`, a trial's **input** (string length in cm | **a labelled choice**: "air / breath at rest / breath after exercise"), its **output** (swing time s | **breaths to milky**), `fit(trials)` (the √L law with g | **per-trial clarity curves and a summary**), `expected(input)` (the pendulum formula | `null`: there is no formula to predict breaths), prediction questions, the result sentence.
* **Categorical input and curves are the new part.** `TrialUi` becomes `{no, inputLabel, outputLabel, outputValue, extras}`; `GraphSpec` (`RecordGraph.kt`) needs **multiple series with a legend** (3 curves, each in a colour), not only points plus one fit line. The PDF (`RecordPdf.kt`) must draw the same.
* Spec/schema: replace `trial_lengths_cm` with `trial_inputs {label, unit?, values[]}` (keep `trial_lengths_cm` as an alias for one release); `predictions` gets `direction` plus an optional numeric `value` (the pendulum `period` block stays valid). Schemas change only by agreement.
* `JourneyTutor.run` builds its DATA block from `ExperimentKind` instead of the hard-coded "Trial n: string length / swing time / g".
* `ChapterPages`: Measure is chosen by kind (`SwingMeasurePage` | `MilkMeasurePage`); Set-up pictures come from the spec's `setup_guide` (add a `picture` key); `PendulumSim` becomes one of several Learn sims.

## 8. Content (CONTENT role: `feat/content-*` branch, JSON only)

File: `content/experiments/chem-limewater.json`, upgraded in place (keep id `chem-limewater`; classLevel [7, 8]; subject chemistry). Copy the structure of `content/experiments/phys-pendulum.json` for the journey-style fields. Counts follow `content/templates/README.md`:

| Section | Count | Notes for this chapter |
|---|---|---|
| `journey` | exactly 10 | the table in section 5 |
| `concepts` | 3-8 | testing for CO₂; the reaction and precipitate; chemical vs physical change; gas in our breath; why it settles; fair test |
| `formulas` | 1-4 | `Ca(OH)2 + CO2 -> CaCO3 + H2O` with every symbol defined; "breaths to milky" as a plain measure |
| `worked_examples` | 2-3 | **replace the placeholders.** Good ones: atom counting to show the equation balances (Ca 1/1, C 1/1, O 4/4, H 2/2), each `calc` recomputed by the validator; comparing two trials ("how many more breaths?") |
| `misconceptions` | 2-5 | keep the three already there (lime juice; air bubbles; "CO₂ turns water into milk"); add "the milk is just dirt", "stirring turns it milky" |
| `real_life` | 2-5 | limestone caves, chalk, whitewash, egg shells, a breath test |
| `practice` | 6-8 | about 3 easy, 3 medium, 1-2 hard; each with answer, hint, explanation |
| `quiz` | 3-5 | chapter shows four |
| `glossary` | 4-30 | reaction, precipitate, solid, gas, carbon dioxide, calcium hydroxide, calcium carbonate, dissolve, filter, settle, fair test ... |
| `takeaways` | 4-6 | one-liners |
| `safety` | 2-6 | lime water is made by an adult (calcium hydroxide powder irritates eyes and skin; wear eye protection, never put it near the mouth); the student only blows **out** through the straw and never sucks the liquid; do not taste; wash hands; wipe spills; keep the phone beside the glass, away from splashes |
| `predictions` | direction + value | section 3 |
| `setup_guide` | 3-6 | glass and lime water, cross card behind the glass, straw, phone on a stand, lighting, "I see the cross" |
| `explore` | 5-7 | settling, stirring, long blowing clears it, egg shell test, limestone, a "what else makes CO₂?" card |
| `record` | aim, apparatus, theory, procedure[], precautions[], sources_of_error[] | sources of error: different glass sizes, different breath strength, light changing, cross not aligned |
| `textbook`, `why` | as Pendulum | Learn page text and the Why text, with variants chosen by code from the student's own results |
| `review` | `status: draft` | until a teacher has checked every formula, unit and number |

Run `tools/validate-content/validate.sh` before every push (CI runs it). Real timings and breath counts go in a separate notes file, never in lesson text.

## 9. Build order, owners and "done" for each step

| # | Step | Owner | Done when |
|---|---|---|---|
| 0 | Agree the plan and option B for the contract; log a decision; put anything BRAIN must supply in `docs/REQUESTS.md` | Aravindh + friend | Entry merged |
| 1 | Prepare lime water safely (adult), run the 3 gases 5+ times each, write results (device, glass, volume, straw, date) | friend | Notes committed; real ranges known |
| 2 | Content v1: upgrade `chem-limewater.json`, validator green, no placeholder maths left | friend (CONTENT) | `validate.sh` passes; Hub shows the chapter; Learn, Explore, Why, Quiz, Record work on placeholders |
| 3 | Generalise the journey (`ExperimentKind`, `TrialUi`, schema alias, multi-series `GraphSpec`); Pendulum behaves exactly as before | Aravindh / Claude (BRAIN) | All existing tests green; Pendulum unchanged on the phone |
| 4 | `MilkAnalyzer` + camera frame source + tests; manual fallback | Aravindh / Claude (BRAIN) | Unit tests; on a real glass the milky moment is within about 1 breath of a human's call (record the measured difference) |
| 5 | `BreathCounter` + `AudioLevelSource` + Fake + tests | Aravindh / Claude (BRAIN) | Unit tests; counts match a human count on real blows (record the result) |
| 6 | Milk Measure page, Set-up pictures, Learn animation | friend (WORLD) | Full 3-trial run on a phone; redo works |
| 7 | Discover graph (3 clarity curves) and Record (table, graph, result, PDF) | friend (WORLD) with `AxisGraph` | PDF matches the on-screen record; scales and units correct |
| 8 | AR page: tubes, milk, specks, ghost, touch; then hand pour and stir | friend (WORLD) | Demo on phone; two paces visible; grab and stir work with a real hand |
| 9 | Tutor grounding: DATA from `ExperimentKind`, misconception notes retrieved, test questions answered sensibly | Aravindh / Claude | Answers stay on the question (D-069 shows how the pendulum prompt was fixed) |
| 10 | Real-device pass: heat and battery, mic and camera permission flows, dark and bright rooms, thresholds tuned | both | Numbers in `docs/PERF.md` with device and date; anything unmeasured labelled "untested on device" |

## 10. Tests to write

* **Unit (JVM):** `MilkAnalyzerTest` (clear, clouding, light change, hand in the way, lost cross), `BreathCounterTest`, `ExperimentKind` for lime water (outputs, categorical input, no-change trial), JourneyEngine redo for chemistry, atom-count `calc`s in the content validator, the hand `stir` gesture, multi-series `GraphSpec` ticks and legend.
* **Contract:** `FakeJourneyViewModel` updated; the Pendulum tests stay unchanged and green.
* **On device (record in `docs/PERF.md`):** a full 3-trial run, a dark room, glare, the manual fallback, redo, PDF share, AR with hand off and on.
* **Tutor questions to try:** "why does it turn milky?", "isn't the milk just bubbles?", "what is a precipitate?", "why did it clear when I kept blowing?", "why is my breath after exercise faster?", "is the milk the same as chalk?".

## 11. Risks and open decisions

1. **Camera seeing through glass:** glare, reflections and auto-exposure can hide the cross. Hence the ratio method, the "I see the cross" step, honest `CROSS_LOST` messages, and the manual "It is milky now" button from day one.
2. **Lime water safety.** Calcium hydroxide powder irritates eyes and skin. An adult prepares and filters the clear solution; the student never handles the powder and only blows out through a straw. Check the wording with a teacher before release.
3. **Breath detection in noisy rooms** may fail; manual "+1 breath" is always there.
4. **Phones near water:** keep the phone on a stand beside the glass, never over it.
5. **Trial 1 may never turn milky.** That is a valid, useful result, so the analyser must report `NO_CHANGE` as success of the control, not as an error.
6. **Contract refactor risk** to the Pendulum: the existing tests are the safety net, and the phone check comes before merge.
7. **Ownership** tags are a suggestion; `CLAUDE.md` applies (CONTENT is data only; WORLD owns `platform/ar`, `ai/vision`, `feature/lab` UI; BRAIN owns `domain/experiments`, `feature/heroes/*/measure`, sensors).
8. **Mic and camera privacy:** no audio and no video are stored or sent; add a line to the Set-up page and the privacy notes before release.
