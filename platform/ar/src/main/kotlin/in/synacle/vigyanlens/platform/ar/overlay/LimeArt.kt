package `in`.synacle.vigyanlens.platform.ar.overlay

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.sin

/**
 * Pre-allocated particle system for calcium carbonate precipitate specks.
 * Zero per-frame allocations: call [update] and draw from [x], [y].
 */
internal class PrecipitateSystem(val capacity: Int = 56) {
  val x = FloatArray(capacity)
  val y = FloatArray(capacity)
  private val speed = FloatArray(capacity)
  private val phase = FloatArray(capacity)

  init {
    for (i in 0 until capacity) {
      x[i] = ((i * 41 + 13) % 100) / 100f
      y[i] = ((i * 67 + 29) % 100) / 100f
      speed[i] = 0.08f + ((i * 19) % 10) * 0.012f
      phase[i] = i * 0.7f
    }
  }

  /** Moves specks downward when still (settling) or swirls them back up when stirring. */
  fun update(dt: Float, stirring: Boolean, timeS: Float) {
    val clamped = dt.coerceIn(0f, 0.08f)
    for (i in 0 until capacity) {
      if (stirring) {
        y[i] = (y[i] - speed[i] * 2.2f * clamped + 0.06f * sin(timeS * 6f + phase[i]) * clamped).coerceIn(0.05f, 0.96f)
        x[i] = (x[i] + 0.35f * sin(timeS * 5f + phase[i]) * clamped).coerceIn(0.08f, 0.92f)
      } else {
        y[i] = (y[i] + speed[i] * clamped).coerceIn(0.05f, 0.97f)
      }
    }
  }

  fun resetSuspended() {
    for (i in 0 until capacity) {
      y[i] = ((i * 67 + 29) % 100) / 100f
    }
  }

  /** Average fraction of particles resting near the bottom (0 = suspended, 1 = settled layer). */
  fun settledFraction(): Float {
    var sum = 0f
    for (i in 0 until capacity) sum += y[i]
    return ((sum / capacity - 0.5f) * 2.1f).coerceIn(0f, 1f)
  }
}

