package `in`.synacle.vigyanlens.core.perf.impl

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import `in`.synacle.vigyanlens.core.perf.api.ThermalMonitor

@Module
@InstallIn(SingletonComponent::class)
internal abstract class PerfModule {
  @Binds abstract fun thermal(impl: AndroidThermalMonitor): ThermalMonitor
}
