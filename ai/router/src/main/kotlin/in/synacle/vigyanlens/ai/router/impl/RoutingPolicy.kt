package `in`.synacle.vigyanlens.ai.router.impl

import `in`.synacle.vigyanlens.ai.router.api.AiTask
import `in`.synacle.vigyanlens.ai.router.api.RouteDecision
import `in`.synacle.vigyanlens.ai.router.api.Target
import `in`.synacle.vigyanlens.core.common.api.DeviceTier
import `in`.synacle.vigyanlens.core.perf.api.QualityTier

/** Everything the router looks at, sampled at decision time. */
internal data class RouterInputs(
  /** A validated internet connection. */
  val online: Boolean,
  /** Our server URL is configured (release builds without a server never route to CLOUD). */
  val cloudConfigured: Boolean,
  val tier: DeviceTier,
  /** The tier's on-device LLM is on the phone. */
  val modelDownloaded: Boolean,
  /** ...and loaded right now (no load wait). */
  val modelLoaded: Boolean,
  /** The loaded model accepts images (Show & Learn on device, HIGH tier). */
  val modelSupportsImage: Boolean,
  val batteryPct: Int,
  val charging: Boolean,
  val quality: QualityTier,
  /** Settings: "Use cloud for better answers" (default off). */
  val useCloud: Boolean,
)

/**
 * The routing rules (PERFORMANCE_RULES §9–10, D-019 on-device first, D-035 tiers). Pure, so every
 * combination is unit-tested.
 *
 * - **Pre-written** for built-in content, always.
 * - **On-device first:** text tasks (narration, explaining a result, follow-up questions, page
 *   concepts, lesson plans) go to the phone's LLM when the tier runs one, the model is on the
 *   phone and the device is healthy. Unhealthy means the quality tier forbids the LLM (thermal
 *   SEVERE+), or the battery is at 15 % or less and not charging.
 * - The **cloud** is an enhancement (the setting puts it first) or the fallback.
 * - **Show & Learn parts:** on device only on HIGH with a vision model loaded. MID and LOW use
 *   the cloud for objects without a pack. The Show & Learn service opens packs before routing.
 * - **Object name:** the on-device classifier, always.
 * - Every decision ends with PREWRITTEN as the last fallback (or is PREWRITTEN), so the student
 *   always gets something.
 */
internal object RoutingPolicy {
  const val LOW_BATTERY_PCT = 15

  fun decide(task: AiTask, s: RouterInputs): RouteDecision {
    val cloud = s.online && s.cloudConfigured
    val lowBattery = s.batteryPct in 0..LOW_BATTERY_PCT && !s.charging
    val healthy = s.quality.llmOnDeviceAllowed && !lowBattery
    // The short text tutor (2 sentences) keeps running when Android reports thermal SEVERE (quality LOW); only CRITICAL or a low battery stop it.
    // Heavy work (vision parts) still needs `healthy` (D-079; same rule as hand tracking in D-066).
    val healthyForText = s.quality != QualityTier.CRITICAL && !lowBattery
    val tierRunsLlm = s.tier != DeviceTier.LOW
    val deviceText = tierRunsLlm && s.modelDownloaded && healthyForText
    val why = buildString {
      append("tier=").append(s.tier).append(", model=")
      append(if (s.modelLoaded) "loaded" else if (s.modelDownloaded) "downloaded" else "none")
      append(", quality=").append(s.quality)
      if (lowBattery) append(", battery ").append(s.batteryPct).append("% not charging")
      append(", ").append(if (cloud) "online" else if (s.online) "no server" else "offline")
      if (s.useCloud) append(", cloud preferred")
    }

    fun d(target: Target, vararg fallbacks: Target, rule: String) =
      RouteDecision(task, target, fallbacks.filter { it != target }.distinct(), "$rule ($why)")

    return when (task) {
      is AiTask.BuiltInContent -> d(Target.PREWRITTEN, rule = "built-in content is pre-written")

      is AiTask.Narration, is AiTask.ExplainResult, is AiTask.FollowUpQuestion, AiTask.PageScan, is AiTask.LessonPlan -> {
        // A model that is on the phone but not loaded would make the student wait for a load:
        // use the cloud if it is there, otherwise load it (offline still works).
        val deviceNow = deviceText && (s.modelLoaded || !cloud)
        when {
          s.useCloud && cloud -> d(Target.CLOUD, *listOfNotNull(Target.DEVICE.takeIf { deviceText }).toTypedArray(), Target.PREWRITTEN, rule = "cloud preferred in settings")
          deviceNow -> d(Target.DEVICE, *listOfNotNull(Target.CLOUD.takeIf { cloud }).toTypedArray(), Target.PREWRITTEN, rule = "on-device first")
          cloud -> d(Target.CLOUD, *listOfNotNull(Target.DEVICE.takeIf { deviceText }).toTypedArray(), Target.PREWRITTEN, rule = if (deviceText) "model not loaded yet, cloud meanwhile" else "no healthy on-device model")
          else -> d(Target.PREWRITTEN, rule = "offline and no healthy on-device model")
        }
      }

      AiTask.ObjectName -> d(Target.DEVICE, *listOfNotNull(Target.CLOUD.takeIf { cloud }).toTypedArray(), Target.PREWRITTEN, rule = "object name comes from the on-device classifier")

      AiTask.ObjectParts -> {
        val deviceVision = s.tier == DeviceTier.HIGH && s.modelLoaded && s.modelSupportsImage && healthy
        when {
          s.useCloud && cloud -> d(Target.CLOUD, *listOfNotNull(Target.DEVICE.takeIf { deviceVision }).toTypedArray(), Target.PREWRITTEN, rule = "cloud preferred in settings")
          deviceVision -> d(Target.DEVICE, *listOfNotNull(Target.CLOUD.takeIf { cloud }).toTypedArray(), Target.PREWRITTEN, rule = "on-device vision (HIGH tier)")
          cloud -> d(Target.CLOUD, Target.PREWRITTEN, rule = "no on-device vision on this tier/state; unknown object to cloud")
          else -> d(Target.PREWRITTEN, rule = "offline without on-device vision: name and labels only")
        }
      }
    }
  }
}
