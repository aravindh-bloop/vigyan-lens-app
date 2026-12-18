package `in`.synacle.vigyanlens.benchmark

import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Cold start to first frame. Budget: <= 800 ms on the iQOO 16 (PERFORMANCE_RULES.md §1). */
@RunWith(AndroidJUnit4::class)
class StartupBenchmark {
  @get:Rule val rule = MacrobenchmarkRule()

  @Test
  fun coldStart() =
    rule.measureRepeated(
      packageName = "in.synacle.vigyanlens",
      metrics = listOf(StartupTimingMetric()),
      iterations = 5,
      startupMode = StartupMode.COLD,
    ) {
      pressHome()
      startActivityAndWait()
    }
}
