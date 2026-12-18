package `in`.synacle.vigyanlens.domain.experiments.api

/**
 * Everything the student does that the runtime cares about. Hand and touch interactions are
 * turned into these by the WORLD side (scene + hand tracking); the runtime and the measurement
 * (BRAIN) react to them. Target ids are scene object ids, e.g. "tube1", "flask", "beaker".
 */
sealed interface StudentAction {
  data class Grab(val targetId: String, val hand: HandSide = HandSide.ANY) : StudentAction

  data class Release(val targetId: String) : StudentAction

  /** Liquid moved from [fromId] into [toId]; [amountMl] measured by the scene (pour angle x time). */
  data class Pour(val fromId: String, val toId: String, val amountMl: Float) : StudentAction

  data class Stir(val targetId: String, val turns: Float = 1f) : StudentAction

  data class Tap(val targetId: String) : StudentAction

  data class Tilt(val targetId: String, val angleDeg: Float) : StudentAction

  /** Prediction choice index from the PREDICT phase. */
  data class Predict(val choice: Int) : StudentAction

  data class AnswerQuiz(val question: Int, val choice: Int) : StudentAction

  /** A numeric input the student typed, e.g. "distance_m" for the clinometer, "length_cm". */
  data class SetInput(val key: String, val value: Double) : StudentAction

  /** A follow-up question for the tutor (typed or speech-to-text). */
  data class Ask(val question: String) : StudentAction

  /** Place the bench / apparatus (SETUP). */
  data object Place : StudentAction

  data object Next : StudentAction

  data object Back : StudentAction

  /** Redo the current measurement trial. */
  data object Retry : StudentAction
}

enum class HandSide {
  LEFT,
  RIGHT,
  ANY,
}
