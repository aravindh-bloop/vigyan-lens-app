package `in`.synacle.vigyanlens.server

import `in`.synacle.vigyanlens.core.common.api.JsonSchemaLite
import `in`.synacle.vigyanlens.core.common.api.SchemaViolation
import java.io.File

/** The shared JSON schemas from content/schemas, validated with the same code the app uses. */
class Schemas(dir: File) {
  private val raw: Map<String, String> =
    listOf(PARTS, DETAILS, CONCEPTS, PLAN).associateWith { File(dir, "$it.schema.json").readText() }
  private val validators = raw.mapValues { JsonSchemaLite(it.value) }

  fun text(name: String): String = raw.getValue(name)

  /** Extracts the JSON object from [reply] and validates it; returns the object or the problems. */
  fun check(name: String, reply: String): Pair<String?, List<SchemaViolation>> {
    val obj = JsonSchemaLite.extractJsonObject(reply) ?: return null to listOf(SchemaViolation("$", "no JSON object in reply"))
    val v = validators.getValue(name).validate(obj)
    return (if (v.isEmpty()) obj else null) to v
  }

  companion object {
    const val PARTS = "showlearn-parts"
    const val DETAILS = "showlearn-details"
    const val CONCEPTS = "concepts"
    const val PLAN = "lesson-plan"
  }
}
