package `in`.synacle.vigyanlens.core.perf.api

import kotlinx.coroutines.flow.StateFlow

/**
 * Quality tiers from PERFORMANCE_RULES.md §13, switched automatically from thermal state. The
 * WORLD side reads these knobs for rendering and hand tracking; the BRAIN side uses
 * [llmOnDeviceAllowed] in the router.
 */
enum class QualityTier(
  val targetFps: Int,
  /** Multiply every particle cap by this (e.g. CaCO3 cloud 1500 -> 750 -> 300). */
  val particleScale: Float,
  val depthAllowed: Boolean,
  val handTrackingHz: Int,
  val llmOnDeviceAllowed: Boolean,
  /** False = stop AR effects, show a static diagram + text; the lesson stays usable. */
  val arEffectsEnabled: Boolean,
) {
  HIGH(targetFps = 60, particleScale = 1.0f, depthAllowed = true, handTrackingHz = 20, llmOnDeviceAllowed = true, arEffectsEnabled = true),
  MEDIUM(targetFps = 45, particleScale = 0.5f, depthAllowed = true, handTrackingHz = 15, llmOnDeviceAllowed = true, arEffectsEnabled = true),
  LOW(targetFps = 30, particleScale = 0.2f, depthAllowed = false, handTrackingHz = 10, llmOnDeviceAllowed = false, arEffectsEnabled = true),
  CRITICAL(targetFps = 30, particleScale = 0f, depthAllowed = false, handTrackingHz = 10, llmOnDeviceAllowed = false, arEffectsEnabled = false),
}

/** The current [QualityTier]. Implemented by BRAIN, consumed by both sides. */
interface QualityTierSource {
  val tier: StateFlow<QualityTier>
}
