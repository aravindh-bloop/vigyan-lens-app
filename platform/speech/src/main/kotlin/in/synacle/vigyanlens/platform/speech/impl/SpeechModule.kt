package `in`.synacle.vigyanlens.platform.speech.impl

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import `in`.synacle.vigyanlens.platform.speech.api.Speaker
import `in`.synacle.vigyanlens.platform.speech.api.SpeechInput

@Module
@InstallIn(SingletonComponent::class)
internal abstract class SpeechModule {
  @Binds abstract fun speaker(impl: AndroidSpeaker): Speaker

  @Binds abstract fun input(impl: AndroidSpeechInput): SpeechInput
}
