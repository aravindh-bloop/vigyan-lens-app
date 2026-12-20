package `in`.synacle.vigyanlens.platform.ar.impl

import `in`.synacle.vigyanlens.core.common.api.CameraFrameConsumer
import `in`.synacle.vigyanlens.core.common.api.CopiedCameraFrame

/**
 * One camera binding, several consumers over time: frames go to [target] (the object spotter while scanning, hand tracking while
 * teaching, or nobody). A lease taken from one consumer is finished with that same consumer even if [target] changes meanwhile.
 */
internal class RoutedFrames : CameraFrameConsumer {
  @Volatile var target: CameraFrameConsumer? = null
  private var leased: CameraFrameConsumer? = null

  @Synchronized override fun acquire(timestampMs: Long): Boolean {
    val t = target ?: return false
    if (!t.acquire(timestampMs)) return false
    leased = t
    return true
  }

  @Synchronized override fun buffer(width: Int, height: Int): CopiedCameraFrame = (leased ?: error("no lease")).buffer(width, height)

  @Synchronized override fun submit(frame: CopiedCameraFrame) { leased?.submit(frame); leased = null }

  @Synchronized override fun cancel() { leased?.cancel(); leased = null }

  override fun sourceStopped() { target?.sourceStopped() }
}
