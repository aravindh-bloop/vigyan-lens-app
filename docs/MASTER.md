# VIGYAN LENS: Master Build Document

> Text extracted from `docs/MASTER.pdf` (the authoritative version, Dec 18 2026, by Aravindh). Tables and the module tree are kept as preformatted text. If anything here disagrees with the PDF, the PDF wins.


     Dec 18, 2026 · ARAVINDH


## Purpose and scope

    VIGYAN LENS is a native Android app that turns any phone into a science lab and tutor for
    Class 6–8 students: AR experiments driven by the phone’s sensors, taught by an AI tutor
    that runs on the phone, with the cloud used only for heavy jobs. This document is the
    single source of truth for what we build and how every part must be built, starting from a
    clone of Google AI Edge Gallery.


## What ships in this build


     • Four hero experiments, one per subject: Pendulum (physics), Lime Water Lab
       (chemistry), Pulse Lab (biology), Clinometer (maths).
     • Show & Learn: point the camera at any object and get its name, labelled parts, an X-ray
       view, how it works and a quiz.
     • Scan, plan and teach: scan a textbook page, upload a PDF or type a topic, and the app
       plans and teaches a 9-phase lesson.
     • On-device AI tutor (offline), with the cloud as an upgrade when available.
     • English and Tamil, text and voice.
    Out of scope for now: more than one experiment per subject, iOS, accounts and logins,
    teacher dashboards.

    Companion files in the repo root: PERFORMANCE_RULES.md (binding performance rules),
    CLAUDE.md (agent instructions, points to both documents), DECISIONS.md (every
    decision and deviation), PERF.md (measured numbers only).


## Starting point: the AI Edge Gallery base

    We start from google-ai-edge/gallery because it already solves on-device LLM plumbing
    in Kotlin and Compose. Everything else is our own work, added as separate modules with
    small commits.


## Day-one steps


     1. Clone, set our repo as origin and Google’s as upstream . First commit: “Import
        Google AI Edge Gallery (Apache-2.0) as base”.
     2. Keep LICENSE ; add NOTICE crediting Google; add a README section “Our work”
        listing what we built.

     3. Build and run unchanged on our phones. Record LLM speed for each candidate model
        in PERF.md .
     4. Rename the package to in.synacle.vigyanlens and the app to VIGYAN LENS (own
        commit).
     5. Strip demo features we do not use (own commit per removal).


## Keep, adapt, remove


     Gallery part                        Decision                  Why

     Model download manager              Keep, wrap in :llm        Needed for all on-device
     (progress, cache, resume)                                     models

     LiteRT-LM inference wrapper         Keep, wrap behind         Core offline tutor
                                          TutorEngine

     Streaming and cancellation          Keep                      Streaming is a hard rule

     Image input to the model            Keep                      Offline Show & Learn

     App shell, theme, navigation        Adapt                     Replace with our design
                                                                   system and screens

     Demo task screens (chat             Remove                    Not part of our product
     playground, prompt lab, etc.)

     Model allowlist / catalogue         Adapt                     Only our chosen models

    Rule: Gallery code we keep is wrapped behind our own interfaces. No feature module
    imports Gallery classes directly, so we can replace them later without touching features.


## Target devices and hard constraints

    The app must run well on the ordinary phones we develop on now, and scale up
    automatically on a flagship like the iQOO 16 at the finale. Features adapt to the device;
    they never assume a flagship.

    Device tiers (detected at first launch from RAM, ARCore support and a quick model
    benchmark, stored in DeviceProfile )

     Tier    Typical phone           On-device LLM       AR                     Hand tracking

     High    8 GB+ RAM, recent       Gemma 4 E2B or      ARCore, depth on       20 Hz
             flagship chip           Qwen 3.5 2B         where needed

     Mid     6 GB RAM                Gemma 3 1B          ARCore, no depth       15 Hz

     Tier   Typical phone        On-device LLM         AR                    Hand tracking

     Low    4 GB RAM or no       None (cloud, then     Overlay AR mode       10 Hz or touch
            ARCore               pre-written)                                fallback


