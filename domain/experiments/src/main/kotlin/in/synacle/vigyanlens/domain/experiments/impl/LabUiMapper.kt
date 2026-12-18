package `in`.synacle.vigyanlens.domain.experiments.impl

import `in`.synacle.vigyanlens.ai.router.api.Target
import `in`.synacle.vigyanlens.domain.experiments.api.AiSource
import `in`.synacle.vigyanlens.domain.experiments.api.CheckUi
import `in`.synacle.vigyanlens.domain.experiments.api.ExperimentSpec
import `in`.synacle.vigyanlens.domain.experiments.api.LessonContent
import `in`.synacle.vigyanlens.domain.experiments.api.InputFieldUi
import `in`.synacle.vigyanlens.domain.experiments.api.LabError
import `in`.synacle.vigyanlens.domain.experiments.api.LabStatus
import `in`.synacle.vigyanlens.domain.experiments.api.LabUiState
import `in`.synacle.vigyanlens.domain.experiments.api.MeasurementInput
import `in`.synacle.vigyanlens.domain.experiments.api.PhaseKind
import `in`.synacle.vigyanlens.domain.experiments.api.QuizQuestionUi
import `in`.synacle.vigyanlens.domain.experiments.api.QuizUi
import `in`.synacle.vigyanlens.domain.experiments.api.ResultUi
import `in`.synacle.vigyanlens.domain.experiments.api.RuntimeState

/** What the controller adds to a [RuntimeState] to make a [LabUiState]. */
internal data class LabExtras(
  val hasMeasurement: Boolean,
  val inputFields: List<MeasurementInput>,
  val hasGraph: Boolean,
  val speechMuted: Boolean,
  /** An error raised by the controller itself (bad length, spec load failure). */
  val localError: LabError? = null,
  /** A runtime error message the student already dismissed. */
  val dismissedRuntimeError: String? = null,
)

/** Pure mapping RuntimeState -> LabUiState: all wording, enabling rules and formatting live here, not in the UI. */
internal object LabUiMapper {
  private val PHASE_LABEL =
    mapOf(
      PhaseKind.HOOK to "Think",
      PhaseKind.PREDICT to "Predict",
      PhaseKind.SETUP to "Set up",
      PhaseKind.MEASURE to "Measure",
      PhaseKind.VISUALIZE to "See it",
      PhaseKind.ANALYZE to "Analyse",
      PhaseKind.COMPARE to "Compare",
      PhaseKind.APPLY to "Apply",
      PhaseKind.QUIZ_RECORD to "Quiz and record",
    )

  private val NOTES =
    mapOf(
      "estimates_disagree" to "The swing times did not agree well, so the result may be a little off.",
      "gates_failed" to "Some checks did not pass during a trial.",
    )

  fun loading(experimentId: String) = LabUiState(status = LabStatus.LOADING, experimentId = experimentId)

  fun failed(experimentId: String, message: String) = LabUiState(status = LabStatus.ERROR, experimentId = experimentId, error = LabError(message, retryable = true))

