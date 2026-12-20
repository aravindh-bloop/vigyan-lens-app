package `in`.synacle.vigyanlens.platform.ar.api

import `in`.synacle.vigyanlens.core.common.api.CameraFrameConsumer
import kotlinx.coroutines.flow.StateFlow

enum class SpotPortStatus { OFF, LOADING, LOOKING, UNAVAILABLE }

/** What the object spotter currently thinks: its best target label, how sure (0..1), and whether the vote is [stable] (act on it). */
data class Sighting(val label: String? = null, val confidence: Float = 0f, val stable: Boolean = false)

/**
 * Object spotting for a camera overlay, supplied by the app (which owns the classifier), so platform/ar does not depend on ai/vision.
 * The overlay feeds camera frames to [frames] while it wants to spot, and reads [sighting].
 */
interface SpotPort {
  val status: StateFlow<SpotPortStatus>
  val sighting: StateFlow<Sighting>
  val frames: CameraFrameConsumer

  /** Starts or stops spotting (it costs battery). Starting also clears the vote. */
  fun setEnabled(on: Boolean)
}
