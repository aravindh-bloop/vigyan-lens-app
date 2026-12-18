package `in`.synacle.vigyanlens.core.perf.impl

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.ar.core.ArCoreApk
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.synacle.vigyanlens.core.common.api.AppDispatchers
import `in`.synacle.vigyanlens.core.common.api.AppError
import `in`.synacle.vigyanlens.core.common.api.DeviceProfile
import `in`.synacle.vigyanlens.core.common.api.DeviceProfileProvider
import `in`.synacle.vigyanlens.core.common.api.DeviceTiering
import `in`.synacle.vigyanlens.core.common.api.Outcome
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Context.deviceStore by preferencesDataStore(name = "device_profile")

/**
 * Detects the [DeviceProfile] once (first launch, or when the OS version changes) and stores it in
 * DataStore; later launches publish the stored profile at once. Until then [profile] is
 * [DeviceProfile.UNKNOWN] (the safe LOW default). Detection: RAM from ActivityManager, ARCore from
 * `ArCoreApk.checkAvailability` (polled while it is still checking), SoC, API level; tier, model
 * and GPU-safe flag from [DeviceTiering].
 */
@Singleton
internal class AndroidDeviceProfileProvider
@Inject
constructor(@ApplicationContext private val context: Context, private val dispatchers: AppDispatchers) : DeviceProfileProvider {
  private val _profile = MutableStateFlow(DeviceProfile.UNKNOWN)
  override val profile: StateFlow<DeviceProfile> = _profile
  private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)

  init {
    scope.launch {
      val stored = load()
      val rulesVersion = context.deviceStore.data.first()[K_RULES]
      if (stored != null && stored.apiLevel == Build.VERSION.SDK_INT && rulesVersion == RULES_VERSION) {
        _profile.value = stored
        Log.i(TAG, "stored profile: $stored")
      } else {
        refresh()
      }
    }
  }

  override suspend fun refresh(): Outcome<DeviceProfile> =
    withContext(dispatchers.io) {
      try {
        val p = detect()
        save(p)
        _profile.value = p
        Log.i(TAG, "detected profile: $p")
        Outcome.Ok(p)
      } catch (e: Exception) {
        Log.w(TAG, "detection failed", e)
        Outcome.Err(AppError.Unknown("device detection failed: ${e.message}"))
      }
    }

  private suspend fun detect(): DeviceProfile {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val ramGb = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }.totalMem / (1024f * 1024f * 1024f)
    val arcore = arcoreSupported()
    val tier = DeviceTiering.tier(ramGb)
    return DeviceProfile(
      tier = tier,
      ramGb = ramGb,
      arcoreSupported = arcore,
      chosenLlmId = DeviceTiering.llmFor(tier),
      socModel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL else Build.HARDWARE,
      apiLevel = Build.VERSION.SDK_INT,
      gpuSafe = DeviceTiering.gpuSafe(ramGb),
      detected = true,
    )
  }

  /** ARCore "supported" means the device is on Google's list (installed or installable). */
  private suspend fun arcoreSupported(): Boolean {
    var last: ArCoreApk.Availability? = null
    repeat(ARCORE_CHECK_TRIES) {
      val a = runCatching { ArCoreApk.getInstance().checkAvailability(context) }.getOrNull() ?: return false
      last = a
      if (!a.isTransient) {
        Log.i(TAG, "ARCore availability: $a")
        return a.isSupported
      }
      delay(ARCORE_CHECK_DELAY_MS)
    }
    Log.i(TAG, "ARCore availability still $last after ${ARCORE_CHECK_TRIES * ARCORE_CHECK_DELAY_MS} ms: treating as unsupported (overlay AR)")
    return false
  }

  private suspend fun load(): DeviceProfile? {
    val p = context.deviceStore.data.first()
    val tier = p[K_TIER] ?: return null
    return DeviceProfile(
      tier = runCatching { enumValueOf<`in`.synacle.vigyanlens.core.common.api.DeviceTier>(tier) }.getOrNull() ?: return null,
      ramGb = p[K_RAM] ?: return null,
      arcoreSupported = p[K_ARCORE] ?: false,
      chosenLlmId = p[K_LLM]?.ifEmpty { null },
      socModel = p[K_SOC] ?: "unknown",
      apiLevel = p[K_API] ?: 0,
      gpuSafe = p[K_GPU] ?: false,
      detected = true,
    )
  }

  private suspend fun save(d: DeviceProfile) {
    context.deviceStore.edit {
      it[K_TIER] = d.tier.name
      it[K_RAM] = d.ramGb
      it[K_ARCORE] = d.arcoreSupported
      it[K_LLM] = d.chosenLlmId ?: ""
      it[K_SOC] = d.socModel
      it[K_API] = d.apiLevel
      it[K_GPU] = d.gpuSafe
      it[K_RULES] = RULES_VERSION
    }
  }

  companion object {
    private const val TAG = "VL_Device"
    private const val ARCORE_CHECK_TRIES = 10
    private const val ARCORE_CHECK_DELAY_MS = 200L
    private val K_TIER = stringPreferencesKey("tier")
    private val K_RAM = floatPreferencesKey("ram_gb")
    private val K_ARCORE = booleanPreferencesKey("arcore")
    private val K_LLM = stringPreferencesKey("llm")
    private val K_SOC = stringPreferencesKey("soc")
    private val K_API = intPreferencesKey("api")
    private val K_GPU = booleanPreferencesKey("gpu_safe")
    private val K_RULES = intPreferencesKey("rules_version")
    /** Bump when DeviceTiering changes, so stored profiles are detected again (2 = D-046). */
    private const val RULES_VERSION = 2
  }
}
