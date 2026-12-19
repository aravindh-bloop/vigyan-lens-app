package `in`.synacle.vigyanlens.platform.ar.api

import `in`.synacle.vigyanlens.core.common.api.CameraFrameConsumer
import kotlinx.coroutines.flow.StateFlow

enum class HandsStatus { OFF, LOADING, SEARCHING, TRACKING, UNAVAILABLE, PAUSED_HOT }

/**
 * Hand input for a camera overlay, supplied by the app (which owns the MediaPipe tracker), so platform/ar does not depend on ai/vision.
 * The overlay feeds camera frames to [frames] and reads the latest pinch/point from [interaction] (x and y are fractions of the screen).
 */
interface HandsPort {
  val status: StateFlow<HandsStatus>
  val interaction: HandInteraction
  val frames: CameraFrameConsumer

  /** Starts or stops the tracker. Off by default: it costs battery. */
  fun setEnabled(on: Boolean)
}
