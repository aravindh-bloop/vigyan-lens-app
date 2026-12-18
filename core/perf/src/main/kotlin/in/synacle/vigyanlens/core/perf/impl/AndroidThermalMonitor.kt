package `in`.synacle.vigyanlens.core.perf.impl

import android.content.Context
import android.os.Build
import android.os.PowerManager
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.synacle.vigyanlens.core.common.api.AppDispatchers
import `in`.synacle.vigyanlens.core.common.api.MonotonicClock
import `in`.synacle.vigyanlens.core.perf.api.ThermalMonitor
import `in`.synacle.vigyanlens.core.perf.api.ThermalState
import `in`.synacle.vigyanlens.core.perf.api.ThermalStatus
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Thermal status via `PowerManager.addThermalStatusListener` (API 29+, cheap, always on) and
 * `getThermalHeadroom` polling every [POLL_MS] only between [startPolling]/[stopPolling]
 * (PERFORMANCE_RULES.md §13). Below API 29 the status stays NONE.
 */
@Singleton
internal class AndroidThermalMonitor
@Inject
constructor(
  @ApplicationContext context: Context,
  private val dispatchers: AppDispatchers,
  private val clock: MonotonicClock,
) : ThermalMonitor {
  private val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
  private val _state = MutableStateFlow(ThermalState.NOMINAL)
  override val state: StateFlow<ThermalState> = _state
  private val scope = CoroutineScope(SupervisorJob() + dispatchers.default)
  private var pollJob: Job? = null
  private var pollers = 0

  init {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      publish(map(power.currentThermalStatus), _state.value.headroom)
      power.addThermalStatusListener(context.mainExecutor) { status -> publish(map(status), _state.value.headroom) }
    }
  }

  @Synchronized
  override fun startPolling() {
    pollers++
    if (pollJob != null || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
    pollJob =
      scope.launch {
        while (isActive) {
          val headroom = power.getThermalHeadroom(FORECAST_S).takeIf { !it.isNaN() }
          publish(_state.value.status, headroom)
          delay(POLL_MS)
        }
      }
  }

  @Synchronized
  override fun stopPolling() {
    pollers = (pollers - 1).coerceAtLeast(0)
    if (pollers == 0) {
      pollJob?.cancel()
      pollJob = null
    }
  }

  private fun publish(status: ThermalStatus, headroom: Float?) {
    _state.value = ThermalState(status, headroom, clock.nowMillis())
  }

  companion object {
    const val POLL_MS = 3_000L
    const val FORECAST_S = 10

    fun map(status: Int): ThermalStatus =
      when (status) {
        PowerManager.THERMAL_STATUS_LIGHT -> ThermalStatus.LIGHT
        PowerManager.THERMAL_STATUS_MODERATE -> ThermalStatus.MODERATE
        PowerManager.THERMAL_STATUS_SEVERE -> ThermalStatus.SEVERE
        PowerManager.THERMAL_STATUS_CRITICAL -> ThermalStatus.CRITICAL
        PowerManager.THERMAL_STATUS_EMERGENCY -> ThermalStatus.EMERGENCY
        PowerManager.THERMAL_STATUS_SHUTDOWN -> ThermalStatus.SHUTDOWN
        else -> ThermalStatus.NONE
      }
  }
}
