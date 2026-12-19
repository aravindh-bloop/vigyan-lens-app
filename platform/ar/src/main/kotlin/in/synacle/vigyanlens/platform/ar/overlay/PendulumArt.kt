package `in`.synacle.vigyanlens.platform.ar.overlay

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** How a pendulum looks: polished copper for the measured one, blue crystal for the student's guess. */
internal enum class BobKind { COPPER, CRYSTAL }

internal object Palette {
  val steelLight = Color(0xFFF2F5F8)
  val steelMid = Color(0xFFB4BEC9)
  val steelDark = Color(0xFF5E6B7A)
  val copperLight = Color(0xFFFFD2A1)
  val copper = Color(0xFFFF7A2F)
  val copperDark = Color(0xFF9A3A0B)
  val crystalLight = Color(0xFFE6F4FF)
  val crystal = Color(0xFF4DA3FF)
  val crystalDark = Color(0xFF1B4FBF)
  val ink = Color(0xFF1E2A3A)
}

/** The art, all in rig coordinates (rig upright, pivots on a horizontal line). The caller rotates the canvas so down is real down. */
internal object PendulumArt {
  /** A steel bar with two brackets: the little lab stand the pendulums hang from. */
  fun DrawScope.rigBar(center: Offset, halfWidth: Float, thickness: Float) {
    val left = center.x - halfWidth
    val top = center.y - thickness * 0.6f
    // soft shadow under the bar
    drawRoundRect(Color.Black.copy(alpha = 0.22f), Offset(left + 4f, top + thickness * 0.7f), Size(halfWidth * 2, thickness), androidx.compose.ui.geometry.CornerRadius(thickness / 2))
    drawRoundRect(
      Brush.verticalGradient(listOf(Palette.steelLight, Palette.steelMid, Palette.steelDark), top, top + thickness),
      Offset(left, top), Size(halfWidth * 2, thickness), androidx.compose.ui.geometry.CornerRadius(thickness / 2),
    )
    drawRoundRect(Color.White.copy(alpha = 0.6f), Offset(left + thickness / 2, top + thickness * 0.14f), Size(halfWidth * 2 - thickness, thickness * 0.16f), androidx.compose.ui.geometry.CornerRadius(thickness))
    // brackets going up
    for (sx in listOf(left + thickness * 1.2f, left + halfWidth * 2 - thickness * 1.2f)) {
      val p = Path().apply {
        moveTo(sx - thickness * 0.55f, top); lineTo(sx + thickness * 0.55f, top)
        lineTo(sx + thickness * 0.3f, top - thickness * 1.6f); lineTo(sx - thickness * 0.3f, top - thickness * 1.6f); close()
      }
      drawPath(p, Brush.horizontalGradient(listOf(Palette.steelDark, Palette.steelLight, Palette.steelDark), sx - thickness * 0.55f, sx + thickness * 0.55f))
    }
  }

  /** The pin the string is tied to: a steel disc with a screw slot. */
  fun DrawScope.pivotPin(p: Offset, r: Float) {
    drawCircle(Color.Black.copy(alpha = 0.25f), r * 1.15f, p + Offset(2f, 3f))
    drawCircle(Brush.radialGradient(listOf(Palette.steelLight, Palette.steelMid, Palette.steelDark), p - Offset(r * 0.3f, r * 0.3f), r * 1.5f), r, p)
    drawCircle(Palette.steelDark, r, p, style = Stroke(1.5f))
    drawLine(Palette.steelDark, p + Offset(-r * 0.55f, r * 0.2f), p + Offset(r * 0.55f, -r * 0.2f), 2.5f, StrokeCap.Round)
  }

