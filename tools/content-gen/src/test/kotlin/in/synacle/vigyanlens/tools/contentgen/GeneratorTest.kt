package `in`.synacle.vigyanlens.tools.contentgen

import `in`.synacle.vigyanlens.core.common.api.JsonSchemaLite
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** No AI is called: a scripted model answers from the shipped Pendulum, and sometimes answers badly. */
class GeneratorTest {
  private val shipped = Json.parseToJsonElement(File("content/experiments/phys-pendulum.json").readText()).jsonObject
  private val schema = JsonSchemaLite(File("content/schemas/experiment.schema.json").readText())

  private val brief: JsonObject =
    buildJsonObject {
      for (k in listOf("id", "version", "subject", "classLevel", "title", "summary", "conceptTags", "measurement", "arScene", "inputs", "offlineReady", "sceneKeys", "params")) shipped[k]?.let { put(k, it) }
    }

  /** Answers each prompt with the matching part of the shipped lesson. [spoil] may damage a section the first time it is asked. */
  private class Scripted(val shipped: JsonObject, val spoil: (String, Int) -> JsonObject?) : TextModel {
    val asked = HashMap<String, Int>()
    val prompts = ArrayList<String>()

    override suspend fun complete(system: String, user: String, maxTokens: Int): String {
      prompts += user
      val section = Regex("Write the object \\{\"(\\w+)\"").find(user)?.groupValues?.get(1)
      val key = if (section == "phases") "core" else section ?: "check"
      val n = (asked[key] ?: 0) + 1
      asked[key] = n
      if (key == "check") return """{"findings":[{"section":"formulas","item":"T = 2*pi*sqrt(L/g)","verdict":"ok","note":"fine"},{"section":"practice","item":"Q7","verdict":"unsure","note":"check"}]}"""
      spoil(key, n)?.let { return "Sure! Here you go:\n```json\n$it\n```" }
      val obj = if (key == "core") JsonObject(listOf("phases", "quiz", "results", "inputs", "offlineReady").associateWith { shipped[it]!! }) else JsonObject(mapOf(key to shipped[key]!!))
      return "```json\n$obj\n```"
    }
  }

  private fun gen(model: TextModel) = Generator(model, schema, File("content/templates"))

  @Test
  fun fillsEverySectionKeepsBriefFieldsAndMarksTheDraft() = runBlocking {
    val m = Scripted(shipped) { _, _ -> null }
    val r = gen(m).generate(brief)
    assertEquals(emptyList<String>(), r.problems.map { "${it.path}: ${it.message}" })
    assertEquals("draft", (r.spec["review"] as JsonObject)["status"].let { (it as? JsonObject)?.get("x") ?: ((r.spec["review"] as JsonObject)["status"] as JsonPrimitive).content })
    assertEquals(shipped["measurement"], r.spec["measurement"]) // never invented
    assertEquals(shipped["sceneKeys"], r.spec["sceneKeys"])
    assertEquals(shipped["practice"], r.spec["practice"])
    assertTrue("later sections see earlier ones", m.prompts.last { it.contains("\"takeaways\"") || it.contains("\"safety\"") }.contains("Already written"))
    assertTrue(m.asked.values.all { it == 1 }) // nothing retried
  }

  @Test
  fun aSectionThatFailsValidationIsRegeneratedOnceWithTheProblemsInThePrompt() = runBlocking {
    val m = Scripted(shipped) { key, n ->
      if (key == "worked_examples" && n == 1) {
        // an arithmetic mistake: the lesson claims 3.0 but the calc gives 2.007
        val bad = shipped["worked_examples"].toString().replace("\"expect\":2.007", "\"expect\":3.0")
        JsonObject(mapOf("worked_examples" to Json.parseToJsonElement(bad)))
      } else null
    }
    val r = gen(m).generate(brief)
    assertEquals(2, m.asked["worked_examples"])
    assertTrue(m.prompts.last { it.contains("worked_examples") }.contains("Your previous answer had these problems"))
    assertTrue(r.problems.isEmpty())
  }

  @Test
  fun aStillBrokenSectionIsReportedNotHidden() = runBlocking {
    val m = Scripted(shipped) { key, _ -> if (key == "practice") JsonObject(mapOf("practice" to Json.parseToJsonElement("[]"))) else null }
    val r = gen(m).generate(brief)
    assertEquals(2, m.asked["practice"]) // retried once, no more
    assertTrue(r.problems.any { it.path == "$.practice" })
  }

  @Test
  fun onlyRegeneratesTheNamedSectionsOnTopOfTheExistingFile() = runBlocking {
    val m = Scripted(shipped) { _, _ -> null }
    val r = gen(m).generate(brief, base = shipped, only = setOf("glossary"))
    assertEquals(setOf("glossary"), m.asked.keys)
    assertEquals(shipped["concepts"], r.spec["concepts"])
  }

  @Test
  fun selfCheckWritesNotesForAHumanAndNeverEditsTheLesson() = runBlocking {
    val m = Scripted(shipped) { _, _ -> null }
    val notes = selfCheck(m, shipped, emptyList())
    assertTrue(notes.contains("Status: **draft**"))
    assertTrue(notes.contains("[x] formulas") && notes.contains("[ ] practice"))
    assertTrue(notes.contains("## Human checklist"))
  }

  @Test
  fun jsonIsExtractedFromChatterAndFences() {
    assertNotNull(extractJson("Here: ```json\n{\"a\": 1}\n``` done"))
    assertNull(extractJson("no json here"))
    assertNull(extractJson("{broken"))
    assertEquals("practice", Generator.sectionOf("$.practice[3].hint"))
    assertEquals("worked_examples", Generator.sectionOf("$.worked_examples[0].calc"))
  }
}
