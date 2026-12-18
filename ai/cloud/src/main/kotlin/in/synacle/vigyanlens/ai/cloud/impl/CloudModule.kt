package `in`.synacle.vigyanlens.ai.cloud.impl

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import `in`.synacle.vigyanlens.ai.cloud.api.CloudAi

@Module
@InstallIn(SingletonComponent::class)
internal abstract class CloudModule {
  @Binds abstract fun cloud(impl: OkHttpCloudAi): CloudAi

  @Binds abstract fun encoder(impl: AndroidImageEncoder): ImageEncoder

  @Binds abstract fun storage(impl: AndroidCloudStorage): CloudStorage
}
