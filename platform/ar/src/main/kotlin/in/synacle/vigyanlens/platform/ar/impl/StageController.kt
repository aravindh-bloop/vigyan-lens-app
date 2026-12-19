package `in`.synacle.vigyanlens.platform.ar.impl

import `in`.synacle.vigyanlens.platform.ar.api.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class StageController : ArStage {
  private val mutable = MutableStateFlow(ArSessionState())
  override val state = mutable.asStateFlow()
  private var requested = ArSessionState()
  private var resumed = false
  private var cameraAllowed = false
  var generation = 0
    private set

  fun setResumed(value: Boolean) {
    if (resumed == value) return
    resumed = value
    generation++
    publish()
  }

  fun start(capability: ArCapability, cameraAllowed: Boolean, forceOverlay: Boolean, gles3: Boolean) {
    this.cameraAllowed = cameraAllowed
    val fallback = when {
      !cameraAllowed -> ArFallback.CAMERA_DENIED
      forceOverlay -> ArFallback.FORCED
      capability.support == ArSupport.UNSUPPORTED -> ArFallback.UNSUPPORTED
      !gles3 -> ArFallback.ERROR
      capability.service == ArServiceStatus.INSTALL_REQUIRED ||
        capability.service == ArServiceStatus.UPDATE_REQUIRED -> ArFallback.SERVICE_REQUIRED
      !capability.arReady -> ArFallback.ERROR
      else -> null
    }
    if (fallback == null) {
      requested = ArSessionState(ArMode.ARCORE, ArPhase.INITIALIZING)
    } else {
      val phase = when (fallback) {
        ArFallback.UNSUPPORTED -> ArPhase.UNSUPPORTED
        ArFallback.ERROR -> ArPhase.SESSION_ERROR
        else -> ArPhase.OVERLAY
      }
      requested = overlay(fallback, phase)
    }
    generation++
    publish()
  }

  fun waiting(phase: ArPhase) {
    requested = ArSessionState(phase = phase)
    generation++
    publish()
  }

  fun fail(token: Int) {
    if (!accepts(token, ArMode.ARCORE)) return
    requested = overlay(ArFallback.ERROR, ArPhase.SESSION_ERROR)
    generation++
    publish()
  }

  fun initialized(token: Int, depthSupported: Boolean) {
    if (accepts(token, ArMode.ARCORE)) {
      mutable.value = mutable.value.copy(depthSupported = depthSupported)
    }
  }

  fun tracking(token: Int, tracking: Boolean, planes: Int, guidance: ArGuidance?) {
    if (!accepts(token, ArMode.ARCORE)) return
    val phase = when {
      !tracking -> ArPhase.TRACKING_LOST
      planes > 0 -> ArPhase.SURFACE_DETECTED
      else -> ArPhase.SEARCHING
    }
    val count = if (tracking) planes else 0
    val hint = if (tracking) null else guidance
    val previous = mutable.value
    if (previous.phase != phase || previous.planes != count || previous.guidance != hint) {
      mutable.value = previous.copy(phase = phase, planes = count, guidance = hint)
    }
  }

  fun preview(token: Int, status: PreviewStatus) {
    if (accepts(token, ArMode.OVERLAY) && mutable.value.preview != status) {
      mutable.value = mutable.value.copy(preview = status)
    }
  }

  override fun rescan() {
    generation++
    publish()
  }

  // Render hosts use generation tokens so callbacks from a released backend cannot mutate state.
  fun accepts(token: Int, mode: ArMode): Boolean =
    resumed && token == generation && mutable.value.mode == mode

  private fun overlay(reason: ArFallback, phase: ArPhase) =
    ArSessionState(
      mode = ArMode.OVERLAY,
      phase = phase,
      fallback = reason,
      preview = if (cameraAllowed) PreviewStatus.STARTING else PreviewStatus.OFF,
    )

  private fun publish() {
    mutable.value = if (!resumed && requested.mode != null) {
      ArSessionState(phase = ArPhase.PAUSED, revision = generation)
    } else requested.copy(revision = generation)
  }
}

internal fun isUsablePlane(upward: Boolean, tracking: Boolean, subsumed: Boolean): Boolean =
  upward && tracking && !subsumed
