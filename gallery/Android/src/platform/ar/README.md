# AR platform

The capability API reports support, Google Play Services for AR readiness and check errors. It is independent of rendering and camera access. The caller owns cancellation. Availability may involve a background device eligibility query. The live stage checks camera permission and AR service readiness before mounting SceneView, then queries Depth support on the resumed session. Depth processing stays off.

The public stage exposes immutable status and rescan. Compose hosts the pinned SceneView Android view and a serial camera handoff. The route pauses and releases the renderer or overlay preview on background or exit. Overlay draws a screen-space grid over the CameraX preview or a plain background when the camera cannot open. Horizontal plane counts exclude stopped, paused, subsumed, and downward-facing planes. Placement, anchoring, manipulation, and experiment-specific rendering come later.

CameraHub is pending. The preview adapter binds only its own CameraX preview use case. The future CameraHub boundary is the AR session frame callback in ArRenderHost. When consumers exist, agree on timestamps, rotation, crop, transient acquisition errors, latest-only delivery, and exactly who closes each acquired image. Keep Frame and its acquired Image inside the backend ownership boundary. Replace the temporary CameraX preview binding with the shared provider when that interface exists.

## Planned adjacent modules

- `platform/assets` will resolve versioned packs through verified local files, resumable downloads and a built-in fallback. Rendering consumes resolved assets and works offline once needed assets are available.
- `ai/vision` will consume CameraHub frames through a lifecycle-aware hand tracking API. Establish screen coordinates and loss handling before depth-assisted interaction. Reuse the Gallery MediaPipe dependency.
- The experiment runtime will own a typed action/event API for approved object IDs, actions and state snapshots. Validate action, object, phase and pose/value bounds before dispatch. Test with deterministic commands or fakes. The tutor has no direct renderer, camera or simulation mutation access.

See the master and performance rules for camera and rendering budgets. Asset and vision modules will be created with their first implementation.

## Object placement

Step 4 adds a provisional core/common CameraFrameConsumer (not CameraHub): reserve before ARCore CPU image acquisition, stride-aware downsample/copy, immediate image close, worker-side inference. Overlay binds CameraX ImageAnalysis beside existing preview. ARCore source mapping uses transformCoordinates2d; CameraX uses ImageProxy/PreviewView transforms. Source invalidation prevents stale mode mappings. Shared CameraHub owner approval is still pending. AR platform does not depend on vision; app composition joins them. Earlier preview-only/no-CPU-image descriptions above describe Steps 1–3, not the Step 4 path.

SceneObjects exposes a single-object scene snapshot and validated typed placement, selection, reposition, yaw, removal and reset commands. AssetDescriptor carries a local GLB location, category, physical size, orientation, version and attribution. The controller accepts a descriptor for later asset-pack resolution. The current UI selects the temporary beaker.

ObjectRenderer loads the GLB once asynchronously per renderer lifetime and keeps it for reposition, removal and replacement. A tracked upward-facing plane hit inside its polygon creates an AnchorNode with the model beneath it. The base origin is at y=0 metres. Model orientation is relative to its parent anchor. Reposition creates the replacement anchor before detaching the previous anchor. AnchorNode.destroy detaches its anchor. Node cleanup precedes SceneView session destruction. Leaving or backgrounding intentionally clears the development scene.

Overlay uses the same ModelNode and GLB inside a transparent SceneView above the exclusive CameraX preview. Its model coordinates derive from the tapped viewport fraction and a fixed virtual camera. It has no ARCore anchor and its apparent size does not measure distance. The selected object is tinted brighter cyan and the UI reports its selection state.

The temporary CC0 beaker is 15,288 bytes, 480 triangles, diameter 7 cm and height 9 cm. It has an open top and a flat base with frosted-glass approximation. It omits markings and a spout. Source and license are in tools/assets/create_beaker.py and assets/models/LICENSE.md. Runtime GLB decoding uses SceneView's loader. Future packs can supply verified local paths through the descriptor.

## Step 5 gesture boundary

GestureRecognizer exposes timestamped, normalized pinch and angular samples; the app maps these to HandInteraction commands. InteractionMachine owns transitions separately from renderer hit testing and plane-constrained transforms. One hand only; ambiguity/loss cancels and requires open-hand rearming. No new inference or camera pipeline. Physical acceptance remains in REAL_DEVICE_CHECKLIST.md.

## Step 6 laboratory sandbox

Touch controls expands the engineering sandbox. Select Beaker, Test tube, Flask or Gas tube, then tap a surface to place that slot. All four may coexist; each keeps its own anchor and renderer. The selected slot is the interaction target, so open-hand/pinch cannot grab an unrelated vessel. Select another slot explicitly to manipulate it. Place/remove/reset remain available. Raise/lower moves the selected vessel in bounded 10 cm steps above its support; Tilt/upright toggles 85 degrees with bounding-box clearance. Gesture tilt limit is now 85 degrees. Fill adds 10 simulated mL per press; CO2 supplies 0.05 simulated mmol per press. Reset laboratory clears all objects and liquid accounting. Background/backend recreation clears the development scene.

Domain laboratory owns all quantities and reactions. Visuals update at most 20 Hz and reuse bounded effect nodes; no additional camera or inference. At most 24 pooled particle nodes (8 per vessel, 2 per vessel at moderate thermal pressure). Streams are thin cylinders. The liquid mesh is 6 radial rings by 24 sectors, top heights clipped to a plane and a simple internal envelope; binary quadrature preserves approximate mesh volume at tilt. Geometry uploads only on changed fill/tilt. Conical vessels use a simplified conical inner envelope; test-tube rounded bottoms and neck details are approximated. No meniscus, viscosity, turbulent mixing, splashes or fluid dynamics. Particles are illustrative, not individual molecules or measured precipitate counts. Gas tube is a placeable accessory; the gas test button supplies simulated dose directly without microphone or gas-path physics.

Receivers use a vertical stream/opening-circle test and must be approximately upright and below the source outlet. Source wrist yaw rotates the outlet direction. Transfer includes overflow/spill in the ledger. Use Raise before tilting to pour into a vessel on the same table. Flow uses approximate freeboard and capped rate. Overlay uses the same virtual coordinates without world-anchor claims. Actual liquid/stream visual alignment and phone performance require physical verification.

## Direct vessel targeting follow-up

For placed vessels, open-hand hover resolves the nearest selectable mesh across all slots and updates the active slot. Exact centre ray takes priority over a 12 dp unambiguous halo. Pinch start must still match the hovered vessel; no automatic switching during hold. Explicit slot selection remains for adding/repositioning objects and touch fallback. This supersedes the earlier requirement to select every placed vessel through the menu. The app now defaults to the previously measured GPU delegate with existing CPU fallback; whole-hand landmarks still provide pinch normalization and orientation. No new latency or child-usability result is established until physical verification.
