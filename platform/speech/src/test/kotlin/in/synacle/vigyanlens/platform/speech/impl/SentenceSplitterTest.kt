package `in`.synacle.vigyanlens.platform.speech.impl

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SentenceSplitterTest {
  @Test
  fun firstSentenceIsReadyBeforeTheReplyEnds() {
    val s = SentenceSplitter()
    assertEquals(emptyList<String>(), s.feed("One full swing took"))
    assertEquals(emptyList<String>(), s.feed(" 1.42 s."))
    assertEquals(listOf("One full swing took 1.42 s."), s.feed(" A longer"))
    assertEquals(emptyList<String>(), s.feed(" string swings slower"))
    assertEquals("A longer string swings slower", s.flush())
    assertNull(s.flush())
  }

  @Test
  fun decimalsAbbreviationsAndInitialsDoNotSplit() {
    val s = SentenceSplitter()
    val out = s.feed("Gravity is about 9.8 m/s² on Earth, e.g. here. Mr. Rao and J. Bose agree! Really? Yes. ")
    assertEquals(listOf("Gravity is about 9.8 m/s² on Earth, e.g. here.", "Mr. Rao and J. Bose agree!", "Really?", "Yes."), out)
  }

  @Test
  fun tokenByTokenStreamingGivesTheSameSentences() {
    val text = "The bob speeds up. Then it slows down! Why? Gravity pulls it back."
    val s = SentenceSplitter()
    val out = text.split(Regex("(?<= )")).flatMap { s.feed(it) } + listOfNotNull(s.flush())
    assertEquals(listOf("The bob speeds up.", "Then it slows down!", "Why?", "Gravity pulls it back."), out)
  }
}
