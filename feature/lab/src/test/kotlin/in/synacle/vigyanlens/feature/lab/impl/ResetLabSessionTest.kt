package `in`.synacle.vigyanlens.feature.lab.impl

import `in`.synacle.vigyanlens.core.testing.FakeJourneyViewModel
import `in`.synacle.vigyanlens.domain.experiments.api.StageKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResetLabSessionTest {
  @Test fun resetStopsInputsAndClearsCompletedExperiment() {
    val journey = FakeJourneyViewModel(doneStages = 10)
    assertTrue(journey.state.value.trials.isNotEmpty())
    resetJourneySession(journey)
    assertEquals(listOf("stopTrial", "stopChemistryTrial", "stopTilt", "stopSpeaking", "startAgain"), journey.actions.takeLast(5))
    assertEquals(StageKind.LEARN, journey.state.value.current)
    assertTrue(journey.state.value.trials.isEmpty())
    assertNull(journey.state.value.prediction.periodGuessS)
    assertEquals(0f, journey.state.value.progress, 0f)
  }

  @Test fun resettingOneExperimentDoesNotResetAnother() {
    val first = FakeJourneyViewModel(doneStages = 4)
    val other = FakeJourneyViewModel(doneStages = 4)
    val before = other.state.value
    resetJourneySession(first)
    assertEquals(before, other.state.value)
    assertTrue(other.actions.isEmpty())
  }

  @Test fun resetIsSafeToRepeatOnAnEmptySession() {
    val journey = FakeJourneyViewModel(doneStages = 0)
    repeat(2) { resetJourneySession(journey) }
    assertEquals(StageKind.LEARN, journey.state.value.current)
    assertTrue(journey.state.value.trials.isEmpty())
  }
}