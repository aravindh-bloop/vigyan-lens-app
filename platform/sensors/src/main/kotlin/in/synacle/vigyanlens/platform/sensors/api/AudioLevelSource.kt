package `in`.synacle.vigyanlens.platform.sensors.api

import kotlinx.coroutines.flow.Flow

/**
 * One loudness summary emitted roughly 10 times per second.
 * Privacy rule: raw audio is NEVER saved, recorded, logged, or sent anywhere.
 */
data class AudioLevelSample(
  val timestampMs: Long,
  /** Overall loudness in dBFS (-120 = silence, 0 = full scale). */
  val rmsDbfs: Float,
  /** Fraction of energy in the low-frequency blow band (0..1). */
  val lowBandRatio: Float,
)

/**
 * Emits ~10 Hz loudness summaries from the microphone for breath counting.
 * Only active while [levels] is collected; releases the microphone immediately when cancelled.
 */
interface AudioLevelSource {
  fun hasPermission(): Boolean

  fun levels(): Flow<AudioLevelSample>
}
