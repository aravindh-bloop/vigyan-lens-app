package `in`.synacle.vigyanlens.domain.experiments.journey

import `in`.synacle.vigyanlens.domain.experiments.api.CurveSeriesUi
import `in`.synacle.vigyanlens.domain.experiments.api.DirectionUi
import `in`.synacle.vigyanlens.domain.experiments.api.ExperimentKind
import `in`.synacle.vigyanlens.domain.experiments.api.ExperimentSpec
import `in`.synacle.vigyanlens.domain.experiments.api.FitUi
import `in`.synacle.vigyanlens.domain.experiments.api.GraphPoint
import `in`.synacle.vigyanlens.domain.experiments.api.GuessVerdict
import `in`.synacle.vigyanlens.domain.experiments.api.InputKind
import `in`.synacle.vigyanlens.domain.experiments.api.JourneyUiState
import `in`.synacle.vigyanlens.domain.experiments.api.LabStatus
import `in`.synacle.vigyanlens.domain.experiments.api.LessonContent
import `in`.synacle.vigyanlens.domain.experiments.api.PredictionUi
import `in`.synacle.vigyanlens.domain.experiments.api.QuizQuestionUi
import `in`.synacle.vigyanlens.domain.experiments.api.QuizUi
import `in`.synacle.vigyanlens.domain.experiments.api.WhyUi
import `in`.synacle.vigyanlens.domain.experiments.api.RecordUi
import `in`.synacle.vigyanlens.domain.experiments.api.SeriesPoint
import `in`.synacle.vigyanlens.domain.experiments.api.StageKind
import `in`.synacle.vigyanlens.domain.experiments.api.StageStatus
import `in`.synacle.vigyanlens.domain.experiments.api.StageUi
import `in`.synacle.vigyanlens.domain.experiments.api.Subject
import `in`.synacle.vigyanlens.domain.experiments.api.TrialUi
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.serialization.Serializable

@Serializable data class SavedPoint(val x: Float, val y: Float)

@Serializable
data class Trial(
  val lengthM: Double = 0.0,
  val periodS: Double = 0.0,
  val swings: Int = 0,
  val uncertaintyS: Double = 0.0,
  // Chemistry (categorical input + clarity curve) fields; empty for Pendulum.
  val inputLabel: String = "",
  val breaths: Int = 0,
  val noChange: Boolean = false,
  val countedByHand: Boolean = false,
  val curve: List<SavedPoint> = emptyList(),
)

/** Everything the student has done in a chapter; this is what is saved between visits. */
@Serializable
data class JourneyProgress(
  val done: Set<String> = emptySet(),
  val direction: Int? = null,
  val guessS: Double? = null,
  val trials: List<Trial> = emptyList(),
  val quiz: Map<Int, Int> = emptyMap(),
  /** Index of a saved trial the student chose to measure again; the next good trial replaces it. */
  val redoIndex: Int? = null,
)

/** T = k √L through the origin, g = 4π²/k². Pure maths, no AI. */
object LengthSweep {
  data class Fit(val k: Double, val rSquared: Double, val g: Double, val errorPercent: Double, val warning: String?) {
    val trusted: Boolean get() = warning == null
  }

  const val G_REFERENCE = 9.8

  fun fit(trials: List<Trial>): Fit? {
    if (trials.size < 2) return null
    val x = trials.map { sqrt(it.lengthM) }
    val y = trials.map { it.periodS }
    val sxx = x.sumOf { it * it }
    if (sxx <= 0.0) return null
    val k = x.indices.sumOf { x[it] * y[it] } / sxx
    if (k <= 0.0) return null
    val mean = y.average()
    val ssTot = y.sumOf { (it - mean) * (it - mean) }
    val ssRes = x.indices.sumOf { (y[it] - k * x[it]).let { r -> r * r } }
    val r2 = if (ssTot <= 1e-12) 0.0 else 1.0 - ssRes / ssTot
    val g = 4 * PI * PI / (k * k)
    val err = abs(g - G_REFERENCE) / G_REFERENCE * 100
    val spreadT = (y.max() - y.min()) / mean
    val spreadX = (x.max() - x.min()) / x.average()
    val warning =
      when {
        spreadX > 0.25 && spreadT < 0.05 ->
          "The periods are almost the same, but the lengths were different. Check that you changed the string length between trials, then measure again."
        r2 < 0.9 -> "The points do not lie close to a straight line. Keep the swing small and still, measure the lengths again, and repeat the trials that look odd."
        err > 15 -> "Your g is more than 15% away from 9.8 m/s^2. Check the string lengths (to the middle of the phone) and keep the swing under 15 degrees."
        else -> null
      }
    return Fit(k, r2, g, err, warning)
  }
}

