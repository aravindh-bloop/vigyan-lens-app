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

  @Test
  fun subjectTemplatesAgreeWithTheValidatorsRequiredSections() {
    for ((subject, required) in `in`.synacle.vigyanlens.core.common.api.TeachingRules.REQUIRED) {
      val t = kotlinx.serialization.json.Json.parseToJsonElement(File("content/templates/$subject.json").readText()) as kotlinx.serialization.json.JsonObject
      val sections = t["sections"] as kotlinx.serialization.json.JsonObject
      for ((name, range) in required) {
        val sec = sections[name] as? kotlinx.serialization.json.JsonObject ?: error("template $subject lacks section $name")
        assertEquals("$subject.$name required", "true", (sec["required"] as kotlinx.serialization.json.JsonPrimitive).content)
        assertEquals("$subject.$name min", range.first, (sec["min"] as kotlinx.serialization.json.JsonPrimitive).content.toInt())
        assertEquals("$subject.$name max", range.second, (sec["max"] as kotlinx.serialization.json.JsonPrimitive).content.toInt())
      }
      val requiredInTemplate = sections.filter { (it.value as kotlinx.serialization.json.JsonObject)["required"].toString() == "true" }.keys
      assertEquals("$subject: sections required by the template", required.keys, requiredInTemplate)
    }
  }
}
