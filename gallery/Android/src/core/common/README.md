# Common frame boundary

`api/CameraFrames.kt` is a provisional copied-frame contract, not CameraHub. No camera is opened here. A producer reserves a single slot before acquiring a CPU image, copies downsampled NV21 with stride awareness, closes the source image, then transfers the copied buffer. Busy/throttled frames are dropped. Mapping describes original image fractions to full viewport fractions; rotation describes clockwise upright conversion. Consumers must not retain source-camera objects.

The future CameraHub owner must approve/replace this seam with its requested-resolution/rate Flow API, fan-out and explicit lease ownership. AR and vision depend on this common API rather than each other.