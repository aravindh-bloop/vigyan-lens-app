# Real device checklist

## Step 5 - acceptance protocol (pending)

Build/install and 33/33 JVM tests passed on 2026-12-19; live controls verified via ADB. Physical gestures not yet verified.

On SM-A325F place a beaker on a textured horizontal surface. Enable hand tracking with the previously measured GPU option if needed, then Hand interaction. Use one hand only. Open thumb/index over the mesh: verify hover tint and HOVERING. Pinch and hold: verify GRABBED then MANIPULATING. Move slowly in Move mode; object should retain its initial finger offset on the support plane, scale unchanged. Open fingers to release, move camera around and verify world stability.

Switch to Rotate mode, open hand and regrab; turn wrist and tilt palm. Verify smooth bounded rotation, no bottom penetration and no transform jump at grab. Release. Hide hand, cover camera, disable tracking, background/return, change modes and touch Reposition/Remove/Reset while grabbed: verify cancellation and no unexpected motion on reacquisition; open hand before regrab. Introduce a second hand to verify safe cancellation.

Repeat mesh hover/grab/move/rotate/release in Test overlay. Confirm screen-space behaviour only. Exercise touch selection/yaw/reposition/remove/reset with hands both enabled and disabled. Close and verify zero camera clients/no ongoing hand inference. Capture actual gesture latency, renderer presentation intervals and thermal state only with a physical gesture session; do not reuse Step 4 measurements as Step 5 results.

- [ ] Native physical pinch selection/move/rotate/release and anchor stability.
- [ ] Tracking-loss and lifecycle recovery, two-hand/identity cancellation.
- [ ] Overlay physical hand interaction and touch fallback.
- [ ] Step 5 sustained performance measurements.


## Latest Step 4 follow-up — 2026-12-18

- [x] Final debug build/install and 26/26 tests passed, preserving all 12 AR tests.
- [x] Correct malformed model pin; CPU initialized after accepting valid task. Device sha256sum matched corrected 64-character pin.
- [x] User confirmed simultaneous beaker and hand skeleton; after initial flicker and timing fix, user reported everything working correctly and requested no further testing.
- [x] GPU short probe: actual task results and SceneView surface presentation timestamps captured; all 60 logged results hand-positive. See PERF.md for window/method limitations.
- [x] Severe thermal pause observed, safety preserved; closing AR released all camera clients. Moderate thermal workload limit observed.
- [ ] Formal moving-phone anchor stability and landmark alignment/recovery protocol; user acceptance is not a quantified accuracy check.
- [ ] Final crop-mapping fix visually checked with a hand in CameraX overlay, all orientations and viewport corners.
- [ ] Five-minute controlled sustained renderer/tracking/conversion/thermal/memory capture. **Not run; stopped at user request.**
- [ ] Thirty-cycle resource stress, native GPU fallback fault injection and source-generation race testing.

Older unchecked entries below remain historical/pending unless explicitly superseded here. CameraHub owner approval and model redistribution-license review remain release/integration gates. Do not interpret functional acceptance as sustained-performance certification.

Record device, OS, build, date, permission state and the observed result. Keep timings and measurements in [PERF.md](PERF.md).

## Step 1
- [x] Run the debug APK on Samsung Galaxy A32 (SM-A325F) and open **Gallery menu ? AR Lab**. Verified via ADB. To repeat in Android Studio, select the app debug variant and the connected device, then choose Run.
- [x] Compare the model and Android version to Settings. Confirm capability, service and mode status agree with the runtime result. Tap **Retry capability check** and confirm the status refreshes.
- [ ] Confirm the screen neither opens the camera nor prompts for camera access or AR installation. Return to Gallery and check normal home navigation.
- [ ] Repeat on an unsupported device or test target. Confirm the overlay message says it is planned and that Gallery continues to work.
- [ ] On a supported test device, cover service missing, outdated and installed where available. Record transient results and confirm retry remains usable.

