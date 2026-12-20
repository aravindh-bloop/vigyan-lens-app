package `in`.synacle.vigyanlens.feature.lab.impl

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.synacle.vigyanlens.core.designsystem.api.VlColors
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

/** A graph description, drawn on screen by [AxisGraph] and into the PDF by [RecordPdf]: the same scales either way. */
internal data class GraphSpec(
  val title: String,
  val xLabel: String,
  val yLabel: String,
  val points: List<Pair<Float, Float>>,
  /** Slope of the best-fit line through the origin. */
  val slope: Float,
  /** For example "T = 2.01 √L". */
  val equation: String,
  val xDecimals: Int = 2,
  val yDecimals: Int = 2,
  /** Draw the curve T = k√x instead of a straight line (for T against L). */
  val curve: Boolean = false,
)

/** Tick positions that look like a school graph sheet: 1, 2, 5 times a power of ten, from 0 up to just past [max]. */
internal fun niceTicks(max: Float, target: Int = 5): List<Float> {
  if (max <= 0f || max.isNaN()) return listOf(0f, 1f)
  val raw = max / target
  val mag = 10.0.pow(floor(log10(raw.toDouble())))
  val f = raw / mag
  val step = ((if (f <= 1) 1.0 else if (f <= 2) 2.0 else if (f <= 5) 5.0 else 10.0) * mag).toFloat()
  val n = ceil(max / step).toInt().coerceAtLeast(1)
  return List(n + 1) { it * step }
}

internal fun fmtTick(v: Float, decimals: Int): String =
  if (abs(v - Math.round(v)) < 1e-4f && decimals == 0) "${Math.round(v)}" else String.format(java.util.Locale.US, "%.${decimals}f", v).trimEnd('0').trimEnd('.').ifEmpty { "0" }

private val Grid = Color(0xFFD7E3EE)
private val Axis = Color(0xFF1E2A3A)

@Composable
internal fun AxisGraph(g: GraphSpec, modifier: Modifier = Modifier, heightDp: Int = 280) {
  val tm = rememberTextMeasurer()
  Canvas(modifier.fillMaxWidth().height(heightDp.dp).clip(RoundedCornerShape(10.dp)).background(Color.White)) {
    drawAxisGraph(tm, g)
  }
}

private fun DrawScope.text(tm: TextMeasurer, s: String, at: Offset, size: Float = 11f, color: Color = Axis, bold: Boolean = false) =
  drawText(tm, s, at, TextStyle(fontSize = size.sp, color = color, fontWeight = if (bold) androidx.compose.ui.text.font.FontWeight.Bold else null))

