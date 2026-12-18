package `in`.synacle.vigyanlens.domain.experiments.impl

import `in`.synacle.vigyanlens.domain.experiments.api.ExperimentSpec
import java.io.File
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class NumberGuardTest {
  private val spec: ExperimentSpec = run {
    var d = File("").absoluteFile
    while (!File(d, "content/experiments").isDirectory) d = d.parentFile
    Json.decodeFromString(ExperimentSpec.serializer(), File(d, "content/experiments/phys-pendulum.json").readText())
  }
  private val guard = NumberGuard(spec, listOf("2.84", "0.50"))

  @Test
  fun measuredSpecAndCountingNumbersPassOthersFail() {
    assertEquals(emptyList<String>(), guard.violations("One swing took 2.84 s with a 0.5 m string."))
    assertEquals(emptyList<String>(), guard.violations("It is 4 times as long, so about 2 times the swing."))
    assertEquals(listOf("9.8", "3.70"), guard.violations("Gravity is 9.8 and it took 3.70 s."))
    assertEquals(listOf("42"), guard.violations("You did 42 swings."))
  }
}

class CompleteSentencesTest {
  @Test
  fun cutRepliesKeepOnlyWholeSentences() {
    assertEquals("It took 2.00 s. Gravity pulls it back.", TutorLines.completeSentences("It took 2.00 s. Gravity pulls it back. This confirms"))
    assertEquals("", TutorLines.completeSentences("This confirms that the"))
    assertEquals("Why? Because.", TutorLines.completeSentences(" Why? Because. "))
  }
}