## Hard constraints


     • Kotlin, Jetpack Compose, minSdk 26, arm64-v8a only.
     • Base APK at most 30 MB. No models or large assets in the APK.
     • Only our server holds API keys (the $50 credits key, Groq, Gemini). The app never
       contains a key.
     • Every feature has a fallback: no ARCore means overlay AR, no hand model means
       touch, no network means on-device or pre-written content.
     • All maths and measurements are done in code, never by an AI model.
     • Measured numbers only in docs, UI and the pitch. Anything unmeasured is labelled
       “untested on device”.
     • PERFORMANCE_RULES.md budgets apply. Budgets marked for the iQOO 16 are re-
       checked on our phones and recorded per device in PERF.md .


## Architecture overview

    Every feature runs through one experiment runtime, which uses the AI and platform
    layers only through interfaces; only the cloud client talks to our server.

    VIGYAN LENS architecture · features, runtime, AI and platform layers, core, server

    Arrows point from a layer to the layer it depends on. Nothing below a layer knows about
    the layer above it, so each part can be built and tested on its own with fakes.


## Repository and module structure

    One Gradle project with feature modules on top of shared core modules. A module may
    depend only on modules below it in this list; features never depend on each other.

     vigyan-lens/
     ├─ app/                                  # entry point, navigation, DI wiring only
     ├─ core/
     │ ├─ common/                             # Result types, dispatchers, logging,
     DeviceProfile
     │ ├─ designsystem/                       # theme, colours, type, shared Compose
     components
     │ ├─ perf/                               # thermal + ADPF, quality tiers, debug HUD,

     trace helpers
     │ └─ testing/                   # fakes, simulated signals, synthetic landmarks
     ├─ platform/
     │ ├─ camera/                    # single camera owner, frame fan-out
     │ ├─ sensors/                   # gyro, accel, magnetometer, mic, DSP
     │ ├─ ar/                        # ARCore session, SceneView, overlay mode, AR
     kit
     │ ├─ assets/                    # asset packs: manifest, download, hash, cache
     │ └─ speech/                    # on-device STT and TTS (English, Tamil)
     ├─ ai/
     │ ├─ llm/                       # TutorEngine over LiteRT-LM (wraps Gallery
     code)
     │ ├─ vision/                    # hand landmarker, object classifier
     │ ├─ rag/                       # on-device lesson index + retrieval
     │ ├─ cloud/                     # client for our server (streaming, retries)
     │ └─ router/                    # AiRouter: device vs cloud vs pre-written
     ├─ domain/
     │ └─ experiments/               # spec schema, 9-phase runtime, measurement +
     scene interfaces
     ├─ feature/
     │ ├─ home/                      # home, subject tiles, onboarding, settings
     │   ├─ lab/                     # experiment player screen
     │   ├─ heroes/                  # pendulum, limewater, pulse, clinometer
     │   ├─ showlearn/               # Show & Learn
     │ └─ scan/                      # scan page / PDF / typed topic -> lesson
     ├─ content/                     # pre-written lessons, quizzes, Tamil text
     (JSON)
     ├─ server/                      # Ktor (or Node) backend: AI proxy, cache, cost
     log
     ├─ tools/
     │ ├─ assets/                    # Blender sources + export scripts for asset
     packs
     │ └─ perf/                      # perf-report.sh, benchmark runners
     ├─ benchmark/                   # Macrobenchmark + Baseline Profile generator
     └─ docs/                        # this document, PERFORMANCE_RULES.md,
     DECISIONS.md, PERF.md

    The dependency direction is feature → domain → ai / platform → core . The app
    module only wires everything together.


## How every module must be built

    Every module follows the same five-part shape, so any person or agent can open any
    module and know where things are.

     1. A public interface in api/ (for example interface SensorService ). Other modules
       use only this.
     2. A real implementation in impl/ , internal to the module.
     3. A fake in core/testing (for example FakeSensorService that plays simulated
        signals). Used by tests and demo mode.
     4. Unit tests in src/test , run on every push. Hot-path maths is tested with simulated
        inputs and known answers.
     5. A README.md of up to one page: what it does, its public API, its lifecycle, its budgets.


## Code rules


     • Kotlin coroutines and Flow for all async work. No GlobalScope , no runBlocking
       outside tests, no callbacks leaking out of impl/ .
     • Dependency injection with Hilt. Constructors take interfaces, never concrete classes
       from another module.
     • State in screens: one ViewModel per screen exposing a single immutable UiState
       through StateFlow ; user actions come in as one sealed UiEvent type.
     • Anything that uses camera, sensors, mic, a model or the renderer exposes start() /
        stop() and is started and stopped by the screen’s lifecycle, never by itself.
     • Errors are values: return Result or a sealed outcome, never throw across a module
       boundary.
     • No per-frame or per-sample allocations in hot paths: preallocated buffers, primitive
       arrays.
     • Strings the student sees live in resources ( values/ and values-ta/ ), never hard-
       coded.
     • Every new dependency gets a line in DECISIONS.md with its size and reason.

