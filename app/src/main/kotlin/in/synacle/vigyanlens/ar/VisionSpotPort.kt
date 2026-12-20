package `in`.synacle.vigyanlens.ar

import android.content.Context
import `in`.synacle.vigyanlens.ai.vision.api.SpotStatus
import `in`.synacle.vigyanlens.ai.vision.api.SpotVoter
import `in`.synacle.vigyanlens.ai.vision.api.VisionPlatform
import `in`.synacle.vigyanlens.core.common.api.CameraFrameConsumer
import `in`.synacle.vigyanlens.platform.ar.api.Sighting
import `in`.synacle.vigyanlens.platform.ar.api.SpotPort
import `in`.synacle.vigyanlens.platform.ar.api.SpotPortStatus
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
 * Joins the MediaPipe object spotter and the vote to the Show & Learn overlay. [targets] are the ImageNet labels that count as an object
 * we can teach (for now only "electric fan"). Off until [setEnabled]; [close] frees the model.
 */
class VisionSpotPort(context: Context, targets: Set<String> = setOf("electric fan")) : SpotPort {
  private val spotter = VisionPlatform.objectSpotter(context)
  private val voter = SpotVoter(targets)
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private var job: Job? = null
  private val mutableStatus = MutableStateFlow(SpotPortStatus.OFF)
  private val mutableSighting = MutableStateFlow(Sighting())

  override val status: StateFlow<SpotPortStatus> = mutableStatus.asStateFlow()
  override val sighting: StateFlow<Sighting> = mutableSighting.asStateFlow()
  override val frames: CameraFrameConsumer get() = spotter.frames

  @Synchronized
  override fun setEnabled(on: Boolean) {
    if (on == (job != null)) return
    if (on) {
      voter.reset()
      mutableSighting.value = Sighting()
      spotter.start(4)
      job = scope.launch {
        var lastTs = -1L
        var seen = 0
        spotter.state.collect { s ->
          mutableStatus.value = when (s.status) {
            SpotStatus.OFF -> SpotPortStatus.OFF
            SpotStatus.LOADING -> SpotPortStatus.LOADING
            SpotStatus.LOOKING -> SpotPortStatus.LOOKING
            SpotStatus.UNAVAILABLE -> SpotPortStatus.UNAVAILABLE
          }
          if (s.status == SpotStatus.LOOKING && s.timestampMs != lastTs && s.top.isNotEmpty()) {
            lastTs = s.timestampMs
            val v = voter.add(s.top)
            if (++seen % 8 == 0) android.util.Log.d("VL_Spotter", "top=${s.top.take(3).joinToString { "${it.label}:${"%.2f".format(it.score)}" }} ${"%.0f".format(s.inferenceMs)}ms")
            mutableSighting.value = Sighting(v.label, v.confidence, v.stable)
            if (v.stable) android.util.Log.i("VL_Spotter", "stable ${v.label} ${"%.2f".format(v.confidence)} top=${s.top.take(3).joinToString { "${it.label}:${"%.2f".format(it.score)}" }}")
          }
        }
      }
    } else {
      job?.cancel(); job = null
      spotter.stop()
      mutableStatus.value = SpotPortStatus.OFF
    }
  }

  fun close() {
    setEnabled(false)
    spotter.close()
    scope.cancel()
  }
}