private fun DrawScope.drawAxisGraph(tm: TextMeasurer, g: GraphSpec) {
  val left = 58.dp.toPx(); val right = 14.dp.toPx(); val top = 30.dp.toPx(); val bottom = 46.dp.toPx()
  val w = size.width - left - right; val h = size.height - top - bottom
  val xTicks = niceTicks((g.points.maxOfOrNull { it.first } ?: 1f) * 1.08f)
  val yTicks = niceTicks((g.points.maxOfOrNull { it.second } ?: 1f) * 1.12f)
  val xMax = xTicks.last(); val yMax = yTicks.last()
  fun px(x: Float) = left + x / xMax * w
  fun py(y: Float) = top + h - y / yMax * h
  // title
  text(tm, g.title, Offset(left, 6.dp.toPx()), 13f, bold = true)
  // minor grid (half steps) then major grid with tick labels
  for (i in 0 until xTicks.size - 1) drawLine(Grid.copy(alpha = 0.5f), Offset(px((xTicks[i] + xTicks[i + 1]) / 2), top), Offset(px((xTicks[i] + xTicks[i + 1]) / 2), top + h), 1f)
  for (i in 0 until yTicks.size - 1) drawLine(Grid.copy(alpha = 0.5f), Offset(left, py((yTicks[i] + yTicks[i + 1]) / 2)), Offset(left + w, py((yTicks[i] + yTicks[i + 1]) / 2)), 1f)
  xTicks.forEach { x ->
    drawLine(Grid, Offset(px(x), top), Offset(px(x), top + h), 2f)
    drawLine(Axis, Offset(px(x), top + h), Offset(px(x), top + h + 5.dp.toPx()), 3f)
    val label = fmtTick(x, g.xDecimals)
    text(tm, label, Offset(px(x) - label.length * 3.2.dp.toPx(), top + h + 7.dp.toPx()))
  }
  yTicks.forEach { y ->
    drawLine(Grid, Offset(left, py(y)), Offset(left + w, py(y)), 2f)
    drawLine(Axis, Offset(left - 5.dp.toPx(), py(y)), Offset(left, py(y)), 3f)
    val label = fmtTick(y, g.yDecimals)
    text(tm, label, Offset(left - 9.dp.toPx() - label.length * 6.2.dp.toPx(), py(y) - 8.dp.toPx()))
  }
  // axes
  drawLine(Axis, Offset(left, top + h), Offset(left + w, top + h), 4f, StrokeCap.Square)
  drawLine(Axis, Offset(left, top), Offset(left, top + h), 4f, StrokeCap.Square)
  // axis titles with units
  text(tm, g.xLabel, Offset(left + w / 2 - g.xLabel.length * 3.6.dp.toPx(), size.height - 20.dp.toPx()), 12f, bold = true)
  rotate(-90f, Offset(14.dp.toPx(), top + h / 2)) { text(tm, g.yLabel, Offset(14.dp.toPx() - g.yLabel.length * 3.4.dp.toPx(), top + h / 2 - 8.dp.toPx()), 12f, bold = true) }
  // best-fit line through the origin, clipped to the plot
  if (g.curve) {
    var prev: Offset? = null
    for (i in 0..80) {
      val x = xMax * i / 80f
      val y = g.slope * sqrt(x)
      if (y > yMax) break
      val o = Offset(px(x), py(y))
      prev?.let { drawLine(VlColors.SkyDeep, it, o, 6f, StrokeCap.Round) }
      prev = o
    }
  } else {
    val xEnd = minOf(xMax, yMax / g.slope)
    drawLine(VlColors.SkyDeep, Offset(px(0f), py(0f)), Offset(px(xEnd), py(g.slope * xEnd)), 6f, StrokeCap.Round)
  }
  // points with their values
  g.points.forEach { (x, y) ->
    val o = Offset(px(x), py(y))
    drawCircle(Axis, 11f, o); drawCircle(VlColors.Coral, 8f, o)
    val label = "(${fmtTick(x, g.xDecimals)}, ${fmtTick(y, g.yDecimals)})"
    text(tm, label, Offset(o.x + 8.dp.toPx(), o.y + 5.dp.toPx()), 10f, VlColors.Muted)
  }
  // equation chip
  text(tm, g.equation, Offset(left + 8.dp.toPx(), top + 6.dp.toPx()), 12f, VlColors.SkyDeep, bold = true)
}

/** One series inside a [MultiSeriesGraphSpec]. */
internal data class SeriesSpec(
  val label: String,
  val color: Color,
  val argb: Int,
  val points: List<Pair<Float, Float>>,
)

/** A multi-series graph (e.g. clarity % against breaths for 3 gases), drawn identically on screen and in PDF. */
internal data class MultiSeriesGraphSpec(
  val title: String,
  val xLabel: String,
  val yLabel: String,
  val series: List<SeriesSpec>,
  val xDecimals: Int = 0,
  val yDecimals: Int = 0,
  val yMaxFixed: Float? = null,
)

@Composable
internal fun MultiSeriesAxisGraph(g: MultiSeriesGraphSpec, modifier: Modifier = Modifier, heightDp: Int = 300) {
  val tm = rememberTextMeasurer()
  Canvas(modifier.fillMaxWidth().height(heightDp.dp).clip(RoundedCornerShape(10.dp)).background(Color.White)) {
    drawMultiSeriesGraph(tm, g)
  }
}

