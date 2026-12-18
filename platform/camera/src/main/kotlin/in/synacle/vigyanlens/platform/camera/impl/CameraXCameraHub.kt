package `in`.synacle.vigyanlens.platform.camera.impl

import android.content.Context
import android.util.Log
import android.util.Size
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.synacle.vigyanlens.core.common.api.AppDispatchers
import `in`.synacle.vigyanlens.core.common.api.AppError
import `in`.synacle.vigyanlens.core.common.api.Outcome
import `in`.synacle.vigyanlens.platform.camera.api.ArFrameSource
import `in`.synacle.vigyanlens.platform.camera.api.CameraHub
import `in`.synacle.vigyanlens.platform.camera.api.CameraState
import `in`.synacle.vigyanlens.platform.camera.api.Frame
import `in`.synacle.vigyanlens.platform.camera.api.FramePlane
import `in`.synacle.vigyanlens.platform.camera.api.FrameSize
import `in`.synacle.vigyanlens.platform.camera.api.FrameSourceKind
import java.lang.ref.WeakReference
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * The single camera owner (PERFORMANCE_RULES §5). CameraX back camera with one ImageAnalysis use
 * case (YUV_420_888, KEEP_ONLY_LATEST) on its own thread; frames fan out through
 * [FrameDistributor]. The camera is bound only while a screen has called [start] **and** at
 * least one consumer collects [frames]; it unbinds (torch off) when the last consumer leaves,
 * on [stop], or when the lifecycle stops. While an [ArFrameSource] is set, CameraX is unbound
 * and the ARCore session feeds the same consumers.
 */