/** 2D glass test tube, jug, and pouring stream art matching [PendulumArt]'s copper vs crystal palette. */
internal object LimeArt {
  fun DrawScope.glassTube(
    topLeft: Offset,
    width: Float,
    height: Float,
    fillFraction: Float,
    milkiness: Float,
    specks: PrecipitateSystem,
    accent: Color,
    bubbling: Boolean,
    timeS: Float,
  ) {
    val r = width / 2f
    val tubeRect = Size(width, height)
    // Soft shadow
    drawRoundRect(
      Color.Black.copy(alpha = 0.24f),
      topLeft + Offset(8f, 10f),
      tubeRect,
      CornerRadius(r),
    )
    // Glass interior tint
    drawRoundRect(
      Brush.horizontalGradient(
        listOf(Color.White.copy(alpha = 0.28f), Color(0xFFDCEEFF).copy(alpha = 0.14f), Color.White.copy(alpha = 0.26f)),
        topLeft.x,
        topLeft.x + width,
      ),
      topLeft,
      tubeRect,
      CornerRadius(r),
    )
    // Liquid column
    val f = fillFraction.coerceIn(0f, 0.86f)
    if (f > 0.02f) {
      val liqH = height * f
      val liqTop = topLeft.y + height - liqH
      val m = milkiness.coerceIn(0f, 1f)
      val settled = specks.settledFraction()
      drawRoundRect(
        Color(0xFFBFE4FF).copy(alpha = 0.62f),
        Offset(topLeft.x + 4f, liqTop),
        Size(width - 8f, liqH - 3f),
        CornerRadius(r * 0.88f),
      )
      if (m > 0.01f) {
        drawRoundRect(
          Color.White.copy(alpha = m * 0.85f * (1f - settled * 0.48f)),
          Offset(topLeft.x + 4f, liqTop),
          Size(width - 8f, liqH - 3f),
          CornerRadius(r * 0.88f),
        )
      }
      // Settled white layer at the rounded base
      if (m > 0.2f && settled > 0.08f) {
        val layerH = (liqH * 0.24f * settled * m).coerceAtLeast(6f)
        drawRoundRect(
          Color(0xFFFAF9F5).copy(alpha = 0.94f),
          Offset(topLeft.x + 6f, topLeft.y + height - layerH - 3f),
          Size(width - 12f, layerH),
          CornerRadius(r * 0.82f),
        )
      }
      // Precipitate specks from pre-allocated pool
      val count = (m * specks.capacity).toInt()
      for (i in 0 until count) {
        val px = topLeft.x + 10f + specks.x[i] * (width - 20f)
        val py = liqTop + 8f + specks.y[i] * (liqH - 18f).coerceAtLeast(4f)
        drawCircle(Color.White.copy(alpha = 0.92f), 3.4f, Offset(px, py))
      }
      // Water meniscus highlight
      drawLine(Color.White.copy(alpha = 0.9f), Offset(topLeft.x + 8f, liqTop + 2f), Offset(topLeft.x + width - 8f, liqTop + 2f), 3.2f, StrokeCap.Round)
      // Rising CO2 bubbles
      if (bubbling) {
        for (b in 0..4) {
          val p = (timeS * 0.85f + b * 0.2f) % 1f
          val bx = topLeft.x + width * 0.5f + sin(p * 7f + b) * (width * 0.20f)
          val by = topLeft.y + height - 16f - p * (liqH - 18f).coerceAtLeast(10f)
          drawCircle(Color.White.copy(alpha = 0.85f), 4f + b * 0.8f, Offset(bx, by), style = Stroke(2f))
        }
      }
    }
    // Outer glass stroke, lip rim, and specular highlight
    drawRoundRect(accent, topLeft, tubeRect, CornerRadius(r), style = Stroke(4.5f))
    drawRoundRect(Color.White.copy(alpha = 0.78f), topLeft + Offset(-5f, -5f), Size(width + 10f, 12f), CornerRadius(6f))
    drawRoundRect(accent, topLeft + Offset(-5f, -5f), Size(width + 10f, 12f), CornerRadius(6f), style = Stroke(3f))
    drawLine(Color.White.copy(alpha = 0.72f), Offset(topLeft.x + 12f, topLeft.y + 18f), Offset(topLeft.x + 12f, topLeft.y + height - 28f), 5.5f, StrokeCap.Round)
  }

  /** A small tilted lime-water jug the student can pinch and tilt to pour into the tubes. */
  fun DrawScope.limeJug(center: Offset, sizePx: Float, tiltDeg: Float, highlighted: Boolean) {
    rotate(tiltDeg, center) {
      val w = sizePx
      val h = sizePx * 1.1f
      val tl = Offset(center.x - w / 2f, center.y - h / 2f)
      drawRoundRect(Color.Black.copy(alpha = 0.22f), tl + Offset(5f, 7f), Size(w, h), CornerRadius(14f))
      drawRoundRect(Color(0xFFCDEAFF).copy(alpha = 0.75f), tl + Offset(4f, h * 0.35f), Size(w - 8f, h * 0.6f), CornerRadius(10f))
      val border = if (highlighted) Color(0xFF58CC02) else Palette.ink
      drawRoundRect(border, tl, Size(w, h), CornerRadius(14f), style = Stroke(if (highlighted) 6f else 4f))
      // Handle
      val handle = Path().apply {
        moveTo(tl.x + w, tl.y + h * 0.25f)
        cubicTo(tl.x + w * 1.45f, tl.y + h * 0.25f, tl.x + w * 1.45f, tl.y + h * 0.78f, tl.x + w, tl.y + h * 0.78f)
      }
      drawPath(handle, border, style = Stroke(5f, cap = StrokeCap.Round))
      // Spout on the left
      val spout = Path().apply {
        moveTo(tl.x, tl.y + 10f)
        lineTo(tl.x - 16f, tl.y)
        lineTo(tl.x, tl.y + 24f)
      }
      drawPath(spout, Color(0xFFDCEEFF))
      drawPath(spout, border, style = Stroke(3.5f))
    }
  }
}
