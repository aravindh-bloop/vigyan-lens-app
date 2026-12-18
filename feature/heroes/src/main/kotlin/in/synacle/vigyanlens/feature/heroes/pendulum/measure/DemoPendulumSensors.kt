package `in`.synacle.vigyanlens.feature.heroes.pendulum.measure

import `in`.synacle.vigyanlens.platform.sensors.api.SensorSample
import `in`.synacle.vigyanlens.platform.sensors.api.SensorService
import `in`.synacle.vigyanlens.platform.sensors.api.SensorType
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Demo mode (stage fallback when a real swing is not possible): a gyroscope that plays an ideal
 * small-angle pendulum for the string length the student typed (T = 2π·sqrt(L/g), g = 9.81), 10°
 * swing, light damping and noise. Clearly a simulation: the debug screen labels it "DEMO".
 */
class DemoPendulumSensors(private val lengthM: () -> Double) : SensorService {
  override fun isAvailable(type: SensorType) = type == SensorType.GYROSCOPE

  override fun stream(type: SensorType, rateHz: Int, maxReportLatencyMs: Int): Flow<SensorSample> = flow {
    if (type != SensorType.GYROSCOPE) return@flow
    val periodMs = 1000L / rateHz.coerceIn(1, 100)
    val sample = SensorSample(type, FloatArray(5))
    val rnd = java.util.Random(42)
    val start = System.nanoTime()
    var i = 0L
    while (true) {
      val t = i * periodMs / 1000.0
      val w = 2 * PI / (2 * PI * sqrt(lengthM().coerceAtLeast(0.05) / G))
      val a = Math.toRadians(10.0) * exp(-t / 60.0)
      sample.values[0] = (-a * w * sin(w * t) + rnd.nextGaussian() * 0.01).toFloat()
      sample.values[1] = (rnd.nextGaussian() * 0.01).toFloat()
      sample.values[2] = (rnd.nextGaussian() * 0.01).toFloat()
      sample.size = 3
      sample.timestampNs = start + i * periodMs * 1_000_000
      emit(sample)
      i++
      delay(periodMs)
    }
  }

  private companion object {
    const val G = 9.81
  }
}
