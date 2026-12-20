package `in`.synacle.vigyanlens.feature.lab.impl

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import `in`.synacle.vigyanlens.domain.experiments.api.RecordUi
import java.io.File

/** Writes the school-style practical record as an A4 PDF in the app's cache (shared through the FileProvider). No network, no AI. */
internal object RecordPdf {
  private const val W = 595
  private const val H = 842
  private const val M = 40f

  fun write(
    context: Context,
    r: RecordUi,
    graphs: List<GraphSpec>,
    multiGraphs: List<MultiSeriesGraphSpec> = emptyList(),
    chemistryTable: Boolean = false,
  ): File {
    val doc = PdfDocument()
    val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(30, 42, 58); textSize = 11f }
    val bold = Paint(ink).apply { typeface = Typeface.DEFAULT_BOLD }
    val muted = Paint(ink).apply { color = Color.rgb(91, 107, 128) }
    val green = Paint(bold).apply { color = Color.rgb(63, 154, 0); textSize = 12f }
    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(30, 42, 58); strokeWidth = 1f; style = Paint.Style.STROKE }
    var pageNo = 0
    lateinit var page: PdfDocument.Page
    lateinit var c: Canvas
    var y = 0f
    fun open() {
      pageNo++
      page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
      c = page.canvas
      y = M + 6
      c.drawText("VIGYAN LENS · Practical record", M, 24f, muted)
      c.drawText("$pageNo", W - M - 8, H - 18f, muted)
    }
    fun close() = doc.finishPage(page)
    fun need(h: Float) { if (y + h > H - 36) { close(); open() } }
    fun wrap(text: String, p: Paint, width: Float): List<String> {
      val out = mutableListOf<String>(); var cur = ""
      for (word in text.split(' ')) {
        val t = if (cur.isEmpty()) word else "$cur $word"
        if (p.measureText(t) > width && cur.isNotEmpty()) { out += cur; cur = word } else cur = t
      }
      if (cur.isNotEmpty()) out += cur
      return out
    }
    fun para(text: String, p: Paint = ink, indent: Float = 0f) { wrap(text, p, W - 2 * M - indent).forEach { need(15f); c.drawText(it, M + indent, y + 11, p); y += 15f } ; y += 3 }
    fun heading(t: String) { need(30f); y += 6; c.drawText(t, M, y + 12, green); y += 16; c.drawLine(M, y, W - M, y, line); y += 8 }

    open()
    bold.textSize = 20f
    c.drawText(r.title, M, y + 20, bold); bold.textSize = 11f; y += 30
    c.drawText("Name: ______________________   Class: ________   Date: ${r.date}", M, y + 11, ink); y += 22
    heading("1. AIM"); para(r.aim)
    heading("2. APPARATUS"); para(r.apparatus)
    heading("3. THEORY"); para(r.theory)
    heading("4. PROCEDURE"); r.procedure.forEachIndexed { i, s -> para("${i + 1}. $s", indent = 6f) }
    if (r.observations.isNotEmpty()) {
      heading("5. OBSERVATIONS")
      val cols = if (chemistryTable) listOf("No.", "Gas", "Breaths", "Note") else listOf("No.", "L (cm)", "√L (√m)", "Swings", "T (s)", "T² (s²)")
      val widths = if (chemistryTable) floatArrayOf(0.09f, 0.45f, 0.22f, 0.24f) else FloatArray(cols.size) { 1f / cols.size }
      val totalW = W - 2 * M
      need(22f * (r.observations.size + 1))
      val top = y
      var cx = M
      cols.forEachIndexed { i, s -> c.drawText(s, cx + 4, y + 15, bold); cx += totalW * widths[i] }; y += 22
      r.observations.forEach { o ->
        val row = if (chemistryTable) {
          listOf("${o.no}", o.inputLabel, o.outputLabel, if (o.countedByHand) "by hand" else "camera+mic")
        } else {
          listOf("${o.no}", o.lengthCm, o.sqrtLength, "${o.swings}", o.period, o.periodSquared)
        }
        cx = M
        row.forEachIndexed { i, s -> c.drawText(s, cx + 4, y + 15, ink); cx += totalW * widths[i] }; y += 22
      }
      for (i in 0..r.observations.size + 1) c.drawLine(M, top + i * 22, W - M, top + i * 22, line)
      cx = M
      c.drawLine(cx, top, cx, y, line)
      widths.forEach { wf -> cx += totalW * wf; c.drawLine(cx, top, cx, y, line) }
      y += 6
      r.predictionLine?.let { para(it, muted) }
      val totalGraphs = graphs.size + multiGraphs.size
      graphs.forEachIndexed { i, g ->
        need(300f)
        heading("${6 + i}. GRAPH: ${g.title}")
        drawGraph(c, g, M, y, W - 2 * M, 250f); y += 262
      }
      multiGraphs.forEachIndexed { i, g ->
        need(320f)
        heading("${6 + graphs.size + i}. GRAPH: ${g.title}")
        drawMultiGraph(c, g, M, y, W - 2 * M, 270f); y += 282
      }
      heading("${6 + totalGraphs}. ${if (chemistryTable) "EQUATION CHECK" else "CALCULATION"}"); r.calculation.forEach { para(it) }
      r.result?.let { heading("${7 + totalGraphs}. RESULT"); para(it, bold) }
    }
    heading("PRECAUTIONS AND SOURCES OF ERROR"); (r.precautions + r.sourcesOfError).forEach { para("•  $it", indent = 4f) }
    close()
    val dir = File(context.cacheDir, "records").apply { mkdirs() }
    val out = File(dir, "lab-record-${r.date.replace(' ', '-')}.pdf")
    out.outputStream().use { doc.writeTo(it) }
    doc.close()
    return out
  }

  /** The same scales as [AxisGraph]: nice ticks, grid, labelled axes with units, value labels, best-fit line and its equation. */
  private fun drawGraph(c: Canvas, g: GraphSpec, x0: Float, y0: Float, w0: Float, h0: Float) {
    val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(30, 42, 58); textSize = 9f; strokeWidth = 1.6f }
    val grid = Paint().apply { color = Color.rgb(215, 227, 238); strokeWidth = 1f }
    val left = x0 + 44; val top = y0 + 6; val w = w0 - 56; val h = h0 - 46
    val xt = niceTicks((g.points.maxOfOrNull { it.first } ?: 1f) * 1.08f); val yt = niceTicks((g.points.maxOfOrNull { it.second } ?: 1f) * 1.12f)
    val xm = xt.last(); val ym = yt.last()
    fun px(x: Float) = left + x / xm * w
    fun py(y: Float) = top + h - y / ym * h
    xt.forEach { x -> c.drawLine(px(x), top, px(x), top + h, grid); c.drawLine(px(x), top + h, px(x), top + h + 4, ink); c.drawText(fmtTick(x, g.xDecimals), px(x) - 8, top + h + 14, ink) }
    yt.forEach { y -> c.drawLine(left, py(y), left + w, py(y), grid); c.drawLine(left - 4, py(y), left, py(y), ink); val s = fmtTick(y, g.yDecimals); c.drawText(s, left - 8 - ink.measureText(s), py(y) + 3, ink) }
    c.drawLine(left, top + h, left + w, top + h, ink); c.drawLine(left, top, left, top + h, ink)
    val lab = Paint(ink).apply { typeface = Typeface.DEFAULT_BOLD; textSize = 10f }
    c.drawText(g.xLabel, left + w / 2 - lab.measureText(g.xLabel) / 2, y0 + h0 - 8, lab)
    c.save(); c.rotate(-90f, x0 + 8, top + h / 2); c.drawText(g.yLabel, x0 + 8 - lab.measureText(g.yLabel) / 2, top + h / 2, lab); c.restore()
    val xe = minOf(xm, ym / g.slope)
    c.drawLine(px(0f), py(0f), px(xe), py(g.slope * xe), Paint(ink).apply { color = Color.rgb(30, 136, 229); strokeWidth = 2.6f })
    g.points.forEach { (x, y) ->
      c.drawCircle(px(x), py(y), 4.5f, Paint(ink).apply { color = Color.rgb(255, 122, 89); style = Paint.Style.FILL })
      c.drawCircle(px(x), py(y), 4.5f, Paint(ink).apply { style = Paint.Style.STROKE })
      c.drawText("(${fmtTick(x, g.xDecimals)}, ${fmtTick(y, g.yDecimals)})", px(x) + 6, py(y) + 12, Paint(ink).apply { color = Color.rgb(91, 107, 128) })
    }
    c.drawText(g.equation, left + 8, top + 14, Paint(lab).apply { color = Color.rgb(30, 136, 229) })
  }

  private fun drawMultiGraph(c: Canvas, g: MultiSeriesGraphSpec, x0: Float, y0: Float, w0: Float, h0: Float) {
    val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(30, 42, 58); textSize = 9f; strokeWidth = 1.6f }
    val grid = Paint().apply { color = Color.rgb(215, 227, 238); strokeWidth = 1f }
    val legendH = g.series.size.coerceAtLeast(1) * 14f + 6f
    val left = x0 + 44; val top = y0 + 6; val w = w0 - 56; val h = h0 - 46 - legendH
    val allPts = g.series.flatMap { it.points }
    val xt = niceTicks((allPts.maxOfOrNull { it.first } ?: 10f).coerceAtLeast(2f) * 1.05f)
    val yt = niceTicks(g.yMaxFixed ?: ((allPts.maxOfOrNull { it.second } ?: 100f) * 1.05f))
    val xm = xt.last(); val ym = yt.last()
    fun px(x: Float) = left + x / xm * w
    fun py(y: Float) = top + h - y / ym * h
    xt.forEach { x -> c.drawLine(px(x), top, px(x), top + h, grid); c.drawLine(px(x), top + h, px(x), top + h + 4, ink); c.drawText(fmtTick(x, g.xDecimals), px(x) - 6, top + h + 14, ink) }
    yt.forEach { y -> c.drawLine(left, py(y), left + w, py(y), grid); c.drawLine(left - 4, py(y), left, py(y), ink); val s = fmtTick(y, g.yDecimals); c.drawText(s, left - 8 - ink.measureText(s), py(y) + 3, ink) }
    c.drawLine(left, top + h, left + w, top + h, ink); c.drawLine(left, top, left + w, top + h, Paint().apply { alpha = 0 })
    c.drawLine(left, top, left, top + h, ink)
    val lab = Paint(ink).apply { typeface = Typeface.DEFAULT_BOLD; textSize = 10f }
    c.drawText(g.xLabel, left + w / 2 - lab.measureText(g.xLabel) / 2, top + h + 28, lab)
    c.save(); c.rotate(-90f, x0 + 8, top + h / 2); c.drawText(g.yLabel, x0 + 8 - lab.measureText(g.yLabel) / 2, top + h / 2, lab); c.restore()
    g.series.forEach { s ->
      val lineP = Paint(ink).apply { color = s.argb; strokeWidth = 2.4f; style = Paint.Style.STROKE }
      val fillP = Paint(ink).apply { color = s.argb; style = Paint.Style.FILL }
      val sorted = s.points.sortedBy { it.first }
      for (i in 1 until sorted.size) {
        c.drawLine(px(sorted[i - 1].first), py(sorted[i - 1].second), px(sorted[i].first), py(sorted[i].second), lineP)
      }
      sorted.forEach { (x, y) ->
        c.drawCircle(px(x), py(y), 3.5f, fillP)
        c.drawCircle(px(x), py(y), 3.5f, Paint(ink).apply { style = Paint.Style.STROKE; strokeWidth = 0.8f })
      }
    }
    var ly = top + h + 44f
    g.series.forEach { s ->
      c.drawCircle(left + 6, ly - 3, 4f, Paint(ink).apply { color = s.argb; style = Paint.Style.FILL })
      c.drawText(s.label, left + 16, ly, lab)
      ly += 14f
    }
  }
}
