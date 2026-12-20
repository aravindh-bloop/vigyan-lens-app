package `in`.synacle.vigyanlens.domain.showlearn.api

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.synacle.vigyanlens.platform.speech.api.HeardSpeech
import `in`.synacle.vigyanlens.platform.speech.api.Speaker
import `in`.synacle.vigyanlens.platform.speech.api.SpeakerState
import `in`.synacle.vigyanlens.platform.speech.api.SpeechInput
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Where the student is: pointing the camera, asking, or watching the AR lesson. */
enum class ShowPhase { SCAN, ASK, TEACH }

data class ShowLearnUiState(
  val phase: ShowPhase = ShowPhase.SCAN,
  val lesson: ObjectLesson? = null,
  /** The classifier's best guess while scanning and how sure it is (0..1), for the "looking" ring. */
  val lookingLabel: String? = null,
  val lookingConfidence: Float = 0f,
  /** Shown after a while with no sure sighting: "This is a fan, teach me". */
  val manualOffer: Boolean = false,
  val question: String = "",
  val askedQuestion: String? = null,
  val listening: Boolean = false,
  /** Microphone loudness while listening, 0..1. */
  val voiceLevel: Float = 0f,
  val answer: String = "",
  val answerSource: AnswerSource? = null,
  val answering: Boolean = false,
  /** The "how it works" step on screen, 0-based. */
  val step: Int = 0,
  val narrating: Boolean = false,
  val quizOpen: Boolean = false,
  val quizIndex: Int = 0,
  val quizChosen: Int? = null,
  val quizScore: Int = 0,
  val muted: Boolean = false,
  /** A short student-facing note ("I can teach fans for now."), or null. */
  val message: String? = null,
)

/**
 * Show & Learn: scan -> ask -> teach. The AR screen reports what the camera sees ([onLooking], [onSpotted]); this decides which lesson to
 * open, takes the question (typed or spoken), gets a grounded answer, reads it aloud and walks the "how it works" steps.
 */
