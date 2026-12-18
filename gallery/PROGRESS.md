# Progress

## Step 6 implementation in progress - 2026-12-19

Added domain/laboratory deterministic quantities/reactions/transfer and generated CC0 vessel kit; AR integration now supports four independently anchored slots with selected-slot gesture manipulation. Liquid mesh uses clipped plane/quadrature; bounded particle/stream previews and compact sandbox controls are wired. Physical pour/reaction, overlay, resource and performance verification pending. Full completion not yet claimed.


## Step 5 visibility follow-up - 2026-12-19

User reports gestures working fine; diagnostic panels obscure the beaker. Both panels now collapse by default. Hand/gesture toggles and move/rotate remain available in compact form; Details reveals diagnostics, Touch controls reveals all existing object controls. Expanded panels have bounded height and scrolling. Thermal pause retains a compact cooling message. User acceptance is functional feedback, not quantified accuracy, overlay or sustained-performance verification.


## Step 5 build/install - 2026-12-19

:platform:ar:testDebugUnitTest, :ai:vision:testDebugUnitTest, :core:testing:testDebugUnitTest and :app:assembleDebug succeeded: 33 JVM tests, zero failures (26 prior plus 7 gesture/manipulation tests). Final debug APK: 464,030,655 bytes. Installed successfully on SM-A325F Android 13 and cold launched via ADB; am start reported TotalTime 3949 ms (single launch, not a startup benchmark). Live AR screen showed Hand interaction/Move mode controls, zero tracked planes at inspection and unsupported Depth. No matched fatal exception in the inspected latest 250 Logcat lines. Physical gesture session and Step 5 performance remain unmeasured.


## Step 5 - gesture implementation, physical acceptance pending

Added pure timestamp-driven GestureRecognizer in ai/vision, typed gesture samples and a separate typed manipulation mailbox/state machine in platform/ar. App composition maps these contracts without an AR dependency on vision. Pinch uses hand-size normalization, .30 close/.55 open hysteresis, 70 ms debounce and time-based smoothing; angular cues use wrapped smoothing. New/changed hands require an observed open hand before pinch; ambiguous two-hand results cancel.

Renderer checks mesh collision hits at viewport pinch coordinates, highlights hover, requires hover before grab, and interpolates constrained motion independently of inference. Native movement intersects the viewport ray with the object's horizontal support plane (no MediaPipe world-depth conversion). Rotation mode uses relative smoothed palm slope and wrist roll; tilt limited to 60 degrees. Bounding-box clearance prevents base penetration. Existing anchors are retained with local child offsets; touch reposition remains the explicit anchor-replacement path. Camera/anchor loss, disabled input, stale input, touch actions and backend disposal cancel manipulation at its last valid pose. Touch controls and screen-space overlay remain available. Existing camera/model/delegate/thermal pipeline unchanged.

Physical pinch/grab/move/rotate/release/overlay acceptance and Step 5 performance measurements are pending. Do not infer completion from source or synthetic tests. No liquid, chemistry or LLM work added.


## Latest Step 4 verification follow-up — 2026-12-18

Final debug build succeeded, installed on SM-A325F; **26/26 JVM tests passed** (12 original AR, 12 tracking maths, 2 fake). APK 464,027,451 bytes. This entry supersedes earlier final-build/hash verification gaps below.

Fixed a critical malformed model SHA-256 pin (66 characters, rejecting the valid official task); verified the actual private task with device sha256sum and added exact-length/value regression coverage. CPU subsequently initialized successfully. Fixed CameraX crop-coordinate mismatch (map the copied image crop rather than full image). Reject incoming results older than 300 ms; expire visible hand state 300 ms after the last accepted hand result, not its capture time, avoiding premature clearing while preserving loss protection. Added regression tests for freshness, expiry timing and crop mapping. CPU fallback and module boundaries preserved; no gestures/chemistry/LLM changes.

User explicitly confirmed beaker and hand skeleton simultaneously visible, initially reported flicker, then after the timing fix reported “everything is working perfectly” and requested no further testing. This is user-reported functional acceptance, not independently quantified alignment/anchor accuracy. GPU probe returned hand-positive results and actual SceneView surface presentations; results/method caveats are in PERF.md. Added tools/perf/verify_hands.py for future SurfaceFlinger presentation timing plus inference/device logs. Five-minute controlled session was NOT performed: initial severe thermal pause, then user stopped further testing. No sustained-compliance claim.