object PeriodGuess {
  fun verdict(guess: Double, expected: Double, tolerancePct: Double): GuessVerdict =
    when {
      abs(guess - expected) / expected * 100 <= tolerancePct -> GuessVerdict.CLOSE
      guess > expected -> GuessVerdict.TOO_HIGH
      else -> GuessVerdict.TOO_LOW
    }
}

/** Pure rules and text for the chapter hub, the fit and the lab record. No Android, no clock (the date is passed in). */
object JourneyEngine {
  private val DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)
  private fun f(v: Double, d: Int) = String.format(Locale.US, "%.${d}f", v)

  // ---- rules ----

  /** Index of the first stage not yet done (the "current" one), or the stage count when all are done. */
  fun currentIndex(progress: JourneyProgress): Int = StageKind.entries.indexOfFirst { it.name !in progress.done }.let { if (it < 0) StageKind.entries.size else it }

  fun isOpenable(progress: JourneyProgress, kind: StageKind): Boolean = kind.ordinal <= currentIndex(progress)

  /** What a stage needs before it can be ticked. */
  fun canComplete(spec: ExperimentSpec, progress: JourneyProgress, kind: StageKind): Boolean =
    isOpenable(progress, kind) &&
      when (kind) {
        StageKind.PREDICT -> progress.direction != null && progress.guessS != null
        StageKind.MEASURE, StageKind.DISCOVER, StageKind.WHY, StageKind.RECORD -> progress.trials.size >= trialCount(spec)
        else -> true
      }

  fun kind(spec: ExperimentSpec): ExperimentKind =
    if (spec.measurement == "LimeWaterMeasurement" || spec.subject == Subject.CHEMISTRY) ExperimentKind.LIME_WATER
    else ExperimentKind.PENDULUM

  fun trialCount(spec: ExperimentSpec): Int =
    spec.trialInputs?.values?.size?.takeIf { it > 0 } ?: spec.trialLengthsCm.size.takeIf { it > 0 } ?: 3

  fun complete(spec: ExperimentSpec, progress: JourneyProgress, kind: StageKind) =
    if (canComplete(spec, progress, kind)) progress.copy(done = progress.done + kind.name) else progress

  /** Opening a view-only stage ticks it (Learn always; Why and Record once the numbers exist). */
  fun open(spec: ExperimentSpec, progress: JourneyProgress, kind: StageKind): JourneyProgress =
    if (!isOpenable(progress, kind)) progress
    else if (kind == StageKind.LEARN || kind == StageKind.WHY || kind == StageKind.RECORD) complete(spec, progress, kind)
    else if (kind == StageKind.DISCOVER) complete(spec, progress, kind)
    else progress

  fun withQuizAnswer(spec: ExperimentSpec, progress: JourneyProgress, question: Int, choice: Int): JourneyProgress {
    val q = spec.quiz.getOrNull(question) ?: return progress
    if (choice !in q.options.indices || question in progress.quiz || !isOpenable(progress, StageKind.QUIZ)) return progress
    val next = progress.copy(quiz = progress.quiz + (question to choice))
    return if (next.quiz.size == spec.quiz.size) complete(spec, next, StageKind.QUIZ) else next
  }

  fun withTrial(spec: ExperimentSpec, progress: JourneyProgress, t: Trial): JourneyProgress =
    when {
      t.periodS <= 0.0 || t.lengthM <= 0.0 -> progress
      progress.redoIndex != null && progress.redoIndex in progress.trials.indices ->
        progress.copy(trials = progress.trials.toMutableList().also { it[progress.redoIndex] = t }, redoIndex = null)
      progress.trials.size >= trialCount(spec) -> progress
      else -> progress.copy(trials = progress.trials + t)
    }

  /** Chemistry trial save: supports NO_CHANGE control trials and redo replacement. */
  fun withChemistryTrial(spec: ExperimentSpec, progress: JourneyProgress, t: Trial): JourneyProgress =
    when {
      t.inputLabel.isBlank() || t.breaths < 0 -> progress
      !t.noChange && t.breaths == 0 -> progress
      progress.redoIndex != null && progress.redoIndex in progress.trials.indices ->
        progress.copy(trials = progress.trials.toMutableList().also { it[progress.redoIndex] = t }, redoIndex = null)
      progress.trials.size >= trialCount(spec) -> progress
      else -> progress.copy(trials = progress.trials + t)
    }

  /** Marks trial [index] (0-based) to be measured again, or cancels with null. */
  fun withRedo(progress: JourneyProgress, index: Int?): JourneyProgress =
    if (index == null) progress.copy(redoIndex = null) else if (index in progress.trials.indices) progress.copy(redoIndex = index) else progress

  fun withGuess(spec: ExperimentSpec, progress: JourneyProgress, s: Double): JourneyProgress {
    val p = spec.predictions?.period
    val v = spec.predictions?.value
    val min = p?.min ?: v?.min ?: return progress
    val max = p?.max ?: v?.max ?: return progress
    return if (s.isNaN() || s < min || s > max) progress else progress.copy(guessS = s)
  }

  // ---- state ----

  fun state(spec: ExperimentSpec, progress: JourneyProgress, today: LocalDate): JourneyUiState {
    val expKind = kind(spec)
    val cur = currentIndex(progress)
    val stages =
      StageKind.entries.mapIndexed { i, kind ->
        val s = spec.journey.getOrNull(i)
        StageUi(
          kind, i + 1, s?.title ?: kind.name.lowercase().replaceFirstChar { it.uppercase() }, s?.subtitle.orEmpty(),
          when {
            kind.name in progress.done -> StageStatus.DONE
            i == cur -> StageStatus.CURRENT
            i < cur -> StageStatus.AVAILABLE
            else -> StageStatus.LOCKED
          },
        )
      }
    val current = StageKind.entries.getOrNull(cur)
    val lengths = spec.trialLengthsCm.map { it.toInt() }
    val inputLabels = spec.trialInputs?.values ?: lengths.map { "$it cm" }
    val fit = if (expKind == ExperimentKind.PENDULUM && progress.trials.size >= trialCount(spec)) LengthSweep.fit(progress.trials) else null
    val trials = progress.trials.mapIndexed { i, t -> trialUi(expKind, i + 1, t) }
    val curves = if (expKind == ExperimentKind.LIME_WATER) progress.trials.map { t -> CurveSeriesUi(t.inputLabel, t.curve.map { SeriesPoint(it.x, it.y) }) } else emptyList()
    val periodQ = spec.predictions?.period
    val valueQ = spec.predictions?.value
    val nextIdx = progress.redoIndex ?: progress.trials.size
    return JourneyUiState(
      status = LabStatus.READY,
      kind = expKind,
      experimentId = spec.id,
      title = spec.title,
      summary = spec.summary,
      chapter = spec.chapter,
      chips = chips(spec),
      progress = progress.done.size / StageKind.entries.size.toFloat(),
      stages = stages,
      current = current,
      continueLabel = if (current == null) "Review the chapter" else "Continue: ${stages[cur].title}",
      prediction = prediction(expKind, spec, progress),
      predictQuestion = periodQ?.question ?: valueQ?.question.orEmpty(),
      predictUnit = periodQ?.unit ?: valueQ?.unit ?: "s",
      predictMin = (periodQ?.min ?: valueQ?.min ?: 0.2).toFloat(),
      predictMax = (periodQ?.max ?: valueQ?.max ?: 3.0).toFloat(),
      predictStep = (valueQ?.step ?: 0.0).toFloat(),
      predictHasFormula = periodQ != null || valueQ?.expect != null,
      setupGuide = spec.setupGuide,
      explore = spec.explore,
      trialLengthsCm = lengths,
      trialInputLabels = inputLabels,
      trials = trials,
      nextTrialLengthCm = lengths.getOrNull(nextIdx),
      nextTrialLabel = inputLabels.getOrNull(nextIdx),
      redoTrialNo = progress.redoIndex?.let { it + 1 },
      fit = fit?.let { fitUi(progress.trials, it) },
      curves = curves,
      record = if (expKind == ExperimentKind.LIME_WATER) chemistryRecord(spec, progress, today) else record(spec, progress, fit, today),
      lesson = lesson(spec),
      textbook = spec.textbook,
      sensors = spec.sensors,
      why = why(expKind, spec, progress),
      quiz = quiz(spec, progress),
    )
  }

  private fun chips(spec: ExperimentSpec): List<String> = buildList {
    if (spec.minutes > 0) add("${spec.minutes} min")
    if (spec.inputs.any { it == InputKind.GYRO || it == InputKind.ACCEL || it == InputKind.ROTATION }) add("Motion sensor")
    if (InputKind.CAMERA in spec.inputs) add("Camera")
    if (InputKind.MIC in spec.inputs) add("Microphone")
    if (spec.arScene.isNotBlank()) add("AR")
  }

  private fun lesson(spec: ExperimentSpec): LessonContent? =
    if (spec.concepts.isEmpty() && spec.formulas.isEmpty()) null
    else LessonContent(spec.concepts, spec.formulas, spec.workedExamples, spec.misconceptions, spec.realLife, spec.practice, spec.glossary, spec.takeaways, spec.safety, spec.review?.status ?: "draft")

  private fun quiz(spec: ExperimentSpec, p: JourneyProgress): QuizUi? {
    if (spec.quiz.isEmpty()) return null
    val qs = spec.quiz.mapIndexed { i, q ->
      val chosen = p.quiz[i]
      QuizQuestionUi(i, q.q, q.options, chosen, if (chosen != null) q.answer else null, if (chosen != null) q.explain else null)
    }
    return QuizUi(qs, p.quiz.size, p.quiz.count { (i, c) -> spec.quiz.getOrNull(i)?.answer == c }, p.quiz.size == spec.quiz.size)
  }

  /** The Why? text: pre-written, chosen by the verdicts that code has already decided. */
  private fun why(expKind: ExperimentKind, spec: ExperimentSpec, p: JourneyProgress): WhyUi? {
    val w = spec.why ?: return null
    val pred = spec.predictions
    val direction = if (pred != null && p.direction != null) (if (p.direction == pred.direction.answer) w.directionRight else w.directionWrong) else null
    val verdict = numericVerdict(expKind, spec, p)
    val period =
      when (verdict) {
        GuessVerdict.CLOSE -> w.periodClose
        GuessVerdict.TOO_HIGH -> w.periodHigh
        GuessVerdict.TOO_LOW -> w.periodLow
        null -> null
      }
    return WhyUi(w.bigIdea, direction, period, w.remember)
  }

  private fun numericVerdict(expKind: ExperimentKind, spec: ExperimentSpec, p: JourneyProgress): GuessVerdict? {
    val g = p.guessS ?: return null
    val pred = spec.predictions ?: return null
    if (expKind == ExperimentKind.PENDULUM && pred.period != null) {
      return PeriodGuess.verdict(g, pred.period.expect.expect, pred.period.tolerancePct)
    }
    val valueQ = pred.value ?: return null
    val exp = valueQ.expect?.expect ?: p.trials.getOrNull(1)?.takeIf { !it.noChange && it.breaths > 0 }?.breaths?.toDouble()
    return exp?.let { PeriodGuess.verdict(g, it, valueQ.tolerancePct) }
  }

  private fun trialUi(expKind: ExperimentKind, no: Int, t: Trial): TrialUi =
    if (expKind == ExperimentKind.LIME_WATER) {
      val out = if (t.noChange) "No change" else "${t.breaths} breaths"
      val extras = buildMap {
        put("mode", if (t.countedByHand) "counted by hand" else "camera + mic")
        if (t.noChange) put("control", "stayed clear")
      }
      TrialUi(
        no = no,
        inputLabel = t.inputLabel,
        outputLabel = out,
        outputValue = t.breaths.toDouble(),
        noChange = t.noChange,
        countedByHand = t.countedByHand,
        clarityCurve = t.curve.map { SeriesPoint(it.x, it.y) },
        extras = extras,
      )
    } else {
      TrialUi(
        no = no,
        lengthCm = f(t.lengthM * 100, 0),
        sqrtLength = f(sqrt(t.lengthM), 3),
        swings = t.swings,
        period = "${f(t.periodS, 3)} ± ${f(t.uncertaintyS, 3)}",
        periodSquared = f(t.periodS * t.periodS, 3),
        periodS = t.periodS,
        inputLabel = "${f(t.lengthM * 100, 0)} cm",
        outputLabel = "${f(t.periodS, 3)} s",
        outputValue = t.periodS,
      )
    }

  private fun prediction(expKind: ExperimentKind, spec: ExperimentSpec, p: JourneyProgress): PredictionUi {
    val q = spec.predictions ?: return PredictionUi(null, null, null, null, null)
    val d = q.direction
    val dir = DirectionUi(d.question, d.choices, p.direction, p.direction?.let { it == d.answer }, if (p.direction != null) d.answer else null, if (p.direction != null) d.explain else null)
    val g = p.guessS
    return if (q.period != null) {
      val exp = q.period.expect.expect
      PredictionUi(dir, g, g?.let { PeriodGuess.verdict(it, exp, q.period.tolerancePct) }, if (g != null) f(exp, 2) else null, if (g != null) q.period.explain else null)
    } else {
      val v = q.value
      val measuredRef = p.trials.getOrNull(1)?.takeIf { !it.noChange && it.breaths > 0 }?.breaths?.toDouble()
      val exp = v?.expect?.expect ?: measuredRef
      PredictionUi(
        dir,
        g,
        if (g != null) numericVerdict(expKind, spec, p) else null,
        if (g != null && exp != null) f(exp, 0) else null,
        if (g != null) v?.explain else null,
      )
    }
  }

  private fun fitUi(trials: List<Trial>, fit: LengthSweep.Fit): FitUi {
    val pts = trials.map { GraphPoint(sqrt(it.lengthM).toFloat(), it.periodS.toFloat()) }
    val xEnd = (trials.maxOf { sqrt(it.lengthM) } * 1.1)
    return FitUi(f(fit.k, 3), f(fit.rSquared, 3), f(fit.g, 2), f(fit.errorPercent, 1), pts, GraphPoint(xEnd.toFloat(), (fit.k * xEnd).toFloat()), fit.trusted, fit.warning)
  }

  // ---- the lab record ----

  private fun record(spec: ExperimentSpec, p: JourneyProgress, fit: LengthSweep.Fit?, today: LocalDate): RecordUi? {
    val r = spec.record ?: return null
    val obs = p.trials.mapIndexed { i, t -> trialUi(ExperimentKind.PENDULUM, i + 1, t) }
    val pred = spec.predictions
    val periodQ = pred?.period
    val predictionLine =
      if (pred != null && periodQ != null && p.direction != null && p.guessS != null)
        "Prediction before the experiment: if the string is made longer, the pendulum swings \"${pred.direction.choices[p.direction]}\". Period of a ${f(periodQ.lengthM * 100, 0)} cm pendulum ≈ ${f(p.guessS, 1)} s (formula: ${f(periodQ.expect.expect, 2)} s)."
      else null
    val graph = p.trials.map { GraphPoint(sqrt(it.lengthM).toFloat(), it.periodS.toFloat()) }
    val calc =
      if (fit == null) emptyList()
      else listOf(
        "Slope of the T–√L line: k = ${f(fit.k, 3)} s/√m (r² = ${f(fit.rSquared, 3)}).",
        "g = 4π² / k² = ${f(4 * PI * PI, 2)} / ${f(fit.k * fit.k, 3)} = ${f(fit.g, 2)} m/s².",
        "Percentage error = |${f(fit.g, 2)} − 9.8| / 9.8 × 100 = ${f(fit.errorPercent, 1)}%.",
      )
    val result =
      fit?.let {
        "The time period of a simple pendulum is proportional to the square root of its length (T ∝ √L). The value of g found is ${f(it.g, 2)} m/s², within ${f(it.errorPercent, 1)}% of 9.8 m/s²." +
          (it.warning?.let { w -> " Note: $w" } ?: "")
      }
    val date = today.format(DATE)
    val text = buildString {
      appendLine(spec.title.uppercase()); appendLine("Practical record · ${spec.subject.name.lowercase()}"); appendLine("Date: $date"); appendLine()
      appendLine("AIM"); appendLine(r.aim); appendLine(); appendLine("APPARATUS"); appendLine(r.apparatus); appendLine(); appendLine("THEORY"); appendLine(r.theory); appendLine()
      appendLine("PROCEDURE"); r.procedure.forEachIndexed { i, s -> appendLine("${i + 1}. $s") }; appendLine()
      if (obs.isNotEmpty()) {
        appendLine("OBSERVATIONS"); appendLine("No. | L (cm) | √L (√m) | Swings | T (s) | T² (s²)")
        obs.forEach { appendLine("${it.no} | ${it.lengthCm} | ${it.sqrtLength} | ${it.swings} | ${it.period} | ${it.periodSquared}") }
        predictionLine?.let { appendLine(it) }; appendLine()
      }
      if (calc.isNotEmpty()) { appendLine("CALCULATION"); calc.forEach { appendLine(it) }; appendLine() }
      result?.let { appendLine("RESULT"); appendLine(it); appendLine() }
      appendLine("PRECAUTIONS AND SOURCES OF ERROR"); (r.precautions + r.sourcesOfError).forEach { appendLine("• $it") }
    }
    return RecordUi(spec.title, date, r.aim, r.apparatus, r.theory, r.procedure, obs, predictionLine, graph, calc, result, r.precautions, r.sourcesOfError, text.trimEnd())
  }

  private fun chemistryRecord(spec: ExperimentSpec, p: JourneyProgress, today: LocalDate): RecordUi? {
    val r = spec.record ?: return null
    val obs = p.trials.mapIndexed { i, t -> trialUi(ExperimentKind.LIME_WATER, i + 1, t) }
    val pred = spec.predictions
    val predictionLine =
      if (pred != null && p.direction != null && p.guessS != null)
        "Prediction before the experiment: fastest gas = \"${pred.direction.choices.getOrElse(p.direction) { "" }}\"; guessed breaths at rest = ${f(p.guessS, 0)} breaths."
      else null
    val calc = listOf(
      "Reaction equation: Ca(OH)₂ + CO₂ → CaCO₃ + H₂O",
      "Atom balance check — Left: Ca=1, C=1, O=4, H=2. Right: Ca=1, C=1, O=4, H=2.",
    )
    val result =
      if (p.trials.size >= trialCount(spec)) {
        val t1 = p.trials[0]
        val t2 = p.trials[1]
        val t3 = p.trials[2]
        val parts = listOf(
          "${t1.inputLabel}: ${if (t1.noChange) "stayed clear (no change)" else "${t1.breaths} breaths"}",
          "${t2.inputLabel}: ${if (t2.noChange) "stayed clear" else "${t2.breaths} breaths"}",
          "${t3.inputLabel}: ${if (t3.noChange) "stayed clear" else "${t3.breaths} breaths"}",
        )
        "Results across the three gases: ${parts.joinToString("; ")}. Carbon dioxide turns clear lime water milky by forming a white precipitate of calcium carbonate."
      } else null
    val date = today.format(DATE)
    val text = buildString {
      appendLine(spec.title.uppercase()); appendLine("Practical record · ${spec.subject.name.lowercase()}"); appendLine("Date: $date"); appendLine()
      appendLine("AIM"); appendLine(r.aim); appendLine(); appendLine("APPARATUS"); appendLine(r.apparatus); appendLine(); appendLine("THEORY"); appendLine(r.theory); appendLine()
      appendLine("PROCEDURE"); r.procedure.forEachIndexed { i, s -> appendLine("${i + 1}. $s") }; appendLine()
      if (obs.isNotEmpty()) {
        appendLine("OBSERVATIONS"); appendLine("No. | Gas | Breaths | Note")
        obs.forEach {
          val note = if (it.countedByHand) "counted by hand" else "camera + mic"
          appendLine("${it.no} | ${it.inputLabel} | ${it.outputLabel} | $note")
        }
        predictionLine?.let { appendLine(it) }; appendLine()
      }
      if (p.trials.isNotEmpty()) { appendLine("EQUATION CHECK"); calc.forEach { appendLine(it) }; appendLine() }
      result?.let { appendLine("RESULT"); appendLine(it); appendLine() }
      appendLine("PRECAUTIONS AND SOURCES OF ERROR"); (r.precautions + r.sourcesOfError).forEach { appendLine("• $it") }
    }
    return RecordUi(spec.title, date, r.aim, r.apparatus, r.theory, r.procedure, obs, predictionLine, emptyList(), calc, result, r.precautions, r.sourcesOfError, text.trimEnd())
  }
}

