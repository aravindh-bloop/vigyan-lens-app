package `in`.synacle.vigyanlens.core.testing

import androidx.lifecycle.LifecycleOwner
import `in`.synacle.vigyanlens.core.common.api.Outcome
import `in`.synacle.vigyanlens.platform.camera.api.ArFrameSource
import `in`.synacle.vigyanlens.platform.camera.api.CameraHub
import `in`.synacle.vigyanlens.platform.camera.api.CameraState
import `in`.synacle.vigyanlens.platform.camera.api.Frame
import `in`.synacle.vigyanlens.platform.camera.api.FramePlane
import `in`.synacle.vigyanlens.platform.camera.api.FrameSize
import `in`.synacle.vigyanlens.platform.camera.api.FrameSourceKind
import java.nio.ByteBuffer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow

/**
 * Emits uniform-colour YUV frames whose RGB comes from [rgbAt] (time in seconds -> r,g,b 0..255).
 * Default: a fingertip over the torch with a 72 bpm pulse (see [SimulatedSignals.ppgRed]), so
 * Pulse Lab can be tested end to end. Tracks torch state and active consumers.
 */
class FakeCameraHub(
  var rgbAt: (Double) -> IntArray = defaultPulse(72.0),
) : CameraHub {
  private val _state = MutableStateFlow<CameraState>(CameraState.Off)
  override val state: StateFlow<CameraState> = _state
  var torchOn = false
    private set
  var activeConsumers = 0
    private set
  var arSource: ArFrameSource? = null
    private set

  override fun start(owner: LifecycleOwner) {
    _state.value = CameraState.Running(FrameSourceKind.CAMERAX, torchOn)
  }

  override fun stop() {
    torchOn = false
    _state.value = CameraState.Off
  }

  override fun frames(consumerId: String, size: FrameSize, maxHz: Int): Flow<Frame> = flow {
    val w = size.width
    val h = size.height
    val yBuf = ByteBuffer.allocateDirect(w * h)
    val uBuf = ByteBuffer.allocateDirect(w * h / 4)
    val vBuf = ByteBuffer.allocateDirect(w * h / 4)
    val periodMs = (1000L / maxHz.coerceAtLeast(1)).coerceAtLeast(1)
    activeConsumers++
    try {
      var i = 0L
      while (true) {
        delay(periodMs)
        val t = i * periodMs / 1000.0
        val (y, u, v) = rgbToYuv(rgbAt(t))
        fill(yBuf, y)
        fill(uBuf, u)
        fill(vBuf, v)
        emit(
          Frame(w, h, i * periodMs * 1_000_000, 0, FramePlane(yBuf, w, 1), FramePlane(uBuf, w / 2, 1), FramePlane(vBuf, w / 2, 1))
        )
        i++
      }
    } finally {
      activeConsumers--
    }
  }

  override suspend fun torch(on: Boolean): Outcome<Unit> {
    torchOn = on
    return Outcome.Unit
  }

  override fun setArFrameSource(source: ArFrameSource?) {
    arSource = source
  }

  private fun fill(buffer: ByteBuffer, value: Int) {
    buffer.clear()
    val b = value.coerceIn(0, 255).toByte()
    while (buffer.hasRemaining()) buffer.put(b)
    buffer.flip()
  }

  companion object {
    /** BT.601 full-range RGB -> YUV, the inverse of what the pulse measurement decodes. */
    fun rgbToYuv(rgb: IntArray): Triple<Int, Int, Int> {
      val r = rgb[0].toDouble()
      val g = rgb[1].toDouble()
      val b = rgb[2].toDouble()
      val y = 0.299 * r + 0.587 * g + 0.114 * b
      val u = 128 - 0.168736 * r - 0.331264 * g + 0.5 * b
      val v = 128 + 0.5 * r - 0.418688 * g - 0.081312 * b
      return Triple(Math.round(y).toInt(), Math.round(u).toInt(), Math.round(v).toInt())
    }

    fun defaultPulse(bpm: Double): (Double) -> IntArray {
      val rate = 30.0
      val red = SimulatedSignals.ppgRed(bpm, rate, 120.0)
      return { t -> intArrayOf(red[(t * rate).toInt().coerceIn(0, red.size - 1)].toInt(), 30, 20) }
    }
  }
}
