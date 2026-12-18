package `in`.synacle.vigyanlens.platform.camera.impl

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import `in`.synacle.vigyanlens.platform.camera.api.CameraHub

@Module
@InstallIn(SingletonComponent::class)
internal abstract class CameraModule {
  @Binds abstract fun hub(impl: CameraXCameraHub): CameraHub
}
