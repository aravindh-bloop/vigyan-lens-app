package `in`.synacle.vigyanlens.feature.lab.impl

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import `in`.synacle.vigyanlens.core.designsystem.api.VlColors
import kotlin.math.cos
import kotlin.math.sin

/** Small, bounded vector scene. Paths, brushes and particle seeds are reused. */
internal class LimeBenchArt {
  private val flask = Path()
  private val water = Path()
  private val specks = FloatArray(96) { ((it * 37 + 13) % 101) / 101f }
  private val glass = Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.5f), Color.White.copy(alpha = 0.05f), Color.White.copy(alpha = 0.4f)))
  private val blue = Color(0xFF23576C)
  private val aqua = Color(0xFF79D0E0)
  private val thin = Stroke(2.5f)

  fun DrawScope.drawBench(
    touch: LimeTouchState, bench: LimeBenchState, fill: Float, milk: Float,
    settled: Float, pulse: Float, time: Float, tilt: Float, pouring: Boolean, accessory: Offset,
  ) {
    val w = size.width
    val h = size.height
    val cx = touch.beakerX * w
    val bottom = touch.beakerBottom * h
    val bw = w * 0.32f
    val bh = h * 0.46f
    val left = cx - bw / 2f
    val top = bottom - bh
    drawRect(Color(0xFFD7E6E9).copy(alpha = 0.7f), Offset(0f, h * 0.85f), Size(w, h * 0.15f))
    repeat(9) { i -> drawLine(Color.White.copy(alpha = 0.35f), Offset(i * w / 8f, h * 0.85f), Offset(i * w / 8f, h), 1f) }
    // Socket highlights explain where dragged accessories belong.
    if (touch.held == LimeTool.FLASK && bench.step == LimeBenchStep.POUR) {
      drawCircle(VlColors.Grass.copy(alpha = if (pouring) 0.45f else 0.15f), w * 0.08f, Offset(touch.pourTargetX * w, touch.pourTargetY * h))
      drawCircle(VlColors.GrassDeep, w * 0.08f, Offset(touch.pourTargetX * w, touch.pourTargetY * h), style = thin)
    }
    val cardX = if (bench.cardPlaced) cx else if (touch.held == LimeTool.CARD) accessory.x * w else w * 0.77f
    // Placed: a card larger than the beaker, centred on it, so the cross shows through the glass.
    val cardY = if (bench.cardPlaced) bottom - bh * 0.5f else if (touch.held == LimeTool.CARD) accessory.y * h else h * 0.17f
    val cw = if (bench.cardPlaced) bw * 1.15f else w * 0.18f
    drawRoundRect(Color.White, Offset(cardX - cw / 2f, cardY - cw / 2f), Size(cw, cw), CornerRadius(8f))
    drawRoundRect(blue.copy(alpha = 0.3f), Offset(cardX - cw / 2f, cardY - cw / 2f), Size(cw, cw), CornerRadius(8f), style = thin)
    val ca = if (bench.cardPlaced) (1f - milk * (1f - settled * 0.7f)).coerceIn(0.06f, 1f) else 1f
    val cr = cw * 0.19f
    drawLine(VlColors.Ink.copy(alpha = ca), Offset(cardX - cr, cardY - cr), Offset(cardX + cr, cardY + cr), w * 0.016f, StrokeCap.Round)
    drawLine(VlColors.Ink.copy(alpha = ca), Offset(cardX + cr, cardY - cr), Offset(cardX - cr, cardY + cr), w * 0.016f, StrokeCap.Round)

    drawOval(blue.copy(alpha = if (touch.held == LimeTool.BEAKER) 0.12f else 0.2f), Offset(left - 12f, h * 0.825f), Size(bw + 24f, h * 0.04f))
    if (touch.held == LimeTool.BEAKER || touch.held == LimeTool.STIR) drawRoundRect(VlColors.Grass.copy(alpha = 0.3f), Offset(left - 7f, top - 7f), Size(bw + 14f, bh + 14f), CornerRadius(18f), style = Stroke(7f))
    val liquidH = bh * fill
    val surface = bottom - liquidH
    if (liquidH > 2f) {
      water.reset()
      water.moveTo(left + 5f, surface)
      val wobble = if (touch.held == LimeTool.BEAKER || touch.held == LimeTool.STIR || pouring) sin(time * 8f) * h * 0.012f else 0f
      water.cubicTo(left + bw * 0.3f, surface + wobble, left + bw * 0.7f, surface - wobble, left + bw - 5f, surface)
      water.lineTo(left + bw - 5f, bottom - 3f)
      water.lineTo(left + 5f, bottom - 3f)
      water.close()
      drawPath(water, aqua.copy(alpha = 0.42f))
      drawPath(water, Color.White.copy(alpha = milk * (1f - settled * 0.65f)))
      drawLine(Color.White.copy(alpha = 0.9f), Offset(left + 7f, surface), Offset(left + bw - 7f, surface), 3f)
      repeat((milk * 48).toInt()) { i ->
        val swirl = if (touch.held == LimeTool.STIR) sin(time * 8f + i) * bw * 0.1f else 0f
        val x = (left + 10f + specks[i * 2] * (bw - 20f) + swirl).coerceIn(left + 8f, left + bw - 8f)
        val y = bottom - 7f - (1f - settled) * specks[i * 2 + 1] * (liquidH - 14f).coerceAtLeast(0f)
        drawCircle(Color.White, w * 0.004f, Offset(x, y))
      }
      if (settled * milk > 0f) drawRoundRect(Color.White, Offset(left + 5f, bottom - liquidH * settled * milk * 0.1f), Size(bw - 10f, liquidH * settled * milk * 0.1f), CornerRadius(4f))
    }
    val targetY = bottom - bh * LimeBenchState.TARGET_FILL
    drawLine(blue, Offset(left + bw * 0.7f, targetY), Offset(left + bw + 9f, targetY), 3f)
    repeat(4) { i ->
      val y = bottom - bh * (0.15f + i * 0.18f)
      drawLine(blue.copy(alpha = 0.45f), Offset(left + bw - 16f, y), Offset(left + bw - 5f, y), 2f)
    }
    val tubeX = if (bench.tubeInserted) cx - bw * 0.16f else if (touch.held == LimeTool.TUBE) accessory.x * w else w * 0.94f
    val tubeBottom = if (bench.tubeInserted) bottom - 15f else if (touch.held == LimeTool.TUBE) accessory.y * h + h * 0.13f else h * 0.52f
    drawLine(VlColors.Coral, Offset(tubeX - w * 0.03f, tubeBottom - bh * 0.94f), Offset(tubeX, tubeBottom), w * 0.014f, StrokeCap.Round)
    drawLine(Color.White.copy(alpha = 0.5f), Offset(tubeX - w * 0.03f + 2f, tubeBottom - bh * 0.94f), Offset(tubeX + 2f, tubeBottom), 2f)
    if (bench.tubeInserted && pulse > 0f) repeat(8) { i ->
      val p = (time * 1.2f + i / 8f) % 1f
      drawCircle(Color.White.copy(alpha = pulse), w * (0.006f + i % 3 * 0.002f), Offset(tubeX + sin(p * 8f + i) * bw * 0.08f, bottom - 17f - p * (liquidH - 22f)), style = thin)
    }
    if (touch.held == LimeTool.STIR) drawLine(blue, Offset(cx + bw * 0.25f, top - 10f), Offset(cx + sin(time * 7f) * bw * 0.15f, bottom - 17f), w * 0.012f, StrokeCap.Round)
    drawRoundRect(glass, Offset(left, top), Size(bw, bh), CornerRadius(12f))
    drawRoundRect(blue, Offset(left, top), Size(bw, bh), CornerRadius(12f), style = Stroke(3f))
    drawLine(blue, Offset(left - 5f, top), Offset(left + bw + 8f, top), 4f, StrokeCap.Round)
    drawLine(Color.White.copy(alpha = 0.9f), Offset(left + 10f, top + 15f), Offset(left + 10f, bottom - 12f), 4f, StrokeCap.Round)

    // Drop-target highlight, drawn on top of the glass so it is always visible while the step needs it.
    val needTube = bench.step == LimeBenchStep.TUBE && !bench.tubeInserted
    val needCard = bench.step == LimeBenchStep.CARD && !bench.cardPlaced
    if (needTube || needCard) {
      val glow = 0.55f + 0.35f * sin(time * 6f)
      val ring = VlColors.GrassDeep.copy(alpha = glow)
      if (needCard) {
        val s = touch.cardTargetHalfSize * 2f * w
        val c = Offset(touch.cardTargetX * w, touch.cardTargetY * h)
        drawRoundRect(VlColors.Grass.copy(alpha = 0.18f), Offset(c.x - s / 2f, c.y - s / 2f), Size(s, s), CornerRadius(12f))
        drawRoundRect(ring, Offset(c.x - s / 2f, c.y - s / 2f), Size(s, s), CornerRadius(12f), style = Stroke(5f))
      } else {
        val p = Offset(cx - bw * 0.16f, top)
        drawCircle(VlColors.Grass.copy(alpha = 0.3f), w * 0.045f, p)
        drawCircle(ring, w * 0.045f, p, style = Stroke(5f))
        drawCircle(VlColors.GrassDeep, w * 0.008f, p)
      }
    }

    val fx = touch.flaskX * w
    val fy = touch.flaskY * h
    val fw = w * 0.22f
    val fh = h * 0.32f
    if (touch.held == LimeTool.FLASK) drawCircle(VlColors.Grass.copy(alpha = 0.22f), fw * 0.75f, Offset(fx, fy))
    rotate(tilt, Offset(fx, fy)) {
      flask.reset()
      flask.moveTo(fx - fw * 0.13f, fy - fh * 0.55f)
      flask.lineTo(fx + fw * 0.13f, fy - fh * 0.55f)
      flask.lineTo(fx + fw * 0.13f, fy - fh * 0.15f)
      flask.lineTo(fx + fw * 0.5f, fy + fh * 0.45f)
      flask.lineTo(fx - fw * 0.5f, fy + fh * 0.45f)
      flask.lineTo(fx - fw * 0.13f, fy - fh * 0.15f)
      flask.close()
      drawPath(flask, glass)
      clipPath(flask) {
        drawRect(aqua.copy(alpha = 0.72f), Offset(fx - fw, fy + fh * (0.02f + fill * 0.45f)), Size(fw * 2f, fh))
      }
      drawPath(flask, blue, style = Stroke(3f))
      drawLine(blue, Offset(fx - fw * 0.17f, fy - fh * 0.55f), Offset(fx + fw * 0.17f, fy - fh * 0.55f), 4f, StrokeCap.Round)
    }
    if (pouring) {
      val radians = tilt * kotlin.math.PI.toFloat() / 180f
      val spout = Offset(fx + sin(radians) * fh * 0.55f, fy - cos(radians) * fh * 0.55f)
      drawLine(aqua.copy(alpha = 0.85f), spout, Offset(cx, surface + 5f), w * 0.012f, StrokeCap.Round)
      drawOval(Color.White.copy(alpha = 0.6f), Offset(cx - bw * 0.16f, surface - 3f), Size(bw * 0.32f, h * 0.016f), style = thin)
    }
    drawRoundRect(Color.White.copy(alpha = 0.9f), Offset(w * 0.04f, h * 0.88f), Size(w * 0.21f, h * 0.095f), CornerRadius(18f))
    drawRoundRect(blue.copy(alpha = 0.4f), Offset(w * 0.04f, h * 0.88f), Size(w * 0.21f, h * 0.095f), CornerRadius(18f), style = thin)
  }
}
