# :platform:sensors

**Owner:** BRAIN

**What it does:** Motion sensors (gyro, accelerometer, magnetometer, rotation vector), microphone
levels for breath detection, and the DSP building blocks the measurements use.

**Public API (`api/`):**
- `SensorService.stream(type, rateHz, maxReportLatencyMs)`: `Flow<SensorSample>`.
- `MicService.levels(blockSize)`: `Flow<MicFrame>` (16 kHz mono PCM16 + RMS dBFS).
- DSP in `Dsp.kt`:
  - `FloatRingBuffer`, `Biquad` (low/high/band-pass), `BandPass`, `MovingAverage`
  - `Fft` (fixed size, radix-2)
  - `Peaks`: maxima with parabolic interpolation, rising zero crossings
  - `OneEuroFilter`

**Lifecycle:** a sensor listener (on its own HandlerThread) or the AudioRecord (on its own
thread) exists only while the flow is collected; cancel the collecting coroutine (phase exit,
pause, screen off) and it is unregistered or released at once.

**Hot paths:**
- **Samples and frames:** they come from preallocated pools. Each is valid only inside the collector call, so copy what you keep.
- **DSP:** classes preallocate in their constructor and allocate nothing per sample (`DspAllocationTest`).

**Rates (PERFORMANCE_RULES §6):** capped per type, at 100 Hz (gyro/accel), 60 Hz (rotation vector) and 50 Hz (magnetometer). The pendulum uses ~50 Hz. Pass `maxReportLatencyMs` to let the hardware batch.

**Privacy:** raw audio lives only in reused in-memory buffers. It is never stored, logged or
sent. `RECORD_AUDIO` is requested at runtime only when the Lime Water Lab starts; without it
`levels()` completes at once.

**Fakes:** `FakeSensorService`, `FakeMicService`, `SimulatedSignals` in `core/testing`.

**Tests:** filter gains, FFT bin, sub-sample peaks, pendulum period < 1 % error on simulated
signals, One-Euro behaviour, zero allocation, pool safety, rate caps, mic dBFS.
