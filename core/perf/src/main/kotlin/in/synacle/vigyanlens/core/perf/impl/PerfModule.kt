package `in`.synacle.vigyanlens.core.perf.impl

import dagger.Binds
import `in`.synacle.vigyanlens.core.common.api.DeviceProfileProvider
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import `in`.synacle.vigyanlens.core.perf.api.PerfHud
import `in`.synacle.vigyanlens.core.perf.api.PerformanceHints
import `in`.synacle.vigyanlens.core.perf.api.QualityTierSource
import `in`.synacle.vigyanlens.core.perf.api.ThermalMonitor

@Module
@InstallIn(SingletonComponent::class)
internal abstract class PerfModule {
  @Binds abstract fun thermal(impl: AndroidThermalMonitor): ThermalMonitor

  @Binds abstract fun quality(impl: ThermalQualityTierSource): QualityTierSource

  @Binds abstract fun hints(impl: AndroidPerformanceHints): PerformanceHints

  @Binds abstract fun hud(impl: AndroidPerfHud): PerfHud

  @Binds abstract fun device(impl: AndroidDeviceProfileProvider): DeviceProfileProvider
}