## Naming


     Thing              Pattern                             Example

     Interface          Noun                                 HandTracker

     Implementation     <Tech><Noun>                         MediaPipeHandTracker

     Fake               Fake<Noun>                           FakeHandTracker

     Screen             <Name>Screen + <Name>ViewModel       LabScreen , LabViewModel

     Experiment id      <subject>-<name>                     chem-limewater


## Module specifications

    Each module below lists its job, its public API and the rules it must follow. Budgets come
    from PERFORMANCE_RULES.md .

    platform/camera
     • Job: the only owner of the camera. When AR is on, frames come from the ARCore
        session; otherwise from CameraX.
     • API: CameraHub.frames(consumer, resolution, maxHz): Flow<Frame> , torch(on) .
     • Rules: keep only the latest frame (drop, never queue); each consumer asks for its own
        small resolution; no Bitmap per frame; camera off when no visible screen needs it.

    platform/sensors
     • Job: gyro, accelerometer, magnetometer and microphone, plus shared signal
        processing (ring buffers, filters, FFT, peak detection).
     • API: SensorService.stream(type, rateHz): Flow<Sample> , MicService.levels() ,
        Dsp helpers.
     • Rules: register only during the measuring phase; lowest rate that works; raw audio
        never stored or sent.

    platform/ar
     • Job: ARCore session, SceneView rendering, tap-to-place anchors, and an overlay
        mode for phones without ARCore.
     • API: ArStage.place(scene) , ArStage.update(state) , ArStage.mode (ARCORE or
        OVERLAY).
     • AR kit (shared building blocks): glass vessel with level-keeping liquid, pour stream,
        bubbles, particle cloud, glow trail, vector arrow, live 3D graph, labels and leader lines,
        angle arc, ruler.
     • Rules: render on demand; instancing for particles; at most 3 custom materials per
        scene; plane detection off after placing; depth on only when the scene asks; dispose
        everything on exit.

    platform/assets
     • Job: download, verify and cache asset packs (GLB models, materials, lesson media)
        per experiment.
     • API: AssetPacks.ensure(packId): Flow<Progress> ,
        AssetPacks.prefetch(packId) .

     • Rules: manifest with version, size and SHA-256 per file; resumable downloads; offline
       after first open; built-in simple fallback when a pack is missing.

    platform/speech
     • Job: speech to text and text to speech in English and Tamil, on-device where the
       phone supports it.
     • Rules: start speaking on the first full sentence; mute and skip instantly.

    ai/llm
     • Job: the on-device tutor, wrapping Gallery’s LiteRT-LM code.
     • API: TutorEngine.load(model) , unload() , generate(prompt, maxTokens):
       Flow<Token> , cancel() .
     • Rules: one generation at a time; short prompts (about 1,000 tokens max) and short
       replies (60 tokens default); always streamed; unload when unused or under memory
       or heat pressure.

    ai/vision
     • Job: hand tracking (MediaPipe Hand Landmarker) and the object classifier for Show &
       Learn.
     • API: HandTracker.hands(): Flow<Hands> , ObjectClassifier.classify(frame) .
     • Rules: hands at 10–20 Hz depending on tier, smoothed with a One-Euro filter;
       classifier runs only when the camera is steady; models downloaded on first use.

    ai/rag
     • Job: a small on-device index of lesson content so tutor answers stay grounded.
     • API: LessonIndex.search(query, k): List<Snippet> .

    ai/cloud
     • Job: the app’s only link to our server.
     • API: CloudAi.stream(task, input): Flow<Partial> .
     • Rules: timeouts on every call; images downscaled before upload; responses are strict
       JSON validated against a schema; cache by content hash.

    ai/router
     • Job: decide per task whether it runs on the phone, in the cloud, or from pre-written
       content.

     • API: AiRouter.route(task): Target .
     • Inputs: connectivity, device tier, model downloaded or not, battery, thermal
       headroom, task type.
     • Rules: every target has a fallback; every decision is logged with latency and cost.

    domain/experiments
     • Job: the experiment spec, its validator, and the 9-phase runtime that plays any
       experiment.
     • API: ExperimentRuntime.start(spec) , plus two interfaces each experiment
       implements: Measurement (sensor data in, result out) and ArScene ( mount ,
        update(state, dt) , dispose ).

    server
     • Job: holds all keys; proxies the $50 credits model, Groq and Gemini with failover;
       caches by hash; logs tokens and cost per session; enforces a spend cap.
     • Endpoints: /tutor/stream , /vision/showlearn , /vision/scan , /plan/lesson ,
        /packs/{id}/manifest .
     • Rules: responses streamed; JSON schemas shared with the app; no student data
       stored beyond the session log.


