package `in`.synacle.vigyanlens.server

import org.junit.Test
import org.junit.Assert.assertEquals

class SseEventTest {
  @Test
  fun multiLineDataGetsOneDataPrefixPerLine() {
    // Regression: Gemini returns pretty-printed JSON; the client saw only "{" (2026-12-18).
    assertEquals("event: result\ndata: {\ndata:   \"a\": 1\ndata: }\n\n", sseEvent("result", "{\n  \"a\": 1\n}"))
  }

  @Test
  fun singleLineDataIsUnchanged() {
    assertEquals("event: done\ndata: {}\n\n", sseEvent("done", "{}"))
  }
}
