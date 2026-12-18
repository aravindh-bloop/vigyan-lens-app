package `in`.synacle.vigyanlens.domain.showlearn.api

import android.graphics.Bitmap
import kotlinx.coroutines.flow.StateFlow

/** A labelled part: its name, ONE fact about it, and where it is in the photo (normalised 0..1). */
data class PartModel(val name: String, val fact: String, val x0: Float, val y0: Float, val x1: Float, val y1: Float)

data class QuizItemModel(val question: String, val options: List<String>, val answerIndex: Int, val explain: String)

/** Where the lesson came from. [PACK] works offline; [CLOUD] needs internet. */
enum class LessonSource { PACK, CLOUD }

/** What the UI shows: the object, its parts (one fact each) and a short quiz. All text is validated and bounded. */
data class LessonModel(
  val objectName: String,
  val parts: List<PartModel>,
  val quiz: List<QuizItemModel>,
  val source: LessonSource,
  /** False while the second (details) request is still running: parts are usable, the quiz may be empty. */
  val complete: Boolean,
)

sealed interface ShowLearnState {
  data object Idle : ShowLearnState

  /** [step] is what to say to the student ("Looking at your photo..."), English. */
  data class Working(val step: String) : ShowLearnState

  data class Ready(val lesson: LessonModel) : ShowLearnState

  /** The object is not in the offline pack and the phone cannot reach the server. Show "needs internet". */
  data object NeedsInternet : ShowLearnState

  /** Something went wrong that retrying may fix; [message] is student-safe English. */
  data class Failed(val message: String) : ShowLearnState
}

/**
 * Show & Learn, app side (Round 2 task 6). The UI hands over a photo (and the on-device classifier's
 * label as [identify]'s `objectHint`, if it has one) and collects [state]. Rules:
 * pre-written pack first when the object matches (offline, instant); otherwise the router decides,
 * and with no internet the state is [ShowLearnState.NeedsInternet], never a spinner that never ends.
 * Nothing is returned that failed schema validation. The photo is only sent to the server when needed,
 * and never stored.
 */
interface ShowLearnService {
  val state: StateFlow<ShowLearnState>

  /** Starts (or restarts) an identification and returns at once; progress is in [state]. */
  fun identify(photo: Bitmap, objectHint: String? = null)

  fun reset()
}
