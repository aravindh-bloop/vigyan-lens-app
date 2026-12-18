package `in`.synacle.vigyanlens.core.common.impl

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import `in`.synacle.vigyanlens.core.common.api.AppDispatchers
import `in`.synacle.vigyanlens.core.common.api.MonotonicClock

@Module
@InstallIn(SingletonComponent::class)
internal abstract class CommonModule {
  @Binds abstract fun dispatchers(impl: DefaultAppDispatchers): AppDispatchers

  @Binds abstract fun clock(impl: SystemMonotonicClock): MonotonicClock
}
