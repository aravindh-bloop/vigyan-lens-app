package `in`.synacle.vigyanlens.domain.experiments.api

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ContractsTest {
  private val json = Json { ignoreUnknownKeys = false }

  @Test
  fun sceneStateTypedGettersAndDefaults() {
    val s = SceneState.of("turbidity" to 0.4f, "stage" to "milky", "bubbles" to true, "count" to 3)
    assertEquals(0.4f, s.float("turbidity"))
    assertEquals("milky", s.string("stage"))
    assertEquals(true, s.bool("bubbles"))
    assertEquals(3, s.int("count"))
    assertEquals(7f, s.float("missing", 7f))
  }

  @Test
  fun sceneStateWithSameValueReturnsSameInstance() {
    val s = SceneState.of("a" to 1f)
    assertSame(s, s.with("a", 1f))
  }

  @Test(expected = IllegalArgumentException::class)
  fun sceneStateRejectsOtherTypes() {
    SceneState.of("bad" to 1.0)
  }

  @Test
  fun phaseKindUsesSnakeCaseNames() {
    assertEquals("\"quiz_record\"", json.encodeToString(PhaseKind.serializer(), PhaseKind.QUIZ_RECORD))
    assertEquals(9, PhaseKind.entries.size)
  }

  @Test
  fun shippedSpecsDecodeIntoTheKotlinModel() {
    var root = java.io.File("").absoluteFile
    while (!java.io.File(root, "content/experiments").isDirectory) root = root.parentFile
    val files = java.io.File(root, "content/experiments").listFiles { f -> f.extension == "json" }.orEmpty()
    assertEquals(true, files.isNotEmpty())
    for (f in files) {
      val spec = json.decodeFromString(ExperimentSpec.serializer(), f.readText())
      assertEquals(f.nameWithoutExtension, spec.id)
      assertEquals(PhaseKind.entries.toList(), spec.phases.map { it.kind })
    }
    val pendulum = json.decodeFromString(ExperimentSpec.serializer(), java.io.File(root, "content/experiments/phys-pendulum.json").readText())
    assertEquals("length_x4", pendulum.phases[1].predictionId)
    assertEquals(setOf("correct", "incorrect", "default"), pendulum.phases[6].explanations.keys)
    assertEquals("period", pendulum.results[1].key)
  }
}
