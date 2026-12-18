# :platform:camera

**Owner:** BRAIN

**What it does:** The only camera owner, frame fan-out and the torch.
- It is CameraX normally, or the WORLD side's ARCore session via `ArFrameSource` while AR runs.

**Public API (`api/`):** `CameraHub`
- `start(owner)` / `stop()`
- `frames(consumerId, size, maxHz)`
- `torch(on)`
- `setArFrameSource(source)`
- `state`

**Lifecycle:** the camera is bound only while a screen has called `start(owner)` **and** at least
one consumer collects `frames()`. It unbinds when the last consumer cancels, on `stop()`, when
the lifecycle stops, or when an `ArFrameSource` takes over. Unbinding also turns the torch off.
Pulse Lab must call `torch(false)` as soon as its measurement ends.

**Hot path (PERFORMANCE_RULES §4–5):**
- **Capture:** one `ImageAnalysis` (YUV_420_888, `KEEP_ONLY_LATEST`) runs on its own thread.
- **Fan-out (`FrameDistributor`):**
  - Each consumer gets frames downscaled to about its requested size: an integer-step nearest-neighbour copy into its own buffers, allocated once.
  - Each consumer is capped at its `maxHz`.
  - Keep-latest: while a consumer is still processing, its new frames are dropped, never queued.
- **Allocation:** no Bitmaps. The `Frame` / `FramePlane` wrappers are reused, so a frame is valid only inside the collector call.

**Fakes:** `FakeCameraHub` in `core/testing`.

**Tests:**
- Downscale correctness with row padding and chroma pixel stride 2.
- Per-consumer rate cap.
- Keep-latest drop under a slow consumer.
- Consumer add/remove driving resolution and unbinding.
- Frame reuse.
