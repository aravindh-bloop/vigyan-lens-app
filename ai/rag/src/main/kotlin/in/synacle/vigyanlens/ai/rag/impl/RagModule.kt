package `in`.synacle.vigyanlens.ai.rag.impl

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import `in`.synacle.vigyanlens.ai.rag.api.LessonIndex

@Module
@InstallIn(SingletonComponent::class)
internal abstract class RagModule {
  @Binds abstract fun index(impl: Bm25LessonIndex): LessonIndex
}
