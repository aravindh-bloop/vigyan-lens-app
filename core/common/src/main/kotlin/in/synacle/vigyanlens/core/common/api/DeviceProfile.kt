package `in`.synacle.vigyanlens.core.common.api

import kotlinx.coroutines.flow.StateFlow

/** Device tier from MASTER.md "Target devices and hard constraints". */
enum class DeviceTier {
  /** 8 GB+ RAM, recent flagship chip: Gemma 4 E2B / Qwen3.5-2B, ARCore with depth, hands 20 Hz. */
  HIGH,

  /** ~6 GB RAM: Gemma 3 1B, ARCore without depth, hands 15 Hz. */
  MID,

  /** 4 GB RAM or no ARCore: no on-device LLM (cloud, then pre-written), overlay AR, hands 10 Hz. */
  LOW,
}

/**
 * What this phone can do, detected once at first launch (RAM, ARCore availability, a quick
 * model micro-benchmark when a model is present) and stored. Features adapt to it; nothing
 * assumes a flagship.
 */
data class DeviceProfile(
  val tier: DeviceTier,
  val ramGb: Float,
  val arcoreSupported: Boolean,
  /** Id of the on-device LLM chosen for this tier, or null when the tier runs no local LLM. */
  val chosenLlmId: String?,
  val socModel: String,
  val apiLevel: Int,
  /** True when the profile came from real detection, false for the safe default before it. */
  val detected: Boolean,
) {
  companion object {
    /** Conservative default used until detection has run. */
    val UNKNOWN =
      DeviceProfile(
        tier = DeviceTier.LOW,
        ramGb = 0f,
        arcoreSupported = false,
        chosenLlmId = null,
        socModel = "unknown",
        apiLevel = 0,
        detected = false,
      )
  }
}

/** Source of the current [DeviceProfile]. Implemented by BRAIN (Phase 2.8). */
interface DeviceProfileProvider {
  val profile: StateFlow<DeviceProfile>

  /** Re-runs detection (e.g. after a model download) and stores the result. */
  suspend fun refresh(): Outcome<DeviceProfile>
}
