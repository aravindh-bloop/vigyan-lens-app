package `in`.synacle.vigyanlens.ai.llm.impl

import android.app.ActivityManager
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.synacle.vigyanlens.ai.llm.api.LlmBackend
import `in`.synacle.vigyanlens.core.common.api.DeviceTiering
import `in`.synacle.vigyanlens.ai.llm.api.LlmModel
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Which backends to try, in order, for a model on this phone (PERFORMANCE_RULES.md §8: prefer
 * NPU -> GPU -> CPU, decided per device and cached).
 *
 * Measured on the Redmi Note 12 (Adreno 610, 5.5 GB): GPU init of Qwen3.5 0.8B took 416 s of
 * OpenCL kernel compilation, and HyperOS then killed the app for 1.4 GB GPU memory (cap 629 MB).
 * So GPU is only tried on phones with >= [GPU_MIN_RAM_GB] GB RAM, and a GPU that failed or loaded
 * slower than [GPU_MAX_LOAD_MS] is remembered per model and skipped next time.
 *
 * GPU memory (A.7, D-036): Android exposes no GPU-memory query, and phone GPUs share system RAM,
 * so the GPU is never initialised unless *available* RAM right now covers the model's GPU need,
 * estimated as [GPU_MEMORY_FACTOR] x file size + [GPU_MEMORY_MARGIN_BYTES].
 */
internal interface BackendPolicy {
  fun order(model: LlmModel): List<LlmBackend>

  /** Records how a backend did, so a bad GPU is not retried. */
  fun report(model: LlmModel, backend: LlmBackend, ok: Boolean, loadMs: Long)
}

@Singleton
internal class DeviceBackendPolicy @Inject constructor(@ApplicationContext context: Context) : BackendPolicy {
  private val prefs = context.getSharedPreferences("llm_backend_policy", Context.MODE_PRIVATE)
  private val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
  private val ramGb: Float = memInfo().totalMem / (1024f * 1024f * 1024f)

  private fun memInfo() = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }

  override fun order(model: LlmModel): List<LlmBackend> =
    order(model, ramGb, gpuBad = prefs.getBoolean(key(model), false), availableBytes = memInfo().availMem)

  override fun report(model: LlmModel, backend: LlmBackend, ok: Boolean, loadMs: Long) {
    if (backend == LlmBackend.GPU && (!ok || loadMs > GPU_MAX_LOAD_MS)) prefs.edit().putBoolean(key(model), true).apply()
  }

  private fun key(model: LlmModel) = "gpu_bad_${model.id}"

  companion object {
    const val GPU_MIN_RAM_GB = DeviceTiering.HIGH_MIN_RAM_GB // "8 GB" phones report ~7.3-7.7 GB usable
    const val GPU_MAX_LOAD_MS = 60_000L

    const val GPU_MEMORY_FACTOR = 1.2
    const val GPU_MEMORY_MARGIN_BYTES = 512L * 1024 * 1024

    fun gpuNeedBytes(model: LlmModel): Long = (model.sizeBytes * GPU_MEMORY_FACTOR).toLong() + GPU_MEMORY_MARGIN_BYTES

    fun order(model: LlmModel, ramGb: Float, gpuBad: Boolean, availableBytes: Long = Long.MAX_VALUE): List<LlmBackend> =
      if (
        model.preferredBackend == LlmBackend.CPU ||
          ramGb < GPU_MIN_RAM_GB ||
          gpuBad ||
          availableBytes < gpuNeedBytes(model)
      ) listOf(LlmBackend.CPU)
      else listOf(LlmBackend.GPU, LlmBackend.CPU)
  }
}