Severe thermal status 3 and THERMAL_PAUSED were directly observed; closing AR released camera clients. Moderate status 2 limited GPU output near the 5 Hz cap. Thermal safeguard was not bypassed. Camera movement, formal recovery/overlay-alignment checks, 30-cycle stress, native fallback fault injection, CameraHub owner approval and model redistribution-license review remain pending despite functional acceptance. No Step 5 implementation started.

The user reports that the original Gallery build launches on the Samsung Galaxy A32 (SM-A325F). Android Gradle root is `Android/src`. The checked out Gallery baseline is `8f9a716b` and already contains model management, download, inference and Compose navigation. The master and its diagram are preserved from the supplied transcription. The separate performance budget sheet still needs to be supplied.

## Step 1 ? Native AR foundation

- Development branch: `feature/ar-lab` from Gallery baseline `8f9a716b`. The existing untracked Android Studio daemon configuration was preserved.
- Added `Android/src/platform/ar` with a typed capability API, ARCore adapter, test fake and capability mapping tests. The existing app module wires the API via Hilt and exposes **Gallery menu ? AR Lab** on debug builds. Optional manifest declarations keep AR hardware and SceneView's GLES 3 requirement optional at the app level.
- The diagnostics show Android/device details, eligibility, install/update status, readiness, errors and retry. Availability is independent of camera permission, session creation, a renderer or an AI model.
- Kept asset packs, hand tracking and typed tutor actions at the integration boundary in the AR module README. The next implementation still needs the camera owner to agree on frame handover and image ownership. Libraries and packaging differences are tracked in [DECISIONS.md](DECISIONS.md).
- Next AR milestone after user direction: world-anchored object placement. Depth support requires a valid session. Live rendering and overlay fallback are future work.

### Build verification

- `gradlew.bat :app:assembleDebug :platform:ar:testDebugUnitTest :app:testDebugUnitTest` passed. The final manifest was rebuilt and verified offline. The AR tests passed 3/3. The Gallery app has no JVM unit test sources.
- The merged manifest declares ARCore optional and both AR camera hardware and GLES 3 as optional. Gradle resolved the AR SDKs and completed duplicate class checks and native packaging.
- The debug APK is 460,188,752 bytes with Gallery's current multi-ABI build. This exceeds the product's 30 MB base APK target. A release build and packaging audit are pending. The existing AGP 9.1.1 reports that compile SDK 37.1 is outside its tested range.

### Device verification ? 2026-12-18

Installed the final debug APK over Gallery and cold launched on Samsung Galaxy A32 (SM-A325F), Android 13 (API 33). Opened AR Lab from the Gallery drawer. The screen reported ARCore **Supported** and Google Play Services for AR **Installed**. Retry returned the same result. Verified the Gallery drawer could reopen AR Lab after leaving the screen. Support and service states were observed directly. Rendered AR, depth, and physical-device coverage of unsupported, missing-service and outdated-service cases are pending.

## Step 2 - Native live AR session

- Added `ArStage`, immutable session state, and the SceneView render host in `Android/src/platform/ar`. The debug AR Lab retains its diagnostics and now opens the live experience through **Start AR Session**.
- The session config enables horizontal detection and uses SceneView autofocus. Status displays eligible upward-facing planes, tracking guidance and runtime Depth capability. Depth and environmental lighting processing are off.
- Added a CameraX preview behind a screen-space grid and a camera-free fallback when preview access is unavailable. Use **Test overlay** to exercise the fallback on a supported phone. The route releases its active backend on background or exit and recreates it on rescan.
- `gradlew.bat :platform:ar:testDebugUnitTest :app:assembleDebug :app:testDebugUnitTest` succeeded and the final resources rebuilt offline. All nine AR tests passed, including the original three. The app task has no JVM unit test sources.
- The final multi-ABI debug APK measures 464,012,648 bytes. The 30 MB production base APK target is a separate packaging investigation.

### Step 2 device verification - 2026-12-18

ADB installed and launched the final APK on the Samsung Galaxy A32 (SM-A325F, Android 13). Starting the live route prompted for foreground camera access. The native session reached searching and then **Surface detected**, reporting one valid upward-facing plane. The resumed session reported **Depth capability: unsupported**.

The debug overlay switch reached CameraX streaming with one active Gallery camera client. Switching back to ARCore and restarting the session with **Rescan** both returned to searching. Closing returned to the diagnostics and Android reported an empty active-camera-client list. Reopening the live route started ARCore again.

