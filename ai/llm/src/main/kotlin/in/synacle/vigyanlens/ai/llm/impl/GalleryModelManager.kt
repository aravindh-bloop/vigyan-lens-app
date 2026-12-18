package `in`.synacle.vigyanlens.ai.llm.impl

import android.content.Context
import android.os.StatFs
import android.util.Log
import androidx.work.NetworkType
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.synacle.vigyanlens.ai.llm.api.LlmModel
import `in`.synacle.vigyanlens.ai.llm.api.LlmModels
import `in`.synacle.vigyanlens.ai.llm.api.ModelInstallState
import `in`.synacle.vigyanlens.ai.llm.api.ModelManager
import `in`.synacle.vigyanlens.ai.llm.api.ModelStatus
import `in`.synacle.vigyanlens.core.common.api.AppDispatchers
import `in`.synacle.vigyanlens.core.common.api.AppError
import `in`.synacle.vigyanlens.core.common.api.Outcome
import `in`.synacle.vigyanlens.gallery.GalleryLifecycleProvider
import `in`.synacle.vigyanlens.gallery.common.getModelStorageDir
import `in`.synacle.vigyanlens.gallery.data.DefaultDownloadRepository
import `in`.synacle.vigyanlens.gallery.data.DownloadStorageManager
import `in`.synacle.vigyanlens.gallery.data.Model
import `in`.synacle.vigyanlens.gallery.data.ModelDownloadInfo
import `in`.synacle.vigyanlens.gallery.data.ModelDownloadStatusType
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * [ModelManager] over the reused Gallery downloader (WorkManager worker with HTTP Range resume).
 * Adds what Gallery lacks: Wi-Fi-only by default, a free-space check, and SHA-256 verification.
 *
 * Debug sideload: adb can only push to external storage, so a file pushed to
 * `<externalFilesDir>/sideload/<fileName>` with the right size is moved once into internal storage
 * (`<filesDir>/sideload/`), because loading through FUSE is slow. See tools/models/sideload.sh.
 */
