package `in`.synacle.vigyanlens.domain.experiments.impl

import android.util.Log
import `in`.synacle.vigyanlens.ai.cloud.api.CloudAi
import `in`.synacle.vigyanlens.ai.llm.api.LessonSnippet
import `in`.synacle.vigyanlens.ai.llm.api.LlmModels
import `in`.synacle.vigyanlens.ai.llm.api.ModelManager
import `in`.synacle.vigyanlens.ai.llm.api.PromptBuilder
import `in`.synacle.vigyanlens.ai.llm.api.TutorEngine
import `in`.synacle.vigyanlens.ai.llm.api.TutorRequest
import `in`.synacle.vigyanlens.ai.rag.api.LessonIndex
import `in`.synacle.vigyanlens.ai.router.api.AiRouter
import `in`.synacle.vigyanlens.ai.router.api.AiTask
import `in`.synacle.vigyanlens.ai.router.api.Target
import `in`.synacle.vigyanlens.core.common.api.AppDispatchers
import `in`.synacle.vigyanlens.core.common.api.AppError
import `in`.synacle.vigyanlens.core.common.api.DeviceProfileProvider
import `in`.synacle.vigyanlens.core.common.api.MonotonicClock
import `in`.synacle.vigyanlens.core.common.api.Outcome
import `in`.synacle.vigyanlens.domain.experiments.api.ExperimentRuntime
import `in`.synacle.vigyanlens.domain.experiments.api.ExperimentSpec
import `in`.synacle.vigyanlens.domain.experiments.api.LabRecord
import `in`.synacle.vigyanlens.domain.experiments.api.LabRecordQuiz
import `in`.synacle.vigyanlens.domain.experiments.api.LabRecordRow
import `in`.synacle.vigyanlens.domain.experiments.api.LabRecordWriter
import `in`.synacle.vigyanlens.domain.experiments.api.Measurement
import `in`.synacle.vigyanlens.domain.experiments.api.Phase
import `in`.synacle.vigyanlens.domain.experiments.api.PhaseKind
import `in`.synacle.vigyanlens.domain.experiments.api.Reading
import `in`.synacle.vigyanlens.domain.experiments.api.RuntimeState
import `in`.synacle.vigyanlens.domain.experiments.api.SceneKeys
import `in`.synacle.vigyanlens.domain.experiments.api.SceneState
import `in`.synacle.vigyanlens.domain.experiments.api.SpecValidation
import `in`.synacle.vigyanlens.domain.experiments.api.SpecValidator
import `in`.synacle.vigyanlens.domain.experiments.api.StudentAction
import `in`.synacle.vigyanlens.domain.experiments.api.TutorLine
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Plays any valid [ExperimentSpec] through the 9 phases (MASTER "The 9 phases"):
 * - **Pre-written first:** every phase shows its spec line at once, with `{placeholders}` filled
 *   from code-computed results; the AI only personalises.
 * - **Never wait on the LLM (A.3c):** personalised lines are generated in the background once a
 *   result exists (prefetch from MEASURE/VISUALIZE on), capped at 40 tokens, routed by
 *   [AiRouter], checked by [NumberGuard], and swapped in only when complete.
 * - **Measurement:** any phase with a `sensor` runs the [Measurement]; sensors are registered only
 *   during that phase; readings throttled to 30 Hz for the UI.
 * - **Prediction vs result** judged in code ([Measurement.correctChoice]); quiz scored in code; lab
 *   record (JSON + PDF) written at the end.
 * - Holds the on-device model while running and preloads it at HOOK (D-033).
 */