A second scan after reopening again detected one plane. Backgrounding from live AR showed an empty camera-client list. Foregrounding Gallery reopened the camera. The last camera-service check had no active clients. Relevant Logcat samples showed SceneView camera stream and engine destruction with no observed app crash or camera contention error. The physical tracking-loss/recovery, permission denial, and unsupported-device/service installation paths remain pending. Tracking loss, fallback and permission selection are covered by unit tests.

## Step 3 - Reusable object placement

Added typed asset descriptors, object state and operations in api/SceneObjects.kt. The object controller accepts descriptors and bounds the scene to one object. ObjectRenderer loads a local GLB asynchronously once per renderer lifetime and owns its model and AnchorNode connections. The live UI exposes placement, selection tint, yaw, reposition, removal and reset. A transparent native SceneView reuses the same GLB in overlay mode.

The original CC0 temporary beaker is 15,288 bytes, 480 triangles, 7 cm diameter and 9 cm tall. See assets/models/LICENSE.md and tools/assets/create_beaker.py. It omits measurement markings and a pouring spout.

The final Gradle build and unit tests succeeded. All 12 AR tests passed, including the previous nine. The final debug APK measures 464,021,524 bytes and was installed and launched on the A32. Native AR entered the live placement workflow and the GLB reached its loaded state. Physical object placement and anchor stability verification is in progress. CameraHub integration and the production 30 MB packaging target remain pending.

The A32 live view reported a selected native object on a detected plane. World-anchor stability, physical scale and base alignment still need visual confirmation. Overlay rendering was inspected in a device screenshot and the translucent open-top model was visible. Overlay placement, rotation, removal, reset and switching back to ARCore were exercised. Device selection testing found that the first collision result did not identify the model reliably. The hit filter now checks all hits and accepts the model's renderable children as well as the model root.

### Step 3 final verification

The user visually confirmed on the A32 that the beaker appears and stays anchored while moving the phone. The final selection fix was built, installed and tested. Tapping the overlay mesh deselected it and a second tap selected it again. Rotation, reposition, removal, reset, AR/overlay switching and repeated entry/exit were exercised on the device. Android reported no active camera clients after closing each tested backend. The inspected Logcat samples showed no application fatal exception. Model appearance was also inspected through a local screenshot of the overlay view.

Final build and test results remained successful with 12/12 AR unit tests. The installed APK is 464,021,524 bytes. Ruler-based scale, close inspection of base alignment, native anchor reposition under tracking loss, and a prolonged lifecycle stress run remain physical verification items. The AR Lab diagnostics screen was left open with the camera released.

## Step 4 — Hand tracking foundation, NOT complete

Added isolated vision API/implementation, provisional copied-frame seam and FakeHandTracker. Live-stream MediaPipe supports one/two hands, CPU/GPU initialization fallback, immutable state, handedness scores, raw/smoothed viewport coordinates, One-Euro filtering, timestamps, skipped-frame/latency diagnostics. ARCore images and CameraX analysis reuse existing camera owners. Touch controls remain; no gestures, science simulation or LLM functionality added.

22 JVM tests passed (12 existing AR, 8 tracking maths, 2 fake). Debug build succeeded and installed on SM-A325F Android 13. For this environment use Android Studio jbr and Gradle `--no-daemon -Dorg.gradle.java.installations.paths=<jbr> -Dorg.gradle.java.installations.auto-detect=false`; auto-discovered IDE JRE lacks jlink. No SDK upgrades.

ADB provisioned official 7,819,105-byte task into app-private storage, not APK. CPU/GPU returned one-hand results in native AR. Screenshot shows skeleton over real hand, horizontal plane count 1, Depth unsupported. Explicit CameraX overlay inference confirmed after fixing main-thread PreviewView transform access; those overlay samples had no hand visible. Close/background left no active camera clients and inspected current logs had no app fatal exception. Metrics are short samples in PERF.md, not sustained compliance.

Open: final source-switch/hash changes need installed-device recheck; beaker+hand simultaneity, dynamic alignment, rotations, overlay hand alignment, two hands, repeated-toggle/30-cycle stress, thermal adaptation, native failures, accurate renderer FPS and optimization. Model redistribution license, production provisioning and CameraHub owner approval remain pending. CPU default falls below desired update rate. Step 4 is not done.

Final source build/test rerun succeeded, 22/22 tests, APK 464,027,451 bytes; final APK installed successfully. Last automated navigation did not produce hand-tracker logs, so final hash/source-switch behavior remains unverified on device (do not infer success from installation). Device was backgrounded and camera-client list was empty. No inspected final app fatal exception. Earlier measured sessions above used the preceding optimized builds.
Compact-panel follow-up (2026-12-19): :app:assembleDebug passed; APK 464034987 bytes installed successfully on A32 and cold launched. No new inference/performance measurement or test rerun for this UI-only change. Final on-screen compact-panel inspection deferred because the phone switched to a different app during navigation; no visual verification claim.

