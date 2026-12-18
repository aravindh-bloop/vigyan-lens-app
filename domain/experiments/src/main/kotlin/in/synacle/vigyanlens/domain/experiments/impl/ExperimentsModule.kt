package `in`.synacle.vigyanlens.domain.experiments.impl

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import `in`.synacle.vigyanlens.domain.experiments.api.ExperimentRuntime
import `in`.synacle.vigyanlens.domain.experiments.api.LabRecordWriter
import `in`.synacle.vigyanlens.domain.experiments.api.SpecValidator

@Module
@InstallIn(SingletonComponent::class)
internal abstract class ExperimentsModule {
  /** Unscoped: each lab screen gets its own runtime. */
  @Binds abstract fun runtime(impl: DefaultExperimentRuntime): ExperimentRuntime

  @Binds abstract fun validator(impl: DefaultSpecValidator): SpecValidator

  @Binds abstract fun records(impl: AndroidLabRecordWriter): LabRecordWriter
}
