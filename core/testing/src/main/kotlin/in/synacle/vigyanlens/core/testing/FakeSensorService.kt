package `in`.synacle.vigyanlens.core.testing

import `in`.synacle.vigyanlens.platform.sensors.api.MicFrame
import `in`.synacle.vigyanlens.platform.sensors.api.MicService
import `in`.synacle.vigyanlens.platform.sensors.api.SensorSample
import `in`.synacle.vigyanlens.platform.sensors.api.SensorService
import `in`.synacle.vigyanlens.platform.sensors.api.SensorType
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Plays simulated signals as sensor streams at the requested rate (virtual time in tests).
 * Program each type with [signal]: a function from time in seconds to the values to emit.
 * Defaults: a 1.42 s pendulum on the gyro, the phone held still for the accelerometer, and a 30
 * degree tilt on the rotation vector. Tracks active streams so tests can assert sensors stop.
 */
class FakeSensorService : SensorService {
  private val signals = HashMap<SensorType, (Double) -> FloatArray>()
  private val unavailable = HashSet<SensorType>()
  var activeStreams = 0
    private set
  val requestedRates = mutableListOf<Pair<SensorType, Int>>()

  init {
    pendulum(periodS = 1.42, amplitudeDeg = 25.0)
    signal(SensorType.ACCELEROMETER) { floatArrayOf(0f, 9.81f, 0f) }
    tilt(30.0)
  }

  fun signal(type: SensorType, generator: (Double) -> FloatArray) {
    signals[type] = generator
  }

  fun setUnavailable(type: SensorType) {
    unavailable += type
  }

  /** Gyro plays a pendulum with known [periodS] (see [SimulatedSignals.pendulumGyro]). */
  fun pendulum(periodS: Double, amplitudeDeg: Double, noiseStd: Double = 0.01, twistRadPerS: Double = 0.0, seed: Long = 1L) {
    val rate = 200.0
    val data = SimulatedSignals.pendulumGyro(periodS, amplitudeDeg, rate, 120.0, noiseStd, twistRadPerS = twistRadPerS, seed = seed)
    signal(SensorType.GYROSCOPE) { t ->
      val i = ((t * rate).toInt()).coerceIn(0, data.size / 3 - 1)
      floatArrayOf(data[i * 3], data[i * 3 + 1], data[i * 3 + 2])
    }
  }

  /** Rotation vector holds a fixed pitch. */
  fun tilt(pitchDeg: Double) {
    val q = SimulatedSignals.tiltQuaternion(pitchDeg)
    signal(SensorType.ROTATION_VECTOR) { q }
    signal(SensorType.GAME_ROTATION_VECTOR) { q }
  }

  override fun isAvailable(type: SensorType): Boolean = type !in unavailable && type in signals

  override fun stream(type: SensorType, rateHz: Int, maxReportLatencyMs: Int): Flow<SensorSample> = flow {
    requestedRates += type to rateHz
    val generator = signals[type] ?: return@flow
    val periodMs = (1000L / rateHz.coerceAtLeast(1)).coerceAtLeast(1)
    val sample = SensorSample(type, FloatArray(5))
    activeStreams++
    try {
      var i = 0L
      while (true) {
        delay(periodMs)
        val t = i * periodMs / 1000.0
        val v = generator(t)
        v.copyInto(sample.values, 0, 0, v.size.coerceAtMost(5))
        sample.size = v.size
        sample.timestampNs = i * periodMs * 1_000_000
        sample.accuracy = 3
        emit(sample)
        i++
      }
    } finally {
      activeStreams--
    }
  }
}

/** Emits blocks of [pcmSource] (16 kHz) in real block timing. Never touches a real microphone. */
class FakeMicService(
  var permission: Boolean = true,
  var pcmSource: (blockIndex: Int, blockSize: Int) -> ShortArray = { i, n -> SimulatedSignals.noisePcm(-60.0, n, seed = i.toLong()) },
) : MicService {
  var activeStreams = 0
    private set

  override fun hasPermission(): Boolean = permission

  override fun levels(blockSize: Int): Flow<MicFrame> = flow {
    val frame = MicFrame(ShortArray(blockSize), 16_000)
    val blockMs = blockSize * 1000L / 16_000
    activeStreams++
    try {
      var i = 0
      while (true) {
        delay(blockMs)
        val pcm = pcmSource(i, blockSize)
        pcm.copyInto(frame.pcm, 0, 0, pcm.size.coerceAtMost(blockSize))
        frame.size = pcm.size.coerceAtMost(blockSize)
        var sum = 0.0
        for (k in 0 until frame.size) sum += frame.pcm[k].toDouble() * frame.pcm[k]
        val rms = Math.sqrt(sum / frame.size.coerceAtLeast(1)) / 32768.0
        frame.rmsDbfs = if (rms > 0) (20 * Math.log10(rms)).toFloat() else -120f
        frame.timestampNs = i * blockMs * 1_000_000
        emit(frame)
        i++
      }
    } finally {
      activeStreams--
    }
  }
}
