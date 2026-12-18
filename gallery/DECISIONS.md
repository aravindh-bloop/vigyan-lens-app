# Decisions

## 008. Step 5 hand interaction without Depth

Recognition consumes existing viewport landmarks and has no MediaPipe class dependency. The app maps vision gesture samples to the AR command API. Handedness plus spatial/temporal continuity is a conservative identity proxy; MediaPipe provides no persistent hand ID. More than one detected hand cancels rather than guessing. Reacquisition requires an open hand; no automatic grab restoration.

Native interaction uses camera projection/view matrices to intersect a ray with a horizontal support plane fixed at grab time. Reject near-parallel rays, intersections beyond 2 m and per-update jumps above .35 m. Relative MediaPipe z only contributes to bounded palm tilt, never world translation. Move/rotate are explicit modes. Keep the existing anchor and convert world targets to its local child coordinates, avoiding anchor churn; touch reposition retains replacement-anchor ownership. Rotation clearance uses a conservative descriptor bounding box. Optional depth-assisted projection can replace the point-resolution method later; unsupported Depth stays disabled. No lift/pour/science added.

The typed mailbox is a development interaction boundary, not an experiment-authorized AI gateway. Future tutor integration must still validate experiment phase, approved object IDs and action bounds through the experiment runtime. Current single-object scene is preserved.


## 007. Step 4 verification follow-up and safety fixes

Corrected malformed hand task hash to the measured 64-character SHA-256 (displayed in eight groups to avoid transcription ambiguity): `fbc2a300 80c3c557 093b5ddf c3346981 32eb3410 44ccee32 2ccf8bcf 3607cde1` (concatenate without spaces). Regression test checks exact value/length. Incoming results older than 300 ms are rejected; last accepted hand-result arrival drives the 300 ms display-loss deadline so processing latency does not prematurely expire a valid result. Explicit empty detections still clear hands immediately. CameraX mapping uses actual copied image crop corners. No detection confidence relaxation, stale-hand hold extension or thermal override.

Renderer verification uses SurfaceFlinger actualPresentTime for the SceneView SurfaceView BLAST layer, not UI vsync/ARCore callbacks. tools/perf/verify_hands.py deduplicates the finite timestamp ring and excludes pre-run entries; unavailable presentation output must remain unmeasured. Short probe preceded that baseline exclusion fix and is labelled accordingly in PERF.md. User requested stopping further physical tests after reporting correct operation; five-minute benchmark remains pending. No new library or model download.

CameraHub handoff still requires its owner's approval: provisional single-consumer reservation seam must become requested-rate/resolution frame Flow with fan-out and explicit lease/generation ownership. Existing camera owners remain ARCore or the single CameraX binding. Official model redistribution license is NOT inferred from sample-code Apache-2.0; review license/model card before bundling/distribution, then integrate verified asset-pack provisioning. No AI-owner code changed.

The master document is the architecture baseline. Record new dependencies with purpose and measured size when available. Record deviations as numbered entries with approval status.

## 001. Native AR dependency baseline

Use SceneView AR 2.3.4, ARCore 1.52.0 and the Filament 1.68.2 libraries supplied by SceneView. Pin the direct ARCore dependency to the same version as SceneView. The Android library is `:platform:ar`. It targets JVM 21 as SceneView 2.3.4 requires. The Gallery app stays on JVM 11, Kotlin 2.2.21, AGP 9.1.1, Gradle 9.3.1, and Compose BOM 2026.12.00. The diagnostic UI uses the module API and avoids SceneView inline calls from the app.

| Artifact | Purpose | Downloaded AAR bytes |
| --- | --- | ---: |
| arsceneview 2.3.4 | Session and Compose AR rendering for subsequent steps | 229674 |
| sceneview 2.3.4 | Compose 3D scene and asset support | 1724887 |
| ARCore 1.52.0 | Runtime capability probe and future tracking | 356658 |
| filament-android 1.68.2 | Native renderer | 4487600 |
| filament-utils-android 1.68.2 | SceneView renderer utilities | 1021009 |
| gltfio-android 1.68.2 | GLB/glTF loading | 6961846 |