internal class DefaultExperimentRuntime
@Inject
constructor(
  private val validator: SpecValidator,
  router: AiRouter,
  private val engine: TutorEngine,
  cloud: CloudAi,
  prompts: PromptBuilder,
  private val records: LabRecordWriter,
  private val dispatchers: AppDispatchers,
  private val clock: MonotonicClock,
  private val models: ModelManager,
  private val device: DeviceProfileProvider,
  private val lessons: LessonIndex,
) : ExperimentRuntime {
  private val lines = TutorLines(router, engine, cloud, prompts, clock)

  private val _state = MutableStateFlow(RuntimeState())
  override val state: StateFlow<RuntimeState> = _state
  private val _scene = MutableStateFlow(SceneState.EMPTY)
  override val scene: StateFlow<SceneState> = _scene
  private val _readings = MutableSharedFlow<Reading>(extraBufferCapacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST)
  override val readings: Flow<Reading> = _readings

  private var scope: CoroutineScope? = null
  private lateinit var spec: ExperimentSpec
  private var measurement: Measurement? = null
  private lateinit var text: ResultText
  private var guard: NumberGuard? = null

  private var phaseScene = SceneState.EMPTY
  private var measurementScene = SceneState.EMPTY
  private var measuringJobs: List<Job> = emptyList()
  private var measuringPhase = -1
  private var lastReadingMs = 0L

  /** Personalised line per phase index; a null value means "tried, keep pre-written". */
  private val personalised = HashMap<Int, Pair<String, Target>?>()
  private var prefetchJob: Job? = null
  private var askJob: Job? = null
  private var hold: AutoCloseable? = null

  override suspend fun start(spec: ExperimentSpec, measurement: Measurement?): Outcome<Unit> {
    stop()
    when (val v = validator.validate(spec)) {
      is SpecValidation.Invalid ->
        return Outcome.Err(AppError.Invalid("spec ${spec.id} is invalid: " + v.errors.take(3).joinToString { "${it.path} ${it.message}" }))
      is SpecValidation.Valid -> Unit
    }
    if (spec.measurement != null && measurement?.id != spec.measurement) {
      return Outcome.Err(AppError.Invalid("spec ${spec.id} needs ${spec.measurement}, got ${measurement?.id}"))
    }
    this.spec = spec
    this.measurement = measurement
    text = ResultText(spec)
    guard = NumberGuard(spec, emptyList())
    personalised.clear()
    phaseScene = SceneState.EMPTY
    measurementScene = SceneState.EMPTY
    val s = CoroutineScope(SupervisorJob() + dispatchers.default)
    scope = s
    _state.value = RuntimeState(experimentId = spec.id)
    hold = engine.hold("lab:${spec.id}")
    preloadModel(s)
    measurement?.reset()
    measurement?.let { m -> s.launch { m.scene.collect { measurementScene = it; publishScene() } } }
    enter(0)
    return Outcome.Unit
  }

  /** Loads the tier's model in the background on the intro screen, if it is on the phone (D-033). */
  private fun preloadModel(s: CoroutineScope) {
    val id = device.profile.value.chosenLlmId ?: return
    val model = LlmModels.ALL.firstOrNull { it.id == id } ?: return
    if (models.localPath(id) == null) return
    s.launch { engine.load(model) }
  }

  override fun onAction(action: StudentAction) {
    if (scope == null) return
    val i = _state.value.phaseIndex
    val phase = spec.phases[i]
    when (action) {
      StudentAction.Next -> if (phase.kind == PhaseKind.QUIZ_RECORD) finish() else if (i + 1 < spec.phases.size) enter(i + 1)
      StudentAction.Back -> if (i > 0 && !_state.value.finished) enter(i - 1)
      is StudentAction.Predict ->
        if (phase.kind == PhaseKind.PREDICT && action.choice in phase.choices.indices) {
          _state.update { it.copy(prediction = action.choice) }
          judgePrediction()
        }
      is StudentAction.AnswerQuiz -> answerQuiz(action)
      is StudentAction.SetInput -> {
        _state.update { it.copy(inputs = it.inputs + (action.key to action.value)) }
        measurement?.onAction(action)
      }
      StudentAction.Retry ->
        if (measuringPhase == i) {
          measurement?.onAction(action)
          stopMeasuring(capture = false)
          startMeasuring(i, phase)
        }
      is StudentAction.Ask -> ask(action.question)
      else -> measurement?.onAction(action) // Grab, Release, Pour, Stir, Tap, Tilt, Place
    }
  }

  override fun stop() {
    scope?.cancel()
    scope = null
    measuringJobs = emptyList()
    if (measuringPhase >= 0) measurement?.stop()
    measuringPhase = -1
    prefetchJob = null
    askJob = null
    engine.cancel()
    hold?.close()
    hold = null
  }

  // ---- phases ----

  private fun enter(i: Int) {
    if (measuringPhase >= 0 && measuringPhase != i) stopMeasuring(capture = true)
    val phase = spec.phases[i]
    phaseScene = phaseScene.mergeArState(phase)
      .with(SceneKeys.PHASE, phase.kind.jsonName())
      .with(SceneKeys.SHOW_PREDICTION, phase.kind == PhaseKind.PREDICT || phase.kind == PhaseKind.COMPARE)
      .with(SceneKeys.MEASURING, false)
    val ready = personalised[i]?.let { (t, src) -> TutorLine(t, src, streaming = false) }
    val pre = prewritten(i)
    _state.update {
      it.copy(
        phaseIndex = i,
        phase = phase.kind,
        prompt = promptText(i),
        prewrittenLine = pre,
        aiLine = ready,
        question = null,
        tutor = ready ?: TutorLine(pre, Target.PREWRITTEN, streaming = false),
        choices = phase.choices,
        gates = if (phase.sensor != null) emptyList() else it.gates,
        quizScore = if (phase.kind == PhaseKind.QUIZ_RECORD) (it.quizScore ?: 0) else it.quizScore,
      )
    }
    publishScene()
    if (phase.sensor != null && measurement != null) startMeasuring(i, phase)
    schedulePrefetch()
  }

  /** The spec's line for phase [i] plus its explanation for the current outcome, numbers filled. */
  internal fun prewritten(i: Int): String = listOf(promptText(i), explanationText(i)).filter { it.isNotBlank() }.joinToString(" ")

  /** The phase's own question or instruction. */
  internal fun promptText(i: Int): String = fillKnown(listOf(spec.phases[i].tutor)).ifBlank { spec.phases[i].tutor.substringBefore('{').trim() }

  /** The pre-written explanation for the current outcome, or "". */
  internal fun explanationText(i: Int): String {
    val phase = spec.phases[i]
    val parts = mutableListOf<String>()
    if (phase.explanations.isNotEmpty()) {
      val key =
        measurement?.outcome(phase.kind)
          ?: if (phase.kind == PhaseKind.COMPARE) _state.value.predictionCorrect?.let { if (it) "correct" else "incorrect" } else null
      (phase.explanations[key ?: "default"] ?: phase.explanations["default"])?.let { parts += it }
    }
    return fillKnown(parts)
  }

  /** Fills `{placeholders}`; a sentence whose number is not measured yet is left out, never shown with a made-up value. */
  private fun fillKnown(parts: List<String>): String {
    val values = text.values(_state.value.result, _state.value.inputs)
    return parts
      .flatMap { SENTENCE.split(it.trim()) }
      .filter { s -> ResultText.PLACEHOLDER.findAll(s).all { it.groupValues[1] in values } }
      .joinToString(" ") { text.fill(it, values) }
  }

  private fun publishScene() {
    _scene.value = phaseScene.merge(measurementScene)
  }

  // ---- measurement ----

  private fun startMeasuring(i: Int, phase: Phase) {
    val m = measurement ?: return
    val s = scope ?: return
    measuringPhase = i
    phaseScene = phaseScene.with(SceneKeys.MEASURING, true)
    publishScene()
    val params = spec.params.mapNotNull { (k, v) -> (v as? JsonPrimitive)?.content?.toDoubleOrNull()?.let { k to it } }.toMap() + _state.value.inputs
    measuringJobs =
      listOf(
        s.launch {
          val r = m.start(params)
          if (r is Outcome.Err) {
            Log.w(TAG, "measurement ${m.id} did not start: ${r.error.message}")
            _state.update { it.copy(error = r.error.message) }
          }
        },
        s.launch {
          m.readings.collect { reading ->
            val now = clock.nowMillis()
            if (now - lastReadingMs >= READING_INTERVAL_MS) {
              lastReadingMs = now
              _readings.tryEmit(reading)
              _state.update { it.copy(latestReading = reading) }
            }
          }
        },
        s.launch { m.gates.collect { g -> _state.update { it.copy(gates = g) } } },
      )
    Log.i(TAG, "measuring in ${phase.kind} with ${phase.sensor}")
  }

  private fun stopMeasuring(capture: Boolean) {
    val m = measurement ?: return
    measuringJobs.forEach { it.cancel() }
    measuringJobs = emptyList()
    m.stop()
    measuringPhase = -1
    phaseScene = phaseScene.with(SceneKeys.MEASURING, false)
    publishScene()
    if (!capture) return
    val result = m.result() ?: return
    _state.update { it.copy(result = result) }
    guard = NumberGuard(spec, text.values(result, _state.value.inputs).values)
    judgePrediction()
    // Lines not shown yet were written for the old numbers: generate them again.
    val current = _state.value.phaseIndex
    personalised.keys.filter { it >= current }.forEach { personalised.remove(it) }
    prefetchJob?.cancel()
    prefetchJob = null
  }

  private fun judgePrediction() {
    val st = _state.value
    val predict = spec.phases.firstOrNull { it.kind == PhaseKind.PREDICT } ?: return
    val id = predict.predictionId ?: return
    val choice = st.prediction ?: return
    if (st.result == null) return
    val correct = measurement?.correctChoice(id) ?: return
    _state.update { it.copy(predictionCorrect = correct == choice, correctChoice = correct) }
  }

  // ---- personalised lines (background, never awaited) ----

  private fun schedulePrefetch() {
    val s = scope ?: return
    if (prefetchJob?.isActive == true || askJob?.isActive == true) return
    if (_state.value.result == null) return
    prefetchJob =
      s.launch {
        while (true) {
          val j = nextToPersonalise() ?: break
          val line = personalise(j)
          personalised[j] = line
          if (line != null && _state.value.phaseIndex == j && askJob?.isActive != true) {
            _state.update {
              val l = TutorLine(line.first, line.second, streaming = false)
              it.copy(tutor = l, aiLine = l)
            }
          }
        }
      }
  }

  /** The current phase first, then the next ones, that want a personal line and have none yet. */
  private fun nextToPersonalise(): Int? {
    val cur = _state.value.phaseIndex
    return (cur until spec.phases.size).firstOrNull { spec.phases[it].personalize && it !in personalised }
  }

  private suspend fun personalise(j: Int): Pair<String, Target>? {
    val phase = spec.phases[j]
    val st = _state.value
    val values = text.values(st.result, st.inputs)
    val predict = spec.phases.firstOrNull { it.kind == PhaseKind.PREDICT }
    val instruction =
      when (phase.kind) {
        PhaseKind.ANALYZE -> "In 1 or 2 short sentences, explain what the student's measured result shows."
        PhaseKind.COMPARE -> {
          val guess = st.prediction?.let { predict?.choices?.getOrNull(it) }
          val right = predict?.predictionId?.let { measurement?.correctChoice(it) }?.let { predict.choices.getOrNull(it) }
          if (guess != null && right != null) "The student guessed \"$guess\". The right answer is \"$right\". In 1 or 2 short sentences, say whether the guess was right and why."
          else "In 1 or 2 short sentences, compare the student's guess with the result."
        }
        PhaseKind.APPLY -> "In 1 or 2 short sentences, link the student's result to everyday life."
        else -> "In 1 or 2 short sentences, help the student with this step."
      }
    val request = TutorRequest(spec.title, spec.subject.jsonName(), phase.kind.jsonName(), text.measured(values), snippets(spec.title + " " + phase.tutor), question = instruction)
    val task = if (phase.kind == PhaseKind.ANALYZE) AiTask.ExplainResult(spec.id) else AiTask.Narration(spec.id, phase.kind.jsonName())
    return lines.generate(task, request, TutorEngine.IN_EXPERIMENT_MAX_TOKENS, guard ?: NumberGuard(spec, values.values))
  }

  /** Top lesson snippets for grounding (BM25, on device); PromptBuilder trims them to budget. */
  private suspend fun snippets(query: String): List<LessonSnippet> =
    runCatching { lessons.search(query, SNIPPETS) }.getOrDefault(emptyList()).map { LessonSnippet(it.chunk.source, it.chunk.text) }

  // ---- follow-up questions ----

  private fun ask(question: String) {
    val s = scope ?: return
    val q = question.trim().take(MAX_QUESTION_CHARS)
    if (q.isEmpty()) return
    prefetchJob?.cancel()
    askJob?.cancel()
    askJob =
      s.launch {
        val st = _state.value
        val phase = spec.phases[st.phaseIndex]
        val values = text.values(st.result, st.inputs)
        _state.update { it.copy(question = q, aiLine = TutorLine("", Target.PREWRITTEN, streaming = true), tutor = TutorLine("", Target.PREWRITTEN, streaming = true)) }
        val request = TutorRequest(spec.title, spec.subject.jsonName(), phase.kind.jsonName(), text.measured(values), snippets("${spec.title} $q"), question = q)
        val answer =
          lines.generate(AiTask.FollowUpQuestion(spec.id, q), request, TutorEngine.DEFAULT_MAX_TOKENS, guard ?: NumberGuard(spec, values.values)) { partial, src ->
            _state.update { val l = TutorLine(partial, src, streaming = true); it.copy(tutor = l, aiLine = l) }
          }
        // No AI available (offline, no model): an empty, finished line; the UI shows its own "can't answer now" text.
        val final = answer?.let { (t, src) -> TutorLine(t, src, streaming = false) } ?: TutorLine("", Target.PREWRITTEN, streaming = false)
        _state.update { it.copy(tutor = final, aiLine = final) }
        askJob = null
        schedulePrefetch()
      }
  }

  // ---- quiz and record ----

  private fun answerQuiz(a: StudentAction.AnswerQuiz) {
    if (spec.phases[_state.value.phaseIndex].kind != PhaseKind.QUIZ_RECORD) return
    val q = spec.quiz.getOrNull(a.question) ?: return
    if (a.choice !in q.options.indices) return
    _state.update {
      val answers = it.quizAnswers + (a.question to a.choice)
      it.copy(quizAnswers = answers, quizScore = answers.count { (qi, c) -> spec.quiz[qi].answer == c })
    }
  }

  private fun finish() {
    val s = scope ?: return
    if (_state.value.finished) return
    if (measuringPhase >= 0) stopMeasuring(capture = true)
    val st = _state.value
    val values = text.values(st.result, st.inputs)
    val predict = spec.phases.firstOrNull { it.kind == PhaseKind.PREDICT }
    val record =
      LabRecord(
        experimentId = spec.id,
        title = spec.title,
        inputs = st.inputs.map { (k, v) -> LabRecordRow(k, text.format(k, v), "") },
        results = text.rows(values),
        prediction = st.prediction?.let { predict?.choices?.getOrNull(it) },
        predictionCorrect = st.predictionCorrect,
        quiz =
          spec.quiz.mapIndexed { i, q ->
            val chosen = st.quizAnswers[i]
            LabRecordQuiz(q.q, chosen?.let { q.options[it] }, q.options[q.answer], chosen == q.answer)
          },
        score = st.quizScore ?: 0,
        trusted = st.result?.trusted == true,
      )
    s.launch {
      val path = records.write(record)
      _state.update { it.copy(finished = true, labRecordPath = (path as? Outcome.Ok)?.value) }
      if (path is Outcome.Err) {
        Log.w(TAG, "lab record not saved: ${path.error.message}")
        _state.update { it.copy(error = "Could not save the lab record: ${path.error.message}") }
      }
    }
  }

  private fun SceneState.mergeArState(phase: Phase): SceneState {
    var out = this
    for ((k, v) in phase.arState) {
      out =
        when {
          v.isString -> out.with(k, v.content)
          v.booleanOrNull != null -> out.with(k, v.booleanOrNull!!)
          v.intOrNull != null && !v.content.contains('.') -> out.with(k, v.intOrNull!!)
          v.floatOrNull != null -> out.with(k, v.floatOrNull!!)
          else -> out
        }
    }
    return out
  }

  companion object {
    private const val TAG = "VL_Runtime"
    private const val READING_INTERVAL_MS = 33L // <= 30 Hz to the UI
    private const val MAX_QUESTION_CHARS = 300
    private const val SNIPPETS = 3
    private val SENTENCE = Regex("(?<=[.!?])\\s+")
  }
}

/** The JSON name of a PhaseKind / Subject constant: its name in lower case (e.g. "quiz_record"). */
internal fun Enum<*>.jsonName(): String = name.lowercase()
