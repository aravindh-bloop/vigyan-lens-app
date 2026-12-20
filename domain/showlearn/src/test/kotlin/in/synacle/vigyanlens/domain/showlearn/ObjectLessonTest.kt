package `in`.synacle.vigyanlens.domain.showlearn

import `in`.synacle.vigyanlens.domain.showlearn.api.XrayMotion
import `in`.synacle.vigyanlens.domain.showlearn.impl.AliasMatch
import `in`.synacle.vigyanlens.domain.showlearn.impl.ObjectLessonParsing
import `in`.synacle.vigyanlens.domain.showlearn.impl.ObjectNotes
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ObjectLessonTest {
  private val fan = ObjectLessonParsing.lesson(File("../../content/showlearn/ceiling-fan.json").readText())

  @Test
  fun theShippedFanPackParsesCompletely() {
    assertEquals("ceiling-fan", fan.id)
    assertEquals("Ceiling fan", fan.objectName)
    assertEquals(5, fan.parts.size)
    assertEquals(5, fan.steps.size)
    assertEquals(3, fan.quiz.size)
    assertTrue(fan.xray.size >= 8)
    assertEquals(XrayMotion.SPIN, fan.xray.first { it.id == "rotor" }.motion)
    assertEquals(XrayMotion.NONE, fan.xray.first { it.id == "stator" }.motion)
    assertEquals(0xFFC77D2B, fan.xray.first { it.id == "stator" }.argb)
    assertTrue(fan.links.first().startsWith("physics: "))
  }

  @Test
  fun aBadBoxDropsThatPartOnlyAndAPackWithNoPartFails() {
    val one = """{"id":"x","object":"X","parts":[{"name":"A","role":"r","box":[0.1,0.1,0.2,0.2]},{"name":"B","role":"r","box":[0.5,0.5,0.4,0.6]}]}"""
    assertEquals(listOf("A"), ObjectLessonParsing.lesson(one).parts.map { it.name })
    val none = """{"id":"x","object":"X","parts":[{"name":"B","role":"r","box":[1.5,0,2,1]}]}"""
    assertTrue(runCatching { ObjectLessonParsing.lesson(none) }.isFailure)
  }

  @Test
  fun classifierLabelsMatchTheFanAliases() {
    assertTrue(AliasMatch.matches("electric fan", fan.aliases))
    assertTrue(AliasMatch.matches("Ceiling fan", fan.aliases))
    assertTrue(AliasMatch.matches("fan", fan.aliases))
    assertFalse(AliasMatch.matches("lampshade", fan.aliases))
    assertFalse(AliasMatch.matches("", fan.aliases))
  }

  @Test
  fun notesFollowTheQuestion() {
    val wind = ObjectNotes.best(fan, "why does it make wind and push air?", 3)
    assertTrue(wind.first().text, wind.first().text.contains("air", ignoreCase = true))
    val motor = ObjectNotes.best(fan, "what is inside the motor?", 3)
    assertTrue(motor.any { it.text.contains("motor", ignoreCase = true) })
    // Everyday words map to the lesson's words.
    val breeze = ObjectNotes.best(fan, "why does it make a breeze?", 2)
    assertTrue(breeze.first().text, breeze.first().text.contains("air", ignoreCase = true))
    // No content words: the first steps, in order.
    assertEquals(fan.steps.first(), ObjectNotes.best(fan, "how does it work?", 3).first().text)
  }
}
