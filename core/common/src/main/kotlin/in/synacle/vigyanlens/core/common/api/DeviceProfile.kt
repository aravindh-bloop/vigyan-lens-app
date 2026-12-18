package `in`.synacle.vigyanlens.core.common.api

import kotlinx.coroutines.flow.StateFlow

/** Device tier from MASTER.md "Target devices and hard constraints". */
enum class DeviceTier {
  /** 8 GB+ RAM, recent flagship chip: Gemma 4 E2B text + vision on device, ARCore with depth, hands 20 Hz. */
  HIGH,

  /** ~6 GB RAM: Gemma 4 E2B text on device (D-035), Show & Learn packs then cloud, ARCore without depth, hands 15 Hz. */
  MID,

  /** ~4 GB RAM: no on-device LLM (cloud, then pre-written), hands 10 Hz. No ARCore -> overlay AR on any tier (D-046). */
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
  /** True when the GPU backend may be tried for on-device models (D-022, D-036). */
  val gpuSafe: Boolean = false,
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

/**
 * The tier rules (MASTER "Target devices", DECISIONS D-022, D-035). Pure, so every module and
 * test agrees. RAM is what the OS reports (`totalMem`): "8 GB" phones report ~7.3-7.7 GB,
 * "6 GB" phones ~5.5 GB, "4 GB" phones ~3.6 GB.
 */
object DeviceTiering {
  const val HIGH_MIN_RAM_GB = 7.5f
  const val MID_MIN_RAM_GB = 5.0f

  /** On-device LLM per tier (ids from ai/llm LlmModels; a test there checks they exist). */
  const val HIGH_LLM = "gemma-4-e2b-it"
  const val MID_LLM = "gemma-4-e2b-it"

  /**
   * The AI tier comes from RAM only (D-046). ARCore support is separate: it picks full AR or the
   * overlay AR mode ([DeviceProfile.arcoreSupported]) and never takes the on-device tutor away.
   */
  fun tier(ramGb: Float): DeviceTier =
    when {
      ramGb >= HIGH_MIN_RAM_GB -> DeviceTier.HIGH
      ramGb >= MID_MIN_RAM_GB -> DeviceTier.MID
      else -> DeviceTier.LOW
    }

  fun llmFor(tier: DeviceTier): String? =
    when (tier) {
      DeviceTier.HIGH -> HIGH_LLM
      DeviceTier.MID -> MID_LLM
      DeviceTier.LOW -> null
    }

  fun gpuSafe(ramGb: Float): Boolean = ramGb >= HIGH_MIN_RAM_GB
}

/** Source of the current [DeviceProfile]. Implemented by BRAIN (Phase 2.4). */
interface DeviceProfileProvider {
  val profile: StateFlow<DeviceProfile>

  /** Re-runs detection (e.g. after a model download) and stores the result. */
  suspend fun refresh(): Outcome<DeviceProfile>
}