## Experiment spec format

    Every experiment is one JSON spec plus one Measurement class, one ArScene class and
    one asset pack. The runtime plays any spec through the same 9 phases, so a new
    experiment never needs new screens.


## The 9 phases (fixed order, every experiment)


     1. Hook: a question or surprise that sets up the concept.
     2. Predict: the student commits to a guess.
     3. Setup: place the AR scene, get the apparatus ready.
     4. Measure: the sensor or hand interaction runs; live readings shown.
     5. Visualize: the AR shows what the numbers mean.
     6. Analyze: code computes the result; the tutor explains it.
     7. Compare: prediction vs result, and why they differ.
     8. Apply: a real-world link or a second trial with one thing changed.
     9. Quiz and record: 3–5 questions and a lab record.


## Spec example (trimmed)


     {
         "id": "chem-limewater",
       "version": 1,
       "subject": "chemistry",
       "classLevel": [7, 8],
       "title": { "en": "Lime Water Lab", "ta": "சுண்ணாம்பு நீர் ஆய்வகம்" },
       "conceptTags": ["carbon dioxide", "lime water", "precipitate",
     "respiration"],
       "assetPack": "pack-chem-limewater@1",
       "measurement": "BreathCo2Measurement",
       "arScene": "LimeWaterScene",
       "inputs": ["hands", "mic", "touch"],
         "offlineReady": true,
         "phases": [
           {
           "kind": "predict",
           "tutor": { "en": "What will happen if you breathe into lime water?",
     "ta": "..." },
              "choices": ["Turns milky", "Stays clear", "Turns blue"],
              "arState": { "bench": "setup" }
            },
            {
                "kind": "measure",
                "sensor": "mic",
                "qualityGates": ["noiseFloorCalibrated", "minBreathDuration:0.3s"],
                "arState": { "bench": "blowing" }
           }
         ],
         "quiz": [ { "q": { "en": "..." }, "options": ["..."], "answer": 0 } ]
     }


## Rules


     • Specs live in content/experiments/<id>.json and are validated at build time and at
         load time against one shared schema.
     • All tutor text for the four heroes is pre-written in English and Tamil, so they run with
         zero AI calls. The LLM only personalises: it explains the student’s own numbers and
         answers follow-up questions.
     • Specs generated by the cloud planner for new chapters use the same schema, but
         with generic AR scenes from the AR kit.


## The four hero experiments

    One experiment per subject, each built to the spec format above, each with a demo mode
    (scripted inputs) and unit tests on simulated signals.

     Experiment    Subject, class    Real input           What code            AR highlight
                                                          measures

     Pendulum      Physics, 6–7      Gyroscope            Period, length vs    Glowing 3D
                   (Motion and                            period fit,          pendulum
                   Time)                                  prediction check     anchored on the
                                                                               table, fading trail,
                                                                               live energy bars,
                                                                               prediction ghost

     Lime Water    Chemistry, 7–     Hand tracking,       Breath count         Grab, pour and
     Lab           8                 microphone           and strength as      stir real-looking
                                     (breath), touch      CO₂ dose; two-       glassware; milky
                                                          stage reaction       CaCO₃ cloud;
                                                          model                molecular zoom

     Pulse Lab     Biology, 6–7      Camera + torch       Heart rate (BPM)     3D heart beating
                                     (fingertip)          with a signal-       at the measured
                                                          quality gate; rest   rate, blood-flow
                                                          vs after exercise    particles

     Clinometer    Maths, 7          Gyroscope /          Angle; height =      Right triangle
                                     accelerometer tilt   distance ×           anchored to a
                                                          tan(angle) + eye     real tree or
                                                          height               building with live
                                                                               angle and height


