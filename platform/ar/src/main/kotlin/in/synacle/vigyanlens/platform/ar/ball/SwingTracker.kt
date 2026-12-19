package `in`.synacle.vigyanlens.platform.ar.ball

import kotlin.math.abs
import kotlin.math.atan2

/**
 * Turns the ball's position, frame by frame, into the swing: its angle from the vertical below the pivot, the amplitude, and the period
 * from successive upward zero crossings (interpolated between frames, so the timing is better than one frame).
 */
internal class SwingTracker(private val hysteresisDeg: Double = 1.0, private val keep: Int = 6) {
  var angleDeg = 0.0
    private set
  var amplitudeDeg = 0.0
    private set
  var swings = 0
    private set

  /** The period in seconds from the recent crossings, or null until two crossings have been seen. */
  val periodS: Double? get() = if (intervals.size < 2) null else intervals.sorted()[intervals.size / 2]

  /** Seconds timestamp of the latest upward crossing, or null. */
  var lastUpCrossS: Double? = null
    private set

  private val intervals = ArrayList<Double>()
  private var side = 0
  private var prevT = 0.0
  private var prevAngle = 0.0
  private var havePrev = false
  private var cycleMax = 0.0

  fun reset() {
    intervals.clear(); swings = 0; side = 0; havePrev = false; lastUpCrossS = null; amplitudeDeg = 0.0; cycleMax = 0.0
  }

  /** Feeds one frame. Returns true when this frame completed an upward crossing. [pivotY] must be above [ballY] (the ball hangs below). */
  fun add(tS: Double, ballX: Float, ballY: Float, pivotX: Float, pivotY: Float): Boolean {
    val dy = ballY - pivotY
    if (dy <= 1f) return false
    val a = Math.toDegrees(atan2((ballX - pivotX).toDouble(), dy.toDouble()))
    angleDeg = a
    cycleMax = maxOf(cycleMax, abs(a))
    var crossed = false
    if (havePrev) {
      if (side <= 0 && a > hysteresisDeg && prevAngle <= hysteresisDeg) {
        // interpolate the moment it passed zero
        val tc = if (a != prevAngle) prevT + (tS - prevT) * (0 - prevAngle).coerceAtMost(0.0).let { _ -> (-prevAngle) / (a - prevAngle) }.coerceIn(0.0, 1.0) else tS
        lastUpCrossS?.let { last -> val d = tc - last; if (d in 0.25..6.0) { intervals.add(d); if (intervals.size > keep) intervals.removeAt(0); swings++ } }
        lastUpCrossS = tc
        amplitudeDeg = cycleMax; cycleMax = 0.0
        side = 1; crossed = true
      } else if (a < -hysteresisDeg) side = -1
    } else if (a < -hysteresisDeg) side = -1
    prevT = tS; prevAngle = a; havePrev = true
    return crossed
  }
}
