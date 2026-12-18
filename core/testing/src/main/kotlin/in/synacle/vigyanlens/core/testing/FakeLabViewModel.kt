package `in`.synacle.vigyanlens.core.testing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import `in`.synacle.vigyanlens.domain.experiments.api.ConceptCard
import `in`.synacle.vigyanlens.domain.experiments.api.FormulaCard
import `in`.synacle.vigyanlens.domain.experiments.api.FormulaSymbol
import `in`.synacle.vigyanlens.domain.experiments.api.GlossaryTerm
import `in`.synacle.vigyanlens.domain.experiments.api.LessonContent
import `in`.synacle.vigyanlens.domain.experiments.api.Misconception
import `in`.synacle.vigyanlens.domain.experiments.api.PracticeItem
import `in`.synacle.vigyanlens.domain.experiments.api.RealLifeItem
import `in`.synacle.vigyanlens.domain.experiments.api.WorkedExample
import `in`.synacle.vigyanlens.domain.experiments.api.AiSource
import `in`.synacle.vigyanlens.domain.experiments.api.CheckUi
import `in`.synacle.vigyanlens.domain.experiments.api.GraphWindow
import `in`.synacle.vigyanlens.domain.experiments.api.InputFieldUi
import `in`.synacle.vigyanlens.domain.experiments.api.LabController
import `in`.synacle.vigyanlens.domain.experiments.api.LabError
import `in`.synacle.vigyanlens.domain.experiments.api.LabStatus
import `in`.synacle.vigyanlens.domain.experiments.api.LabUiState
import `in`.synacle.vigyanlens.domain.experiments.api.LiveUi
import `in`.synacle.vigyanlens.domain.experiments.api.LiveValue
import `in`.synacle.vigyanlens.domain.experiments.api.PhaseKind
import `in`.synacle.vigyanlens.domain.experiments.api.QuizQuestionUi
import `in`.synacle.vigyanlens.domain.experiments.api.QuizUi
import `in`.synacle.vigyanlens.domain.experiments.api.ResultUi
import `in`.synacle.vigyanlens.domain.experiments.api.SceneState
import kotlin.math.PI
import kotlin.math.cos
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** What goes wrong (if anything) in the simulated swing, so the UI can show every check state. */
enum class FakeSwing {
  /** A clean swing: all checks end up ticked. */
  GOOD,
  /** Starts too wide (22°): the "Swing size" check fails with its fix text until Retry. */
  TOO_WIDE,
  /** Twisting phone: the "Steady swing" check fails until Retry. */
  TWISTING,
}

/**
 * A [LabController] that plays the Pendulum end to end with **no sensors, runtime, AI or speech**,
 * for building and screenshotting screens on an emulator. It behaves like the real one (same
 * enabling rules, same wording, a 15 Hz sine graph, an AI line that is swapped in after
 * [aiDelayMs]). **Every number here is made up** (a perfect 1.00 m pendulum); never present it as a
 * measurement.
 *
 * Use it with `FakeLabViewModel(initialPhase = PhaseKind.ANALYZE)` to open a screen directly at a
 * phase, or `swing = FakeSwing.TOO_WIDE` to see failing checks. All delays use coroutine time, so
 * tests can run it with virtual time.
 */