## Pendulum

     • Student hangs the phone (or holds it on a string) and lets it swing; gyro at about 50
       Hz, twist rejection, quality gates (swing too wide, fewer than 4 swings, phone still).
     • Repeat at two or three string lengths; code fits period against the square root of
       length.
     • Phase 2 prediction is shown in AR as a ghost pendulum swinging at the guessed
       period beside the real one.


## Lime Water Lab (fully virtual chemicals)

     • Chemistry: CO₂ + Ca(OH)₂ → CaCO₃ + H₂O (milky). More CO₂: CaCO₃ + CO₂ + H₂O →
        Ca(HCO₃)₂ (clears). Both equations atom-balance-checked in code.
     • Flow: prepare lime water (spatula of Ca(OH)₂ into water, stir with a glass rod, filter
        through a funnel into a flask) → set up a test tube with a straw → blow across the mic
        → bubbles and milky cloud → keep blowing, it clears → control test: pour vinegar onto
        baking soda and route the gas into a second tube.
     • Hands: pinch or grip near a vessel grabs it; wrist roll tilts it and pours past the lip
        angle; one hand pours, the other holds the receiving vessel; circular finger motion
        stirs. Hand lost for more than 300 ms: the vessel freezes upright.
     • Effects: level-keeping liquid shader, pour stream with splash, Fresnel bubbles driven
        by real breath, about 1,500 soft particles for the CaCO₃ cloud, molecular zoom with
        ions snapping into a crystal.
     • Fallbacks: touch-and-tilt mode if hand tracking is slow or missing; label in-app as
        “virtual lab simulation”.


## Pulse Lab

     • Fingertip over the rear camera with torch on; mean red channel of a 64×48 region at
        30 fps; band-pass 0.7–3 Hz; peak detection with sub-sample timing; reject when signal
        quality is low.
     • Two readings: at rest and after 20 jumping jacks; the tutor explains the difference.


## Clinometer

     • Student enters the distance to the object (or paces it), sights its top through the
        camera, and code computes the height from the tilt angle.
     • AR draws the triangle, angle arc and height label over the real object; compare with a
        known height where available.


## Show & Learn

    Show & Learn is the flagship: point the camera at any object and within a second the app
    names it, then pins labelled parts to the real object, shows an X-ray of its insides, animates
    how it works and quizzes the student.


## Pipeline


     1. Instant name (on-device): when the camera is steady, the object classifier names it. If
        it is one of about 50 common objects with a pre-made pack (fan, bicycle, tap, bulb,
        leaf, clock, etc.), the full lesson opens instantly and offline.

     2. Parts (cloud, or on-device LLM with vision offline): one downscaled frame goes to
        the vision model, which returns JSON: parts with names, bounding boxes and one-line
        roles.
     3. Anchored labels: each box centre is raycast against ARCore depth or planes and
        pinned as a world-space label with a leader line. Overlay mode pins labels in screen
        space and re-detects every few seconds.
     4. X-ray scene: the model returns the object’s internals as a JSON scene (components,
        simple shapes, positions, motion). The app validates it against a bounded schema and
        renders it procedurally with the AR kit.
     5. How it works: 3–5 animated steps driven by the same scene JSON.
     6. Cross-subject links: where the object touches physics, chemistry, biology or maths,
        with a button to start a related lesson.
     7. Ask and quiz: voice or text questions through the router; 3 auto-made questions.

    Modes on screen: Parts · X-ray · How it works · Ask · Quiz.


## Rules


     • The first visible result within 1 second (the name), parts within about 2 seconds,
        everything streamed.
     • Responses are cached by object class and image hash; repeat scans are instant.
     • Scene JSON is limited (maximum parts, shapes and nesting) so a bad response can
        never break or slow the renderer; invalid JSON gets one repair retry, then falls back to
        labels only.
     • The pre-made packs for common objects are generated once before launch with the
        strongest model, then checked for science errors.


## Scan, plan and teach; where AI is used

    Any chapter becomes a lesson in one planning call: the app first tries to match a built-in
    experiment, and only plans a new lesson when nothing matches.


## Flow


     1. Student scans a page, uploads a PDF or types a topic.
     2. Vision model reads the page into concept tags (cached by image hash).
     3. Tags match a built-in experiment → open it (offline, zero further AI calls).
     4. No match → the planner returns a spec in the standard schema with generic AR
        scenes; validated, cached, then played by the same runtime.
     5. While the student works on phase N, phase N+1 content is prepared in the
        background.


