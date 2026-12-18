package `in`.synacle.vigyanlens.core.perf.impl

import android.util.Log
import `in`.synacle.vigyanlens.core.common.api.AppDispatchers
import `in`.synacle.vigyanlens.core.common.api.MonotonicClock
import `in`.synacle.vigyanlens.core.perf.api.QualityTier
import `in`.synacle.vigyanlens.core.perf.api.QualityTierSource
import `in`.synacle.vigyanlens.core.perf.api.ThermalMonitor
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** [QualityTierSource] driven by [ThermalMonitor] through [QualityTierPolicy]. */
@Singleton
internal class ThermalQualityTierSource
@Inject
constructor(thermal: ThermalMonitor, dispatchers: AppDispatchers, private val clock: MonotonicClock) : QualityTierSource {
  private val policy = QualityTierPolicy()
  private val _tier = MutableStateFlow(QualityTier.HIGH)
  override val tier: StateFlow<QualityTier> = _tier
  private val scope = CoroutineScope(SupervisorJob() + dispatchers.default)

  init {
    scope.launch {
      thermal.state.collect { s ->
        apply(policy.update(s, clock.nowMillis()))
        // A pending upgrade needs a later re-check even if no new reading arrives.
        while (policy.tier != QualityTierPolicy.target(s, policy.tier)) {
          delay(UPGRADE_CHECK_MS)
          apply(policy.update(s, clock.nowMillis()))
        }
      }
    }
  }

  private fun apply(t: QualityTier) {
    if (_tier.value != t) Log.i(TAG, "quality tier ${_tier.value} -> $t")
    _tier.value = t
  }

  companion object {
    private const val TAG = "VL_Quality"
    private const val UPGRADE_CHECK_MS = 2_000L
  }
}
