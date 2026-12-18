package `in`.synacle.vigyanlens.core.testing

import `in`.synacle.vigyanlens.ai.vision.api.*
import `in`.synacle.vigyanlens.core.common.api.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Deterministic test input, not evidence of real-world landmark accuracy. */
class FakeHandTracker : HandTracker, CameraFrameConsumer {
  private val mutable = MutableStateFlow(HandTrackingState())
  override val state = mutable.asStateFlow()
  override val frames: CameraFrameConsumer get() = this
  private var closed = false
  override fun start(config: HandTrackingConfig) {
    if (!closed) mutable.value = HandTrackingState(status = HandTrackingStatus.SEARCHING, delegate = config.delegate)
  }
  fun emit(value: HandTrackingState) {
    if (!closed && mutable.value.status != HandTrackingStatus.DISABLED) mutable.value = value
  }
  override fun stop() { mutable.value = HandTrackingState() }
  override fun close() { stop(); closed = true }
  override fun acquire(timestampMs: Long) = false
  override fun buffer(width: Int, height: Int) = CopiedCameraFrame(width, height)
  override fun submit(frame: CopiedCameraFrame) = Unit
  override fun cancel() = Unit
  override fun sourceStopped() = stop()
}