## Step 2
- [x] Install the current debug build on the A32. Open Gallery menu, AR Lab, then **Start AR Session**. Verify camera permission is requested at entry or skipped if already granted.
- [x] With permission granted, point the back camera down at a well-lit textured table or floor and slowly sweep across it. Verify the live camera, guide mesh, **Surface detected**, and a count of at least one. Record the reported Depth capability. Processing must be off.
- [ ] Cover the lens to limit tracking, then uncover and re-scan. Confirm the guidance and that the valid plane count clears on tracking loss and recovers.
- [x] Tap **Rescan**. Verify the state goes back through initialization and reaches scanning again. Tap **Close**, then reopen. Repeat after backgrounding and foregrounding the app.
- [x] Use **Test overlay**. Verify a camera preview behind a fixed grid. Tap **Use ARCore** and ensure the camera starts again. Use Logcat to inspect `VigyanArStage`, `Sceneview` and `AndroidRuntime`.
- [ ] Deny camera permission on a test run. Verify the grid appears with a permission settings action and without a live preview.
- [ ] On a device that lacks ARCore or its service, confirm Overlay Mode and the appropriate compatibility or installation message.

## Later milestones
- [ ] Move around an anchored object, leave and reopen the screen, and check resource cleanup. Check overlay and touch fallback paths.
- [ ] Check hand latency, tracking loss, left/right interaction and camera handover. Measure quality on each tier.
- [ ] Lime Water Lab: compare virtual clear, milky and clear-again phases and verify volume conservation within the approved tolerance.
- [ ] Pendulum: time 20 swings with a stopwatch and compare mean period. Pulse: compare rest and post-exercise readings to a manual count or reference device. Clinometer: compare computed height to a known-height target.
- [ ] Record approved numerical tolerances before using the later checks as release gates.

## Step 3
- [ ] Open Gallery menu, AR Lab, Start AR Session. Scan a textured table slowly, then tap the visible guide in the camera area above the status panel.
- [ ] Inspect the translucent open-top beaker. Compare its apparent 7 cm diameter and 9 cm height with a ruler on the same surface. View the base from the side to inspect surface alignment.
- [ ] Move around the table and return. Confirm the base stays in the same physical place. Cover the lens briefly, uncover, and check that tracking and the object recover.
- [ ] Tap the model to toggle selection. Confirm its cyan tint and selection text change. Select it and tap Rotate. Tap Reposition, then another tracked location. Confirm only one beaker remains.
- [ ] Tap Remove and place again. Tap Reset scene and confirm the object disappears and scanning resumes.
- [ ] Test overlay. Tap above the panel to place the same model. Check selection, rotation and removal. Confirm the object stays in screen space when the phone moves.
- [ ] Alternate modes and close/reopen five times. Background and resume. Confirm each new scene starts empty, camera access recovers and Logcat has no anchor or renderer lifecycle errors.

Step 3 observed results: user confirmed native visible beaker and world-anchor stability. ADB verified overlay placement, selection toggle, rotation, reposition, removal, reset and mode switching. Repeated entry/exit left no camera clients. Ruler comparison, base alignment, extended native tracking recovery and five-cycle stress coverage remain pending.

## Step 4 — incomplete physical gates

SM-A325F Android 13/API 33, 2026-12-18, camera granted; official task provisioned privately, not in APK.
- [x] Build/install and preserve Gallery/AR Lab entry.
- [x] CPU native one-hand results, 21-point skeleton over real hand in screenshot, horizontal plane count 1, unsupported Depth.
- [x] GPU initialization/results verified (no NPU claim).
- [x] Explicit Overlay Mode delivers inference with one camera client after transform-thread fix; visible-hand alignment remains pending.
- [x] Close/background leaves zero camera clients; no inspected app fatal exception.
- [ ] Place beaker and maintain anchor while hand skeleton is simultaneously visible; move phone around and return.
- [ ] Dynamic finger/phone alignment, viewport corners, landscape/reverse portrait, left/right/two hands and identity changes.
- [ ] Visible-hand skeleton alignment in CameraX overlay.
- [ ] Recheck final source-generation invalidation and model hash changes on final installed APK.
- [ ] Thirty enable/disable/backend/close/background cycles; no ongoing inference after disable/exit; memory near baseline.
- [ ] Missing/corrupt model and native GPU failure/fallback paths; touch remains usable.
- [ ] Sustained actual renderer FPS/frame time (not UI callback cadence), output rate, latency, conversion, PSS/thermal; exercise thermal reduction/pause.

