package `in`.synacle.vigyanlens.platform.ar.impl

import android.content.Context
import android.os.SystemClock
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import com.google.ar.core.Coordinates2d
import com.google.ar.core.exceptions.NotYetAvailableException
import `in`.synacle.vigyanlens.core.common.api.CameraFrameConsumer
import `in`.synacle.vigyanlens.core.common.api.ViewportMapping
import android.util.Log
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleRegistry
import com.google.ar.core.Config
import com.google.ar.core.Plane
import com.google.ar.core.TrackingFailureReason
import com.google.ar.core.TrackingState
import `in`.synacle.vigyanlens.platform.ar.api.ArGuidance
import `in`.synacle.vigyanlens.platform.ar.api.ArMode
import `in`.synacle.vigyanlens.platform.ar.api.ArSessionState
import `in`.synacle.vigyanlens.platform.ar.api.PreviewStatus
import io.github.sceneview.ar.ARSceneView

/** A single host serializes the two camera backends on the main thread. */
internal class ArRenderHost(
  context: Context,
  private val stage: StageController,
  private val routeLifecycle: Lifecycle,
  private val objects: ObjectController,
  private val frames: CameraFrameConsumer? = null,
  private val interaction: `in`.synacle.vigyanlens.platform.ar.api.HandInteraction? = null,
) : FrameLayout(context) {
  private val imageCorners = floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f)
  private val viewportCorners = FloatArray(6)
  private val cameraCopier = CameraImageCopier()
  private var sensorOrientation = 90
  private val routeObserver = LifecycleEventObserver { _, event ->
    if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_DESTROY) release()
  }

  init { routeLifecycle.addObserver(routeObserver) }

  fun dispose() {
    routeLifecycle.removeObserver(routeObserver)
    release()
  }
  private var activeGeneration = -1
  private var renderer: ARSceneView? = null
  private var overlayRenderer: io.github.sceneview.SceneView? = null
  private var objectRenderer: ObjectRenderer? = null
  private var preview: OverlayPreview? = null
  private var owner: RenderLifecycle? = null
  private var frameAt = 0L
  private var token = -1
  private val arWatchdog = object : Runnable {
    override fun run() {
      if (renderer == null || !stage.accepts(token, ArMode.ARCORE)) return
      if (SystemClock.uptimeMillis() - frameAt > AR_TIMEOUT_MS) {
        Log.w(TAG, "ARCore stopped delivering frames")
        stage.fail(token)
      } else {
        postDelayed(this, 1000)
      }
    }
  }
  private val previewTimeout = Runnable {
    if (preview != null && stage.state.value.preview == PreviewStatus.STARTING) {
      preview?.close()
      preview?.view?.let { removeView(it) }
      stage.preview(token, PreviewStatus.UNAVAILABLE)
    }
  }

  fun render(state: ArSessionState, generation: Int) {
    if (generation == activeGeneration) return
    release()
    activeGeneration = generation
    token = generation
    val mode = state.mode ?: return
    if (!stage.accepts(generation, mode)) return
    if (mode == ArMode.OVERLAY && state.preview == PreviewStatus.OFF) return

    val lifecycleOwner = RenderLifecycle()
    owner = lifecycleOwner
    if (mode == ArMode.ARCORE) {
      try {
        showAr(lifecycleOwner, generation)
      } catch (error: Exception) {
        Log.w(TAG, "AR view could not start", error)
        release()
        stage.fail(generation)
      } catch (error: LinkageError) {
        Log.w(TAG, "AR renderer could not load", error)
        release()
        stage.fail(generation)
      }
    } else {
      val camera = OverlayPreview(context, lifecycleOwner, frames) { stage.preview(generation, it) }
      preview = camera
      addView(camera.view, LayoutParams(-1, -1))
      try {
        val scene = io.github.sceneview.SceneView(context, isOpaque = false)
        overlayRenderer = scene
        scene.lifecycle = lifecycleOwner.lifecycle
        scene.cameraNode.position = io.github.sceneview.math.Position(0f, .04f, .6f)
        addView(scene, LayoutParams(-1, -1))
        objectRenderer = ObjectRenderer(scene, objects, ArMode.OVERLAY, interaction)
      } catch (error: Exception) {
        Log.w(TAG, "Overlay renderer failed", error)
        objects.error(`in`.synacle.vigyanlens.platform.ar.api.PlacementStatus.LOAD_FAILED)
      }
      lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED
      camera.start()
      postDelayed(previewTimeout, AR_TIMEOUT_MS)
    }
  }

  private fun showAr(owner: RenderLifecycle, generation: Int) {
    var lastScan = -SCAN_INTERVAL_MS
    var previousTracking = false
    val view = object : ARSceneView(
      context = context,
      sessionConfiguration = { _, config ->
        config.planeFindingMode = Config.PlaneFindingMode.HORIZONTAL
        config.depthMode = Config.DepthMode.DISABLED
        // Plane guides are unlit. Skip environmental lighting until a scene needs it.
        config.lightEstimationMode = Config.LightEstimationMode.DISABLED
      },
      onSessionResumed = { session ->
        stage.initialized(generation, session.isDepthModeSupported(Config.DepthMode.AUTOMATIC))
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        sensorOrientation = manager.getCameraCharacteristics(session.cameraConfig.cameraId)
          .get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
      },
      onSessionFailed = { error ->
        Log.w(TAG, "ARCore session failed", error)
        stage.fail(generation)
      },
      onSessionUpdated = { session, frame ->
        objectRenderer?.tracking()
        frameAt = SystemClock.uptimeMillis()
        val camera = frame.camera
        val tracking = camera.trackingState == TrackingState.TRACKING
        if (tracking != previousTracking || frameAt - lastScan >= SCAN_INTERVAL_MS) {
          previousTracking = tracking
          lastScan = frameAt
          var count = 0
          if (tracking) {
            for (plane in session.getAllTrackables(Plane::class.java)) {
              if (isUsablePlane(
                plane.type == Plane.Type.HORIZONTAL_UPWARD_FACING,
                plane.trackingState == TrackingState.TRACKING,
                plane.subsumedBy != null,
              )) count++
            }
          }
          stage.tracking(generation, tracking, count, if (tracking) null else camera.trackingFailureReason.toGuidance())
        }
        val now = SystemClock.uptimeMillis()
        if (frames?.acquire(now) == true) {
          try {
            val copied = frame.acquireCameraImage().use { image ->
              val (w, h) = copiedSize(image.cropRect.width(), image.cropRect.height())
              val buffer = frames.buffer(w, h)
              cameraCopier.copy(image, buffer)
              buffer.timestampMs = now
              buffer.rotationDegrees = (sensorOrientation - (display?.rotation ?: 0) * 90 + 360) % 360
              // ARCore accounts for display rotation and camera-background viewport cropping.
              frame.transformCoordinates2d(Coordinates2d.IMAGE_NORMALIZED, imageCorners,
                Coordinates2d.VIEW_NORMALIZED, viewportCorners)
              buffer.mapping = ViewportMapping.fromCorners(viewportCorners)
              buffer
            }
            frames.submit(copied)
          } catch (_: NotYetAvailableException) { frames.cancel() }
            catch (e: Exception) { frames.cancel(); Log.w(TAG, "CPU frame skipped", e) }
        }
      },
    ) {
      // The Compose host owns permission and AR service installation. No SceneView launchers.
      override val activity: ComponentActivity? get() = null
    }
    renderer = view
    objectRenderer = ObjectRenderer(view, objects, ArMode.ARCORE, interaction)
    view.keepScreenOn = false
    view.planeRenderer.isShadowReceiver = false
    view.planeRenderer.maxHitTestPerSecond = 10
    frameAt = SystemClock.uptimeMillis()
    view.lifecycle = owner.lifecycle
    addView(view, LayoutParams(-1, -1))
    owner.registry.currentState = Lifecycle.State.RESUMED
    postDelayed(arWatchdog, AR_TIMEOUT_MS)
  }

  fun release() {
    frames?.sourceStopped()
    activeGeneration = -1
    removeCallbacks(arWatchdog)
    removeCallbacks(previewTimeout)
    val child = renderer
    val lifecycle = owner?.registry
    // Move through onPause before destroying or binding any replacement camera.
    if (lifecycle?.currentState?.isAtLeast(Lifecycle.State.STARTED) == true) {
      try {
        lifecycle.currentState = Lifecycle.State.CREATED
      } catch (error: RuntimeException) {
        Log.w(TAG, "AR camera pause failed", error)
      }
    }
    objectRenderer?.close()
    objectRenderer = null
    overlayRenderer?.let { it.lifecycle = null; it.destroy() }
    overlayRenderer = null
    preview?.close()
    preview = null
    if (child != null) {
      // SceneView detaches and destroys its own resources. Strip the observer to prevent a second
      // destroy via the private lifecycle when the child is detached.
      child.lifecycle = null
      child.destroy()
    }
    removeAllViews()
    if (lifecycle?.currentState?.isAtLeast(Lifecycle.State.CREATED) == true) {
      lifecycle.currentState = Lifecycle.State.DESTROYED
    }
    renderer = null
    owner = null
  }

  private class RenderLifecycle : LifecycleOwner {
    val registry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = registry
  }

  private companion object {
    const val TAG = "VigyanArStage"
    const val SCAN_INTERVAL_MS = 200L
    const val AR_TIMEOUT_MS = 8_000L
  }
}

private fun TrackingFailureReason.toGuidance() = when (this) {
  TrackingFailureReason.INSUFFICIENT_LIGHT -> ArGuidance.MORE_LIGHT
  TrackingFailureReason.INSUFFICIENT_FEATURES -> ArGuidance.TEXTURED_SURFACE
  TrackingFailureReason.CAMERA_UNAVAILABLE -> ArGuidance.CAMERA_UNAVAILABLE
  else -> ArGuidance.MOVE_SLOWLY
}