  fun map(spec: ExperimentSpec, rs: RuntimeState, x: LabExtras): LabUiState {
    val i = rs.phaseIndex.coerceIn(0, spec.phases.lastIndex)
    val phase = spec.phases[i]
    val text = ResultText(spec)
    val values = text.values(rs.result, rs.inputs)
    val measuring = phase.sensor != null && x.hasMeasurement && !rs.finished
    val checks = if (measuring) rs.gates.map { g -> CheckUi(g.id, g.label.ifBlank { g.id }, g.passed, g.detail, if (g.passed) "" else g.fix, g.blocking) } else emptyList()
    val last = i == spec.phases.lastIndex
    val quiz = if (phase.kind == PhaseKind.QUIZ_RECORD) quiz(spec, rs) else null

    val fields =
      if (x.inputFields.isEmpty() || phase.kind !in INPUT_PHASES) emptyList()
      else x.inputFields.map { f -> InputFieldUi(f.key, f.label, f.unit, rs.inputs[f.key], f.min, f.max) }

    val (nextEnabled, blocked) = nextRule(spec, rs, x, phase.kind, checks, quiz, fields)
    val ai = rs.aiLine
    val ranError = rs.error?.takeIf { it != x.dismissedRuntimeError }?.let { LabError(it, retryable = true) }

    return LabUiState(
      status = LabStatus.READY,
      experimentId = spec.id,
      title = spec.title,
      summary = spec.summary,
      phaseIndex = i,
      phaseCount = spec.phases.size,
      phase = phase.kind,
      phaseLabel = PHASE_LABEL.getValue(phase.kind),
      prompt = rs.prompt,
      explanation = rs.prewrittenLine.removePrefix(rs.prompt).trim(),
      prewrittenLine = rs.prewrittenLine,
      aiLine = ai?.text,
      aiSource = ai?.let { if (it.source == Target.CLOUD) AiSource.CLOUD else AiSource.DEVICE },
      askedQuestion = rs.question,
      aiStreaming = ai?.streaming == true,
      tutorLine = ai?.text?.takeIf { it.isNotEmpty() } ?: rs.prewrittenLine,
      steps = phase.steps,
      choices = phase.choices,
      selectedChoice = rs.prediction,
      predictionCorrect = rs.predictionCorrect.takeIf { phase.kind.ordinal >= PhaseKind.COMPARE.ordinal },
      correctChoice = rs.correctChoice.takeIf { phase.kind.ordinal >= PhaseKind.COMPARE.ordinal },
      inputs = fields,
      inputsEditable = fields.isNotEmpty() && phase.kind != PhaseKind.MEASURE,
      measuring = measuring,
      checks = checks,
      showGraph = measuring && x.hasGraph,
      results = spec.results.mapNotNull { r -> values[r.key]?.let { ResultUi(r.key, r.label, it, r.unit) } }.filter { rs.result != null && it.key in rs.result!!.values },
      resultTrusted = rs.result?.trusted,
      resultNotes = rs.result?.let { r -> (if (!r.trusted) listOf("Some checks did not pass, so treat these numbers with care.") else emptyList()) + r.notes.mapNotNull { NOTES[it] }.distinct() } ?: emptyList(),
      lesson = lessonOf(spec),
      quiz = quiz,
      finished = rs.finished,
      labRecordPath = rs.labRecordPath,
      canGoBack = i > 0 && !rs.finished,
      nextEnabled = nextEnabled && !rs.finished,
      nextBlockedReason = if (rs.finished) null else blocked,
      isLastPhase = last,
      canRetry = measuring,
      speechMuted = x.speechMuted,
      error = x.localError ?: ranError,
    )
  }

  private val INPUT_PHASES = setOf(PhaseKind.SETUP, PhaseKind.MEASURE, PhaseKind.APPLY)

  private fun quiz(spec: ExperimentSpec, rs: RuntimeState): QuizUi {
    val qs =
      spec.quiz.mapIndexed { qi, q ->
        val chosen = rs.quizAnswers[qi]
        QuizQuestionUi(qi, q.q, q.options, chosen, if (chosen != null) q.answer else null, if (chosen != null) q.explain else null)
      }
    return QuizUi(qs, qs.count { it.chosen != null }, rs.quizScore ?: 0, qs.all { it.chosen != null })
  }

  private fun nextRule(spec: ExperimentSpec, rs: RuntimeState, x: LabExtras, kind: PhaseKind, checks: List<CheckUi>, quiz: QuizUi?, fields: List<InputFieldUi>): Pair<Boolean, String?> {
    when (kind) {
      PhaseKind.PREDICT -> if (rs.prediction == null && spec.phases[rs.phaseIndex].choices.isNotEmpty()) return false to "Pick an answer first."
      PhaseKind.SETUP -> fields.firstOrNull { it.value == null }?.let { return false to "Type the ${it.label.lowercase()} first (${it.unit})." }
      PhaseKind.QUIZ_RECORD -> if (quiz != null && !quiz.allAnswered) return false to "Answer all the questions first."
      else -> Unit
    }
    if (spec.phases[rs.phaseIndex].sensor != null && x.hasMeasurement) {
      if (rs.error != null) return false to rs.error
      if (checks.isEmpty()) return false to "Waiting for the first readings."
      checks.firstOrNull { it.blocking && !it.passed }?.let { return false to it.fix.ifBlank { it.detail } }
    }
    return true to null
  }

  /** The teaching sections, or null when the spec has none. Shares the spec's lists (no copying). */
  internal fun lessonOf(spec: ExperimentSpec): LessonContent? =
    if (spec.concepts.isEmpty() && spec.formulas.isEmpty() && spec.practice.isEmpty()) null
    else
      LessonContent(
        spec.concepts, spec.formulas, spec.workedExamples, spec.misconceptions, spec.realLife, spec.practice, spec.glossary, spec.takeaways, spec.safety,
        reviewStatus = spec.review?.status ?: "draft",
      )
}
