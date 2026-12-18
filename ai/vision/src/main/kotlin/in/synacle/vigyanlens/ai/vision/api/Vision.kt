package `in`.synacle.vigyanlens.ai.vision.api

import `in`.synacle.vigyanlens.core.common.api.Outcome
import `in`.synacle.vigyanlens.platform.camera.api.Frame
import kotlinx.coroutines.flow.Flow

enum class Handedness {
  LEFT,
  RIGHT,
}

/**
 * One tracked hand: 21 MediaPipe landmarks as x,y,z triples in [landmarks] (63 floats). x and y
 * are normalised to the camera image (0..1), z is relative depth (smaller = closer).
 */
class Hand(val handedness: Handedness, val landmarks: FloatArray, val score: Float) {
  fun x(i: Int): Float = landmarks[i * 3]

  fun y(i: Int): Float = landmarks[i * 3 + 1]

  fun z(i: Int): Float = landmarks[i * 3 + 2]

  companion object {
    const val LANDMARK_COUNT = 21
    const val WRIST = 0
    const val THUMB_TIP = 4
    const val INDEX_TIP = 8
    const val MIDDLE_TIP = 12
    const val INDEX_MCP = 5
    const val PINKY_MCP = 17
  }
}

/** Hands visible in one frame (empty list = no hand). */
class Hands(val timestampNs: Long, val hands: List<Hand>)

/**
 * MediaPipe Hand Landmarker at 10-20 Hz depending on the quality tier, smoothed with a One-Euro
 * filter. Runs only while [hands] is collected. Implemented by WORLD.
 */
interface HandTracker {
  fun hands(): Flow<Hands>
}

data class Classification(val label: String, val score: Float)

/** Show & Learn first result: names the object when the camera is steady. Implemented by WORLD. */
interface ObjectClassifier {
  suspend fun classify(frame: Frame): Outcome<List<Classification>>
}
