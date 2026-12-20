package `in`.synacle.vigyanlens.feature.heroes

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import `in`.synacle.vigyanlens.core.common.api.AppDispatchers
import `in`.synacle.vigyanlens.core.common.api.MonotonicClock
import `in`.synacle.vigyanlens.domain.experiments.api.Measurement
import `in`.synacle.vigyanlens.domain.experiments.api.MeasurementFactory
import `in`.synacle.vigyanlens.feature.heroes.limewater.measure.LimeWaterMeasurement
import `in`.synacle.vigyanlens.feature.heroes.pendulum.measure.DemoPendulumSensors
import `in`.synacle.vigyanlens.feature.heroes.pendulum.measure.PendulumMeasurement
import `in`.synacle.vigyanlens.platform.sensors.api.SensorService
import javax.inject.Inject
import javax.inject.Singleton

/** Builds the BRAIN measurement a spec names (Pendulum and Lime Water). */
@Singleton
internal class HeroMeasurementFactory @Inject constructor(private val sensors: SensorService, private val dispatchers: AppDispatchers, private val clock: MonotonicClock) : MeasurementFactory {
  override fun create(id: String, demo: Boolean, lengthM: () -> Double): Measurement? =
    when (id) {
      "PendulumMeasurement" -> PendulumMeasurement(if (demo) DemoPendulumSensors(lengthM) else sensors, dispatchers, clock)
      "LimeWaterMeasurement" -> LimeWaterMeasurement()
      else -> null
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class HeroesModule {
  @Binds abstract fun measurements(impl: HeroMeasurementFactory): MeasurementFactory
}