@Singleton
internal class CameraXCameraHub
@Inject
constructor(@ApplicationContext private val context: Context, private val dispatchers: AppDispatchers) : CameraHub {
  private val scope = CoroutineScope(SupervisorJob() + dispatchers.main)
  private val _state = MutableStateFlow<CameraState>(CameraState.Off)
  override val state: StateFlow<CameraState> = _state

  private val distributor = FrameDistributor { n -> scope.launch { reconcile() } }
  private val analysisExecutor = Executors.newSingleThreadExecutor { r -> Thread(r, "camera-analysis") }

  private var owner: WeakReference<LifecycleOwner>? = null
  private var provider: ProcessCameraProvider? = null
  private var analysis: ImageAnalysis? = null
  private var camera: Camera? = null
  private var boundSize: FrameSize? = null
  private var torchOn = false

  private var arSource: ArFrameSource? = null
  private var arJob: Job? = null

  // One reused wrapper for CameraX images (planes re-pointed per frame): no allocation per frame.
  private var proxyFrame: Frame? = null

  override fun start(owner: LifecycleOwner) {
    this.owner = WeakReference(owner)
    scope.launch { reconcile() }
  }

  override fun stop() {
    owner = null
    scope.launch { reconcile() }
  }

  override fun frames(consumerId: String, size: FrameSize, maxHz: Int): Flow<Frame> = distributor.frames(consumerId, size, maxHz)

  override suspend fun torch(on: Boolean): Outcome<Unit> =
    withContext(dispatchers.main) {
      val ar = arSource
      if (ar != null) {
        return@withContext if (ar.setTorch(on)) Outcome.Ok(Unit).also { setTorchState(on) } else Outcome.Err(AppError.Unavailable("AR session could not set the torch"))
      }
      val cam = camera ?: return@withContext Outcome.Err(AppError.Unavailable("camera is not running"))
      if (!cam.cameraInfo.hasFlashUnit()) return@withContext Outcome.Err(AppError.Unavailable("this phone has no torch"))
      val ok = suspendCancellableCoroutine { cont ->
        val f = cam.cameraControl.enableTorch(on)
        f.addListener({ cont.resume(runCatching { f.get() }.isSuccess) }, ContextCompat.getMainExecutor(context))
      }
      if (ok) {
        setTorchState(on)
        Outcome.Ok(Unit)
      } else Outcome.Err(AppError.Unavailable("torch failed"))
    }

  override fun setArFrameSource(source: ArFrameSource?) {
    scope.launch {
      arJob?.cancel()
      arSource = source
      if (source != null) {
        unbindCameraX()
        arJob = scope.launch(dispatchers.default) { source.frames.collect { distributor.distribute(it) } }
        _state.value = CameraState.Running(FrameSourceKind.ARCORE, torchOn = false)
      }
      reconcile()
    }
  }

  private fun setTorchState(on: Boolean) {
    torchOn = on
    val s = _state.value
    if (s is CameraState.Running) _state.value = s.copy(torchOn = on)
  }

  /** Binds or unbinds CameraX to match: started + consumers + no AR source. Main thread. */
  private suspend fun reconcile() {
    if (arSource != null) return
    val lifecycleOwner = owner?.get()
    val want = lifecycleOwner != null && distributor.count > 0
    if (!want) {
      unbindCameraX()
      return
    }
    val size = distributor.largestRequest() ?: return
    if (camera != null && boundSize == size) return
    _state.value = CameraState.Starting
    val p = provider ?: awaitProvider().also { provider = it }
    if (p == null) {
      _state.value = CameraState.Failed("camera provider unavailable")
      return
    }
    val a =
      ImageAnalysis.Builder()
        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
        .setResolutionSelector(
          ResolutionSelector.Builder()
            .setResolutionStrategy(ResolutionStrategy(Size(size.width, size.height), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
            .build()
        )
        .build()
    a.setAnalyzer(analysisExecutor, ::analyze)
    try {
      p.unbindAll()
      camera = p.bindToLifecycle(lifecycleOwner!!, CameraSelector.DEFAULT_BACK_CAMERA, a)
      analysis = a
      boundSize = size
      torchOn = false
      _state.value = CameraState.Running(FrameSourceKind.CAMERAX, torchOn = false)
      Log.i(TAG, "bound for ${distributor.count} consumer(s), analysis ~${size.width}x${size.height}")
    } catch (e: Exception) {
      Log.w(TAG, "bind failed", e)
      _state.value = CameraState.Failed(e.message ?: "bind failed")
    }
  }

  private fun unbindCameraX() {
    val a = analysis ?: run {
      if (arSource == null) _state.value = CameraState.Off
      return
    }
    a.clearAnalyzer()
    provider?.unbind(a) // also turns the torch off
    analysis = null
    camera = null
    boundSize = null
    torchOn = false
    if (arSource == null) _state.value = CameraState.Off
    Log.i(TAG, "camera unbound")
  }

  private suspend fun awaitProvider(): ProcessCameraProvider? = suspendCancellableCoroutine { cont ->
    val f = ProcessCameraProvider.getInstance(context)
    f.addListener({ cont.resume(runCatching { f.get() }.getOrNull()) }, ContextCompat.getMainExecutor(context))
  }

  /** Analysis thread: wrap the image's planes (no copy) and fan out; consumers copy/scale. */
  private fun analyze(image: ImageProxy) {
    try {
      val planes = image.planes
      val f = proxyFrame?.takeIf { it.width == image.width && it.height == image.height }
        ?: Frame(
            image.width,
            image.height,
            0,
            0,
            FramePlane(planes[0].buffer, planes[0].rowStride, planes[0].pixelStride),
            FramePlane(planes[1].buffer, planes[1].rowStride, planes[1].pixelStride),
            FramePlane(planes[2].buffer, planes[2].rowStride, planes[2].pixelStride),
          )
          .also { proxyFrame = it }
      f.y.set(planes[0].buffer, planes[0].rowStride, planes[0].pixelStride)
      f.u.set(planes[1].buffer, planes[1].rowStride, planes[1].pixelStride)
      f.v.set(planes[2].buffer, planes[2].rowStride, planes[2].pixelStride)
      f.timestampNs = image.imageInfo.timestamp
      f.rotationDegrees = image.imageInfo.rotationDegrees
      distributor.distribute(f)
    } finally {
      image.close()
    }
  }

  companion object {
    private const val TAG = "VL_Camera"
  }
}