AAR sizes are measured from the Gradle cache. APK impact depends on build variant and ABI. The AR module declares Kotlin coroutines core 1.10.2 for cancellation, IO dispatch and bounded retries. It uses JUnit 4.13.2 from the existing catalogue. MediaPipe stays managed by Gallery. See the [SceneView version matrix](https://sceneview.github.io/docs/upgrading-from-2-3/) and [ARCore optional setup](https://developers.google.com/ar/develop/java/enable-arcore).

## 002. Camera ownership and offline boundary

The debug route uses availability checks only. The future AR session supplies camera frames to CameraHub while active. CameraX is the non-AR source. Before opening a camera, agree with the CameraHub owner on exclusive handover, frame metadata, latest-frame backpressure and image closing. Shared interface coordination is pending. The AR platform README records the seams for asset packs, MediaPipe and experiment actions. The experiment runtime will validate approved typed actions and remain the authority for deterministic science.

## 003. Packaging and scope pending team approval

The Gallery app currently has minSdk 31 and no app-level arm64-only filter. The master specifies minSdk 26, arm64-only and a base APK ceiling of 30 MB. Step 1 retains Gallery packaging and keeps the AR module's Android floor at 26. Product packaging and a dependency audit are pending. The master lists Pendulum as the first integrated hero. The user's AR scope calls for Lime Water Lab as the first complete AR proof of concept. Coordinate shared runtime integration with the other developer. Local model selection, benchmarking and routing remain with their owner.

SceneView declares GLES 3 as required in its library manifest. The app makes that feature optional so a renderer requirement does not filter Gallery installs. Check graphics capability before creating a renderer. The cached coroutines JVM 1.10.2 JAR is 1,479,317 bytes.

## 004. Live stage and preview ownership

Step 2 keeps ARCore 1.52.0, SceneView 2.3.4 and Filament 1.68.2. The Compose entry point hosts the SceneView Android view so the view owns its renderer and session. The route checks permission and calls the ARCore installation API before creating that view. Detection uses horizontal tracking and samples valid upward-facing, tracked, independent planes at most five times per second in steady tracking. SceneView provides the horizontal guides and sets autofocus on resume. Depth capability comes from the actual resumed session. Depth processing and lighting estimation are disabled for the plane-only scene.

Gallery already resolved Core 1.19.0, Activity Compose 1.12.1 and Lifecycle Compose 2.11.0-alpha03 in the Step 1 APK. The catalogue now exposes those versions to the isolated AR module. CameraX 1.4.2 is reused for an overlay preview, and the module binds only its own Preview use case. The AR frame callback is the CameraHub integration point. No CPU images are acquired in Step 2.

SceneView rendering stays active while the live AR route is resumed because continuous tracking requires camera frames. The render host destroys the active backend when the route pauses or the user rescans, switches mode, or leaves. CameraHub is absent from this checkout. The current preview adapter is scoped to this route and will give way to the shared camera boundary.

The A32 debug smoke test validated native plane detection, overlay streaming, rescan, reverse handoff and camera release. The unchanged 30 MB production base APK target is still open. The Step 2 multi-ABI debug APK measured 464,012,648 bytes.

## 005. Step 3 scene objects and temporary asset

Use the existing AR module for the minimal asset descriptor and typed object API. Object loading and rendering stay internal. The scene is bounded to one object for this milestone and accepts reusable asset descriptors. No new dependency was introduced. Generate original temporary CC0 geometry with tools/assets/create_beaker.py and bundle the 15,288-byte GLB. The beaker is 0.07 m wide and 0.09 m tall at unit scale with a bottom-centred origin. Its 480 triangles use one unlit translucent material. It is a placement placeholder.

Use a SceneView AnchorNode for the world-space parent, attach the ModelNode to it, and keep transform edits local to that anchor. Reposition creates a new anchor and destroys the prior anchor node. Plane finding turns off after placement and resumes for reposition or reset. Overlay uses a transparent SceneView with the same asset above the preview. It uses screen coordinates with a virtual camera. The shared CameraHub boundary is unchanged.

Device selection requires checking the full collision result list and matching ModelNode renderable children as well as the root. The A32 confirmed deselection and reselection after this fix. All Step 3 changes keep the existing native SDK versions.

## 006. Step 4 hand tracking — provisional integration, verification incomplete

Reuse Gallery MediaPipe tasks-vision 1.2.0/native libraries, without SDK upgrades. Add ai/vision, core/common copied-frame contract and core/testing fake. App wiring joins AR and vision without platform depending on AI. The common single-consumer seam is provisional, NOT CameraHub. CameraHub owner agreement, fan-out and requested resolution/rate Flow integration remain outstanding; user authorized this minimum boundary for Step 4.

ARCore remains sole camera owner. Reserve before acquireCameraImage, copy stride-aware NV21 into reusable storage, close Image, then rotate/convert RGB on one worker. CameraX binds analysis with existing preview, KEEP_ONLY_LATEST. One in-flight inference drops busy frames. ARCore transforms IMAGE_NORMALIZED to VIEW_NORMALIZED on source frame; CameraX maps ImageProxy to PreviewView transform snapshotted on main thread. Relative z is never absolute world depth.

Default CPU/one hand/10 Hz cap prioritizes reliable initialization. Explicit GPU uses CPU fallback at initialization. A32 short samples favored GPU but do not establish sustained rendering stability. Native setup/submission/destruction share a worker. Moderate thermal status caps tracking at 5 Hz; severe releases inference and requires re-enable (thermal branches unverified). Model is separately provisioned, SHA-256 pinned; missing/read/hash failures retain touch fallback. Source/size/hash and pending model redistribution-license review are in ai/vision/README.md. No LLM work occurred.

Open deviations: development wrapper owns Compose lifecycle state rather than consolidated ViewModel/Hilt; bounded source-copy work remains on AR callback; no measured Filament FPS (UI callback cadence labelled separately); physical stress, production asset management and robust hand identity remain pending. Do not declare Step 4 complete from synthetic tests.
## 009. Compact development controls

Following user-reported scene occlusion, hand diagnostics and scene controls collapse by default. Keep hand/gesture toggles, move/rotate and placement reachable; reveal full diagnostics and touch fallback controls on demand. Expanded panels scroll within bounded height. Preserve thermal pause and its compact cooling notice. This is a development UI adjustment within Step 5.

## 010. Step 6 laboratory simulation and rendering

New domain/laboratory module owns typed deterministic chemistry/volume commands and immutable state, independent of rendering/vision/AI. New LabScene composes one existing ObjectController/ObjectRenderer per fixed kit slot, preserving independent anchors. Selection explicitly scopes gesture interaction to a slot; it does not search all vessels automatically. Native AR/overlay continue to share the existing camera and vision pipeline. Unchanged hand thermal safeguards remain active. Prior statements that thermal pause auto-resumes were inaccurate: existing tracker may require disabling and re-enabling after cooling; no automatic recovery was implemented here.

Educational approximations and physical verification limits are documented in module READMEs. Original generated GLBs use CC0-1.0; no imported third-party assets or dependencies. Beaker markings are schematic. Liquid surface uses deterministic mesh quadrature; simulation quantities remain authoritative even when visual envelopes approximate vessels. Pour/receiver geometry is isolated in renderer while domain transfer accounts for volume and solutes. 85-degree tilt and bounded elevation are required for pouring above another vessel; prior Step 5 60-degree limit is superseded for this sandbox.

Multi-vessel interaction follow-up: user reported difficult selection. Removed the requirement to preselect an already placed vessel in the menu: open-hand hover now routes to the nearest selectable mesh across slots. Exact centre ray wins; a 12 dp halo assists narrow tubes only when it identifies one unique vessel. Ambiguous halos do not select. Routing runs once per fresh OPEN/START command, never once per render frame. START must match the hovered target; HOLD does not switch targets. Adding/repositioning a vessel retains the explicit placement slot. Touch can select other placed vessels directly. Existing release/loss cancellation and gold/ring/haptic feedback remain. GPU is now the development default based on prior A32 measurements, with existing CPU fallback; no new speed result or full-hand-model change claimed.

Liquid/CO2 visibility follow-up: reproduced a placed overlay beaker reporting 10.0 mL while liquid was barely distinguishable through strongly tinted glass. CO2 test presses later showed nonzero turbidity; fill amounts changed during live manual interaction, so this is not a controlled timing/accuracy sample. Fixed liquid top/bottom face winding and made the dedicated material double-sided; increased water/milky contrast and reduced vessel-wall alpha. Controls now show target/readings first, disable fill until a container is placed and gas until liquid exists, explain gas-tube accessory limits, and freeze automatic hover selection while controls are expanded. Physical post-fix visibility and native verification pending.
