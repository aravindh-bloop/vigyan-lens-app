package `in`.synacle.vigyanlens.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import `in`.synacle.vigyanlens.BuildConfig
import `in`.synacle.vigyanlens.ai.cloud.api.CloudConfig
import javax.inject.Singleton

/** App-level wiring: values that differ per build type. */
@Module
@InstallIn(SingletonComponent::class)
object AppModule {
  @Provides @Singleton fun cloudConfig(): CloudConfig = CloudConfig(BuildConfig.SERVER_BASE_URL)
}
