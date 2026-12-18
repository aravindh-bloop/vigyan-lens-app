package `in`.synacle.vigyanlens.core.common.api

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** One schema violation with a JSON-path-like location, e.g. "$.parts[2].box". */
data class SchemaViolation(val path: String, val message: String)

/**
 * A small JSON Schema validator for the subset our shared schemas in `content/schemas` use:
 * type, enum, required, properties, additionalProperties (false or schema), items, minItems,
 * maxItems, minLength, maxLength, minimum, maximum, pattern, oneOf, and local `$ref` to
 * `#/$defs/...`. Pure Kotlin so the app, tests and tools share exactly the same rules.
 */
class JsonSchemaLite(schemaJson: String) {
  private val root: JsonObject = Json.parseToJsonElement(schemaJson).jsonObject

  /** Parses [json] and validates it. Unparseable input is one violation at "$". */
  fun validate(json: String): List<SchemaViolation> {
    val element =
      try {
        Json.parseToJsonElement(json)
      } catch (e: Exception) {
        return listOf(SchemaViolation("$", "not valid JSON: ${e.message?.take(80)}"))
      }
    return validate(element)
  }

  /**
   * Deterministic clean-up before validation, so trivial model slips do not cost a repair round:
   * enum strings matched case-insensitively ("Physics" -> "physics"). Nothing else is changed.
   */
  fun normalize(json: String): String =
    try {
      normalize(root, Json.parseToJsonElement(json)).toString()
    } catch (e: Exception) {
      json
    }

  private fun normalize(rawSchema: JsonObject, value: JsonElement): JsonElement {
    val schema = resolve(rawSchema)
    schema["enum"]?.jsonArray?.let { allowed ->
      if (value is JsonPrimitive && value.isString && allowed.none { it == value }) {
        allowed.firstOrNull { it is JsonPrimitive && it.isString && it.content.equals(value.content, ignoreCase = true) }?.let { return it }
      }
      return value
    }
    return when (value) {
      is JsonObject -> {
        val props = schema["properties"]?.jsonObject ?: return value
        JsonObject(value.mapValues { (k, v) -> props[k]?.jsonObject?.let { normalize(it, v) } ?: v })
      }
      is JsonArray -> {
        val items = schema["items"]?.jsonObject ?: return value
        JsonArray(value.map { normalize(items, it) })
      }
      else -> value
    }
  }

  fun validate(element: JsonElement): List<SchemaViolation> {
    val out = ArrayList<SchemaViolation>()
    check(root, element, "$", out)
    return out
  }

  private fun resolve(schema: JsonObject): JsonObject {
    val ref = (schema["\$ref"] as? JsonPrimitive)?.content ?: return schema
    require(ref.startsWith("#/")) { "only local refs are supported: $ref" }
    var node: JsonElement = root
    for (part in ref.removePrefix("#/").split('/')) node = node.jsonObject[part] ?: error("unresolved ref $ref")
    return node.jsonObject
  }

  private fun check(rawSchema: JsonObject, value: JsonElement, path: String, out: MutableList<SchemaViolation>) {
    val schema = resolve(rawSchema)

    schema["oneOf"]?.jsonArray?.let { options ->
      val matches = options.count { opt -> ArrayList<SchemaViolation>().also { check(opt.jsonObject, value, path, it) }.isEmpty() }
      if (matches != 1) out += SchemaViolation(path, "must match exactly one of ${options.size} options (matched $matches)")
      return
    }

    schema["enum"]?.jsonArray?.let { allowed ->
      if (allowed.none { it == value }) out += SchemaViolation(path, "must be one of ${allowed.joinToString { it.toString() }}")
      return
    }

    schema["type"]?.let { t ->
      val types = if (t is JsonArray) t.map { it.jsonPrimitive.content } else listOf(t.jsonPrimitive.content)
      if (types.none { typeMatches(it, value) }) {
        out += SchemaViolation(path, "must be ${types.joinToString("|")}")
        return
      }
    }

    when (value) {
      is JsonObject -> checkObject(schema, value, path, out)
      is JsonArray -> checkArray(schema, value, path, out)
      is JsonPrimitive -> checkPrimitive(schema, value, path, out)
      else -> Unit
    }
  }

