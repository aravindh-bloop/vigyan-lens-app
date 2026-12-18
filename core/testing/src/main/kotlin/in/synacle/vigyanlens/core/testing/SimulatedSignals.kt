package `in`.synacle.vigyanlens.core.testing

import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/**
 * Deterministic simulated sensor signals with known answers, for unit tests and demo mode
 * (MASTER.md "Tests every module must have"). Every generator takes a seed so results repeat.
 */
object SimulatedSignals {
  /**
   * Gyroscope of a phone swinging as a pendulum. Small-angle motion
   * theta(t) = A * e^(-t/tau) * cos(2*pi*t/T); returns angular velocity in rad/s on the swing
   * axis (x), plus a constant [twistRadPerS] on the z axis and gaussian noise on all three.
   * Returns interleaved x,y,z samples (length = 3 * n).
   */
  fun pendulumGyro(
    periodS: Double,
    amplitudeDeg: Double,
    sampleRateHz: Double,
    durationS: Double,
    noiseStd: Double = 0.01,
    dampingTauS: Double = 60.0,
    twistRadPerS: Double = 0.0,
    seed: Long = 1L,
  ): FloatArray {
    val n = (durationS * sampleRateHz).toInt()
    val out = FloatArray(n * 3)
    val rnd = Random(seed)
    val a = Math.toRadians(amplitudeDeg)
    val w = 2 * PI / periodS
    for (i in 0 until n) {
      val t = i / sampleRateHz
      val env = exp(-t / dampingTauS)
      val omega = a * env * (-w * sin(w * t) - cos(w * t) / dampingTauS)
      out[i * 3] = (omega + rnd.nextGaussian() * noiseStd).toFloat()
      out[i * 3 + 1] = (rnd.nextGaussian() * noiseStd).toFloat()
      out[i * 3 + 2] = (twistRadPerS + rnd.nextGaussian() * noiseStd).toFloat()
    }
    return out
  }

  /**
   * Mean red channel (0..255) of a fingertip over the torch-lit camera: a pulse wave at [bpm]
   * (systolic peak + dicrotic notch) on a slowly drifting baseline, plus noise.
   */
  fun ppgRed(
    bpm: Double,
    sampleRateHz: Double,
    durationS: Double,
    baseline: Double = 180.0,
    amplitude: Double = 3.0,
    driftPerS: Double = 0.2,
    noiseStd: Double = 0.3,
    seed: Long = 2L,
  ): DoubleArray {
    val n = (durationS * sampleRateHz).toInt()
    val out = DoubleArray(n)
    val rnd = Random(seed)
    val beat = 60.0 / bpm
    for (i in 0 until n) {
      val t = i / sampleRateHz
      val phase = (t % beat) / beat
      val systolic = exp(-((phase - 0.15) * (phase - 0.15)) / 0.004)
      val dicrotic = 0.4 * exp(-((phase - 0.45) * (phase - 0.45)) / 0.006)
      // Blood volume up = more absorption = darker red, so the pulse dips the signal.
      out[i] = baseline + driftPerS * t - amplitude * (systolic + dicrotic) + rnd.nextGaussian() * noiseStd
    }
    return out
  }

  /**
   * Rotation-vector quaternion (x, y, z, w) for a phone pitched up by [pitchDeg] about its x axis
   * (the clinometer case: sighting the top of a tree).
   */
  fun tiltQuaternion(pitchDeg: Double): FloatArray {
    val half = Math.toRadians(pitchDeg) / 2
    return floatArrayOf(sin(half).toFloat(), 0f, 0f, cos(half).toFloat())
  }

  /** 16 kHz mono PCM of white noise at [rmsDbfs]; for the breath detector's noise floor tests. */
  fun noisePcm(rmsDbfs: Double, samples: Int, seed: Long = 3L): ShortArray {
    val rnd = Random(seed)
    val rms = 32767.0 * Math.pow(10.0, rmsDbfs / 20.0)
    return ShortArray(samples) { (rnd.nextGaussian() * rms).coerceIn(-32768.0, 32767.0).toInt().toShort() }
  }

  /** 16 kHz mono PCM tone at [freqHz] and [rmsDbfs] (a pure tone, e.g. to mimic a voiced vowel). */
  fun tonePcm(freqHz: Double, rmsDbfs: Double, samples: Int, sampleRateHz: Int = 16_000): ShortArray {
    val peak = 32767.0 * Math.pow(10.0, rmsDbfs / 20.0) * Math.sqrt(2.0)
    return ShortArray(samples) { i -> (peak * sin(2 * PI * freqHz * i / sampleRateHz)).toInt().toShort() }
  }
}
