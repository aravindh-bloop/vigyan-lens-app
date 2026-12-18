package `in`.synacle.vigyanlens.core.common.api

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JsonSchemaLiteTest {
  private fun schema(name: String) = JsonSchemaLite(File(rootDir(), "content/schemas/$name").readText())

  private fun rootDir(): File {
    var d = File("").absoluteFile
    while (!File(d, "settings.gradle.kts").exists()) d = d.parentFile
    return d
  }

  @Test
  fun validShowLearnPartsPasses() {
    val ok = """{"object":"table fan","parts":[{"name":"blade","role":"pushes air","box":[0.1,0.1,0.6,0.5]}]}"""
    assertEquals(emptyList<SchemaViolation>(), schema("showlearn-parts.schema.json").validate(ok))
  }

  @Test
  fun outOfRangeBoxAndExtraFieldAreReported() {
    val bad = """{"object":"fan","parts":[{"name":"blade","role":"r","box":[0,0,1.5,1]}],"extra":1}"""
    val v = schema("showlearn-parts.schema.json").validate(bad)
    assertTrue(v.any { it.path == "$.parts[0].box[2]" })
    assertTrue(v.any { it.path == "$.extra" })
  }

  @Test
  fun tooManyXrayShapesRejected() {
    val shapes = (1..13).joinToString(",") { """{"id":"s$it","shape":"box","pos":[0,0,0],"size":[0.1,0.1,0.1]}""" }
    val json = """{"xray":[$shapes],"steps":["a","b","c"]}"""
    assertTrue(schema("showlearn-details.schema.json").validate(json).any { it.message.contains("at most 12") })
  }

  @Test
  fun missingRequiredAndBadEnum() {
    val v = schema("concepts.schema.json").validate("""{"topic":"Light","subject":"history"}""")
    assertTrue(v.any { it.path == "$.tags" && it.message == "is required" })
    assertTrue(v.any { it.path == "$.subject" })
  }

  @Test
  fun oneOfAcceptsExactlyOneBranch() {
    val s = JsonSchemaLite("""{"oneOf":[{"type":"string"},{"type":"object","required":["en"]}]}""")
    assertTrue(s.validate("\"hi\"").isEmpty())
    assertTrue(s.validate("""{"en":"hi"}""").isEmpty())
    assertTrue(s.validate("""{"x":1}""").isNotEmpty())
  }

  @Test
  fun refWorksForPhaseText() {
    val s = schema("experiment.schema.json")
    val phase = """{"kind":"hook","tutor":"Hi"}"""
    val bad = """{"kind":"hook","tutor":{"en":"objects are no longer allowed"}}"""
    fun wrap(p: String) = """{"id":"phys-demo","version":1,"subject":"physics","classLevel":[6],"title":"Test","summary":"A minimal spec for schema tests.","conceptTags":["ab"],"arScene":"kit-bench","inputs":["touch"],"offlineReady":true,"results":[],"phases":[${List(9) { p }.joinToString(",")}],"quiz":[${List(3) { """{"q":"Which one?","options":["a","b"],"answer":0,"explain":"Because a."}""" }.joinToString(",")}]}"""
    assertEquals(emptyList<SchemaViolation>(), s.validate(wrap(phase)))
    assertTrue(s.validate(wrap(bad)).isNotEmpty())
  }

  @Test
  fun garbageIsOneViolation() {
    assertEquals(1, schema("concepts.schema.json").validate("not json").size)
  }

  @Test
  fun extractsJsonFromProseAndFences() {
    val reply = "Sure! ```json\n{\"a\": \"x}\", \"b\": {\"c\": 1}}\n``` hope it helps"
    assertEquals("{\"a\": \"x}\", \"b\": {\"c\": 1}}", JsonSchemaLite.extractJsonObject(reply))
    assertEquals(null, JsonSchemaLite.extractJsonObject("no json here"))
  }

  @Test
  fun normalizeFixesEnumCaseOnly() {
    val s = schema("concepts.schema.json")
    val raw = JsonSchemaLite.extractJsonObject("```json\n{\"topic\":\"Light\",\"subject\":\"Physics\",\"tags\":[\"Lens\"]}\n```")!!
    assertTrue(s.validate(raw).isNotEmpty())
    val fixed = s.normalize(raw)
    assertEquals(emptyList<SchemaViolation>(), s.validate(fixed))
    assertTrue(fixed.contains("\"Lens\"")) // non-enum strings untouched
    assertEquals("not json", s.normalize("not json"))
  }
}
