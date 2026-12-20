@file:androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class, androidx.camera.view.TransformExperimental::class)

package `in`.synacle.vigyanlens.platform.ar.impl

import android.content.Context
import android.util.Log
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.view.transform.ImageProxyTransformFactory
import androidx.camera.view.transform.CoordinateTransform
import `in`.synacle.vigyanlens.core.common.api.CameraFrameConsumer
import `in`.synacle.vigyanlens.core.common.api.ViewportMapping
import android.os.SystemClock
import java.util.concurrent.Executors
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import `in`.synacle.vigyanlens.platform.ar.api.PreviewStatus

// Preview-only adapter until the shared CameraHub owns the non-AR camera path.
internal class OverlayPreview(
  context: Context,
  private val owner: LifecycleOwner,
  private val frames: CameraFrameConsumer? = null,
  private val status: (PreviewStatus) -> Unit,
) {
  val view = PreviewView(context).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE }
  private var provider: ProcessCameraProvider? = null
  private var preview: Preview? = null
  private var analysis: ImageAnalysis? = null
  private val executor = Executors.newSingleThreadExecutor()
  private val copier = CameraImageCopier()
  @Volatile private var viewport: androidx.camera.view.transform.OutputTransform? = null
  private val updateTransform = object : Runnable {
    override fun run() {
      if (closed) return
      viewport = view.outputTransform
      view.postDelayed(this, 200)
    }
  }
  private var closed = false
  private var started = false

  fun start() {
    if (closed || started) return
    started = true
    // Overlay routes can coexist during navigation transitions. Transfer ownership before
    // binding rather than briefly asking older devices for two Preview streams.
    active?.takeIf { it !== this }?.close()
    active = this
    view.post(updateTransform)
    val pending = ProcessCameraProvider.getInstance(view.context)
    pending.addListener({
      if (!closed) {
        try {
          val source = pending.get()
          val useCase = Preview.Builder()
            .setResolutionSelector(ResolutionSelector.Builder().setResolutionStrategy(
              ResolutionStrategy(Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER),
            ).build())
            .build().also { it.surfaceProvider = view.surfaceProvider }
          provider = source
          preview = useCase
          view.previewStreamState.observe(owner) { stream ->
            if (!closed) {
              status(if (stream == PreviewView.StreamState.STREAMING) PreviewStatus.STREAMING else PreviewStatus.STARTING)
            }
          }
          val analyzer = ImageAnalysis.Builder()
            .setResolutionSelector(ResolutionSelector.Builder().setResolutionStrategy(
              ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER),
            ).build())
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setTargetRotation(view.display?.rotation ?: android.view.Surface.ROTATION_0)
            .build()
          analysis = analyzer
          analyzer.setAnalyzer(executor) { proxy ->
            val now = SystemClock.uptimeMillis()
            var reserved = false
            try {
              if (closed || frames == null || !frames.acquire(now)) return@setAnalyzer
              reserved = true
              val image = proxy.image ?: return@setAnalyzer
              val target = viewport ?: return@setAnalyzer
              val factory = ImageProxyTransformFactory().apply {
                isUsingCropRect = false; isUsingRotationDegrees = false
              }
              // Inference copies cropRect, so map that same rectangle, not the full sensor image.
              val crop = image.cropRect
              val points = floatArrayOf(crop.left.toFloat(), crop.top.toFloat(),
                crop.right.toFloat(), crop.top.toFloat(), crop.left.toFloat(), crop.bottom.toFloat())
              CoordinateTransform(factory.getOutputTransform(proxy), target).mapPoints(points)
              for (i in 0..2) { points[i * 2] /= view.width; points[i * 2 + 1] /= view.height }
              val (w, h) = copiedSize(image.cropRect.width(), image.cropRect.height())
              val buffer = frames.buffer(w, h)
              copier.copy(image, buffer)
              buffer.timestampMs = now
              buffer.rotationDegrees = proxy.imageInfo.rotationDegrees
              buffer.mapping = ViewportMapping.fromCorners(points)
              // Source is closed in finally BEFORE asynchronous submission.
              proxy.close()
              frames.submit(buffer)
              reserved = false
            } catch (e: Exception) { Log.w("VigyanArStage", "Overlay frame skipped", e) }
            finally { if (reserved) frames?.cancel(); proxy.close() }
          }
          val group = UseCaseGroup.Builder().addUseCase(useCase).addUseCase(analyzer)
          view.viewPort?.let { group.setViewPort(it) }
          // The visible overlay is the camera's single owner (PERFORMANCE_RULES §5). Release
          // any Preview left by an earlier screen; older devices cannot add Preview+Analysis
          // next to an existing Preview stream.
          source.unbindAll()
          source.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, group.build())
        } catch (error: Exception) {
          Log.w("VigyanArStage", "Overlay camera could not start", error)
          close()
          status(PreviewStatus.UNAVAILABLE)
        }
      }
    }, ContextCompat.getMainExecutor(view.context))
  }

  fun close() {
    if (closed) return
    closed = true
    if (active === this) active = null
    view.removeCallbacks(updateTransform)
    viewport = null
    view.previewStreamState.removeObservers(owner)
    preview?.let { provider?.unbind(it) }
    analysis?.let { it.clearAnalyzer(); provider?.unbind(it) }
    analysis = null
    executor.shutdown()
    preview = null
    provider = null
  }

  private companion object {
    // start/close are called on the main thread by the visible overlay's lifecycle.
    var active: OverlayPreview? = null
  }
}
