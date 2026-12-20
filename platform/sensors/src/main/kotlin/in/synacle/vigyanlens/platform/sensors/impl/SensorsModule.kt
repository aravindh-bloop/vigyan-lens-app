package `in`.synacle.vigyanlens.platform.sensors.impl

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import `in`.synacle.vigyanlens.platform.sensors.api.AudioLevelSource
import `in`.synacle.vigyanlens.platform.sensors.api.MicService
import `in`.synacle.vigyanlens.platform.sensors.api.SensorService

@Module
@InstallIn(SingletonComponent::class)
internal abstract class SensorsModule {
  @Binds abstract fun sensors(impl: AndroidSensorService): SensorService

  @Binds abstract fun mic(impl: AndroidMicService): MicService

  @Binds abstract fun audioLevels(impl: MicAudioLevelSource): AudioLevelSource
}
