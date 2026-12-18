package `in`.synacle.vigyanlens.feature.heroes.debug

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.synacle.vigyanlens.ai.llm.api.LlmLoadState
import `in`.synacle.vigyanlens.ai.llm.api.TutorEngine
import `in`.synacle.vigyanlens.ai.router.api.AiRouter
import `in`.synacle.vigyanlens.ai.router.api.RouteDecision
import `in`.synacle.vigyanlens.core.common.api.DeviceProfile
import `in`.synacle.vigyanlens.core.common.api.DeviceProfileProvider
import `in`.synacle.vigyanlens.core.perf.api.HudSnapshot
import `in`.synacle.vigyanlens.core.perf.api.PerfHud
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Developer diagnostics only (device tier, model state, last routing decision). Not part of the lab API. */
@HiltViewModel
class DebugInfoViewModel @Inject constructor(router: AiRouter, engine: TutorEngine, device: DeviceProfileProvider, private val hud: PerfHud) : ViewModel() {
  /** Live OS numbers (also logged to `VL_HUD`). Nothing is polled unless this flow is collected. */
  fun hudSnapshots(): Flow<HudSnapshot> = hud.snapshots()

  val lastDecision: StateFlow<RouteDecision?> = router.lastDecision
  val engineState: StateFlow<LlmLoadState> = engine.state
  val profile: StateFlow<DeviceProfile> = device.profile
}
