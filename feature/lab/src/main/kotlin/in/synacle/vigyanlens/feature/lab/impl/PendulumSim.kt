package `in`.synacle.vigyanlens.feature.lab.impl

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import `in`.synacle.vigyanlens.core.designsystem.api.VlColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Period of a small swing, T = 2π√(L/g). The simulations use the same formula as the lesson. */
internal fun periodOf(lengthM: Float, gravity: Float = 9.8f): Float = (2 * PI * sqrt(lengthM / gravity)).toFloat()

/**
 * A live pendulum that swings with the real physics of the lesson. [periodS] overrides the formula (for "your guess" pendulums);
 * [ghostPeriodS] draws a second, see-through pendulum on the same pivot so differences in timing drift visibly apart;
 * [showEnergy] draws the height and speed energy bars; [bobScale] makes the bob bigger or smaller (it never changes the period).
 */
@Composable
internal fun PendulumView(
  modifier: Modifier = Modifier,
  lengthM: Float = 0.5f,
  gravity: Float = 9.8f,
  amplitudeDeg: Float = 12f,
  periodS: Float? = null,
  bobScale: Float = 1f,
  color: Color = VlColors.Coral,
  ghostPeriodS: Float? = null,
  ghostColor: Color = VlColors.SkyDeep,
  showEnergy: Boolean = false,
  labels: Boolean = false,
  height: Dp = 220.dp,
) {
  var t by remember { mutableFloatStateOf(0f) }
  LaunchedEffect(Unit) {
    var last = 0L
    while (true) androidx.compose.runtime.withFrameNanos { n -> if (last != 0L) t += (n - last) / 1e9f; last = n }
  }
  val period = periodS ?: periodOf(lengthM, gravity)
  Canvas(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(18.dp)).background(Color(0xFFEAF6FF))) {
    val pivot = Offset(size.width / 2f, size.height * 0.1f)
    val len = size.height * (0.3f + 0.5f * (lengthM / 2f).coerceIn(0.05f, 1f))
    val amp = Math.toRadians(amplitudeDeg.toDouble())
    fun draw(per: Float, c: Color, alpha: Float) {
      val th = (amp * cos(2 * PI * t / per)).toFloat()
      val bob = Offset(pivot.x + len * sin(th), pivot.y + len * cos(th))
      drawLine(c.copy(alpha = alpha), pivot, bob, 5f, StrokeCap.Round)
      val r = 13.dp.toPx() * bobScale
      drawCircle(VlColors.Ink.copy(alpha = alpha), r + 3f, bob)
      drawCircle(c.copy(alpha = alpha), r, bob)
    }
    // support bar and the vertical dotted line
    drawLine(VlColors.Ink, Offset(pivot.x - 60f, pivot.y), Offset(pivot.x + 60f, pivot.y), 10f, StrokeCap.Round)
    for (i in 0 until 12) drawLine(VlColors.Muted.copy(alpha = 0.35f), Offset(pivot.x, pivot.y + i * len / 11f), Offset(pivot.x, pivot.y + i * len / 11f + len / 24f), 3f)
    ghostPeriodS?.let { draw(it, ghostColor, 0.55f) }
    draw(period, color, 1f)
    if (labels) {
      val p = androidx.compose.ui.graphics.Paint()
      drawCircle(VlColors.Sun, 9f, pivot)
    }
    if (showEnergy) {
      val th = (amp * cos(2 * PI * t / period)).toFloat()
      val pe = ((1 - cos(th)) / (1 - cos(amp.toFloat())).coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
      val ke = 1 - pe
      val bw = 26.dp.toPx(); val bh = size.height * 0.6f; val x0 = size.width - 3 * bw; val y0 = size.height * 0.2f
      drawRect(VlColors.Paper, Offset(x0, y0), androidx.compose.ui.geometry.Size(bw, bh))
      drawRect(VlColors.Paper, Offset(x0 + 1.4f * bw, y0), androidx.compose.ui.geometry.Size(bw, bh))
      drawRect(VlColors.Sun, Offset(x0, y0 + bh * (1 - pe)), androidx.compose.ui.geometry.Size(bw, bh * pe))
      drawRect(VlColors.Grass, Offset(x0 + 1.4f * bw, y0 + bh * (1 - ke)), androidx.compose.ui.geometry.Size(bw, bh * ke))
    }
  }
}
