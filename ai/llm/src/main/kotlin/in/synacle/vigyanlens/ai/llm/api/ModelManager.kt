package `in`.synacle.vigyanlens.ai.llm.api

import `in`.synacle.vigyanlens.core.common.api.AppError
import `in`.synacle.vigyanlens.core.common.api.Outcome
import kotlinx.coroutines.flow.StateFlow

enum class ModelInstallState {
  NOT_DOWNLOADED,
  /** Waiting for an allowed network (Wi-Fi only by default) or for WorkManager to start. */
  QUEUED,
  DOWNLOADING,
  /** A partial file exists; [ModelManager.download] resumes it. */
  PAUSED,
  /** Download finished; checking size and SHA-256. */
  VERIFYING,
  READY,
  FAILED,
}

data class ModelStatus(
  val modelId: String,
  val state: ModelInstallState,
  val receivedBytes: Long = 0,
  val totalBytes: Long = 0,
  val bytesPerSecond: Long = 0,
  /** True when the file was pushed with adb (debug sideload) instead of downloaded. */
  val sideloaded: Boolean = false,
  val error: AppError? = null,
)

/**
 * On-device model files (PERFORMANCE_RULES.md §2): never in the APK, opt-in download, Wi-Fi only by
 * default, resumable, size + SHA-256 verified, removable. Implemented by BRAIN over the reused
 * Gallery downloader.
 */
interface ModelManager {
  /** Models this build knows about ([LlmModels.ALL]). */
  val catalog: List<LlmModel>

  val statuses: StateFlow<Map<String, ModelStatus>>

  /** Re-reads what is on disk (downloaded, partial, sideloaded). */
  suspend fun refresh()

  /**
   * Starts or resumes a download after checking free storage. With [allowMobileData] false the
   * download waits for Wi-Fi.
   */
  suspend fun download(modelId: String, allowMobileData: Boolean = false): Outcome<Unit>

  fun cancel(modelId: String)

  suspend fun delete(modelId: String): Outcome<Unit>

  /** Absolute path of a READY model file, or null. */
  fun localPath(modelId: String): String?
}