  private fun checkObject(schema: JsonObject, value: JsonObject, path: String, out: MutableList<SchemaViolation>) {
    val props = schema["properties"]?.jsonObject ?: JsonObject(emptyMap())
    schema["required"]?.jsonArray?.forEach { r ->
      val key = r.jsonPrimitive.content
      if (key !in value) out += SchemaViolation("$path.$key", "is required")
    }
    val additional = schema["additionalProperties"]
    for ((key, child) in value) {
      val propSchema = props[key]?.jsonObject
      when {
        propSchema != null -> check(propSchema, child, "$path.$key", out)
        additional is JsonPrimitive && additional.booleanOrNull == false -> out += SchemaViolation("$path.$key", "is not allowed")
        additional is JsonObject -> check(additional, child, "$path.$key", out)
      }
    }
  }

  private fun checkArray(schema: JsonObject, value: JsonArray, path: String, out: MutableList<SchemaViolation>) {
    schema.int("minItems")?.let { if (value.size < it) out += SchemaViolation(path, "needs at least $it items") }
    schema.int("maxItems")?.let { if (value.size > it) out += SchemaViolation(path, "allows at most $it items") }
    schema["items"]?.jsonObject?.let { itemSchema -> value.forEachIndexed { i, item -> check(itemSchema, item, "$path[$i]", out) } }
  }

  private fun checkPrimitive(schema: JsonObject, value: JsonPrimitive, path: String, out: MutableList<SchemaViolation>) {
    if (value.isString) {
      val s = value.content
      schema.int("minLength")?.let { if (s.length < it) out += SchemaViolation(path, "shorter than $it") }
      schema.int("maxLength")?.let { if (s.length > it) out += SchemaViolation(path, "longer than $it") }
      (schema["pattern"] as? JsonPrimitive)?.content?.let { if (!Regex(it).containsMatchIn(s)) out += SchemaViolation(path, "does not match $it") }
    } else {
      val d = value.doubleOrNull ?: return
      schema.double("minimum")?.let { if (d < it) out += SchemaViolation(path, "below minimum $it") }
      schema.double("maximum")?.let { if (d > it) out += SchemaViolation(path, "above maximum $it") }
    }
  }

  private fun typeMatches(type: String, v: JsonElement): Boolean =
    when (type) {
      "object" -> v is JsonObject
      "array" -> v is JsonArray
      "string" -> v is JsonPrimitive && v.isString
      "boolean" -> v is JsonPrimitive && !v.isString && v.booleanOrNull != null
      "integer" -> v is JsonPrimitive && !v.isString && (v.longOrNull != null || v.doubleOrNull?.let { it == Math.floor(it) } == true)
      "number" -> v is JsonPrimitive && !v.isString && v.doubleOrNull != null
      "null" -> v is JsonNull
      else -> false
    }

  private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull

  private fun JsonObject.double(key: String): Double? = (this[key] as? JsonPrimitive)?.doubleOrNull

  companion object {
    /**
     * Pulls the first top-level JSON object out of a model reply (models sometimes wrap JSON in
     * prose or ``` fences). Returns null when there is no balanced object.
     */
    fun extractJsonObject(text: String): String? {
      val start = text.indexOf('{')
      if (start < 0) return null
      var depth = 0
      var inString = false
      var escaped = false
      for (i in start until text.length) {
        val c = text[i]
        if (inString) {
          if (escaped) escaped = false else if (c == '\\') escaped = true else if (c == '"') inString = false
          continue
        }
        when (c) {
          '"' -> inString = true
          '{' -> depth++
          '}' -> if (--depth == 0) return text.substring(start, i + 1)
        }
      }
      return null
    }
  }
}
