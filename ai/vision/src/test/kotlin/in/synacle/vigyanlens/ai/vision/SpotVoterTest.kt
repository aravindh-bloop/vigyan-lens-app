package `in`.synacle.vigyanlens.ai.vision

import `in`.synacle.vigyanlens.ai.vision.api.SpotGuess
import `in`.synacle.vigyanlens.ai.vision.api.SpotVoter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotVoterTest {
  private val fan = listOf(SpotGuess("electric fan", 0.42f), SpotGuess("lampshade", 0.2f))
  private val lamp = listOf(SpotGuess("lampshade", 0.6f), SpotGuess("table lamp", 0.2f))
  private val weakFan = listOf(SpotGuess("lampshade", 0.5f), SpotGuess("electric fan", 0.05f))

  @Test
  fun oneGoodFrameIsNotEnoughButThreeInSixAre() {
    val v = SpotVoter(setOf("electric fan"))
    assertFalse(v.add(fan).stable)
    assertFalse(v.add(lamp).stable)
    assertFalse(v.add(fan).stable)
    val s = v.add(fan)
    assertTrue(s.stable)
    assertEquals("electric fan", s.label)
    assertEquals(0.42f, s.confidence, 1e-6f)
  }

  @Test
  fun aLowScoreOrAFanOutsideTheTopThreeDoesNotCount() {
    val v = SpotVoter(setOf("electric fan"))
    repeat(6) { assertFalse(v.add(weakFan).stable) }
    val outside = listOf(SpotGuess("a", .3f), SpotGuess("b", .2f), SpotGuess("c", .2f), SpotGuess("electric fan", .15f))
    repeat(6) { assertFalse(v.add(outside).stable) }
  }

  @Test
  fun oldHitsSlideOutOfTheWindowAndResetClearsThem() {
    val v = SpotVoter(setOf("electric fan"), window = 6, need = 3)
    repeat(3) { v.add(fan) }
    repeat(4) { v.add(lamp) }
    assertFalse(v.add(lamp).stable)
    repeat(3) { v.add(fan) }
    assertTrue(v.add(fan).stable)
    v.reset()
    assertFalse(v.add(fan).stable)
  }

  @Test
  fun labelsAreMatchedWithoutCase() {
    val v = SpotVoter(setOf("electric fan"))
    repeat(3) { v.add(listOf(SpotGuess("Electric Fan", 0.3f))) }
    assertTrue(v.add(listOf(SpotGuess("Electric Fan", 0.3f))).stable)
  }
}
