package `in`.synacle.vigyanlens.ai.vision.api

import `in`.synacle.vigyanlens.core.common.api.CameraFrameConsumer
import kotlinx.coroutines.flow.StateFlow

enum class SpotStatus { OFF, LOADING, LOOKING, UNAVAILABLE }

/** One label from the image classifier and its score (0..1). */
data class SpotGuess(val label: String, val score: Float)

data class SpotState(
  val status: SpotStatus = SpotStatus.OFF,
  /** Best labels for the latest frame, highest first. */
  val top: List<SpotGuess> = emptyList(),
  val timestampMs: Long = 0,
  val inferenceMs: Float = 0f,
  /** MODEL_MISSING, MODEL_HASH_MISMATCH, MODEL_LOAD_FAILED, ... when [status] is UNAVAILABLE. */
  val error: String? = null,
)

/**
 * Names what the camera sees, a few times a second, for Show & Learn. Fed by the same copied-frame seam as hand tracking ([frames]).
 * Off until [start]; [close] frees the native model. The model file is provisioned separately (README).
 */
interface ObjectSpotter {
  val state: StateFlow<SpotState>
  val frames: CameraFrameConsumer

  fun start(maxHz: Int = 4)

  fun stop()

  fun close()
}

/** What the vote says about the latest frame. [stable] = sure enough to act on; [label] is then the target that won. */
data class SpotVote(val label: String?, val confidence: Float, val stable: Boolean)

/**
 * Decides when the classifier is sure (pure, tested): a frame "hits" when one of [targets] is in its top [topK] with a score of at least
 * [minScore]; the sighting is stable when [need] of the last [window] frames hit. One good frame is not enough, and one bad frame does
 * not cancel a sighting. [confidence] is the best target score in the latest frame, for the "looking" ring.
 */
class SpotVoter(
  private val targets: Set<String>,
  private val window: Int = 6,
  private val need: Int = 3,
  private val minScore: Float = 0.10f,
  private val topK: Int = 3,
) {
  private val hits = ArrayDeque<String?>()

  fun add(top: List<SpotGuess>): SpotVote {
    val best = top.take(topK).filter { it.label.lowercase() in targets }.maxByOrNull { it.score }
    val hit = best?.takeIf { it.score >= minScore }?.label?.lowercase()
    hits.addLast(hit)
    while (hits.size > window) hits.removeFirst()
    val winner = hits.filterNotNull().groupingBy { it }.eachCount().maxByOrNull { it.value }
    val stable = winner != null && winner.value >= need
    return SpotVote(if (stable) winner!!.key else best?.label?.lowercase(), best?.score ?: 0f, stable)
  }

  fun reset() = hits.clear()
}