private fun DrawScope.drawMultiSeriesGraph(tm: TextMeasurer, g: MultiSeriesGraphSpec) {
  val left = 54.dp.toPx(); val right = 14.dp.toPx(); val top = 30.dp.toPx()
  val legendRows = g.series.size.coerceAtLeast(1)
  val legendH = legendRows * 16.dp.toPx() + 8.dp.toPx()
  val bottom = 46.dp.toPx() + legendH
  val w = size.width - left - right; val h = (size.height - top - bottom).coerceAtLeast(40f)
  val allPts = g.series.flatMap { it.points }
  val rawXMax = (allPts.maxOfOrNull { it.first } ?: 10f).coerceAtLeast(2f)
  val rawYMax = g.yMaxFixed ?: ((allPts.maxOfOrNull { it.second } ?: 100f) * 1.05f)
  val xTicks = niceTicks(rawXMax * 1.05f)
  val yTicks = niceTicks(rawYMax)
  val xMax = xTicks.last(); val yMax = yTicks.last()
  fun px(x: Float) = left + x / xMax * w
  fun py(y: Float) = top + h - y / yMax * h
  text(tm, g.title, Offset(left, 6.dp.toPx()), 13f, bold = true)
  xTicks.forEach { x ->
    drawLine(Grid, Offset(px(x), top), Offset(px(x), top + h), 2f)
    drawLine(Axis, Offset(px(x), top + h), Offset(px(x), top + h + 5.dp.toPx()), 3f)
    val label = fmtTick(x, g.xDecimals)
    text(tm, label, Offset(px(x) - label.length * 3.2.dp.toPx(), top + h + 7.dp.toPx()))
  }
  yTicks.forEach { y ->
    drawLine(Grid, Offset(left, py(y)), Offset(left + w, py(y)), 2f)
    drawLine(Axis, Offset(left - 5.dp.toPx(), py(y)), Offset(left, py(y)), 3f)
    val label = fmtTick(y, g.yDecimals)
    text(tm, label, Offset(left - 9.dp.toPx() - label.length * 6.2.dp.toPx(), py(y) - 8.dp.toPx()))
  }
  drawLine(Axis, Offset(left, top + h), Offset(left + w, top + h), 4f, StrokeCap.Square)
  drawLine(Axis, Offset(left, top), Offset(left, top + h), 4f, StrokeCap.Square)
  text(tm, g.xLabel, Offset(left + w / 2 - g.xLabel.length * 3.6.dp.toPx(), top + h + 24.dp.toPx()), 12f, bold = true)
  rotate(-90f, Offset(14.dp.toPx(), top + h / 2)) { text(tm, g.yLabel, Offset(14.dp.toPx() - g.yLabel.length * 3.4.dp.toPx(), top + h / 2 - 8.dp.toPx()), 12f, bold = true) }
  g.series.forEach { s ->
    val sorted = s.points.sortedBy { it.first }
    for (i in 1 until sorted.size) {
      drawLine(s.color, Offset(px(sorted[i - 1].first), py(sorted[i - 1].second)), Offset(px(sorted[i].first), py(sorted[i].second)), 5f, StrokeCap.Round)
    }
    sorted.forEach { (x, y) ->
      val o = Offset(px(x), py(y))
      drawCircle(Axis, 7f, o); drawCircle(s.color, 5f, o)
    }
  }
  var ly = top + h + 44.dp.toPx()
  g.series.forEach { s ->
    drawCircle(s.color, 5.dp.toPx(), Offset(left + 6.dp.toPx(), ly + 6.dp.toPx()))
    text(tm, s.label, Offset(left + 16.dp.toPx(), ly - 2.dp.toPx()), 11f, Axis, bold = true)
    ly += 16.dp.toPx()
  }
}
