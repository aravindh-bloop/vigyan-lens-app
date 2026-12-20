package `in`.synacle.vigyanlens.platform.ar.overlay

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Colours for the Show & Learn overlay: a cool "scanner" teal, and a warm accent for what is being explained right now. */
internal object FanPalette {
  val scan = Color(0xFF3FE0C5)
  val found = Color(0xFF58CC02)
  val accent = Color(0xFFFFB020)
  val glass = Color(0xE61A2433)
  val ink = Color(0xFF1E2A3A)
  val air = Color(0xFF9FD3F5)
}

/** One label in the AR lesson: the point on the fan it names, and where its pill sits. Screen pixels. */
internal data class Callout(val index: Int, val name: String, val role: String, val point: Offset, val pillTopLeft: Offset, val pillSize: Size) {
  fun hit(p: Offset, slop: Float) =
    p.x in pillTopLeft.x - slop..pillTopLeft.x + pillSize.width + slop && p.y in pillTopLeft.y - slop..pillTopLeft.y + pillSize.height + slop
}

/** A part as the overlay needs it: name, role and its box in the pack's reference picture (fractions). */
internal data class ArPart(val name: String, val role: String, val x0: Float, val y0: Float, val x1: Float, val y1: Float)

/** One x-ray piece in pack units (y up); see content/showlearn. */
internal data class ArXray(val label: String, val shape: String, val x: Float, val y: Float, val w: Float, val h: Float, val color: Color, val spin: Boolean, val pulse: Boolean)

/**
 * Air particles pushed down by the blades. Pre-allocated (no per-frame allocation): each has a horizontal place across the blade disc and
 * a progress 0..1 down the stream.
 */
internal class AirParticles(private val n: Int = 48) {
  private val across = FloatArray(n) { ((it * 0.6180339f) % 1f) * 2f - 1f }
  private val progress = FloatArray(n) { (it * 0.37f) % 1f }
  private val speed = FloatArray(n) { 0.35f + ((it * 0.7548777f) % 1f) * 0.35f }

  fun step(dtS: Float, power: Float) {
    for (i in 0 until n) {
      progress[i] += dtS * speed[i] * power
      if (progress[i] > 1f) progress[i] -= 1f
    }
  }

  fun DrawScope.draw(center: Offset, radius: Float, tilt: Float, alpha: Float) {
    if (alpha <= 0f) return
    val top = center.y + radius * tilt * 0.6f
    val depth = radius * 1.7f
    for (i in 0 until n) {
      val p = progress[i]
      val x = center.x + across[i] * radius * (0.85f + p * 0.25f)
      val y = top + p * depth
      val a = alpha * (1f - p) * (if (p < 0.1f) p * 10f else 1f)
      val len = radius * 0.13f
      drawLine(FanPalette.air.copy(alpha = a * 0.9f), Offset(x, y - len), Offset(x, y), 3.2f, StrokeCap.Round)
      // a small arrowhead pointing down
      drawLine(FanPalette.air.copy(alpha = a), Offset(x, y), Offset(x - len * 0.28f, y - len * 0.3f), 2.4f, StrokeCap.Round)
      drawLine(FanPalette.air.copy(alpha = a), Offset(x, y), Offset(x + len * 0.28f, y - len * 0.3f), 2.4f, StrokeCap.Round)
    }
  }
}

internal object FanArt {
  /** Scanning brackets with a sweeping arc; teal while looking, green when found. [confidence] fills the ring. */
  fun DrawScope.reticle(center: Offset, r: Float, tS: Float, confidence: Float, found: Boolean) {
    val c = if (found) FanPalette.found else FanPalette.scan
    val arm = r * 0.32f
    for ((sx, sy) in listOf(-1f to -1f, 1f to -1f, -1f to 1f, 1f to 1f)) {
      val corner = Offset(center.x + sx * r, center.y + sy * r)
      drawLine(c, corner, corner + Offset(-sx * arm, 0f), 7f, StrokeCap.Round)
      drawLine(c, corner, corner + Offset(0f, -sy * arm), 7f, StrokeCap.Round)
    }
    val ring = r * 0.62f
    drawCircle(Color.White.copy(alpha = 0.25f), ring, center, style = Stroke(5f))
    drawArc(c, -90f, 360f * confidence.coerceIn(0f, 1f), false, center - Offset(ring, ring), Size(ring * 2, ring * 2), style = Stroke(9f, cap = StrokeCap.Round))
    if (!found) {
      val sweep = (tS * 160f) % 360f
      drawArc(c.copy(alpha = 0.55f), sweep, 42f, false, center - Offset(ring * 1.18f, ring * 1.18f), Size(ring * 2.36f, ring * 2.36f), style = Stroke(4f, cap = StrokeCap.Round))
    }
  }