Step 5 grip confirmation: valid grab/hold now maintains a gold object tint distinct from hover/selection. A short expanding ring marks the pinch midpoint; a one-time haptic confirms entry, and compact mode-aware text says In your control - move/rotate now. Release and cancellation clear the held feedback; release gets brief confirmation. Uses actual renderer interaction state and object ID, not pinch recognition alone. No geometry, scale, anchoring, camera or inference changes. Physical feedback verification pending.

Grip-feedback follow-up 2026-12-19: app debug build and all 16 AR JVM tests passed; APK 464036991 bytes installed successfully on SM-A325F through ADB. New visual/haptic cues not physically verified; no new performance measurements.

Step 6 final source build passed, 38 JVM tests passed, APK 464044774 bytes. First Step 6 install succeeded; final resource-label build also passed. Device system shade/lock screen blocked app interaction; unlock prompt sent. Native/overlay liquid visuals, pouring/hand integration and performance remain pending physical acceptance.

Step 6 device follow-up: first native run exposed Filament SIGABRT from empty initial liquid bounds, with a glTF material vertex-attribute warning. Fixed by initializing from nonempty half-fill geometry, supplying normals and using dedicated plain-color materials, with culling/shadows disabled for the dynamic mesh. Rebuilt and reinstalled; corrected native route opened successfully, surface detection observed and all four asset slots/sandbox controls visible via accessibility. New atom-balance test passed: total 39 JVM tests. Actual vessel/liquid placement, pouring, overlay and final lifecycle acceptance remain in progress; no success claim for those yet.

Multi-vessel interaction follow-up: user reported difficult selection. Removed the requirement to preselect an already placed vessel in the menu: open-hand hover now routes to the nearest selectable mesh across slots. Exact centre ray wins; a 12 dp halo assists narrow tubes only when it identifies one unique vessel. Ambiguous halos do not select. Routing runs once per fresh OPEN/START command, never once per render frame. START must match the hovered target; HOLD does not switch targets. Adding/repositioning a vessel retains the explicit placement slot. Touch can select other placed vessels directly. Existing release/loss cancellation and gold/ring/haptic feedback remain. GPU is now the development default based on prior A32 measurements, with existing CPU fallback; no new speed result or full-hand-model change claimed.

Direct-target follow-up also adds a small white thumb/index midpoint cursor before grab, retaining the gold confirmation ring during hold. AR/vision regression tests passed 31/31. Multi-vessel physical accuracy, child usability and new latency measurements remain unverified.

Direct-target/aiming-cursor build passed and installed successfully on A32; APK 464044774 bytes. 31 AR/vision regression tests passed. No fresh interaction-latency or targeting-accuracy measurement; physical multi-vessel check requested.

Liquid/CO2 visibility follow-up: reproduced a placed overlay beaker reporting 10.0 mL while liquid was barely distinguishable through strongly tinted glass. CO2 test presses later showed nonzero turbidity; fill amounts changed during live manual interaction, so this is not a controlled timing/accuracy sample. Fixed liquid top/bottom face winding and made the dedicated material double-sided; increased water/milky contrast and reduced vessel-wall alpha. Controls now show target/readings first, disable fill until a container is placed and gas until liquid exists, explain gas-tube accessory limits, and freeze automatic hover selection while controls are expanded. Physical post-fix visibility and native verification pending.

Liquid visibility fix: final build/install succeeded, 22 laboratory/AR tests passed, APK 464047698 bytes. Overlay 10 mL fill reading and visible blue liquid layer confirmed through device screenshot. Subsequent reaction probe was not controlled: selected slot and quantities changed during capture, so no milky/clear or bubble success claim from that probe. Requested untouched-phone interval before further testing. No new performance metrics.

Controlled post-fix A32 overlay verification completed with phone untouched: placed one beaker, added exactly 10.0 mL; volume/spill stayed 10.0/0.0 through four 0.05 mmol CO2 test doses. Turbidity readings were 0.00 -> 0.50 -> 1.00 -> 0.50 -> 0.00. Screenshot inspection confirmed distinguishable blue liquid, white milky layer and small gas-bubble dots. Native AR appearance, larger fill/tilt, multi-vessel chemistry and sustained performance are not verified by this overlay probe. 22 laboratory/AR tests passed and final build installed. Left the filled beaker in overlay with controls collapsed for user inspection.
