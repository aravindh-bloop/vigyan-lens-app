package `in`.synacle.vigyanlens.domain.experiments.api

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
  fun localizedTextAcceptsStringOrObject() {
    val plain = json.decodeFromString(LocalizedText.serializer(), "\"Turns milky\"")
    assertEquals("Turns milky", plain.en)
    assertNull(plain.ta)
    val both = json.decodeFromString(LocalizedText.serializer(), """{"en":"Hi","ta":"வணக்கம்"}""")
    assertEquals("வணக்கம்", both.get(Language.TA))
    assertEquals("Hi", plain.copy(en = "Hi").get(Language.TA))
  }

  @Test
  fun phaseKindUsesSnakeCaseNames() {
    assertEquals("\"quiz_record\"", json.encodeToString(PhaseKind.serializer(), PhaseKind.QUIZ_RECORD))
    assertEquals(9, PhaseKind.entries.size)
  }
}