## Where AI is used


     Feature                   Runs on              Model                      Fallback

     Tutor narration, hints,   Phone                Gemma 4 E2B / Qwen         Cloud, then pre-
     explaining the                                 3.5 2B (high), Gemma 3     written text
     student’s numbers                              1B (mid)

     Follow-up questions       Phone, grounded      Same                       Cloud
                               by on-device
                               RAG

     Hand tracking             Phone                MediaPipe Hand             Touch and tilt
                                                    Landmarker

     Object name (Show &       Phone                Small classifier           Cloud vision
     Learn)

     Object parts, X-ray       Cloud                Strongest vision model     On-device
     scene, how it works                            in the credits             multimodal LLM,
                                                                               then labels only

     Page / PDF reading        Cloud                Gemini vision              Typed topic

     Lesson planning for       Cloud                Fast model (Groq or        Nearest built-in
     new chapters                                   credits)                   experiment

     Voice in and out          Phone                Android on-device STT      Text
                                                    / TTS

     Choosing where each       Phone                Rules in AiRouter (not     —
     task runs                                      a model)

    Not AI: every measurement, formula and reaction model is plain tested code.


## UI structure

    Six screens, one dark design system, every screen usable one-handed by a 12-year-old.

     Screen                    What is on it

     Onboarding (3 cards)      What the app does, permissions asked only when
                               first needed, language choice (English / Tamil)

     Home                      Four subject tiles, a large Show & Learn button, a
                               Scan / Upload / Type bar, offline badge

     Screen                  What is on it

     Subject                 The hero experiment card (time, sensors used,
                             offline badge) plus scanned chapters for that
                             subject

     Lab player              Camera / AR view full screen; phase progress strip
                             (1–9); tutor bubble with streamed text and speaker
                             button; live readings card; prediction and quiz
                             sheets

     Show & Learn            Camera view, mode chips (Parts, X-ray, How it
                             works, Ask, Quiz), mic button

     Settings                Offline tutor download (size, Wi-Fi only, delete),
                             language, voice on/off, quality (auto / battery
                             saver), debug HUD toggle (hidden)


## Design rules


     • core/designsystem owns colours, type scale, spacing (multiples of 8), corner radius
        and every shared component; feature modules never define their own styles.
     • Dark theme with one accent colour per subject (physics, chemistry, biology, maths)
        used consistently in tiles, AR labels and charts.
     • Partial content within 100 ms of any tap; skeleton states instead of spinners; no
        spinner longer than 2 seconds without content.
     • Animations at most 300 ms; UI updates from sensors throttled to 30 per second.
     • All text in string resources with Tamil translations; layouts tested at large font sizes.


## Performance, testing and verification

    Nothing counts as done until it is tested in code and measured on a real phone.
    PERFORMANCE_RULES.md holds the full budgets; the essentials are below.


## Performance essentials


     • Nothing heavy runs unless its result is on screen now; everything stops on exit and
        when the app is backgrounded.
     • Models load when a screen that needs them opens, warm up once, and unload when
        unused or under memory or heat pressure.
     • Quality tiers (high, medium, low, critical) switch automatically from the thermal
        headroom API and ADPF hints: fewer particles, lower frame rate, slower hand tracking,
        LLM to cloud.
     • Baseline Profiles for fast cold start; R8 full mode; arm64 only.


## Tests every module must have


     Area                Test

     Measurements        Simulated signals with known answers: pendulum
                         period, BPM, breath detection, tilt angle and height

     Reaction model      Both equations atom-balanced; milky then clear
                         stages; volume conserved across pours

     Hand interaction    Synthetic landmark sequences: grab, pour angle,
                         stir circle, hand lost, left and right hands

     Specs               Every spec validates; invalid specs are rejected
                         with clear errors

     Router              Each input combination picks the expected target
                         and fallback

     Cloud client        Timeouts, invalid JSON repair, cache hits, offline
                         behaviour (fake server)

     Leaks               Open and close every experiment 30 times;
                         memory, models and loops return to baseline
                         (LeakCanary in debug)

     Performance         Macrobenchmark: cold start, opening each hero,
                         60 s of each AR scene


