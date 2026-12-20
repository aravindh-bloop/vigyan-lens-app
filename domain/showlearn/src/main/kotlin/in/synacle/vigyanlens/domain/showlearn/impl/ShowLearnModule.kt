package `in`.synacle.vigyanlens.domain.showlearn.impl

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import `in`.synacle.vigyanlens.domain.showlearn.api.ShowLearnService

@Module
@InstallIn(SingletonComponent::class)
internal abstract class ShowLearnModule {
  @Binds abstract fun service(impl: DefaultShowLearnService): ShowLearnService

  @Binds abstract fun content(impl: AssetShowLearnContent): ShowLearnContent

  @Binds abstract fun lessons(impl: AssetObjectLessons): `in`.synacle.vigyanlens.domain.showlearn.api.ObjectLessons

  @Binds abstract fun tutor(impl: DefaultObjectTutor): `in`.synacle.vigyanlens.domain.showlearn.api.ObjectTutor
}
