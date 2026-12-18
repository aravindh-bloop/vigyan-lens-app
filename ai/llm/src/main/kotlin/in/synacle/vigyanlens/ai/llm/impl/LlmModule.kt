package `in`.synacle.vigyanlens.ai.llm.impl

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import `in`.synacle.vigyanlens.ai.llm.api.LlmBench
import `in`.synacle.vigyanlens.ai.llm.api.ModelManager
import `in`.synacle.vigyanlens.ai.llm.api.PromptBuilder
import `in`.synacle.vigyanlens.ai.llm.api.TutorEngine

@Module
@InstallIn(SingletonComponent::class)
internal abstract class LlmModule {
  @Binds abstract fun engine(impl: LiteRtTutorEngine): TutorEngine

  @Binds abstract fun runtime(impl: GalleryLlmRuntime): LlmRuntime

  @Binds abstract fun models(impl: GalleryModelManager): ModelManager

  @Binds abstract fun prompts(impl: DefaultPromptBuilder): PromptBuilder

  @Binds abstract fun memory(impl: AndroidMemoryPressure): MemoryPressure

  @Binds abstract fun bench(impl: DefaultLlmBench): LlmBench

  @Binds abstract fun backends(impl: DeviceBackendPolicy): BackendPolicy
}
