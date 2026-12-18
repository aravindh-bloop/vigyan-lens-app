package `in`.synacle.vigyanlens.domain.experiments.api

import `in`.synacle.vigyanlens.core.common.api.Outcome

/** One row of the lab record: a result as the student saw it. */
data class LabRecordRow(val label: String, val value: String, val unit: String)

data class LabRecordQuiz(val question: String, val chosen: String?, val correct: String, val right: Boolean)

/** The student's lab record (QUIZ_RECORD phase), saved as JSON + a simple PDF. */
data class LabRecord(
  val experimentId: String,
  val title: String,
  val inputs: List<LabRecordRow>,
  val results: List<LabRecordRow>,
  val prediction: String?,
  val predictionCorrect: Boolean?,
  val quiz: List<LabRecordQuiz>,
  val score: Int,
  /** True when every quality gate passed for the measured result. */
  val trusted: Boolean,
)

/** Saves a [LabRecord]; returns the path of the PDF (the JSON sits next to it). BRAIN. */
interface LabRecordWriter {
  suspend fun write(record: LabRecord): Outcome<String>
}
