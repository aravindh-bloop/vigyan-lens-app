package `in`.synacle.vigyanlens.core.testing

import `in`.synacle.vigyanlens.core.perf.api.HintSession
import `in`.synacle.vigyanlens.core.perf.api.HudSnapshot
import `in`.synacle.vigyanlens.core.perf.api.PerfHud
import `in`.synacle.vigyanlens.core.perf.api.PerformanceHints
import `in`.synacle.vigyanlens.core.common.api.DeviceProfile
import `in`.synacle.vigyanlens.core.common.api.DeviceProfileProvider
import `in`.synacle.vigyanlens.core.common.api.DeviceTier
import `in`.synacle.vigyanlens.core.common.api.Outcome
import `in`.synacle.vigyanlens.core.perf.api.QualityTier
import `in`.synacle.vigyanlens.core.perf.api.QualityTierSource
import `in`.synacle.vigyanlens.core.perf.api.ThermalMonitor
import `in`.synacle.vigyanlens.core.perf.api.ThermalState
import `in`.synacle.vigyanlens.core.perf.api.ThermalStatus
import kotlinx.coroutines.flow.MutableStateFlow

/** Thermal state the test sets directly. */
class FakeThermalMonitor(initial: ThermalState = ThermalState.NOMINAL) : ThermalMonitor {
  override val state = MutableStateFlow(initial)
  var polling = false
    private set

  fun set(status: ThermalStatus, headroom: Float? = null) {
    state.value = ThermalState(status, headroom, state.value.timestampMs + 1)
  }

  override fun startPolling() {
    polling = true
  }

  override fun stopPolling() {
    polling = false
  }
}

class FakeQualityTierSource(initial: QualityTier = QualityTier.HIGH) : QualityTierSource {
  override val tier = MutableStateFlow(initial)
}

class FakeDeviceProfileProvider(
  initial: DeviceProfile =
    DeviceProfile(DeviceTier.MID, 5.5f, arcoreSupported = true, chosenLlmId = "gemma-4-e2b-it", socModel = "fake", apiLevel = 35, detected = true),
) : DeviceProfileProvider {
  override val profile = MutableStateFlow(initial)

  override suspend fun refresh(): Outcome<DeviceProfile> = Outcome.Ok(profile.value)
}

/** Records hint sessions and reported work durations. */
class FakePerformanceHints(var supported: Boolean = true) : PerformanceHints {
  val sessions = mutableListOf<FakeHintSession>()

  override fun createSession(name: String, threadIds: IntArray, targetWorkNs: Long): HintSession? =
    if (!supported) null else FakeHintSession(name, targetWorkNs).also { sessions += it }
}

class FakeHintSession(val name: String, var targetNs: Long) : HintSession {
  val reported = mutableListOf<Long>()
  var closed = false

  override fun reportActualWork(durationNs: Long) {
    reported += durationNs
  }

  override fun updateTarget(targetWorkNs: Long) {
    targetNs = targetWorkNs
  }

  override fun close() {
    closed = true
  }
}

/** A HUD that replays [snapshot] every interval. */
class FakePerfHud(var snapshot: HudSnapshot = HudSnapshot(0, 400, 2_000, 31.5f, ThermalStatus.NONE, null, QualityTier.HIGH)) : PerfHud {
  override fun snapshots(intervalMs: Long) = kotlinx.coroutines.flow.flow {
    while (true) {
      emit(snapshot)
      kotlinx.coroutines.delay(intervalMs)
    }
  }
}
