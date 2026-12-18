package `in`.synacle.vigyanlens.core.perf.impl

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Debug
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.synacle.vigyanlens.core.common.api.MonotonicClock
import `in`.synacle.vigyanlens.core.perf.api.HudSnapshot
import `in`.synacle.vigyanlens.core.perf.api.PerfHud
import `in`.synacle.vigyanlens.core.perf.api.QualityTierSource
import `in`.synacle.vigyanlens.core.perf.api.ThermalMonitor
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart

/** [PerfHud] from `Debug.getPss`, `ActivityManager.MemoryInfo`, the sticky battery intent, [ThermalMonitor] and [QualityTierSource]. */
@Singleton
internal class AndroidPerfHud
@Inject
constructor(
  @ApplicationContext private val context: Context,
  private val thermal: ThermalMonitor,
  private val quality: QualityTierSource,
  private val clock: MonotonicClock,
) : PerfHud {
  private val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager

  override fun snapshots(intervalMs: Long): Flow<HudSnapshot> =
    flow {
        while (true) {
          emit(read())
          delay(intervalMs)
        }
      }
      // Headroom is polled by the thermal monitor only while somebody is watching.
      .onStart { thermal.startPolling() }
      .onCompletion { thermal.stopPolling() }

  private fun read(): HudSnapshot {
    val mem = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
    val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val tenths = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
    val t = thermal.state.value
    val s =
      HudSnapshot(
        timestampMs = clock.nowMillis(),
        pssMb = (Debug.getPss() / 1024).toInt(),
        availMemMb = (mem.availMem / (1024 * 1024)).toInt(),
        batteryTempC = if (tenths == Int.MIN_VALUE) null else tenths / 10f,
        thermalStatus = t.status,
        thermalHeadroom = t.headroom,
        tier = quality.tier.value,
      )
    Log.i(TAG, "pss=${s.pssMb}MB avail=${s.availMemMb}MB batt=${s.batteryTempC}C thermal=${s.thermalStatus} headroom=${s.thermalHeadroom} tier=${s.tier}")
    return s
  }

  companion object {
    private const val TAG = "VL_HUD"
  }
}
