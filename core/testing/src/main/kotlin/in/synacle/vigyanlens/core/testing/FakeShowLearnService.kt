package `in`.synacle.vigyanlens.core.testing

import android.graphics.Bitmap
import `in`.synacle.vigyanlens.domain.showlearn.api.LessonModel
import `in`.synacle.vigyanlens.domain.showlearn.api.LessonSource
import `in`.synacle.vigyanlens.domain.showlearn.api.PartModel
import `in`.synacle.vigyanlens.domain.showlearn.api.QuizItemModel
import `in`.synacle.vigyanlens.domain.showlearn.api.ShowLearnService
import `in`.synacle.vigyanlens.domain.showlearn.api.ShowLearnState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * For the UI developer: plays [outcome] after [delayMs] with no camera, network or model.
 * The lesson is made up (a "Desk lamp"), never a real photo's result.
 */
class FakeShowLearnService(
  private val scope: CoroutineScope,
  var outcome: Outcome = Outcome.READY,
  var delayMs: Long = 1_200,
) : ShowLearnService {
  enum class Outcome { READY, NEEDS_INTERNET, FAILED }

  private val _state = MutableStateFlow<ShowLearnState>(ShowLearnState.Idle)
  override val state: StateFlow<ShowLearnState> = _state
  private var job: Job? = null
  val hints = mutableListOf<String?>()

  override fun identify(photo: Bitmap, objectHint: String?) {
    hints += objectHint
    job?.cancel()
    _state.value = ShowLearnState.Working("Looking at your photo...")
    job =
      scope.launch {
        delay(delayMs)
        when (outcome) {
          Outcome.NEEDS_INTERNET -> _state.value = ShowLearnState.NeedsInternet
          Outcome.FAILED -> _state.value = ShowLearnState.Failed("I could not understand this photo. Try a clearer photo of one object.")
          Outcome.READY -> {
            val parts =
              listOf(
                PartModel("Shade", "The shade spreads the light so it does not dazzle you.", 0.1f, 0.05f, 0.9f, 0.4f),
                PartModel("Bulb", "The bulb glows when current heats a thin wire inside it.", 0.3f, 0.35f, 0.7f, 0.6f),
                PartModel("Base", "The heavy base keeps the lamp from tipping over.", 0.2f, 0.8f, 0.8f, 0.98f),
              )
            val first = LessonModel("Desk lamp (fake)", parts, emptyList(), LessonSource.CLOUD, complete = false)
            _state.value = ShowLearnState.Ready(first)
            delay(delayMs)
            val quiz = listOf(QuizItemModel("Why is the base heavy?", listOf("To look nice", "So the lamp does not tip", "To make light"), 1, "A heavy base keeps the weight low and steady."))
            _state.value = ShowLearnState.Ready(first.copy(quiz = quiz, complete = true))
          }
        }
      }
  }

  override fun reset() {
    job?.cancel()
    _state.value = ShowLearnState.Idle
  }
}