class FakeLabViewModel(
  private val initialPhase: PhaseKind = PhaseKind.HOOK,
  private val swing: FakeSwing = FakeSwing.GOOD,
  private val aiDelayMs: Long = 3_000,
  /** Real time to simulate one second of swinging; 1.0 = real time. */
  private val speed: Float = 1f,
) : ViewModel(), LabController {
  private val phases = PhaseKind.entries
  private var idx = phases.indexOf(initialPhase)
  private var selected: Int? = if (idx > 1) 1 else null
  private var length: Double? = if (idx > 2) 1.0 else null
  private var quizAnswers = HashMap<Int, Int>()
  private var finished = false
  private var muted = false
  private var error: LabError? = null
  private var question: String? = null
  private var ai: String? = null
  private var aiStreaming = false
  private var checks: List<CheckUi> = emptyList()
  private var measuring = false
  private var hasResult = idx > 3
  private var attempt = 0
  private var sim: Job? = null
  private var aiJob: Job? = null
  private var started = false

  private val _state = MutableStateFlow(LabUiState())
  override val state: StateFlow<LabUiState> = _state
  private val _live = MutableStateFlow(LiveUi())
  override val live: StateFlow<LiveUi> = _live
  private val _scene = MutableStateFlow(SceneState.EMPTY)
  override val scene: StateFlow<SceneState> = _scene

  /** Every action the UI called, for UI tests. */
  val actions = mutableListOf<String>()

  init {
    _state.value = build()
  }

  override fun start(experimentId: String, demo: Boolean) {
    if (started) return
    started = true
    actions += "start($experimentId)"
    enter(idx, firstTime = true)
  }

  override fun restart() {
    actions += "restart"
    sim?.cancel(); aiJob?.cancel()
    idx = 0; selected = null; length = null; quizAnswers.clear(); finished = false; hasResult = false; attempt = 0
    enter(0, firstTime = true)
  }

  // ---- actions ----

  override fun next() {
    actions += "next"
    val s = _state.value
    if (!s.nextEnabled || s.isLastPhase) return
    enter(idx + 1)
  }

  override fun back() {
    actions += "back"
    if (idx > 0 && !finished) enter(idx - 1)
  }

  override fun retry() {
    actions += "retry"
    if (measuring) {
      attempt++
      startSwing()
    }
  }

  override fun setLength(metres: Double) {
    actions += "setLength($metres)"
    if (metres.isNaN() || metres < 0.1 || metres > 3.0) {
      error = LabError("Please type a string length between 0.1 and 3 m.", retryable = true)
    } else {
      error = null
      length = metres
    }
    publish()
  }

  override fun answerPrediction(choice: Int) {
    actions += "answerPrediction($choice)"
    if (phases[idx] == PhaseKind.PREDICT && choice in CHOICES.indices) selected = choice
    publish()
  }

  override fun answerQuiz(question: Int, choice: Int) {
    actions += "answerQuiz($question,$choice)"
    if (phases[idx] == PhaseKind.QUIZ_RECORD && question in QUIZ.indices && choice in QUIZ[question].options.indices) quizAnswers[question] = choice
    publish()
  }

  override fun finish() {
    actions += "finish"
    val s = _state.value
    if (s.isLastPhase && s.nextEnabled) {
      finished = true
      publish()
    }
  }

  override fun ask(question: String) {
    actions += "ask($question)"
    this.question = question
    ai = ""
    aiStreaming = true
    publish()
    aiJob?.cancel()
    aiJob = viewModelScope.launch {
      val words = "A longer string means the weight has farther to travel, so each swing takes more time.".split(" ")
      for (w in words) {
        delay(120)
        ai = ((ai ?: "") + (if (ai.isNullOrEmpty()) "" else " ") + w)
        publish()
      }
      aiStreaming = false
      publish()
    }
  }

  /** Stops the simulated swing and any pending AI line (call it at the end of a test; ViewModel.onCleared does it for you in an app). */
  fun stop() {
    sim?.cancel()
    aiJob?.cancel()
    measuring = false
  }

  public override fun onCleared() = stop()

  override fun toggleMute() {
    actions += "toggleMute"
    muted = !muted
    publish()
  }

  override fun skipSpeech() {
    actions += "skipSpeech"
  }

  override fun dismissError() {
    actions += "dismissError"
    error = null
    publish()
  }

  // ---- simulation ----

  private fun enter(i: Int, firstTime: Boolean = false) {
    val phase = phases[i.coerceIn(0, phases.lastIndex)]
    if (measuring && phase != PhaseKind.MEASURE && phase != PhaseKind.APPLY) {
      sim?.cancel(); measuring = false; hasResult = true; checks = emptyList()
    }
    idx = phases.indexOf(phase)
    question = null; ai = null; aiStreaming = false
    aiJob?.cancel()
    if (phase == PhaseKind.MEASURE || phase == PhaseKind.APPLY) {
      measuring = true
      startSwing()
    } else if (phase.ordinal >= PhaseKind.ANALYZE.ordinal && phase != PhaseKind.QUIZ_RECORD && hasResult) {
      // The personalised line arrives later and is swapped in (never awaited).
      aiJob = viewModelScope.launch {
        delay(aiDelayMs)
        ai = AI_LINES.getValue(phase)
        publish()
      }
    }
    publish()
  }

  private fun startSwing() {
    sim?.cancel()
    _live.value = LiveUi()
    val period = 2.0
    val wide = swing == FakeSwing.TOO_WIDE && attempt == 0
    val twist = swing == FakeSwing.TWISTING && attempt == 0
    val amp = if (wide) 22.0 else 10.0
    val ts = FloatArray(MAX) ; val vs = FloatArray(MAX); var n = 0
    sim = viewModelScope.launch {
      var t = 0.0
      var lastSwings = -1
      while (true) {
        delay((66 / speed).toLong().coerceAtLeast(1))
        t += 0.066
        val angle = amp * cos(2 * PI * t / period)
        if (n == MAX) { System.arraycopy(ts, 1, ts, 0, MAX - 1); System.arraycopy(vs, 1, vs, 0, MAX - 1); n-- }
        ts[n] = t.toFloat(); vs[n] = angle.toFloat(); n++
        var from = 0
        while (from < n && ts[n - 1] - ts[from] > 10f) from++
        _live.value = LiveUi(
          listOf(LiveValue("angle_deg", "Swing angle", angle, "°")),
          GraphWindow("Swing angle", "°", FloatArray(n - from) { ts[from + it] - ts[n - 1] }, FloatArray(n - from) { vs[from + it] }, -20f, 20f, 10f),
        )
        val swings = (t / period).toInt()
        if (swings != lastSwings || t < 0.1) {
          lastSwings = swings
          checks = listOf(
            CheckUi("swinging", "Phone is swinging", t > 1.0, if (t > 1.0) "swinging" else "waiting for the swing", if (t > 1.0) "" else "Pull the phone a little to one side and let go.", true),
            CheckUi("minSwings", "Enough swings", swings >= 4, "$swings of 4 swings", if (swings >= 4) "" else "Keep it swinging a little longer.", true),
            CheckUi("maxAmplitude", "Swing size", !wide, if (wide) "swing 22° (max 15°)" else "swing 10° (max 15°)", if (wide) "The swing is too wide. Let go from about a hand's width to the side, then press Retry." else "", false),
            CheckUi("twist", "Steady swing", !twist, if (twist) "the phone is twisting" else "steady", if (twist) "The phone is twisting. Let go without turning it, then press Retry." else "", false),
          )
          publish()
        }
      }
    }
  }

  private fun publish() {
    _state.value = build()
    _scene.value = SceneState.EMPTY.with("phase", phases[idx].name.lowercase()).with("measuring", measuring)
  }

  private fun build(): LabUiState {
    val phase = phases[idx]
    val prompt = PROMPTS.getValue(phase)
    val explanation = if (hasResult) EXPLANATIONS[phase].orEmpty() else ""
    val pre = listOf(prompt, explanation).filter { it.isNotBlank() }.joinToString(" ")
    val quiz = if (phase == PhaseKind.QUIZ_RECORD) QuizUi(
      QUIZ.mapIndexed { qi, q -> val c = quizAnswers[qi]; QuizQuestionUi(qi, q.question, q.options, c, c?.let { q.answer }, c?.let { q.explain }) },
      quizAnswers.size, quizAnswers.count { (qi, c) -> QUIZ[qi].answer == c }, quizAnswers.size == QUIZ.size,
    ) else null
    val fields = if (phase == PhaseKind.SETUP || phase == PhaseKind.APPLY || phase == PhaseKind.MEASURE) listOf(InputFieldUi("length", "String length", "m", length, 0.1, 3.0)) else emptyList()
    val blocked = when {
      finished -> null
      phase == PhaseKind.PREDICT && selected == null -> "Pick an answer first."
      phase == PhaseKind.SETUP && length == null -> "Type the string length first (m)."
      phase == PhaseKind.QUIZ_RECORD && quiz?.allAnswered != true -> "Answer all the questions first."
      measuring && checks.isEmpty() -> "Waiting for the first readings."
      measuring -> checks.firstOrNull { it.blocking && !it.passed }?.fix
      else -> null
    }
    val results = if (hasResult) listOf(ResultUi("length", "String length", "1.00", "m"), ResultUi("period", "Time for one swing", "2.01", "s"), ResultUi("swings", "Swings measured", "6", ""), ResultUi("gEstimate", "Gravity worked out from your swings", "9.8", "m/s²")) else emptyList()
    return LabUiState(
      status = LabStatus.READY,
      experimentId = "phys-pendulum", title = "Pendulum", summary = "Swing your phone on a string and find out what decides how long one swing takes.",
      phaseIndex = idx, phase = phase, phaseLabel = LABELS.getValue(phase),
      prompt = prompt, explanation = explanation, prewrittenLine = pre,
      aiLine = ai, aiSource = ai?.let { AiSource.DEVICE }, askedQuestion = question, aiStreaming = aiStreaming,
      tutorLine = ai?.takeIf { it.isNotEmpty() } ?: pre,
      steps = if (phase == PhaseKind.SETUP) SETUP_STEPS else emptyList(),
      choices = if (phase == PhaseKind.PREDICT) CHOICES else emptyList(),
      selectedChoice = selected,
      predictionCorrect = if (phase.ordinal >= PhaseKind.COMPARE.ordinal) selected == 1 else null,
      correctChoice = if (phase.ordinal >= PhaseKind.COMPARE.ordinal) 1 else null,
      inputs = fields, inputsEditable = fields.isNotEmpty() && phase != PhaseKind.MEASURE,
      measuring = measuring, checks = if (measuring) checks else emptyList(), showGraph = measuring,
      results = if (hasResult && !measuring) results else emptyList(),
      resultTrusted = if (hasResult && !measuring) swing == FakeSwing.GOOD || attempt > 0 else null,
      resultNotes = if (hasResult && !measuring && swing != FakeSwing.GOOD && attempt == 0) listOf("Some checks did not pass, so treat these numbers with care.") else emptyList(),
      lesson = FAKE_LESSON, quiz = quiz, finished = finished, labRecordPath = if (finished) "/data/user/0/app/files/records/phys-pendulum-fake.pdf" else null,
      canGoBack = idx > 0 && !finished, nextEnabled = blocked == null && !finished, nextBlockedReason = blocked,
      isLastPhase = idx == phases.lastIndex, canRetry = measuring, speechMuted = muted, error = error,
    )
  }

  private class Q(val question: String, val options: List<String>, val answer: Int, val explain: String)

  private companion object {
    const val MAX = 400
    val LABELS = PhaseKind.entries.associateWith { when (it) { PhaseKind.HOOK -> "Think"; PhaseKind.PREDICT -> "Predict"; PhaseKind.SETUP -> "Set up"; PhaseKind.MEASURE -> "Measure"; PhaseKind.VISUALIZE -> "See it"; PhaseKind.ANALYZE -> "Analyse"; PhaseKind.COMPARE -> "Compare"; PhaseKind.APPLY -> "Apply"; PhaseKind.QUIZ_RECORD -> "Quiz and record" } }
    val CHOICES = listOf("It stays the same", "It becomes about 2 times as long", "It becomes about 4 times as long", "It becomes half as long")
    val SETUP_STEPS = listOf("Put the phone in a cloth bag or pouch and tie a string to it firmly.", "Tie the other end to a door handle or a hook, so the phone hangs freely without touching anything.", "Measure the string from the knot at the top to the middle of the phone.", "Type that length into the app.")
    val PROMPTS = mapOf(
      PhaseKind.HOOK to "A swing in the park goes back and forth again and again. Does a big push make each swing take longer? Let's find out with your phone.",
      PhaseKind.PREDICT to "Imagine the string is made 4 times as long. What happens to the time for one swing?",
      PhaseKind.SETUP to "Let's build a pendulum. Your phone is the weight at the bottom.",
      PhaseKind.MEASURE to "Pull the phone a little to one side, no more than a hand's width, and let go. Don't push it. Keep still while it swings.",
      PhaseKind.VISUALIZE to "The wave on the screen is your phone swinging. Each hill and valley pair is one full swing there and back.",
      PhaseKind.ANALYZE to "With a 1.00 m string, one full swing took 2.01 s.",
      PhaseKind.COMPARE to "Now look at your guess again.",
      PhaseKind.APPLY to "Let's test it! Shorten the string and swing again.",
      PhaseKind.QUIZ_RECORD to "Great experimenting! Answer a few questions, then save your lab record.",
    )
    val EXPLANATIONS = mapOf(
      PhaseKind.ANALYZE to "The app timed 6 swings and took the average, so one slow or quick swing does not spoil the answer.",
      PhaseKind.COMPARE to "Well done! You guessed that a string 4 times as long makes each swing about 2 times as long.",
      PhaseKind.APPLY to "Clocks with pendulums use this idea. To make a pendulum clock run slower, you make its pendulum longer.",
    )
    val AI_LINES = mapOf(
      PhaseKind.ANALYZE to "Your phone swung once every 2.01 s on a 1.00 m string. That matches what physics predicts for a pendulum of that length.",
      PhaseKind.COMPARE to "Your guess was right: 4 times the length gives about 2 times the swing time.",
      PhaseKind.APPLY to "Try a quarter of the length. Your swing should take about half as long.",
      PhaseKind.VISUALIZE to "Each wave on the graph is one swing there and back.",
    )
    val QUIZ = listOf(
      Q("What changes the time for one swing of a pendulum the most?", listOf("How hard you push it", "The length of the string", "The colour of the weight"), 1, "For small swings, only the length of the string (and gravity) decides the swing time."),
      Q("You make a pendulum's string longer. What happens to each swing?", listOf("It takes longer", "It takes less time", "It takes the same time"), 0, "A longer pendulum swings more slowly, so each swing takes longer."),
      Q("Why did the app time several swings instead of just one?", listOf("To make the phone warm", "To get a more reliable average", "Because one swing is too fast to see"), 1, "Averaging many swings means one uneven swing does not spoil the result."),
      Q("A pendulum clock is running too fast. What should you do to its pendulum?", listOf("Make it shorter", "Make it longer", "Make it heavier"), 1, "A longer pendulum swings more slowly, so the clock ticks more slowly."),
    )
  }
}

