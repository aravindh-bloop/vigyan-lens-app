package `in`.synacle.vigyanlens.domain.experiments.journey

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.sqrt

/**
 * Tilt of a hanging phone from its resting position, from accelerometer samples. At rest the accelerometer reads gravity, so the
 * direction of that reading is "down". The first steady samples (or [calibrate]) fix the hanging direction; after that the angle
 * between the current reading and the hanging direction is the tilt. Pure code, no allocation per sample.
 */
class TiltTracker(private val steadySamples: Int = 15, private val autoCalibrate: Boolean = true) {
  private var rx = 0f; private var ry = 0f; private var rz = 0f
  private var haveRef = false
  private var ax = 0f; private var ay = 0f; private var az = 0f
  private var cx = 0f; private var cy = 0f; private var cz = 0f; private var count = 0

  /** Tilt in degrees from the hanging position, or null until the hanging position is known. */
  var angleDeg: Float? = null
    private set

  val calibrated: Boolean get() = haveRef

  fun reset() { haveRef = false; angleDeg = null; count = 0; cx = 0f; cy = 0f; cz = 0f }

  fun add(x: Float, y: Float, z: Float) {
    val m = sqrt(x * x + y * y + z * z)
    if (m < 1f) return
    // exponential smoothing so a shaky hand does not jitter the angle
    ax = if (ax == 0f && ay == 0f && az == 0f) x else ax + 0.3f * (x - ax)
    ay = if (ax == 0f && ay == 0f && az == 0f) y else ay + 0.3f * (y - ay)
    az = if (ax == 0f && ay == 0f && az == 0f) z else az + 0.3f * (z - az)
    if (!haveRef) {
      if (!autoCalibrate) return
      // steady = close to 1 g; collect a run of steady samples to define "hanging"
      if (abs(m - G) < 0.6f) { cx += x; cy += y; cz += z; count++ } else { count = 0; cx = 0f; cy = 0f; cz = 0f }
      if (count >= steadySamples) setRef(cx, cy, cz)
      return
    }
    angleDeg = angleBetween(ax, ay, az, rx, ry, rz)
  }

  /** Takes the current (smoothed) reading as the hanging position. */
  fun calibrate() { if (ax != 0f || ay != 0f || az != 0f) { setRef(ax, ay, az); angleDeg = 0f } }

  private fun setRef(x: Float, y: Float, z: Float) {
    val m = sqrt(x * x + y * y + z * z)
    rx = x / m; ry = y / m; rz = z / m
    haveRef = true
    angleDeg = 0f
  }

  private fun angleBetween(x: Float, y: Float, z: Float, ux: Float, uy: Float, uz: Float): Float {
    val m = sqrt(x * x + y * y + z * z)
    val dot = ((x * ux + y * uy + z * uz) / m).coerceIn(-1f, 1f)
    return Math.toDegrees(acos(dot.toDouble())).toFloat()
  }

  companion object {
    const val G = 9.81f
  }
}
