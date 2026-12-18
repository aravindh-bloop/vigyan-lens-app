package `in`.synacle.vigyanlens.core.common.api

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentRulesTest {
  private fun root(): File {
    var d = File("").absoluteFile
    while (!File(d, "content/schemas").isDirectory) d = d.parentFile
    return d
  }

  private val experimentSchema = JsonSchemaLite(File(root(), "content/schemas/experiment.schema.json").readText())
  private val packSchema = JsonSchemaLite(File(root(), "content/schemas/showlearn-pack.schema.json").readText())
  private val pendulum = File(root(), "content/experiments/phys-pendulum.json").readText()
  private val fan = File(root(), "content/showlearn/ceiling-fan.json").readText()

  /** Edits a JSON document: [edit] gets a mutable copy of the root object. */
  private fun mutate(json: String, edit: (MutableMap<String, JsonElement>) -> Unit): String {
    val m = Json.parseToJsonElement(json).jsonObject.toMutableMap()
    edit(m)
    return JsonObject(m).toString()
  }

  private fun phases(m: MutableMap<String, JsonElement>) = m["phases"]!!.jsonArray.map { it.jsonObject.toMutableMap() }.toMutableList()

  private fun setPhases(m: MutableMap<String, JsonElement>, list: List<Map<String, JsonElement>>) {
    m["phases"] = JsonArray(list.map { JsonObject(it) })
  }

  private fun experimentProblems(json: String, file: String? = "phys-pendulum") = ContentRules.validateExperiment(experimentSchema, json, file)

  @Test
  fun shippedExamplesAreValid() {
    assertEquals(emptyList<SchemaViolation>(), experimentProblems(pendulum))
    assertEquals(emptyList<SchemaViolation>(), ContentRules.validatePack(packSchema, fan, "ceiling-fan"))
  }

  @Test
  fun phasesOutOfOrderAreReportedWithTheExpectedKind() {
    val bad = mutate(pendulum) { m -> val p = phases(m); p[1] = p[2].also { p[2] = p[1] }; setPhases(m, p) }
    val v = experimentProblems(bad)
    assertTrue(v.toString(), v.any { it.path == "$.phases[1].kind" && it.message.contains("\"predict\"") })
  }

  @Test
  fun unknownPlaceholderIsReported() {
    val bad = mutate(pendulum) { m -> val p = phases(m); p[5]["tutor"] = JsonPrimitive("One swing took {perod} s."); setPhases(m, p) }
    val v = experimentProblems(bad)
    assertTrue(v.toString(), v.any { it.path == "$.phases[5].tutor" && it.message.contains("{perod}") })
  }

  @Test
  fun quizAnswerOutOfRangeIsReported() {
    val bad = mutate(pendulum) { m ->
      val q = m["quiz"]!!.jsonArray.map { it.jsonObject.toMutableMap() }
      q[0]["answer"] = JsonPrimitive(3)
      m["quiz"] = JsonArray(q.map { JsonObject(it) })
    }
    val v = experimentProblems(bad)
    assertTrue(v.toString(), v.any { it.path == "$.quiz[0].answer" })
  }

  @Test
  fun measureSensorMustBeAnInput() {
    val bad = mutate(pendulum) { m -> m["inputs"] = JsonArray(listOf(JsonPrimitive("touch"))) }
    assertTrue(experimentProblems(bad).any { it.path == "$.phases[3].sensor" })
  }

  @Test
  fun predictNeedsChoicesAndId() {
    val bad = mutate(pendulum) { m -> val p = phases(m); p[1].remove("predictionId"); p[1].remove("choices"); setPhases(m, p) }
    val v = experimentProblems(bad)
    assertTrue(v.any { it.path == "$.phases[1].predictionId" })
    assertTrue(v.any { it.path == "$.phases[1].choices" })
  }

  @Test
  fun explanationsNeedDefault() {
    val bad = mutate(pendulum) { m -> val p = phases(m); p[6]["explanations"] = JsonObject(mapOf("correct" to JsonPrimitive("Yes!"))); setPhases(m, p) }
    assertTrue(experimentProblems(bad).any { it.path == "$.phases[6].explanations" })
  }

  @Test
  fun idMustMatchFileAndSubject() {
    assertTrue(experimentProblems(pendulum, "phys-swing").any { it.path == "$.id" && it.message.contains("file name") })
    val bad = mutate(pendulum) { m -> m["subject"] = JsonPrimitive("chemistry") }
    assertTrue(experimentProblems(bad).any { it.path == "$.id" && it.message.contains("prefix") })
  }

  @Test
  fun schemaErrorsComeFirstAndRulesAreSkipped() {
    val bad = mutate(pendulum) { m -> m.remove("phases") }
    assertEquals(listOf("$.phases"), experimentProblems(bad).map { it.path })
  }

  @Test
  fun packBoxCornersMustBeOrdered() {
    val bad = mutate(fan) { m ->
      val parts = m["parts"]!!.jsonArray.map { it.jsonObject.toMutableMap() }
      parts[0]["box"] = JsonArray(listOf(0.9, 0.1, 0.2, 0.5).map { JsonPrimitive(it) })
      m["parts"] = JsonArray(parts.map { JsonObject(it) })
    }
    assertTrue(ContentRules.validatePack(packSchema, bad, "ceiling-fan").any { it.path == "$.parts[0].box" })
  }

  @Test
  fun packMovingShapeNeedsAxisAndUniqueIds() {
    val bad = mutate(fan) { m ->
      val x = m["xray"]!!.jsonArray.map { it.jsonObject.toMutableMap() }
      x[1].remove("axis")
      x[2]["id"] = JsonPrimitive("stator")
      m["xray"] = JsonArray(x.map { JsonObject(it) })
    }
    val v = ContentRules.validatePack(packSchema, bad, "ceiling-fan")
    assertTrue(v.toString(), v.any { it.path == "$.xray[1].axis" })
    assertTrue(v.toString(), v.any { it.path == "$.xray" && it.message.contains("stator") })
  }

  @Test
  fun brokenJsonIsOneClearProblem() {
    assertEquals(listOf("$"), ContentRules.validatePack(packSchema, "{ not json", null).map { it.path })
  }
}