/** A short made-up Pendulum lesson so UI work needs no content file. Real content: content/experiments/phys-pendulum.json. */
private val FAKE_LESSON =
  LessonContent(
    concepts = listOf(
      ConceptCard("pendulum", "What is a pendulum?", "A pendulum is a weight hanging from a string. It swings back and forth again and again.", "A playground swing is a pendulum.", "A string, a bob and a dotted arc.", listOf("pendulum")),
      ConceptCard("period", "Time for one swing", "One full swing goes out and back. The time it takes is called the period, T.", "Like one tick-tock of a clock.", "The arc marked as one swing.", listOf("period")),
    ),
    formulas = listOf(
      FormulaCard(
        "Time for one swing", "T = 2*pi*sqrt(L/g)", "T = 2π√(L/g)",
        listOf(FormulaSymbol("T", "time for one swing", "s"), FormulaSymbol("L", "string length", "m"), FormulaSymbol("g", "pull of gravity", "m/s^2")),
        "Galileo timed a swinging lamp with his pulse.", "Small swings of a weight on a light string.", "Wide swings take a little longer.",
      ),
    ),
    workedExamples = listOf(WorkedExample("A pendulum has a 1.00 m string. Find T. Use g = 9.8 m/s^2.", listOf("T = 2π√(1.00 / 9.8).", "1.00 / 9.8 = 0.102; its square root is 0.319.", "2π × 0.319 = 2.01."), "T = 2.01 s", "s")),
    misconceptions = listOf(Misconception("A heavier weight swings faster.", "Heavy things seem to fall faster.", "A heavier weight is pulled harder but is also harder to move, so the swing time stays the same.", "Time 10 swings with and without extra coins.")),
    realLife = listOf(RealLifeItem("Pendulum clocks", "The pendulum is made to take exactly 2 seconds per swing.")),
    practice = listOf(
      PracticeItem("easy", "Does mass change the swing time for small swings?", "", "No.", "The formula for T has no mass in it."),
      PracticeItem("medium", "By what factor must L grow to double T?", "T depends on the square root of L.", "4 times.", "√4 = 2."),
    ),
    glossary = listOf(GlossaryTerm("pendulum", "A weight hanging from a string that swings."), GlossaryTerm("period", "The time for one full swing."), GlossaryTerm("bob", "The weight at the end of a pendulum.")),
    takeaways = listOf("T depends on L and g.", "A longer string swings slower.", "Mass does not matter.", "Keep swings small."),
    safety = listOf("Tie the string firmly before you let go."),
    reviewStatus = "draft",
  )