## Proof on the phone


     • Debug HUD (hidden toggle): fps, frame time, inference ms per model, active sensors,
       RAM, thermal status, router target.
     • tools/perf/perf-report.sh : a 15-minute scripted session per hero using adb
       (batterystats, meminfo, gfxinfo, thermal), output as a table.
     • Perfetto trace saved for each hero per release.
     • PERF.md records device, build, date and the measured numbers only.
     • REAL_DEVICE_CHECKLIST.md : exact physical steps and expected value ranges per
       hero (for example, compare the pendulum period with a 20-swing stopwatch timing).
     • Demo mode for every experiment, used for tests, CI and recording the video.


## Git workflow, team split and build order

    Two builders work in parallel on separate modules, merging small pull requests into main
    every day.


## Git rules


     • main always builds and passes tests. Work on feat/<module>-<thing> branches;
        merge by pull request with CI green.
     • Small commits with clear messages ( sensors: add pendulum period detector with
        tests ). One feature or fix per commit.
     • Never commit keys, .env files or model files. Models and asset packs live on the
        server.
     • Every deviation from this document or PERFORMANCE_RULES.md gets a numbered
        entry in DECISIONS.md .


## Team split (2 people)


     Builder      Owns

     Builder A    platform/ar , platform/assets , ai/vision ,
                  Lime Water Lab, Show & Learn, Blender assets

     Builder B    platform/camera , platform/sensors , ai/llm ,
                  ai/rag , ai/router , ai/cloud , server ,
                  Pendulum, Pulse Lab, Clinometer

     Shared       domain/experiments , core/* , UI screens, tests,
                  PERF.md


## Build order (each step ends with something running on a real phone)


     1. Base: clone, rename, strip, CI, docs in the root, module skeleton with empty interfaces
        and fakes.
     2. Spikes (prove the risky parts): ARCore tap-to-place a beaker; hand landmarks from
        the camera with timing; LLM candidates benchmarked on both phones; server
        streaming one tutor call and one vision call.
     3. Core engines: camera hub, sensor service, experiment runtime and spec validator,
        asset packs, AI router, quality tiers, debug HUD.
     4. First hero end to end: Pendulum through all 9 phases, offline, with tests and demo
        mode. This proves the whole architecture.
     5. Remaining heroes: Lime Water Lab, then Pulse Lab and Clinometer.
     6. Show & Learn: classifier, cloud parts, anchored labels, X-ray scene, ask and quiz, the
        50 pre-made packs.
     7. Scan, plan and teach: page and PDF reading, planner, RAG, lab record.
     8. UI polish and Tamil: all six screens on the design system, translations, voice.

     9. Performance pass: Baseline Profiles, Macrobenchmarks, Perfetto traces, perf report,
        fixes until budgets pass.
    10. Ship: real-device checklist, demo video, deck updated with measured numbers,
        README “Our work”.


## Risks and fallbacks

    The biggest risks are device-dependent, so each is tested in the spikes (build step 2)
    before features are built on it.

     Risk                           How we find out                Fallback

     Our phones don’t support       ARCore availability check on   Overlay AR mode (gyro-
     ARCore                         day one                        locked, tap to place)

     On-device LLM too slow or      Benchmark in step 2;           Smaller model, then cloud,
     too hot on ordinary phones     thermal status during a 15-    then pre-written text
                                    minute session

     Hand tracking laggy or         Inference ms and jitter in     Lower rate with smoothing,
     inaccurate                     step 2                         then touch-and-tilt mode

     ARCore and hand tracking       Spike: hands fed from the      Turn ARCore off for that
     fighting over the camera       ARCore camera image            scene and use overlay mode

     Weak Tamil from the small      Same prompts in Tamil          Pre-written Tamil content;
     LLM                            during the benchmark           LLM answers in English with
                                                                   Tamil TTS of fixed lines

     Pulse signal noisy (camera,    Real readings vs a             Signal-quality gate and retry
     torch differences)             smartwatch or manual count     prompt; demo mode for the
                                                                   video

     Cloud credits run out or       Cost log and spend cap on      Groq / Gemini failover; on-
     rules change                   the server                     device and pre-written
                                                                   paths

     Base Gallery code changes      We pin our clone; no           Our interfaces isolate
     under us                       upstream merges without a      Gallery code
                                    reason

    Open questions to settle in DECISIONS.md after the spikes: which LLM per tier, ARCore
    on or overlay by default on our phones, and Kotlin (Ktor) or Node for the server.

