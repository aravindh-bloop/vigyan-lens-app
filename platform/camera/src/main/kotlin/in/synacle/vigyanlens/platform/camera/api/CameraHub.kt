package `in`.synacle.vigyanlens.platform.camera.api

import androidx.lifecycle.LifecycleOwner
import `in`.synacle.vigyanlens.core.common.api.Outcome
import java.nio.ByteBuffer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

data class FrameSize(val width: Int, val height: Int)

/** One plane of a YUV_420_888 image. Mutable so the hub can re-point it per frame without allocating. */
class FramePlane(buffer: ByteBuffer, rowStride: Int, pixelStride: Int) {
  var buffer: ByteBuffer = buffer
  var rowStride: Int = rowStride
  var pixelStride: Int = pixelStride

  fun set(buffer: ByteBuffer, rowStride: Int, pixelStride: Int) {
    this.buffer = buffer
    this.rowStride = rowStride
    this.pixelStride = pixelStride
  }
}

/**
 * A camera frame as YUV_420_888 planes (no Bitmap, PERFORMANCE_RULES.md §5).
 *
 * Lifetime: a [Frame] is only valid inside the collector call that received it; the hub reuses
 * its buffers for later frames. Copy what you need (e.g. a 64x48 ROI mean) before returning.
 */
class Frame(
  val width: Int,
  val height: Int,
  timestampNs: Long,
  rotationDegrees: Int,
  val y: FramePlane,
  val u: FramePlane,
  val v: FramePlane,
) {
  /** Capture time (ns, camera clock). Mutable so the hub can reuse one Frame per consumer. */
  var timestampNs: Long = timestampNs

  /** Clockwise rotation to apply to the image to show it upright. */
  var rotationDegrees: Int = rotationDegrees
}

enum class FrameSourceKind {
  CAMERAX,
  ARCORE,
}

sealed interface CameraState {
  data object Off : CameraState

  data object Starting : CameraState

  data class Running(val source: FrameSourceKind, val torchOn: Boolean) : CameraState

  data class Failed(val reason: String) : CameraState
}

/**
 * The single owner of the camera (MASTER.md platform/camera). Everyone else consumes frames from
 * here; nobody opens a second camera stream. Implemented by BRAIN.
 *
 * Lifecycle: the screen calls [start] with its lifecycle owner and [stop] when it leaves. Frames
 * flow only while at least one consumer collects [frames]; the camera turns off when the last
 * collector cancels or the lifecycle stops.
 */
interface CameraHub {
  val state: StateFlow<CameraState>

  fun start(owner: LifecycleOwner)

  fun stop()

  /**
   * Frames for one consumer, downscaled to about [size], at most [maxHz] per second. Keep-latest
   * backpressure: a slow consumer drops frames, it never queues them.
   */
  fun frames(consumerId: String, size: FrameSize, maxHz: Int): Flow<Frame>

  /** Torch for Pulse Lab. Must be turned off immediately after the measurement. */
  suspend fun torch(on: Boolean): Outcome<Unit>

  /**
   * When AR is on, the ARCore session owns the camera and becomes the frame source. Pass null to
   * return to CameraX. See [ArFrameSource].
   */
  fun setArFrameSource(source: ArFrameSource?)
}

/**
 * Implemented by the WORLD side's ARCore session (platform/ar) so that, while AR runs, CameraHub
 * consumers (hand tracking, classifier) get frames from the ARCore camera image instead of a
 * second stream.
 */
interface ArFrameSource {
  /** CPU camera images from the ARCore session, as YUV planes. Same lifetime rule as [Frame]. */
  val frames: Flow<Frame>

  /** ARCore owns the torch while it runs; returns false if the torch cannot be set. */
  suspend fun setTorch(on: Boolean): Boolean
}
