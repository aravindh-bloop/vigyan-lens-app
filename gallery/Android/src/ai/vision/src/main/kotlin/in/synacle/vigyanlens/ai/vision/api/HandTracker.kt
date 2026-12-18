package `in`.synacle.vigyanlens.ai.vision.api

import `in`.synacle.vigyanlens.core.common.api.CameraFrameConsumer
import kotlinx.coroutines.flow.StateFlow

enum class HandTrackingStatus { DISABLED, LOADING, SEARCHING, TRACKING, LOST, UNAVAILABLE, ERROR }
enum class HandDelegate { CPU, GPU }
enum class Handedness { LEFT, RIGHT, UNKNOWN }
data class HandTrackingConfig(
  val maxHands: Int = 1,
  val maxHz: Int = 10,
  val delegate: HandDelegate = HandDelegate.CPU,
  val smoothing: Boolean = true,
  val detectionThreshold: Float = .5f,
  val presenceThreshold: Float = .5f,
  val trackingThreshold: Float = .5f,
) {
  init {
    require(maxHands in 1..2 && maxHz in 1..20)
    require(listOf(detectionThreshold, presenceThreshold, trackingThreshold).all { it in 0f..1f })
  }
}
/** x/y are viewport fractions; z is MediaPipe relative depth, NEVER AR world distance. */
data class HandPoint(val x: Float, val y: Float, val z: Float)
data class TrackedHand(
  val handedness: Handedness,
  val handednessConfidence: Float,
  val raw: List<HandPoint>,
  val smoothed: List<HandPoint>,
  // HandLandmarker does not publish per-result detector/tracker confidence scores.
  val detectionConfidence: Float? = null,
  val trackingConfidence: Float? = null,
)
data class HandTrackingState(
  val status: HandTrackingStatus = HandTrackingStatus.DISABLED,
  val hands: List<TrackedHand> = emptyList(),
  val timestampMs: Long = 0,
  val inferenceMs: Float = 0f,
  val conversionMs: Float = 0f,
  val effectiveHz: Float = 0f,
  val skippedFrames: Long = 0,
  val delegate: HandDelegate? = null,
  val fallbackReason: String? = null,
  val error: String? = null,
)
interface HandTracker {
  val state: StateFlow<HandTrackingState>
  val frames: CameraFrameConsumer
  fun start(config: HandTrackingConfig = HandTrackingConfig())
  fun stop()
  fun close()
}