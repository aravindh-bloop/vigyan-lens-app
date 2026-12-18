package `in`.synacle.vigyanlens.platform.ar.api

import kotlinx.coroutines.flow.StateFlow

interface ArStage {
  val state: StateFlow<ArSessionState>
  fun rescan()
}

enum class ArMode { ARCORE, OVERLAY }
enum class ArPhase {
  CHECKING, PERMISSION, INITIALIZING, SEARCHING, SURFACE_DETECTED, TRACKING_LOST,
  UNSUPPORTED, SESSION_ERROR, OVERLAY, PAUSED,
}
enum class ArGuidance { MOVE_SLOWLY, MORE_LIGHT, TEXTURED_SURFACE, CAMERA_UNAVAILABLE }
enum class ArFallback { FORCED, UNSUPPORTED, SERVICE_REQUIRED, CAMERA_DENIED, ERROR }
enum class PreviewStatus { OFF, STARTING, STREAMING, UNAVAILABLE }

data class ArSessionState(
  val mode: ArMode? = null,
  val phase: ArPhase = ArPhase.CHECKING,
  val planes: Int = 0,
  val depthSupported: Boolean? = null,
  val guidance: ArGuidance? = null,
  val fallback: ArFallback? = null,
  val preview: PreviewStatus = PreviewStatus.OFF,
  val revision: Int = 0,
)
