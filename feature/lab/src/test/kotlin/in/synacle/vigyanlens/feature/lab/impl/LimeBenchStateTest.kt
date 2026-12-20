package `in`.synacle.vigyanlens.feature.lab.impl

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class LimeBenchStateTest {
  @Test fun preparationRequiresFreshSolutionThenTubeThenCard() {
    var bench = LimeBenchState()
    assertEquals(LimeBenchStep.POUR, bench.step)
    bench = bench.prepareNext()
    assertEquals(LimeBenchStep.TUBE, bench.step)
    assertFalse(bench.tubeInserted)
    bench = bench.prepareNext()
    assertEquals(LimeBenchStep.CARD, bench.step)
    bench = bench.prepareNext()
    assertEquals(LimeBenchStep.READY, bench.step)
    assertEquals(bench, bench.prepareNext())
  }

  @Test fun draggingFillsIncrementallyAndCannotOverfill() {
    val partial = LimeBenchState().pour(0.2f)
    assertEquals(0.2f, partial.fill, 0.0001f)
    assertEquals(LimeBenchStep.POUR, partial.step)
    val filled = partial.pour(10f)
    assertEquals(LimeBenchState.TARGET_FILL, filled.fill, 0f)
    assertEquals(filled, filled.pour(1f))
  }

  @Test fun invalidPourDoesNotCorruptTheBench() {
    val bench = LimeBenchState()
    listOf(-1f, 0f, Float.NaN, Float.POSITIVE_INFINITY).forEach {
      assertEquals(bench, bench.pour(it))
    }
  }

  @Test fun freshSolutionResetsAllApparatus() {
    val ready = LimeBenchState().prepareNext().prepareNext().prepareNext()
    assertEquals(LimeBenchStep.READY, ready.step)
    val fresh = LimeBenchState()
    assertEquals(0f, fresh.fill, 0f)
    assertFalse(fresh.cardPlaced)
    assertFalse(fresh.tubeInserted)
  }
}