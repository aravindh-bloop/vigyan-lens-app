package `in`.synacle.vigyanlens.domain.experiments.impl

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.synacle.vigyanlens.core.common.api.AppDispatchers
import `in`.synacle.vigyanlens.core.common.api.AppError
import `in`.synacle.vigyanlens.core.common.api.Outcome
import `in`.synacle.vigyanlens.domain.experiments.api.LabRecord
import `in`.synacle.vigyanlens.domain.experiments.api.LabRecordWriter
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Writes `files/records/<id>-<time>.json` and a one-page A4 `.pdf` next to it. Stays on the phone. */
internal class AndroidLabRecordWriter
@Inject
constructor(@ApplicationContext private val context: Context, private val dispatchers: AppDispatchers) : LabRecordWriter {
  override suspend fun write(record: LabRecord): Outcome<String> =
    withContext(dispatchers.io) {
      try {
        val dir = File(context.filesDir, "records").apply { mkdirs() }
        val now = Date()
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(now)
        val base = File(dir, "${record.experimentId}-$stamp")
        File("${base.path}.json").writeText(json(record, now).toString())
        val pdf = File("${base.path}.pdf")
        writePdf(record, now, pdf)
        Outcome.Ok(pdf.absolutePath)
      } catch (e: Exception) {
        Outcome.Err(AppError.Unknown("could not save the lab record: ${e.message}"))
      }
    }

  private fun json(r: LabRecord, at: Date) = buildJsonObject {
    put("experimentId", r.experimentId)
    put("title", r.title)
    put("savedAt", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).format(at))
    put("inputs", buildJsonArray { r.inputs.forEach { add(buildJsonObject { put("label", it.label); put("value", it.value); put("unit", it.unit) }) } })
    put("results", buildJsonArray { r.results.forEach { add(buildJsonObject { put("label", it.label); put("value", it.value); put("unit", it.unit) }) } })
    r.prediction?.let { put("prediction", it) }
    r.predictionCorrect?.let { put("predictionCorrect", it) }
    put("quiz", buildJsonArray { r.quiz.forEach { add(buildJsonObject { put("question", it.question); it.chosen?.let { c -> put("chosen", c) }; put("correct", it.correct); put("right", it.right) }) } })
    put("score", r.score)
    put("trusted", r.trusted)
  }

  private fun writePdf(r: LabRecord, at: Date, out: File) {
    val doc = PdfDocument()
    val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
    val c = page.canvas
    val title = Paint().apply { textSize = 20f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }
    val head = Paint().apply { textSize = 13f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }
    val body = Paint().apply { textSize = 11f; isAntiAlias = true }
    var y = 56f
    fun line(text: String, p: Paint = body, gap: Float = 16f) {
      if (y > 800f) return // one page; the JSON holds everything
      c.drawText(text.take(95), 48f, y, p)
      y += gap
    }
    line("VIGYAN LENS lab record: ${r.title}", title, 28f)
    line(SimpleDateFormat("d MMM yyyy, HH:mm", Locale.US).format(at), body, 24f)
    if (r.inputs.isNotEmpty()) {
      line("What you set", head, 18f)
      r.inputs.forEach { line("${it.label}: ${it.value} ${it.unit}".trim()) }
      y += 8f
    }
    line("Results (measured by the app)", head, 18f)
    if (r.results.isEmpty()) line("No result recorded.")
    r.results.forEach { line("${it.label}: ${it.value} ${it.unit}".trim()) }
    if (!r.trusted) line("Note: some quality checks did not pass, so treat these numbers with care.")
    y += 8f
    r.prediction?.let {
      line("Your prediction", head, 18f)
      line(it + when (r.predictionCorrect) { true -> "  (correct)"; false -> "  (not quite)"; null -> "" })
      y += 8f
    }
    line("Quiz: ${r.score} of ${r.quiz.size}", head, 18f)
    r.quiz.forEachIndexed { i, q ->
      line("${i + 1}. ${q.question}")
      line("    Your answer: ${q.chosen ?: "-"}${if (q.right) "  (right)" else "   Right answer: ${q.correct}"}")
    }
    doc.finishPage(page)
    out.outputStream().use { doc.writeTo(it) }
    doc.close()
  }
}
