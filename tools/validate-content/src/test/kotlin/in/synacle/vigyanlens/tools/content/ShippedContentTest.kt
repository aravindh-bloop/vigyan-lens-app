package `in`.synacle.vigyanlens.tools.content

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShippedContentTest {
  @Test
  fun everyShippedContentFileIsValid() {
    val (problems, checked) = validateContent(File("."))
    assertEquals(problems.joinToString("\n"), emptyList<ContentProblem>(), problems)
    assertTrue("checked $checked", checked >= 2)
  }
}
