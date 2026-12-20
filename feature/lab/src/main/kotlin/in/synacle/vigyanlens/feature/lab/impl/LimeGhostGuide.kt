package `in`.synacle.vigyanlens.feature.lab.impl

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.sin

/** What the see-through hand demonstrates next, in bench fractions. */
internal data class GhostMove(
  val tool: LimeTool,
  val fromX: Float, val fromY: Float,
  val toX: Float, val toY: Float,
  val pour: Boolean = false,
  val tapOnly: Boolean = false,
)

/** Next demonstration for the current step; null when nothing needs showing. */
internal fun ghostMoveFor(bench: LimeBenchState, touch: LimeTouchState, running: Boolean, ready: Boolean): GhostMove? = when {
  bench.step == LimeBenchStep.POUR -> GhostMove(LimeTool.FLASK, touch.flaskX, touch.flaskY, touch.pourTargetX, touch.pourTargetY, pour = true)
  bench.step == LimeBenchStep.TUBE -> GhostMove(LimeTool.TUBE, LimeTouchState.TUBE_HOME_X, LimeTouchState.TUBE_HOME_Y, touch.tubeTargetX, touch.tubeTargetY)
  bench.step == LimeBenchStep.CARD -> GhostMove(LimeTool.CARD, LimeTouchState.CARD_HOME_X, LimeTouchState.CARD_HOME_Y, touch.cardTargetX, touch.cardTargetY)
  ready || running -> GhostMove(LimeTool.NONE, GAS_X, GAS_Y, GAS_X, GAS_Y, tapOnly = true)
  else -> null
}

private const val GAS_X = 0.145f
private const val GAS_Y = 0.925f

/** Hand pose along the 0..1 loop: reach open, pinch, carry, (tilt), open, fade. */
internal data class GhostPose(val x: Float, val y: Float, val pinch: Float, val tilt: Float, val alpha: Float, val carrying: Boolean)

internal fun ghostPose(m: GhostMove, t: Float): GhostPose {
  val p = t.coerceIn(0f, 1f)
  if (m.tapOnly) {
    val pinch = if (p in 0.25f..0.55f) 1f else 0f
    return GhostPose(m.fromX, m.fromY, pinch, 0f, fade(p), false)
  }
  return when {
    p < 0.18f -> GhostPose(m.fromX, m.fromY, 0f, 0f, fade(p), false)
    p < 0.30f -> GhostPose(m.fromX, m.fromY, (p - 0.18f) / 0.12f, 0f, 1f, true)
    p < 0.62f -> {
      val k = ease((p - 0.30f) / 0.32f)
      GhostPose(m.fromX + (m.toX - m.fromX) * k, m.fromY + (m.toY - m.fromY) * k, 1f, 0f, 1f, true)
    }
    m.pour && p < 0.84f -> GhostPose(m.toX, m.toY, 1f, 55f * ease((p - 0.62f) / 0.22f), 1f, true)
    else -> GhostPose(m.toX, m.toY, 0f, 0f, fade(p), false)
  }
}

private fun ease(k: Float) = k.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
private fun fade(p: Float) = when { p < 0.08f -> p / 0.08f; p > 0.9f -> (1f - p) / 0.1f; else -> 1f }.coerceIn(0f, 1f)

/** A white, see-through hand drawn over the camera, with a dotted path to the target. */
internal fun DrawScope.drawGhostHand(m: GhostMove, t: Float) {
  val pose = ghostPose(m, t)
  val w = size.width
  val h = size.height
  val u = w / 360f
  val target = Offset(m.toX * w, m.toY * h)
  val pulse = 0.5f + 0.5f * sin(t * 12.6f)
  // Where it goes: dotted path plus a breathing ring.
  if (!m.tapOnly) drawLine(Color.White.copy(alpha = 0.7f), Offset(m.fromX * w, m.fromY * h), target, 3f * u,
    StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(8f * u, 9f * u)))
  drawCircle(Color(0xFF58CC02).copy(alpha = 0.18f + 0.22f * pulse), (22f + 6f * pulse) * u, target)
  drawCircle(Color.White, (22f + 6f * pulse) * u, target, style = Stroke(3f * u))

  val a = 0.62f * pose.alpha
  if (a <= 0.01f) return
  val c = Offset(pose.x * w, pose.y * h)
  val fill = Color.White.copy(alpha = a * 0.55f)
  val edge = Color.White.copy(alpha = a)
  if (pose.carrying) {
    // The object travels inside the ghost pinch so children see what is being carried.
    when (m.tool) {
      LimeTool.CARD -> {
        drawRoundRect(fill, c + Offset(-20f, -20f) * u, Size(40f * u, 40f * u), CornerRadius(5f * u))
        drawLine(edge, c + Offset(-9f, -9f) * u, c + Offset(9f, 9f) * u, 4f * u, StrokeCap.Round)
        drawLine(edge, c + Offset(9f, -9f) * u, c + Offset(-9f, 9f) * u, 4f * u, StrokeCap.Round)
      }
      LimeTool.TUBE -> drawLine(Color(0xFFFF6B5A).copy(alpha = a), c + Offset(-10f, -42f) * u, c + Offset(0f, 30f) * u, 6f * u, StrokeCap.Round)
      else -> Unit
    }
  }
  // Hand: palm sits below-right of the fingertip point so the pinch is exactly on the object.
  rotate(-pose.tilt, c) {
    val palm = c + Offset(26f, 38f) * u
    drawRoundRect(fill, palm + Offset(-22f, -20f) * u, Size(46f * u, 50f * u), CornerRadius(16f * u))
    drawRoundRect(edge, palm + Offset(-22f, -20f) * u, Size(46f * u, 50f * u), CornerRadius(16f * u), style = Stroke(2.5f * u))
    repeat(3) { i ->
      val base = palm + Offset((-4f + i * 12f) * u, -18f * u)
      val tip = base + Offset(4f * u, (-30f + i * 6f) * u)
      drawLine(fill, base, tip, 11f * u, StrokeCap.Round)
    }
    val open = 1f - pose.pinch
    val index = c + Offset(open * -6f, open * -26f) * u
    val thumb = c + Offset(open * -26f, open * 8f) * u
    drawLine(fill, palm + Offset(-14f, -16f) * u, index, 11f * u, StrokeCap.Round)
    drawLine(fill, palm + Offset(-20f, 2f) * u, thumb, 12f * u, StrokeCap.Round)
    drawCircle(edge, 5f * u, index)
    drawCircle(edge, 5f * u, thumb)
    if (pose.pinch > 0.8f) drawCircle(Color(0xFF58CC02).copy(alpha = a), 13f * u, c, style = Stroke(3f * u))
  }
}