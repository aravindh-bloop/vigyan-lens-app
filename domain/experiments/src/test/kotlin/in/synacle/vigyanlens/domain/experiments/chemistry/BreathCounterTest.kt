package `in`.synacle.vigyanlens.domain.experiments.chemistry

import `in`.synacle.vigyanlens.platform.sensors.api.AudioLevelSample
import org.junit.Assert.assertEquals
import org.junit.Test

class BreathCounterTest {
  private fun feed(c: BreathCounter, samples: List<AudioLevelSample>): Int {
    var counted = 0
    samples.forEach { if (c.process(it)) counted++ }
    return counted
  }

  private fun quiet(startMs: Long, count: Int, stepMs: Long = 100L) =
    List(count) { i -> AudioLevelSample(startMs + i * stepMs, rmsDbfs = -58f, lowBandRatio = 0.2f) }

  private fun blow(startMs: Long, count: Int, db: Float = -28f, lowRatio: Float = 0.80f, stepMs: Long = 100L) =
    List(count) { i -> AudioLevelSample(startMs + i * stepMs, rmsDbfs = db, lowBandRatio = lowRatio) }

  @Test
  fun oneBreathIsCountedOnce() {
    val c = BreathCounter()
    val seq = quiet(0, 5) + blow(500, 8) + quiet(1300, 5)
    assertEquals(1, feed(c, seq))
    assertEquals(1, c.count)
  }

  @Test
  fun twoCloseBreathsAreCountedSeparately() {
    val c = BreathCounter()
    val seq = quiet(0, 5) + blow(500, 6) + quiet(1100, 4) + blow(1500, 6) + quiet(2100, 5)
    assertEquals(2, feed(c, seq))
    assertEquals(2, c.count)
  }

  @Test
  fun shortCoughIsIgnored() {
    val c = BreathCounter()
    val seq = quiet(0, 5) + blow(500, 2) + quiet(700, 5)
    assertEquals(0, feed(c, seq))
    assertEquals(0, c.count)
  }

  @Test
  fun highFrequencyTalkingIsIgnored() {
    val c = BreathCounter()
    val seq = quiet(0, 5) + blow(500, 10, db = -24f, lowRatio = 0.25f) + quiet(1500, 5)
    assertEquals(0, feed(c, seq))
    assertEquals(0, c.count)
  }

  @Test
  fun longSteadyBlowCountsAsOneBreath() {
    val c = BreathCounter()
    val seq = quiet(0, 5) + blow(500, 35) + quiet(4000, 5)
    assertEquals(1, feed(c, seq))
    assertEquals(1, c.count)
  }

  @Test
  fun soundModeCountsVoiceAndBlowSeparatedByQuiet() {
    val c = BreathCounter(minLowBandRatio = 0f)
    val seq = quiet(0, 5) + blow(500, 8, lowRatio = 0.25f) +
      quiet(1300, 5) + blow(1800, 8) + quiet(2600, 5)
    assertEquals(2, feed(c, seq))
  }

  @Test
  fun soundModeStillIgnoresShortClicksAndCountsLongVoiceOnce() {
    val c = BreathCounter(minLowBandRatio = 0f)
    val seq = quiet(0, 5) + blow(500, 2, lowRatio = 0.25f) +
      quiet(700, 5) + blow(1200, 30, lowRatio = 0.25f) + quiet(4200, 5)
    assertEquals(1, feed(c, seq))
  }
}
