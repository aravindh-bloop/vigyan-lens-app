package `in`.synacle.vigyanlens.ai.vision.api

import kotlin.math.*

enum class GesturePhase { OPEN, PINCH_START, PINCH_HOLD, PINCH_RELEASE, CANCELLED }
data class GestureSample(
  val timestampMs: Long,
  val phase: GesturePhase,
  val x: Float = 0f,
  val y: Float = 0f,
  val roll: Float = 0f,
  val tilt: Float = 0f,
  /** True when the pinched hand is tracing a circle (accumulated angle past threshold). */
  val isStirring: Boolean = false,
  /** Accumulated signed stir angle in radians since the pinch started. */
  val stirAngleRad: Float = 0f,
)

/** Timestamp-based, hand-size-normalized recognition. No MediaPipe implementation types. */
class GestureRecognizer {
  private var last = -1L
  private var identity: Handedness? = null
  private var pinched = false
  private var armed = false
  private var candidate = -1L
  private var ratio = 1f
  private var smoothRoll = 0f
  private var smoothTilt = 0f
  private var px = 0f
  private var py = 0f
  private var stirCx = 0f
  private var stirCy = 0f
  private var prevStirAngle = 0f
  private var hasPrevStir = false
  private var stirAccumRad = 0f
  fun reset(): GestureSample {
    last = -1; identity = null; pinched = false; armed = false; candidate = -1
    hasPrevStir = false; stirAccumRad = 0f
    return GestureSample(0, GesturePhase.CANCELLED)
  }
  fun process(state: HandTrackingState): GestureSample? {
    if (state.hands.size != 1 || state.status != HandTrackingStatus.TRACKING) return reset()
    if (state.timestampMs <= last) return null
    val h = state.hands.single(); val p = h.smoothed
    if (p.size != 21 || p.any { !it.x.isFinite() || !it.y.isFinite() || !it.z.isFinite() }) return reset()
    val x = (p[4].x+p[8].x)/2; val y = (p[4].y+p[8].y)/2
    val changed = identity != h.handedness || (last >= 0 &&
      (state.timestampMs-last > 400 || hypot(x-px,y-py) > .3f))
    val dt = if (last < 0) 0L else state.timestampMs-last
    last = state.timestampMs; px=x; py=y
    if (changed) { identity=h.handedness; pinched=false; armed=false; candidate=-1 }
    fun distance(a: Int,b: Int) = hypot(p[a].x-p[b].x,p[a].y-p[b].y)
    val size = max(distance(0,9),distance(5,17))
    if (size < .025f) return reset()
    val r = distance(4,8)/size
    val alpha = 1-exp(-dt.toFloat()/55f)
    ratio = if (changed || dt==0L) r else ratio + alpha*(r-ratio)
    val roll = atan2(p[5].y-p[17].y,p[5].x-p[17].x)*180f/PI.toFloat()
    // Relative palm slope is an orientation cue only; it is never a world position.
    val tilt = (atan2(p[9].z-p[0].z,distance(0,9))*180f/PI.toFloat()).coerceIn(-60f,60f)
    val angleAlpha=1-exp(-dt.toFloat()/100f)
    smoothRoll=if(changed) roll else smoothRoll+angleAlpha*(((roll-smoothRoll+540f)%360f)-180f)
    smoothTilt=if(changed) tilt else smoothTilt+angleAlpha*(tilt-smoothTilt)
    if (changed) return GestureSample(last,GesturePhase.CANCELLED,x,y,roll,tilt)
    if (!armed && ratio > .5f) armed=true
    // A closed hand reacquired after loss is not an open/release gesture.
    // Wait for visible open fingers before reporting OPEN or allowing a new pinch.
    if (!armed) return GestureSample(last,GesturePhase.CANCELLED,x,y,smoothRoll,smoothTilt)
    var phase = if(pinched) GesturePhase.PINCH_HOLD else GesturePhase.OPEN
    val threshold = if(pinched) ratio > .6f else armed && ratio < .4f
    if (threshold) {
      if(candidate<0) candidate=last
      if(last-candidate>=70) {
        pinched=!pinched; candidate=-1
        phase=if(pinched) GesturePhase.PINCH_START else GesturePhase.PINCH_RELEASE
        if (pinched) {
          stirCx = x; stirCy = y; hasPrevStir = false; stirAccumRad = 0f
        } else {
          hasPrevStir = false; stirAccumRad = 0f
        }
      }
    } else candidate=-1
    // Circular stir detection while pinched: track signed angle around a running centroid.
    if (pinched) {
      stirCx += (x - stirCx) * 0.12f
      stirCy += (y - stirCy) * 0.12f
      val dx = x - stirCx
      val dy = y - stirCy
      val rCircle = hypot(dx, dy)
      if (rCircle > 0.02f) {
        val ang = atan2(dy, dx)
        if (hasPrevStir) {
          var delta = ang - prevStirAngle
          while (delta > PI.toFloat()) delta -= (2.0 * PI).toFloat()
          while (delta < -PI.toFloat()) delta += (2.0 * PI).toFloat()
          stirAccumRad += delta
        }
        prevStirAngle = ang
        hasPrevStir = true
      }
    }
    val stirring = pinched && abs(stirAccumRad) >= STIR_TRIGGER_RAD
    return GestureSample(last, phase, x, y, smoothRoll, smoothTilt, isStirring = stirring, stirAngleRad = stirAccumRad)
  }

  private companion object {
    const val STIR_TRIGGER_RAD = 2.0f
  }
}
