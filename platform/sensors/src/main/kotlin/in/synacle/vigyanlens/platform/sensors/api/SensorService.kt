package `in`.synacle.vigyanlens.platform.sensors.api

import kotlinx.coroutines.flow.Flow

enum class SensorType {
  GYROSCOPE,
  ACCELEROMETER,
  MAGNETOMETER,
  ROTATION_VECTOR,
  GAME_ROTATION_VECTOR,
  GRAVITY,
  LINEAR_ACCELERATION,
}

/**
 * One sensor event. Units follow Android: rad/s (gyro), m/s^2 (accel), uT (magnetometer), unit
 * quaternion x,y,z,w (rotation vectors).
 *
 * Zero allocation: the service reuses a small pool of samples, so a sample is only valid inside
 * the collector call that received it. Copy [values] if you keep them.
 */
class SensorSample(val type: SensorType, val values: FloatArray) {
  var timestampNs: Long = 0L
  var accuracy: Int = 0
  /** Number of meaningful entries in [values] (3 for vectors, 4 for quaternions). */
  var size: Int = 0
}

/**
 * Motion sensors (MASTER.md platform/sensors). Register only while a measuring phase collects:
 * the listener is registered when [stream] is collected and unregistered when collection stops.
 * Implemented by BRAIN.
 */
interface SensorService {
  fun isAvailable(type: SensorType): Boolean

  /**
   * Samples at about [rateHz] (capped per PERFORMANCE_RULES.md §6; pendulum gyro ~50 Hz). With
   * [maxReportLatencyMs] > 0 the hardware may batch events to save power.
   */
  fun stream(type: SensorType, rateHz: Int, maxReportLatencyMs: Int = 0): Flow<SensorSample>
}

/**
 * One block of microphone audio, 16 kHz mono PCM. Raw audio never leaves this process and is never
 * stored or sent (PERFORMANCE_RULES.md §6). [pcm] is a reused buffer valid only inside the
 * collector call.
 */
class MicFrame(val pcm: ShortArray, val sampleRateHz: Int) {
  var timestampNs: Long = 0L
  /** Valid samples in [pcm]. */
  var size: Int = 0
  /** RMS level of this block in dBFS (0 = full scale, more negative = quieter). */
  var rmsDbfs: Float = -120f
}

/** Microphone levels for breath detection. Recording runs only while [levels] is collected. */
interface MicService {
  fun hasPermission(): Boolean

  fun levels(blockSize: Int = 512): Flow<MicFrame>
}
