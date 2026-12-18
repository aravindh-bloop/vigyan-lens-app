package `in`.synacle.vigyanlens.ai.router.impl

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import `in`.synacle.vigyanlens.ai.router.api.AiRouter
import `in`.synacle.vigyanlens.ai.router.api.AiSettings

@Module
@InstallIn(SingletonComponent::class)
internal abstract class RouterModule {
  @Binds abstract fun router(impl: RuleBasedAiRouter): AiRouter

  @Binds abstract fun settings(impl: DataStoreAiSettings): AiSettings
}
