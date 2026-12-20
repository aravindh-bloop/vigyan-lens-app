package `in`.synacle.vigyanlens.ar

import android.content.Context
import `in`.synacle.vigyanlens.ai.vision.api.GesturePhase
import `in`.synacle.vigyanlens.ai.vision.api.GestureRecognizer
import `in`.synacle.vigyanlens.ai.vision.api.HandDelegate
import `in`.synacle.vigyanlens.ai.vision.api.HandTrackingConfig
import `in`.synacle.vigyanlens.ai.vision.api.HandTrackingStatus
import `in`.synacle.vigyanlens.ai.vision.api.VisionPlatform
import `in`.synacle.vigyanlens.core.common.api.CameraFrameConsumer
import `in`.synacle.vigyanlens.platform.ar.api.HandInteraction
import `in`.synacle.vigyanlens.platform.ar.api.HandsPort
import `in`.synacle.vigyanlens.platform.ar.api.HandsStatus
import `in`.synacle.vigyanlens.platform.ar.api.ManipulationCommand
import `in`.synacle.vigyanlens.platform.ar.api.PinchPhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Joins the MediaPipe hand tracker and the pinch recogniser to the AR overlay. Off until [setEnabled]; the tracker, its worker and its model
 * are released by [setEnabled] (false) or [close]. The model file is provisioned separately (see ai/vision/README.md); without it the status
 * is UNAVAILABLE and touch keeps working.
 */
class VisionHandsPort(context: Context) : HandsPort {
  private val tracker = VisionPlatform.handTracker(context)
  private val recogniser = GestureRecognizer()
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private var job: Job? = null
  private val mutableStatus = MutableStateFlow(HandsStatus.OFF)

  override val status: StateFlow<HandsStatus> = mutableStatus.asStateFlow()
  override val interaction = HandInteraction()
  override val frames: CameraFrameConsumer get() = tracker.frames

  @Synchronized
  override fun setEnabled(on: Boolean) {
    if (on == (job != null)) return
    if (on) {
      mutableStatus.value = HandsStatus.LOADING
      // GPU first, with the tracker's built-in automatic CPU fallback (logged as fallbackReason).
      // Rate stays at 20 Hz (D-067); latency is logged per result as VigyanHands latencyMs.
      tracker.start(HandTrackingConfig(maxHz = 20, delegate = HandDelegate.GPU, detectionThreshold = .4f, presenceThreshold = .4f, trackingThreshold = .4f))
      job = scope.launch {
        tracker.state.collect { s ->
          mutableStatus.value = when (s.status) {
            HandTrackingStatus.DISABLED -> HandsStatus.OFF
            HandTrackingStatus.LOADING -> HandsStatus.LOADING
            HandTrackingStatus.SEARCHING, HandTrackingStatus.LOST -> HandsStatus.SEARCHING
            HandTrackingStatus.TRACKING -> HandsStatus.TRACKING
            HandTrackingStatus.UNAVAILABLE -> if (s.error == "THERMAL_PAUSED") HandsStatus.PAUSED_HOT else HandsStatus.UNAVAILABLE
            HandTrackingStatus.ERROR -> HandsStatus.UNAVAILABLE
          }
          recogniser.process(s)?.let { g ->
            val phase = when (g.phase) {
              GesturePhase.OPEN -> PinchPhase.OPEN
              GesturePhase.PINCH_START -> PinchPhase.START
              GesturePhase.PINCH_HOLD -> PinchPhase.HOLD
              GesturePhase.PINCH_RELEASE -> PinchPhase.RELEASE
              GesturePhase.CANCELLED -> PinchPhase.CANCEL
            }
            interaction.submit(ManipulationCommand(g.timestampMs, phase, g.x, g.y, g.roll, g.tilt, g.isStirring, g.stirAngleRad))
          }
        }
      }
    } else {
      job?.cancel(); job = null
      tracker.stop()
      recogniser.reset()
      interaction.cancel()
      mutableStatus.value = HandsStatus.OFF
    }
  }

  fun close() {
    setEnabled(false)
    tracker.close()
    scope.cancel()
  }
}
