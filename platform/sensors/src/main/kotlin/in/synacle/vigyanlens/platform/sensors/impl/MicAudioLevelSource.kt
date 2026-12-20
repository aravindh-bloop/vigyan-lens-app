package `in`.synacle.vigyanlens.platform.sensors.impl

import `in`.synacle.vigyanlens.platform.sensors.api.AudioLevelSample
import `in`.synacle.vigyanlens.platform.sensors.api.AudioLevelSource
import `in`.synacle.vigyanlens.platform.sensors.api.MicService
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * [AudioLevelSource] built over [MicService] (16 kHz mono PCM16). Aggregates blocks into ~10 Hz
 * loudness + low-frequency energy ratio (simple 1st-order IIR low-pass around ~600 Hz).
 * Zero raw audio is saved, recorded, logged, or sent.
 */
@Singleton
internal class MicAudioLevelSource @Inject constructor(private val mic: MicService) : AudioLevelSource {
  override fun hasPermission(): Boolean = mic.hasPermission()

  override fun levels(): Flow<AudioLevelSample> = flow {
    if (!mic.hasPermission()) return@flow
    var totalEnergy = 0.0
    var lowEnergy = 0.0
    var sampleCount = 0
    var lp = 0.0
    val alpha = LOW_PASS_ALPHA // ~600 Hz cutoff at 16 kHz
    mic.levels(BLOCK_SIZE).collect { frame ->
      val pcm = frame.pcm
      val n = frame.size
      for (i in 0 until n) {
        val x = pcm[i] / 32768.0
        lp += alpha * (x - lp)
        totalEnergy += x * x
        lowEnergy += lp * lp
      }
      sampleCount += n
      if (sampleCount >= EMIT_SAMPLES) {
        val rms = kotlin.math.sqrt(totalEnergy / sampleCount)
        val dbfs = if (rms <= 1e-6) -120f else (20.0 * kotlin.math.log10(rms)).toFloat()
        val ratio = if (totalEnergy <= 1e-12) 0f else (lowEnergy / totalEnergy).toFloat().coerceIn(0f, 1f)
        emit(AudioLevelSample(frame.timestampNs / 1_000_000L, dbfs, ratio))
        totalEnergy = 0.0
        lowEnergy = 0.0
        sampleCount = 0
      }
    }
  }

  private companion object {
    const val BLOCK_SIZE = 512
    const val EMIT_SAMPLES = 1600 // 100 ms at 16 kHz => ~10 Hz
    const val LOW_PASS_ALPHA = 0.21 // fc ≈ 600 Hz at fs = 16 kHz
  }
}
