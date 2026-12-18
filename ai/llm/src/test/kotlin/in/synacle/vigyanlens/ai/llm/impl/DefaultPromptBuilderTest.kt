package `in`.synacle.vigyanlens.ai.llm.impl

import `in`.synacle.vigyanlens.ai.llm.api.LessonSnippet
import `in`.synacle.vigyanlens.ai.llm.api.MeasuredValue
import `in`.synacle.vigyanlens.ai.llm.api.PromptBuilder
import `in`.synacle.vigyanlens.ai.llm.api.TutorLanguage
import `in`.synacle.vigyanlens.ai.llm.api.TutorRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultPromptBuilderTest {
  private val builder = DefaultPromptBuilder()
  private val base =
    TutorRequest(
      experimentTitle = "Pendulum",
      subject = "physics",
      phase = "analyze",
      measured = listOf(MeasuredValue("period", "1.42", "s"), MeasuredValue("length", "50", "cm"), MeasuredValue("g estimate", "9.79", "m/s²")),
      question = "Why is the period 1.42 s?",
    )

  @Test
  fun systemPromptFitsItsBudgetAndIsFixed() {
    val a = builder.build(base)
    val b = builder.build(base.copy(question = "Something else", language = TutorLanguage.TA))
    assertTrue("system ${a.estimatedSystemTokens}", a.estimatedSystemTokens <= PromptBuilder.MAX_SYSTEM_TOKENS)
    assertEquals(a.system, b.system)
  }

  @Test
  fun measuredNumbersArePassedVerbatim() {
    val p = builder.build(base)
    assertTrue(p.user.contains("- period: 1.42 s"))
    assertTrue(p.user.contains("- length: 50 cm"))
    assertTrue(p.user.contains("- g estimate: 9.79 m/s²"))
    assertTrue(p.user.contains("use these exact numbers"))
  }

  @Test
  fun numbersAreNotReformatted() {
    val p = builder.build(base.copy(measured = listOf(MeasuredValue("period", "1.420", "s"), MeasuredValue("bpm", "072", ""))))
    assertTrue(p.user.contains("1.420 s"))
    assertTrue(p.user.contains("bpm: 072"))
  }

  @Test
  fun languageSwitch() {
    assertTrue(builder.build(base).user.endsWith("Reply in English."))
    val ta = builder.build(base.copy(language = TutorLanguage.TA)).user
    assertTrue(ta.contains("Reply in Tamil"))
    assertFalse(ta.contains("Reply in English"))
  }

  @Test
  fun snippetsBeyondTheirBudgetAreDropped() {
    val snippets = List(40) { LessonSnippet("lesson-$it", "A pendulum's period depends on its length and on gravity. ".repeat(3)) }
    val p = builder.build(base.copy(snippets = snippets))
    assertTrue(p.droppedSnippets > 0)
    assertTrue("total ${p.estimatedTotalTokens}", p.estimatedTotalTokens <= PromptBuilder.MAX_TOTAL_TOKENS)
    assertTrue(p.user.contains("[lesson-0]"))
  }

  @Test
  fun hugeQuestionIsShortenedToFitTotalBudget() {
    val p = builder.build(base.copy(question = "why ".repeat(2000)))
    assertTrue("total ${p.estimatedTotalTokens}", p.estimatedTotalTokens <= PromptBuilder.MAX_TOTAL_TOKENS)
    assertTrue(p.user.contains("- period: 1.42 s"))
  }

  @Test
  fun tamilCountsAsMoreTokensThanEnglish() {
    assertTrue(TokenEstimator.estimate("ஊசலின் அலைவு நேரம்") > TokenEstimator.estimate("pendulum period"))
  }
}