Short sampled measurements in PERF.md do not establish sustained 10 Hz tracking. CameraHub owner approval, production task provisioning and redistribution-license review remain open.
Step 5 user feedback: gestures reported working fine; information panels obscured the beaker. Compact-panel follow-up needs final on-device visibility inspection; this does not establish sustained performance or all overlay/recovery gates.

Grip feedback check: hover then pinch over mesh. Gold tint/ring/vibration and In your control appear only after actual grab, remain during hold, clear on release/loss/disable. Rotate mode uses rotate now wording. Verify no added scene occlusion and no persistent gold highlight after touch cancellation; physical check pending.

## Step 6 physical acceptance

- [ ] Open Touch controls. Select/place beaker and test tube on table, flask nearby and gas tube accessory. Inspect spout, ticks, dimensions and independent anchors.
- [ ] Select beaker, fill several times; inspect fill and simulated volume. Select test tube and fill twice; verify overflow appears as spill. Select each vessel before touch or hand manipulation.
- [ ] Add CO2 in doses; inspect rising bubbles, gradual turbidity, milky then clear after excess. All quantities are simulated; no real-gas measurement.
- [ ] Fill source, raise it above receiver, tilt using hand or Tilt/upright. Move source outlet over an upright receiver. Verify visible stream, source decreases, receiver increases, overflow/spill ledger conserved. Move away to spill; return upright/empty to stop.
- [ ] Rotate and inspect level liquid surface and approximate container containment. Verify mesh does not disappear or flicker during tilt. Gas tube is an accessory, not a physical gas delivery calculation.
- [ ] Repeat in overlay; screen-space only. Touch fallback, remove/reset, tracking loss, pause/exit and backend switch must stop physics and release resources.
- [ ] Capture actual presentation FPS, memory and thermal behaviour; no performance claim from tests.

Step 6 device follow-up: first native run exposed Filament SIGABRT from empty initial liquid bounds, with a glTF material vertex-attribute warning. Fixed by initializing from nonempty half-fill geometry, supplying normals and using dedicated plain-color materials, with culling/shadows disabled for the dynamic mesh. Rebuilt and reinstalled; corrected native route opened successfully, surface detection observed and all four asset slots/sandbox controls visible via accessibility. New atom-balance test passed: total 39 JVM tests. Actual vessel/liquid placement, pouring, overlay and final lifecycle acceptance remain in progress; no success claim for those yet.

Direct selection check: place separated beaker/test tube/flask, collapse controls, enable hands/gestures. Hover each without menu selection and pinch to grab. Verify held target stays locked while crossing another vessel; release then grab a different vessel. Test narrow-tube halo, overlapping vessels and tracking loss in native/overlay. GPU default must retain CPU fallback and thermal limits. Physical accuracy/latency pending.

Direct-target follow-up also adds a small white thumb/index midpoint cursor before grab, retaining the gold confirmation ring during hold. AR/vision regression tests passed 31/31. Multi-vessel physical accuracy, child usability and new latency measurements remain unverified.

Liquid visibility follow-up: verify invalid fill/gas disabled with guidance; place beaker, fill, inspect visible low fill. Confirm selected name cannot change from hover while controls open. Dose CO2 and observe bubbles/white turbidity with readings; excess clears. Repeat native and overlay.

Controlled post-fix A32 overlay verification completed with phone untouched: placed one beaker, added exactly 10.0 mL; volume/spill stayed 10.0/0.0 through four 0.05 mmol CO2 test doses. Turbidity readings were 0.00 -> 0.50 -> 1.00 -> 0.50 -> 0.00. Screenshot inspection confirmed distinguishable blue liquid, white milky layer and small gas-bubble dots. Native AR appearance, larger fill/tilt, multi-vessel chemistry and sustained performance are not verified by this overlay probe. 22 laboratory/AR tests passed and final build installed. Left the filled beaker in overlay with controls collapsed for user inspection.
