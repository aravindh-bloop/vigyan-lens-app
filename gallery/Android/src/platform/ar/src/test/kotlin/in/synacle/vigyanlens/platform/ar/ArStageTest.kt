package `in`.synacle.vigyanlens.platform.ar

import `in`.synacle.vigyanlens.platform.ar.api.*
import `in`.synacle.vigyanlens.platform.ar.impl.StageController
import `in`.synacle.vigyanlens.platform.ar.impl.isUsablePlane
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Test

internal class FakeArStage(initial: ArSessionState) : ArStage {
  override val state = MutableStateFlow(initial)
  override fun rescan() { state.value = state.value.copy(planes = 0, phase = ArPhase.SEARCHING) }
}

class ArStageTest {
  private val supported = ArCapability(ArSupport.SUPPORTED, ArServiceStatus.INSTALLED)
  private val stage = StageController().apply { setResumed(true) }

  @Test fun entersPermissionStateAndFallsBackWithoutCameraWhenDenied() {
    stage.waiting(ArPhase.PERMISSION)
    assertEquals(ArPhase.PERMISSION, stage.state.value.phase)
    stage.start(supported, false, false, true)
    assertEquals(ArFallback.CAMERA_DENIED, stage.state.value.fallback)
    assertEquals(PreviewStatus.OFF, stage.state.value.preview)
  }

  @Test fun selectsOverlayForUnsupportedServiceAndDebugCases() {
    stage.start(ArCapability(ArSupport.UNSUPPORTED), true, false, true)
    assertEquals(ArPhase.UNSUPPORTED, stage.state.value.phase)
    assertEquals(PreviewStatus.STARTING, stage.state.value.preview)
    stage.start(supported.copy(service = ArServiceStatus.UPDATE_REQUIRED), true, false, true)
    assertEquals(ArFallback.SERVICE_REQUIRED, stage.state.value.fallback)
    stage.start(supported, true, true, true)
    assertEquals(ArFallback.FORCED, stage.state.value.fallback)
  }

  @Test fun reportsSearchDetectionAndTrackingLoss() {
    stage.start(supported, true, false, true)
    assertEquals(ArPhase.INITIALIZING, stage.state.value.phase)
    val token = stage.generation
    stage.initialized(token, true)
    stage.tracking(token, true, 0, null)
    assertEquals(ArPhase.SEARCHING, stage.state.value.phase)
    stage.tracking(token, true, 1, null)
    assertEquals(ArPhase.SURFACE_DETECTED, stage.state.value.phase)
    stage.tracking(token, false, 1, ArGuidance.MORE_LIGHT)
    assertEquals(ArPhase.TRACKING_LOST, stage.state.value.phase)
    assertEquals(ArGuidance.MORE_LIGHT, stage.state.value.guidance)
    assertEquals(0, stage.state.value.planes)
    assertEquals(true, stage.state.value.depthSupported)
  }

  @Test fun acceptsOnlyIndependentTrackedUpwardPlanes() {
    assertTrue(isUsablePlane(true, true, false))
    assertFalse(isUsablePlane(false, true, false))
    assertFalse(isUsablePlane(true, false, false))
    assertFalse(isUsablePlane(true, true, true))
  }

  @Test fun pauseAndRescanInvalidateOldCallbacks() {
    stage.start(supported, true, false, true)
    val first = stage.generation
    stage.setResumed(false)
    stage.tracking(first, true, 5, null)
    assertEquals(ArPhase.PAUSED, stage.state.value.phase)
    assertNull(stage.state.value.mode)
    stage.setResumed(true)
    assertEquals(ArPhase.INITIALIZING, stage.state.value.phase)
    val resumed = stage.state.value.revision
    stage.rescan()
    assertNotEquals(resumed, stage.state.value.revision)
    stage.tracking(resumed, true, 5, null)
    assertEquals(0, stage.state.value.planes)
  }

  @Test fun failureSwitchesToOverlayAndCanRetryAr() {
    stage.start(supported, true, false, true)
    val ar = stage.generation
    stage.fail(ar)
    assertEquals(ArMode.OVERLAY, stage.state.value.mode)
    assertEquals(ArPhase.SESSION_ERROR, stage.state.value.phase)
    stage.preview(stage.generation, PreviewStatus.UNAVAILABLE)
    assertEquals(PreviewStatus.UNAVAILABLE, stage.state.value.preview)
    stage.start(supported, true, false, true)
    stage.fail(ar)
    assertEquals(ArMode.ARCORE, stage.state.value.mode)
  }
}