  /** The ball, its eye-hook, and the thread. [bob] is the centre of the ball, [pivot] the pin. */
  fun DrawScope.pendulum(pivot: Offset, bob: Offset, r: Float, kind: BobKind, dashedThread: Boolean) {
    val dx = pivot.x - bob.x; val dy = pivot.y - bob.y
    val len = hypot(dx, dy).coerceAtLeast(1f)
    val ux = dx / len; val uy = dy / len
    val eye = Offset(bob.x + ux * r, bob.y + uy * r) // where the thread meets the ball
    // thread: a dark line with a thin highlight beside it
    val threadColor = if (kind == BobKind.COPPER) Palette.ink.copy(alpha = 0.92f) else Palette.crystalLight.copy(alpha = 0.95f)
    val effect = if (dashedThread) PathEffect.dashPathEffect(floatArrayOf(16f, 9f)) else null
    drawLine(threadColor, pivot, eye, 3.6f, StrokeCap.Round, pathEffect = effect)
    if (!dashedThread) drawLine(Color.White.copy(alpha = 0.45f), pivot + Offset(1.4f, 0f), eye + Offset(1.4f, 0f), 1.2f, StrokeCap.Round)
    // soft drop shadow behind the ball, offset like a light from the upper left
    drawCircle(Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.30f), Color.Transparent), bob + Offset(r * 0.28f, r * 0.34f), r * 1.7f), r * 1.7f, bob + Offset(r * 0.28f, r * 0.34f))
    when (kind) {
      BobKind.COPPER -> {
        // glow, then a polished sphere: radial light from the upper left, dark rim, a hard specular and a soft reflected light below
        drawCircle(Brush.radialGradient(listOf(Palette.copper.copy(alpha = 0.35f), Color.Transparent), bob, r * 2.0f), r * 2.0f, bob)
        drawCircle(Brush.radialGradient(listOf(Palette.copperLight, Palette.copper, Palette.copperDark), bob - Offset(r * 0.38f, r * 0.42f), r * 1.55f), r, bob)
        drawCircle(Palette.copperDark.copy(alpha = 0.85f), r, bob, style = Stroke(2.2f))
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.95f), Color.Transparent), bob - Offset(r * 0.40f, r * 0.46f), r * 0.42f), r * 0.42f, bob - Offset(r * 0.40f, r * 0.46f))
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFB27A).copy(alpha = 0.28f), Color.Transparent), bob + Offset(r * 0.25f, r * 0.45f), r * 0.6f), r * 0.6f, bob + Offset(r * 0.25f, r * 0.45f))
      }
      BobKind.CRYSTAL -> {
        // glass: see-through, brighter at the rim, with a bright arc and a small inner arc like a refraction
        drawCircle(Brush.radialGradient(listOf(Palette.crystal.copy(alpha = 0.30f), Color.Transparent), bob, r * 2.0f), r * 2.0f, bob)
        drawCircle(Brush.radialGradient(listOf(Palette.crystalLight.copy(alpha = 0.40f), Palette.crystal.copy(alpha = 0.42f), Palette.crystalDark.copy(alpha = 0.72f)), bob - Offset(r * 0.25f, r * 0.30f), r * 1.35f), r, bob)
        drawCircle(Color.White.copy(alpha = 0.9f), r, bob, style = Stroke(2.6f))
        drawArc(Color.White.copy(alpha = 0.95f), 200f, 70f, false, bob - Offset(r * 0.78f, r * 0.78f), Size(r * 1.56f, r * 1.56f), style = Stroke(4.2f, cap = StrokeCap.Round))
        drawArc(Color.White.copy(alpha = 0.45f), 20f, 50f, false, bob - Offset(r * 0.6f, r * 0.6f), Size(r * 1.2f, r * 1.2f), style = Stroke(2.4f, cap = StrokeCap.Round))
        drawCircle(Color.White.copy(alpha = 0.85f), r * 0.11f, bob - Offset(r * 0.40f, r * 0.46f))
      }
    }
    // the eye-hook ring where the thread is tied
    drawCircle(Palette.steelMid, r * 0.16f, eye, style = Stroke(r * 0.07f))
  }

  /** A fading trail of where the ball has just been. */
  fun DrawScope.trail(points: List<Offset>, color: Color, width: Float) {
    for (i in 1 until points.size) {
      val a = i / points.size.toFloat()
      drawLine(color.copy(alpha = a * 0.5f), points[i - 1], points[i], width * (0.35f + 0.65f * a), StrokeCap.Round)
    }
  }

  /** A protractor fan around [pivot]: ticks every 5 degrees from -[spanDeg] to +[spanDeg] (0 is straight down), numbers every 15, and a pointer at [angleDeg]. */
  fun DrawScope.protractor(pivot: Offset, radius: Float, spanDeg: Int, angleDeg: Float, tm: TextMeasurer, accent: Color) {
    val rect = Offset(pivot.x - radius, pivot.y - radius)
    drawArc(Color.White.copy(alpha = 0.16f), 90f - spanDeg, spanDeg * 2f, true, rect, Size(radius * 2, radius * 2))
    drawArc(Color.White.copy(alpha = 0.55f), 90f - spanDeg, spanDeg * 2f, false, rect, Size(radius * 2, radius * 2), style = Stroke(2f))
    var d = -spanDeg
    while (d <= spanDeg) {
      val a = d * PI / 180
      val long = d % 15 == 0
      val inner = radius - if (long) 22f else 12f
      drawLine(Color.White.copy(alpha = if (long) 0.9f else 0.55f), Offset(pivot.x + inner * sin(a).toFloat(), pivot.y + inner * cos(a).toFloat()), Offset(pivot.x + radius * sin(a).toFloat(), pivot.y + radius * cos(a).toFloat()), if (long) 3f else 1.6f)
      if (long && d != 0) {
        val lab = "${kotlin.math.abs(d)}°"
        val tr = (radius + 20f)
        drawText(tm, lab, Offset(pivot.x + tr * sin(a).toFloat() - 14f, pivot.y + tr * cos(a).toFloat() - 12f), TextStyle(fontSize = 11.sp, color = Color.White.copy(alpha = 0.9f), fontWeight = FontWeight.Bold))
      }
      d += 5
    }
    val ang = angleDeg.coerceIn(-spanDeg.toFloat(), spanDeg.toFloat()) * PI / 180
    drawLine(accent, pivot, Offset(pivot.x + radius * sin(ang).toFloat(), pivot.y + radius * cos(ang).toFloat()), 4f, StrokeCap.Round)
    drawCircle(accent, 7f, Offset(pivot.x + radius * sin(ang).toFloat(), pivot.y + radius * cos(ang).toFloat()))
  }

  /** A dotted plumb line straight down from [pivot], so the real vertical is easy to see. */
  fun DrawScope.plumb(pivot: Offset, length: Float) {
    drawLine(Color.White.copy(alpha = 0.55f), pivot, Offset(pivot.x, pivot.y + length), 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 11f)))
  }
}