@HiltViewModel
class ShowLearnViewModel
@Inject
constructor(
  private val lessons: ObjectLessons,
  private val tutor: ObjectTutor,
  private val speaker: Speaker,
  private val speech: SpeechInput,
) : ViewModel() {
  private val _state = MutableStateFlow(ShowLearnUiState(muted = speaker.muted.value))
  val state: StateFlow<ShowLearnUiState> = _state.asStateFlow()

  private var manualJob: Job? = null
  private var voiceJob: Job? = null
  private var answerJob: Job? = null
  private var narrationJob: Job? = null

  init {
    viewModelScope.launch { speaker.prepare() }
    startManualTimer()
  }

  /** Live classifier output while scanning (any label, any score), for the looking ring. */
  fun onLooking(label: String?, confidence: Float) {
    if (_state.value.phase != ShowPhase.SCAN) return
    _state.update { it.copy(lookingLabel = label, lookingConfidence = confidence.coerceIn(0f, 1f)) }
  }

  /** The camera is sure it sees [label]. Opens the matching lesson, or says what it can teach. */
  fun onSpotted(label: String) {
    if (_state.value.phase != ShowPhase.SCAN) return
    val lesson = lessons.find(label)
    if (lesson == null) {
      _state.update { it.copy(message = "I can teach fans for now. Point the camera at a fan.") }
      return
    }
    openLesson(lesson)
  }

  /** "This is a fan, teach me" when the camera is not sure. */
  fun teachAnyway() {
    if (_state.value.phase != ShowPhase.SCAN) return
    (lessons.find("fan") ?: lessons.all().firstOrNull())?.let { openLesson(it) }
  }

  fun setQuestion(text: String) = _state.update { it.copy(question = text.take(MAX_QUESTION)) }

  /** Starts listening; partial words fill the box, and the final words are sent at once. */
  fun startVoice() {
    if (_state.value.listening) return
    speaker.skip()
    _state.update { it.copy(listening = true, voiceLevel = 0f, message = null) }
    voiceJob = viewModelScope.launch {
      try {
        speech.listen().collect { h ->
          when (h) {
            is HeardSpeech.Partial -> setQuestion(h.text)
            is HeardSpeech.Level -> _state.update { it.copy(voiceLevel = ((h.rmsDb + 2f) / 12f).coerceIn(0f, 1f)) }
            is HeardSpeech.Final -> {
              setQuestion(h.text)
              _state.update { it.copy(listening = false, voiceLevel = 0f) }
              if (h.text.isNotBlank() && _state.value.phase == ShowPhase.ASK) submit()
            }
            is HeardSpeech.Failed -> _state.update { it.copy(listening = false, voiceLevel = 0f, message = "I did not catch that. Try again, or type your question.") }
          }
        }
      } finally {
        _state.update { it.copy(listening = false, voiceLevel = 0f) }
      }
    }
  }

  fun stopVoice() { voiceJob?.cancel(); voiceJob = null }

  /** Sends the question (empty = "How does it work?") and starts the AR lesson. */
  fun submit() {
    val s = _state.value
    val lesson = s.lesson ?: return
    if (s.phase == ShowPhase.TEACH && s.answering) return
    stopVoice()
    val q = s.question.trim().ifEmpty { "How does it work?" }
    narrationJob?.cancel(); answerJob?.cancel(); speaker.skip()
    _state.update { it.copy(phase = ShowPhase.TEACH, askedQuestion = q, question = "", answer = "", answerSource = null, answering = true, step = 0, quizOpen = false, message = null) }
    answerJob = viewModelScope.launch {
      val a = tutor.ask(lesson, q) { text, src -> _state.update { it.copy(answer = text, answerSource = src) } }
      _state.update { it.copy(answer = a.text, answerSource = a.source, answering = false) }
      speakAndWait(a.text)
      narrate(from = 0)
    }
  }

  fun nextStep() = goToStep(_state.value.step + 1)

  fun prevStep() = goToStep(_state.value.step - 1)

  fun goToStep(i: Int) {
    val steps = _state.value.lesson?.steps ?: return
    if (i !in steps.indices) return
    narrationJob?.cancel()
    speaker.skip()
    narration(i, once = true)
  }

  /** Back to the input bar, keeping the lesson. */
  fun askAgain() {
    if (_state.value.lesson == null) return
    narrationJob?.cancel(); answerJob?.cancel(); speaker.skip()
    _state.update { it.copy(phase = ShowPhase.ASK, answering = false, narrating = false, quizOpen = false) }
  }

  /** Back to the camera, forgetting the lesson. */
  fun scanAgain() {
    stopVoice(); narrationJob?.cancel(); answerJob?.cancel(); speaker.skip()
    _state.value = ShowLearnUiState(muted = speaker.muted.value)
    startManualTimer()
  }

  fun openQuiz() {
    if (_state.value.lesson?.quiz.isNullOrEmpty()) return
    narrationJob?.cancel(); speaker.skip()
    _state.update { it.copy(quizOpen = true, quizIndex = 0, quizChosen = null, quizScore = 0, narrating = false) }
  }

  fun answerQuiz(choice: Int) {
    val s = _state.value
    val q = s.lesson?.quiz?.getOrNull(s.quizIndex) ?: return
    if (s.quizChosen != null) return
    _state.update { it.copy(quizChosen = choice, quizScore = it.quizScore + if (choice == q.answerIndex) 1 else 0) }
  }

  fun nextQuiz() {
    val s = _state.value
    val n = s.lesson?.quiz?.size ?: 0
    if (s.quizIndex + 1 < n) _state.update { it.copy(quizIndex = it.quizIndex + 1, quizChosen = null) } else closeQuiz()
  }

  fun closeQuiz() = _state.update { it.copy(quizOpen = false) }

  fun toggleMute() {
    val m = !_state.value.muted
    speaker.setMuted(m)
    _state.update { it.copy(muted = m) }
  }

  fun dismissMessage() = _state.update { it.copy(message = null) }

  override fun onCleared() {
    speaker.skip()
    super.onCleared()
  }

  private fun openLesson(lesson: ObjectLesson) {
    manualJob?.cancel()
    // Load the model while the student types, so the answer is quicker.
    tutor.warmUp()
    _state.update { it.copy(phase = ShowPhase.ASK, lesson = lesson, manualOffer = false, message = null) }
  }

  private fun startManualTimer() {
    manualJob?.cancel()
    manualJob = viewModelScope.launch {
      delay(MANUAL_OFFER_MS)
      if (_state.value.phase == ShowPhase.SCAN) _state.update { it.copy(manualOffer = true) }
    }
  }

  private suspend fun narrate(from: Int) {
    val steps = _state.value.lesson?.steps ?: return
    _state.update { it.copy(narrating = true) }
    for (i in from until steps.size) {
      _state.update { it.copy(step = i) }
      speakAndWait(steps[i])
      // Muted or no voice: give time to read; otherwise a short pause between spoken steps.
      delay(if (_state.value.muted || speaker.state.value == SpeakerState.UNAVAILABLE) STEP_MS else STEP_PAUSE_MS)
    }
    _state.update { it.copy(narrating = false) }
  }

  private fun narration(i: Int, once: Boolean) {
    narrationJob = viewModelScope.launch {
      if (once) {
        _state.update { it.copy(step = i, narrating = false) }
        speakAndWait(_state.value.lesson?.steps?.getOrNull(i) ?: return@launch)
      } else narrate(i)
    }
  }

  /** Speaks [text] and returns when it has been read (or at once when muted or no voice is available). */
  private suspend fun speakAndWait(text: String) {
    if (_state.value.muted || speaker.state.value == SpeakerState.UNAVAILABLE || text.isBlank()) return
    speaker.speak(text)
    withTimeoutOrNull(START_WAIT_MS) { speaker.state.first { it == SpeakerState.SPEAKING } } ?: return
    withTimeoutOrNull(SPEAK_MAX_MS) { speaker.state.first { it != SpeakerState.SPEAKING } }
  }

  private companion object {
    const val MAX_QUESTION = 200
    const val MANUAL_OFFER_MS = 8_000L
    const val STEP_MS = 6_000L
    const val STEP_PAUSE_MS = 700L
    const val START_WAIT_MS = 1_500L
    const val SPEAK_MAX_MS = 25_000L
  }
}