@Singleton
internal class GalleryModelManager
@Inject
constructor(@ApplicationContext private val context: Context, private val dispatchers: AppDispatchers) : ModelManager {
  override val catalog: List<LlmModel> = LlmModels.ALL
  private val _statuses = MutableStateFlow(catalog.associate { it.id to ModelStatus(it.id, ModelInstallState.NOT_DOWNLOADED) })
  override val statuses: StateFlow<Map<String, ModelStatus>> = _statuses

  private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
  private val allowMobile = ConcurrentHashMap<String, Boolean>()
  private val lifecycle = GalleryLifecycleProvider().apply { isAppInForeground = true }
  private val repository by lazy {
    DefaultDownloadRepository(
      context = context,
      lifecycleProvider = lifecycle,
      logAnalyticsEvent = { _, _ -> },
      requiredNetworkType = { m -> if (allowMobile[m.name] == true) NetworkType.CONNECTED else NetworkType.UNMETERED },
    )
  }
  private val storage by lazy { DownloadStorageManager(context) }
  private val galleryModels = catalog.associate { it.id to toGallery(it) }

  init {
    scope.launch { refresh() }
  }

  private fun toGallery(m: LlmModel): Model =
    Model(
      name = m.id,
      downloadInfo =
        ModelDownloadInfo(
          url = m.downloadUrl,
          sizeInBytes = m.sizeBytes,
          downloadFileName = m.fileName,
          version = commitOf(m.downloadUrl),
        ),
    )

  private fun pushedFile(m: LlmModel): File? = context.getExternalFilesDir("sideload")?.let { File(it, m.fileName) }

  private fun sideloadFile(m: LlmModel): File = File(File(context.filesDir, "sideload").apply { mkdirs() }, m.fileName)

  /** Moves an adb-pushed file from external to internal storage (copy + delete, FUSE can't rename across). */
  private fun adoptPushed(m: LlmModel) {
    val pushed = pushedFile(m) ?: return
    if (!pushed.exists() || pushed.length() != m.sizeBytes) return
    set(ModelStatus(m.id, ModelInstallState.VERIFYING, 0, m.sizeBytes, sideloaded = true))
    val target = sideloadFile(m)
    val t0 = System.nanoTime()
    pushed.copyTo(target, overwrite = true, bufferSize = 1 shl 20)
    Log.i(TAG, "moved sideloaded ${m.fileName} to internal storage in ${(System.nanoTime() - t0) / 1_000_000} ms")
    pushed.delete()
    pushed.parentFile?.listFiles { f -> f.name.startsWith(m.fileName + "_") }?.forEach { it.delete() }
  }

  private fun downloadedFile(m: LlmModel): File = File(galleryModels.getValue(m.id).getPath(context))

  private fun verifiedMarker(f: File) = File(f.parentFile, f.name + ".verified")

  private val refreshLock = Mutex()

  override suspend fun refresh() =
    withContext(dispatchers.io) { refreshLock.withLock { refreshLocked() } }

  private fun refreshLocked() {
      for (m in catalog) {
        adoptPushed(m)
        val side = sideloadFile(m)
        if (side.exists() && side.length() == m.sizeBytes) {
          set(ModelStatus(m.id, ModelInstallState.READY, m.sizeBytes, m.sizeBytes, sideloaded = true))
          continue
        }
        val current = _statuses.value[m.id]?.state
        if (current == ModelInstallState.DOWNLOADING || current == ModelInstallState.QUEUED || current == ModelInstallState.VERIFYING) continue
        val s = storage.getModelDownloadStatus(galleryModels.getValue(m.id))
        set(
          when (s.status) {
            ModelDownloadStatusType.SUCCEEDED ->
              if (verifiedMarker(downloadedFile(m)).exists()) ModelStatus(m.id, ModelInstallState.READY, m.sizeBytes, m.sizeBytes)
              else verify(m)
            ModelDownloadStatusType.PARTIALLY_DOWNLOADED -> ModelStatus(m.id, ModelInstallState.PAUSED, s.receivedBytes, m.sizeBytes)
            else -> ModelStatus(m.id, ModelInstallState.NOT_DOWNLOADED, 0, m.sizeBytes)
          }
        )
      }
  }

  override suspend fun download(modelId: String, allowMobileData: Boolean): Outcome<Unit> {
    val m = LlmModels.byId(modelId) ?: return Outcome.Err(AppError.Invalid("unknown model $modelId"))
    val status = _statuses.value[modelId]
    if (status?.state == ModelInstallState.READY) return Outcome.Unit
    // The download plus the CPU weight cache LiteRT-LM builds next to it on first load
    // (measured: 765 MB for a 965 MB model, i.e. ~0.8x).
    val needed = m.sizeBytes - (status?.receivedBytes ?: 0) + (m.sizeBytes * CACHE_FACTOR).toLong()
    val free = withContext(dispatchers.io) { StatFs(getModelStorageDir(context).absolutePath).availableBytes }
    if (free < needed + STORAGE_MARGIN_BYTES) {
      return Outcome.Err(AppError.Unavailable("not enough storage: need ${mb(needed + STORAGE_MARGIN_BYTES)} MB, free ${mb(free)} MB"))
    }
    allowMobile[m.id] = allowMobileData
    set(ModelStatus(m.id, ModelInstallState.QUEUED, status?.receivedBytes ?: 0, m.sizeBytes))
    repository.downloadModel(task = null, model = galleryModels.getValue(m.id), includeExtraDataFiles = false) { _, s ->
      when (s.status) {
        ModelDownloadStatusType.IN_PROGRESS ->
          set(ModelStatus(m.id, ModelInstallState.DOWNLOADING, s.receivedBytes, m.sizeBytes, s.bytesPerSecond))
        ModelDownloadStatusType.PARTIALLY_DOWNLOADED -> set(ModelStatus(m.id, ModelInstallState.PAUSED, s.receivedBytes, m.sizeBytes))
        ModelDownloadStatusType.SUCCEEDED -> scope.launch { set(verify(m)) }
        ModelDownloadStatusType.FAILED ->
          set(ModelStatus(m.id, ModelInstallState.FAILED, s.receivedBytes, m.sizeBytes, error = AppError.Unknown(s.errorMessage.ifEmpty { "download failed" })))
        else -> Unit
      }
    }
    return Outcome.Unit
  }

  private fun verify(m: LlmModel): ModelStatus {
    set(ModelStatus(m.id, ModelInstallState.VERIFYING, m.sizeBytes, m.sizeBytes))
    val f = downloadedFile(m)
    val problem = FileVerifier.check(f, m.sizeBytes, m.sha256)
    return if (problem == null) {
      verifiedMarker(f).writeText(m.sha256 ?: "size-only")
      ModelStatus(m.id, ModelInstallState.READY, m.sizeBytes, m.sizeBytes)
    } else {
      Log.w(TAG, "${m.id} failed verification: $problem; deleting")
      storage.deleteDirFromModelsDir(galleryModels.getValue(m.id).normalizedName)
      ModelStatus(m.id, ModelInstallState.FAILED, error = AppError.Invalid("verification failed: $problem"))
    }
  }

  override fun cancel(modelId: String) {
    val gm = galleryModels[modelId] ?: return
    repository.cancelDownloadModel(gm)
    scope.launch { refresh() }
  }

  override suspend fun delete(modelId: String): Outcome<Unit> =
    withContext(dispatchers.io) {
      val m = LlmModels.byId(modelId) ?: return@withContext Outcome.Err(AppError.Invalid("unknown model $modelId"))
      galleryModels[modelId]?.let {
        repository.cancelDownloadModel(it)
        storage.deleteDirFromModelsDir(it.normalizedName)
      }
      sideloadFile(m).let { f ->
        f.delete()
        deleteRuntimeCaches(f)
      }
      pushedFile(m)?.delete()
      deleteRuntimeCaches(downloadedFile(m))
      set(ModelStatus(m.id, ModelInstallState.NOT_DOWNLOADED, 0, m.sizeBytes))
      Outcome.Unit
    }

  override fun localPath(modelId: String): String? {
    val m = LlmModels.byId(modelId) ?: return null
    if (_statuses.value[modelId]?.state != ModelInstallState.READY) return null
    val side = sideloadFile(m)
    if (side.exists() && side.length() == m.sizeBytes) return side.absolutePath
    return downloadedFile(m).takeIf { it.exists() }?.absolutePath
  }

  /** LiteRT-LM writes `<file>_<stamp>_<size>.xnnpack_cache` and `..._mldrift_*.bin` next to the model. */
  private fun deleteRuntimeCaches(model: File) {
    model.parentFile?.listFiles { f -> f.name.startsWith(model.name + "_") }?.forEach { it.delete() }
  }

  private fun set(status: ModelStatus) = _statuses.update { it + (status.modelId to status) }

  companion object {
    private const val TAG = "VL_ModelManager"
    private const val STORAGE_MARGIN_BYTES = 300L * 1024 * 1024
    private const val CACHE_FACTOR = 0.8

    private fun mb(b: Long) = b / (1024 * 1024)

    /** The pinned commit from a `.../resolve/<commit>/<file>` URL, used as Gallery's version dir. */
    fun commitOf(url: String): String = url.substringAfter("/resolve/").substringBefore('/')
  }
}
