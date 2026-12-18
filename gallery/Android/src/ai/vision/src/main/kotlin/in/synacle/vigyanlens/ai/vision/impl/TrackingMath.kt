package `in`.synacle.vigyanlens.ai.vision.impl

import `in`.synacle.vigyanlens.ai.vision.api.HandPoint
import kotlin.math.PI
import kotlin.math.abs

/** One slot, no queue. Reservation happens before acquiring a camera image. */
internal class FrameGate {
  private var active = false
  private var busy = false
  private var last = Long.MIN_VALUE
  private var interval = 100L
  var skipped = 0L; private set
  @Synchronized fun start(hz: Int) { active = true; interval = 1000L / hz; last = Long.MIN_VALUE; skipped = 0 }
  @Synchronized fun stop() { active = false }
  @Synchronized fun acquire(now: Long): Boolean {
    if (!active) return false
    if (busy || (last != Long.MIN_VALUE && now - last < interval)) { skipped++; return false }
    busy = true; last = now; return true
  }
  @Synchronized fun release() { busy = false }
  @Synchronized fun limitHz(hz: Int) { interval = 1000L / hz }
}

internal class MonotonicTimestamp {
  private var previous = -1L
  fun next(source: Long): Long { previous = maxOf(source, previous + 1); return previous }
}

/** Interaction safety: expired landmarks must never revive a lost hand. */
internal fun isFreshHandFrame(capturedAt: Long, now: Long) = now >= capturedAt && now - capturedAt <= 300L

internal const val HAND_MODEL_SHA256 = "fbc2a300" + "80c3c557" + "093b5ddf" + "c3346981" +
  "32eb3410" + "44ccee32" + "2ccf8bcf" + "3607cde1"

/** Upright result fractions back to original unrotated camera image fractions. */
internal fun unrotate(x: Float, y: Float, degrees: Int): Pair<Float, Float> = when (degrees) {
  90 -> y to 1f - x
  180 -> 1f - x to 1f - y
  270 -> 1f - y to x
  else -> x to y
}

internal class OneEuro(private val minCutoff: Float = 1.5f, private val beta: Float = .04f) {
  private var lastTime = 0L
  private var raw = 0f
  private var filtered = 0f
  private var derivative = 0f
  fun filter(value: Float, time: Long): Float {
    if (lastTime == 0L || time <= lastTime || time - lastTime > 300) {
      lastTime = time; raw = value; filtered = value; derivative = 0f; return value
    }
    val dt = (time - lastTime) / 1000f
    fun alpha(cutoff: Float) = 1f / (1f + 1f / (2f * PI.toFloat() * cutoff * dt))
    derivative += alpha(1f) * ((value - raw) / dt - derivative)
    filtered += alpha(minCutoff + beta * abs(derivative)) * (value - filtered)
    lastTime = time; raw = value
    return filtered
  }
}

internal class LandmarkSmoother {
  private val filters = Array(63) { OneEuro() }
  fun apply(points: List<HandPoint>, timestamp: Long) = points.mapIndexed { i, p ->
    HandPoint(filters[i * 3].filter(p.x, timestamp), filters[i * 3 + 1].filter(p.y, timestamp),
      filters[i * 3 + 2].filter(p.z, timestamp))
  }
}

internal fun delegateOrder(requested: `in`.synacle.vigyanlens.ai.vision.api.HandDelegate) =
  if (requested == `in`.synacle.vigyanlens.ai.vision.api.HandDelegate.GPU)
    listOf(requested, `in`.synacle.vigyanlens.ai.vision.api.HandDelegate.CPU) else listOf(requested)