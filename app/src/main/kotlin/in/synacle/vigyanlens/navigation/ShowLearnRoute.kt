package `in`.synacle.vigyanlens.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.synacle.vigyanlens.ar.VisionHandsPort
import `in`.synacle.vigyanlens.ar.VisionSpotPort
import `in`.synacle.vigyanlens.domain.showlearn.api.AnswerSource
import `in`.synacle.vigyanlens.domain.showlearn.api.ShowLearnUiState
import `in`.synacle.vigyanlens.domain.showlearn.api.ShowLearnViewModel
import `in`.synacle.vigyanlens.domain.showlearn.api.ShowPhase
import `in`.synacle.vigyanlens.domain.showlearn.api.XrayMotion
import `in`.synacle.vigyanlens.platform.ar.ui.FanArActions
import `in`.synacle.vigyanlens.platform.ar.ui.FanArPart
import `in`.synacle.vigyanlens.platform.ar.ui.FanArPhase
import `in`.synacle.vigyanlens.platform.ar.ui.FanArQuiz
import `in`.synacle.vigyanlens.platform.ar.ui.FanArScreen
import `in`.synacle.vigyanlens.platform.ar.ui.FanArUi
import `in`.synacle.vigyanlens.platform.ar.ui.FanArXray

/** Show & Learn: the view model's state drawn by the AR screen, with the object spotter and hand tracking supplied by the app. */
@Composable
fun ShowLearnRoute(onClose: () -> Unit) {
  val vm: ShowLearnViewModel = hiltViewModel()
  val s by vm.state.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val spot = remember { VisionSpotPort(context) }
  val hands = remember { VisionHandsPort(context) }
  DisposableEffect(Unit) { onDispose { spot.close(); hands.close() } }
  val actions = remember(vm) {
    object : FanArActions {
      override fun onLooking(confidence: Float) = vm.onLooking(null, confidence)
      override fun onSpotted(label: String) = vm.onSpotted(label)
      override fun teachAnyway() = vm.teachAnyway()
      override fun setQuestion(text: String) = vm.setQuestion(text)
      override fun startVoice() = vm.startVoice()
      override fun stopVoice() = vm.stopVoice()
      override fun submit() = vm.submit()
      override fun nextStep() = vm.nextStep()
      override fun prevStep() = vm.prevStep()
      override fun askAgain() = vm.askAgain()
      override fun scanAgain() = vm.scanAgain()
      override fun openQuiz() = vm.openQuiz()
      override fun answerQuiz(choice: Int) = vm.answerQuiz(choice)
      override fun nextQuiz() = vm.nextQuiz()
      override fun closeQuiz() = vm.closeQuiz()
      override fun toggleMute() = vm.toggleMute()
      override fun dismissMessage() = vm.dismissMessage()
    }
  }
  FanArScreen(ui = s.toUi(), actions = actions, spot = spot, hands = hands, onClose = onClose)
}

private val SUGGESTIONS = listOf("How does it work?", "Why does it make wind?", "What is inside the motor?")

private fun ShowLearnUiState.toUi(): FanArUi {
  val l = lesson
  val quizItem = l?.quiz?.getOrNull(quizIndex)
  return FanArUi(
    phase = when (phase) { ShowPhase.SCAN -> FanArPhase.SCAN; ShowPhase.ASK -> FanArPhase.ASK; ShowPhase.TEACH -> FanArPhase.TEACH },
    objectName = l?.objectName,
    parts = l?.parts.orEmpty().map { FanArPart(it.name, it.role, it.x0, it.y0, it.x1, it.y1) },
    xray = l?.xray.orEmpty().map { FanArXray(it.label, it.shape, it.x, it.y, it.width, it.height, it.argb, it.motion == XrayMotion.SPIN, it.motion == XrayMotion.PULSE) },
    steps = l?.steps.orEmpty(),
    step = step,
    lookingConfidence = lookingConfidence,
    manualOffer = manualOffer,
    message = message,
    question = question,
    askedQuestion = askedQuestion,
    listening = listening,
    voiceLevel = voiceLevel,
    answer = answer,
    answerSource = when (answerSource) {
      AnswerSource.DEVICE -> "AI on your phone"
      AnswerSource.CLOUD -> "AI in the cloud"
      AnswerSource.LESSON -> "From the ${l?.objectName?.lowercase() ?: "object"} lesson"
      null -> null
    },
    answering = answering,
    quiz = if (quizOpen && quizItem != null) FanArQuiz(quizIndex, l.quiz.size, quizItem.question, quizItem.options, quizItem.answerIndex, quizChosen, quizItem.explain, quizScore) else null,
    hasQuiz = !l?.quiz.isNullOrEmpty(),
    muted = muted,
    suggestions = SUGGESTIONS,
  )
}