  /** The "lesson is landing" pulse at the anchor, [p] 0..1. */
  fun DrawScope.landingPulse(center: Offset, r: Float, p: Float) {
    if (p !in 0f..1f) return
    drawCircle(FanPalette.scan.copy(alpha = (1f - p) * 0.8f), r * (0.3f + p * 1.2f), center, style = Stroke(6f * (1f - p) + 1f))
    drawCircle(FanPalette.scan.copy(alpha = (1f - p) * 0.25f), r * (0.3f + p * 1.2f), center)
  }

  /** Three translucent blades turning over the real fan, seen at an angle ([tilt] squashes the circle), with a hub. */
  fun DrawScope.ghostRotor(center: Offset, r: Float, angleDeg: Float, tilt: Float, alpha: Float, highlight: Boolean) {
    if (alpha <= 0f) return
    val edge = if (highlight) FanPalette.accent else Color.White
    drawOval(Color.White.copy(alpha = 0.10f * alpha), center - Offset(r, r * tilt), Size(r * 2, r * 2 * tilt))
    drawOval(edge.copy(alpha = 0.55f * alpha), center - Offset(r, r * tilt), Size(r * 2, r * 2 * tilt), style = Stroke(2.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))))
    for (k in 0 until 3) {
      val a0 = Math.toRadians((angleDeg + k * 120f).toDouble())
      val path = Path()
      val pts = listOf(-9.0 to 0.22f, -5.0 to 0.95f, 7.0 to 0.97f, 10.0 to 0.24f)
      pts.forEachIndexed { i, (dDeg, rr) ->
        val a = a0 + Math.toRadians(dDeg)
        val p = Offset(center.x + (cos(a) * r * rr).toFloat(), center.y + (sin(a) * r * rr * tilt).toFloat())
        if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
      }
      path.close()
      drawPath(path, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.42f * alpha), FanPalette.scan.copy(alpha = 0.22f * alpha))))
      drawPath(path, edge.copy(alpha = 0.85f * alpha), style = Stroke(2.5f))
    }
    drawOval(Color(0xFF6B7A8F).copy(alpha = 0.85f * alpha), center - Offset(r * 0.2f, r * 0.2f * tilt), Size(r * 0.4f, r * 0.4f * tilt))
    drawOval(Color.White.copy(alpha = 0.7f * alpha), center - Offset(r * 0.2f, r * 0.2f * tilt), Size(r * 0.4f, r * 0.4f * tilt), style = Stroke(2f))
  }

  /** A label: a dot on the part, a leader line, and a pill with the name. [appear] 0..1 grows it in. */
  fun DrawScope.callout(c: Callout, tm: TextMeasurer, appear: Float, highlight: Boolean, selected: Boolean) {
    if (appear <= 0f) return
    val a = appear.coerceIn(0f, 1f)
    val col = if (highlight || selected) FanPalette.accent else FanPalette.scan
    val pillMid = Offset(if (c.pillTopLeft.x > c.point.x) c.pillTopLeft.x else c.pillTopLeft.x + c.pillSize.width, c.pillTopLeft.y + c.pillSize.height / 2)
    val end = c.point + (pillMid - c.point) * a
    drawLine(col.copy(alpha = 0.9f * a), c.point, end, 3f, StrokeCap.Round)
    drawCircle(Color.White.copy(alpha = a), 9f, c.point)
    drawCircle(col.copy(alpha = a), 9f, c.point, style = Stroke(4f))
    if (highlight || selected) drawCircle(col.copy(alpha = 0.35f * a), 20f, c.point)
    if (a < 0.6f) return
    val pa = ((a - 0.6f) / 0.4f).coerceIn(0f, 1f)
    drawRoundRect(FanPalette.glass.copy(alpha = 0.92f * pa), c.pillTopLeft, c.pillSize, CornerRadius(c.pillSize.height / 2))
    drawRoundRect(col.copy(alpha = pa), c.pillTopLeft, c.pillSize, CornerRadius(c.pillSize.height / 2), style = Stroke(if (highlight || selected) 4f else 2.5f))
    val layout = tm.measure(c.name, TextStyle(fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color.White.copy(alpha = pa)))
    drawText(layout, topLeft = Offset(c.pillTopLeft.x + (c.pillSize.width - layout.size.width) / 2, c.pillTopLeft.y + (c.pillSize.height - layout.size.height) / 2))
  }

  /**
   * The inside of the motor, drawn as a side cut-away from the pack's x-ray parts (pack units, y up): cylinders and boxes as blocks,
   * a torus as its two cross-sections, a cone (moving air) pulsing. Spinning parts show moving stripes. Each distinct label is listed on the
   * right with a leader line to its first piece; [highlight] labels glow.
   */
  fun DrawScope.xrayPanel(topLeft: Offset, size: Size, parts: List<ArXray>, tS: Float, highlight: Set<String>, tm: TextMeasurer, appear: Float) {
    if (appear <= 0f || parts.isEmpty()) return
    val a = appear.coerceIn(0f, 1f)
    val tl = topLeft + Offset((1f - a) * 60f, 0f)
    drawRoundRect(FanPalette.glass.copy(alpha = 0.9f * a), tl, size, CornerRadius(28f))
    drawRoundRect(FanPalette.scan.copy(alpha = 0.8f * a), tl, size, CornerRadius(28f), style = Stroke(2.5f))
    val title = tm.measure("Inside the motor (cut-away)", TextStyle(fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = FanPalette.scan.copy(alpha = a)))
    drawText(title, topLeft = tl + Offset(22f, 16f))
    val drawW = size.width * 0.46f
    val area = Pair(tl + Offset(18f, 30f + title.size.height), Size(drawW, size.height - 48f - title.size.height))
    // Scale to the machine itself; the air cone is wide and would shrink everything, so it is drawn clipped instead.
    val body = parts.filter { it.shape != "cone" }.ifEmpty { parts }
    val minX = body.minOf { it.x - it.w / 2 }; val maxX = body.maxOf { it.x + it.w / 2 }
    val minY = body.minOf { it.y - it.h / 2 }; val maxY = body.maxOf { it.y + it.h / 2 }
    val sc = min(area.second.width / (maxX - minX), area.second.height / (maxY - minY))
    val ox = area.first.x + (area.second.width - (maxX - minX) * sc) / 2
    val oy = area.first.y + (area.second.height - (maxY - minY) * sc) / 2
    fun px(x: Float) = ox + (x - minX) * sc
    fun py(y: Float) = oy + (maxY - y) * sc
    val anchors = LinkedHashMap<String, Offset>()
    clipRect(tl.x, tl.y, tl.x + size.width, tl.y + size.height) {
      // air first, so the machine sits on top
      for (p in parts.sortedBy { if (it.shape == "cone") 0 else 1 }) {
        val glow = p.label in highlight
        val col = p.color.copy(alpha = a * (if (p.pulse) 0.35f + 0.25f * sin(tS * 4f) else 0.95f))
        val cx = px(p.x); val cy = py(p.y); val w = p.w * sc; val h = max(p.h * sc, 6f)
        when (p.shape) {
          "torus" -> {
            val ring = max(w * 0.16f, 8f)
            for (side in listOf(-1f, 1f)) drawRoundRect(col, Offset(cx + side * (w / 2 - ring / 2) - ring / 2, cy - h / 2), Size(ring, h), CornerRadius(ring / 2))
            if (p.spin) drawSpinStripes(Offset(cx - w / 2, cy - h / 2), Size(w, h), tS, a)
          }
          "cone" -> {
            val path = Path().apply { moveTo(cx - w / 2, cy - h / 2); lineTo(cx + w / 2, cy - h / 2); lineTo(cx, cy + h / 2); close() }
            drawPath(path, col)
          }
          "sphere" -> drawCircle(col, min(w, h) / 2, Offset(cx, cy))
          else -> {
            drawRoundRect(col, Offset(cx - w / 2, cy - h / 2), Size(w, h), CornerRadius(6f))
            if (p.label.contains("coil", ignoreCase = true)) for (k in 1..5) {
              val x = cx - w / 2 + w * k / 6f
              drawLine(Color(0xFF8A4F14).copy(alpha = a), Offset(x, cy - h / 2 + 3f), Offset(x, cy + h / 2 - 3f), 2.2f)
            }
            if (p.spin) drawSpinStripes(Offset(cx - w / 2, cy - h / 2), Size(w, h), tS, a)
          }
        }
        if (glow) drawRoundRect(FanPalette.accent.copy(alpha = a), Offset(cx - w / 2 - 4f, cy - h / 2 - 4f), Size(w + 8f, h + 8f), CornerRadius(8f), style = Stroke(3.5f))
        anchors.putIfAbsent(p.label, Offset(cx + (if (p.shape == "torus") w / 2 else 0f), cy))
      }
    }
    // labels on the right, one per distinct label, with leader lines
    val colX = tl.x + drawW + 34f
    val rows = anchors.entries.sortedBy { it.value.y }
    val rowH = (size.height - 40f - title.size.height) / max(rows.size, 1)
    rows.forEachIndexed { i, (label, at) ->
      val glow = label in highlight
      val y = tl.y + 30f + title.size.height + rowH * (i + 0.5f)
      val c = if (glow) FanPalette.accent else Color.White
      drawLine(c.copy(alpha = 0.6f * a), at, Offset(colX - 8f, y), 1.6f)
      drawCircle(parts.first { it.label == label }.color.copy(alpha = a), 7f, Offset(colX + 4f, y))
      val t = tm.measure(label, TextStyle(fontSize = 11.sp, fontWeight = if (glow) FontWeight.ExtraBold else FontWeight.SemiBold, color = c.copy(alpha = a)))
      drawText(t, topLeft = Offset(colX + 18f, y - t.size.height / 2))
    }
  }

  private fun DrawScope.drawSpinStripes(tl: Offset, s: Size, tS: Float, a: Float) {
    val step = 18f
    val shift = (tS * 90f) % step
    clipRect(tl.x, tl.y, tl.x + s.width, tl.y + s.height) {
      var x = tl.x - step + shift
      while (x < tl.x + s.width) {
        drawLine(Color.White.copy(alpha = 0.45f * a), Offset(x, tl.y), Offset(x + 6f, tl.y + s.height), 2.5f)
        x += step
      }
    }
  }

  /** Where each part's label goes: alternate left and right of the fan, spaced so pills never overlap, kept on screen. */
  fun layoutCallouts(parts: List<ArPart>, center: Offset, r: Float, vw: Float, vh: Float, tm: TextMeasurer, top: Float, bottom: Float): List<Callout> {
    if (parts.isEmpty()) return emptyList()
    val ref = parts.firstOrNull { it.name.contains("motor", ignoreCase = true) }?.let { Offset((it.x0 + it.x1) / 2, (it.y0 + it.y1) / 2) } ?: Offset(0.5f, 0.5f)
    val points = parts.mapIndexed { i, p ->
      val wide = p.x1 - p.x0 > 0.6f
      val px = if (wide) p.x0 + (p.x1 - p.x0) * 0.14f else (p.x0 + p.x1) / 2
      val py = (p.y0 + p.y1) / 2
      i to Offset(center.x + (px - ref.x) * 2f * r, center.y + (py - ref.y) * 2f * r)
    }
    val style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
    val sized = points.map { (i, pt) -> val m = tm.measure(parts[i].name, style); Triple(i, pt, Size(m.size.width + 36f, m.size.height + 18f)) }
    val left = mutableListOf<Triple<Int, Offset, Size>>(); val right = mutableListOf<Triple<Int, Offset, Size>>()
    sized.sortedBy { it.second.y }.forEachIndexed { k, s -> if ((s.second.x < center.x - r * 0.3f) || (k % 2 == 0 && s.second.x <= center.x + r * 0.3f)) left += s else right += s }
    val out = ArrayList<Callout>()
    for ((side, list) in listOf(-1 to left, 1 to right)) {
      var lastBottom = top
      for ((i, pt, sz) in list.sortedBy { it.second.y }) {
        val x = if (side < 0) min(center.x - r * 1.15f, pt.x - 40f) - sz.width else max(center.x + r * 1.15f, pt.x + 40f)
        val cx = x.coerceIn(10f, vw - sz.width - 10f)
        var y = (pt.y - sz.height / 2).coerceIn(top, bottom - sz.height)
        if (y < lastBottom + 10f) y = lastBottom + 10f
        lastBottom = y + sz.height
        out += Callout(i, parts[i].name, parts[i].role, pt, Offset(cx, y), sz)
      }
    }
    // A stack that ran past the bottom edge (many labels on one side) slides up as a whole, but never above the top.
    val bySide = out.groupBy { it.pillTopLeft.x < center.x }
    val fixed = ArrayList<Callout>()
    for ((_, list) in bySide) {
      val sorted = list.sortedBy { it.pillTopLeft.y }
      val overflow = sorted.last().let { it.pillTopLeft.y + it.pillSize.height - bottom }
      val shift = if (overflow > 0f) min(overflow, (sorted.first().pillTopLeft.y - top).coerceAtLeast(0f)) else 0f
      sorted.forEach { fixed += it.copy(pillTopLeft = it.pillTopLeft.copy(y = it.pillTopLeft.y - shift)) }
    }
    return fixed.sortedBy { it.index }
  }

  /** Which labels a step talks about: a part or x-ray label is lit when one of its words (4+ letters) appears in the step. */
  fun mentioned(step: String?, labels: List<String>): Set<String> {
    if (step.isNullOrBlank()) return emptySet()
    val s = step.lowercase()
    fun root(w: String) = w.lowercase().trimEnd('s').let { if (it.endsWith("e") && it.length > 4) it.dropLast(1) else it }
    return labels.filter { l -> Regex("[A-Za-z]+").findAll(l).map { root(it.value) }.any { it.length >= 4 && s.contains(it) } }.toSet()
  }

  /** Smooth 0..1 ease for the build-up animations. */
  fun ease(t: Float): Float { val x = t.coerceIn(0f, 1f); return 1f - (1f - x) * (1f - x) * (1f - x) }

  /** Angle helper kept here so the screen does not need maths imports. */
  fun spinDeg(tS: Float, rpmLike: Float) = (tS * rpmLike) % 360f

}
