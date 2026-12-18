package `in`.synacle.vigyanlens.tools.contentgen

import `in`.synacle.vigyanlens.core.common.api.ContentRules
import `in`.synacle.vigyanlens.core.common.api.JsonSchemaLite
import `in`.synacle.vigyanlens.core.common.api.SchemaViolation
import `in`.synacle.vigyanlens.core.common.api.TeachingRules
import `in`.synacle.vigyanlens.server.Config
import `in`.synacle.vigyanlens.server.ServerDeps
import `in`.synacle.vigyanlens.server.providers.Modality
import `in`.synacle.vigyanlens.server.providers.ProviderRequest
import java.io.File
import kotlin.system.exitProcess
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/** The one thing the generator calls: text in, text out. Faked in tests; real = the server's provider chain. */
fun interface TextModel {
  suspend fun complete(system: String, user: String, maxTokens: Int): String
}

private val PRETTY = Json { prettyPrint = true; prettyPrintIndent = "  " }

/** Teaching sections the model fills, in order (earlier ones are shown to later ones for consistency). */
val SECTION_ORDER = listOf("concepts", "formulas", "worked_examples", "misconceptions", "real_life", "practice", "glossary", "takeaways", "safety")

internal const val SYSTEM =
  "You write science lessons for a 6th-7th standard student in India. Rules: plain English only, short sentences (12 words on average, never above 25), " +
    "no jargon without a definition (every technical word goes in the glossary), units always shown, every number either given in the brief or computed. " +
    "Never mention any textbook, board or exam by name. No other language or script. Never invent measurements. " +
    "Reply with ONE JSON object and nothing else: no code fences, no comments."

/** Pulls the first JSON object out of a model reply (tolerates code fences and chatter). */
fun extractJson(reply: String): JsonObject? {
  val start = reply.indexOf('{')
  val end = reply.lastIndexOf('}')
  if (start < 0 || end <= start) return null
  return runCatching { Json.parseToJsonElement(reply.substring(start, end + 1)).jsonObject }.getOrNull()
}

class Generator(private val model: TextModel, private val schema: JsonSchemaLite, private val templates: File, private val log: (String) -> Unit = {}) {
  private var skeleton: JsonObject = JsonObject(emptyMap())

  /** Builds the draft experiment for [brief]; [only] limits which sections are (re)generated on top of [base]. */
  suspend fun generate(brief: JsonObject, base: JsonObject? = null, only: Set<String>? = null): Result {
    val subject = brief.str("subject") ?: error("brief needs a subject")
    val template = Json.parseToJsonElement(File(templates, "$subject.json").readText()).jsonObject
    val sections = template["sections"]!!.jsonObject
    skeleton = template["skeleton"] as? JsonObject ?: JsonObject(emptyMap())
    val doc = LinkedHashMap<String, JsonElement>(base.orEmpty())
    // 1. fixed fields come from the brief verbatim (measurement and AR ids are never invented)
    for (k in BRIEF_FIELDS) brief[k]?.let { doc[k] = it }
    // 2. the 9 phases, results and quiz in one call, then the teaching sections one by one
    if (only == null || "core" in only) fill(doc, "core", corePrompt(brief), 3500, listOf("phases", "quiz"))
    for (name in SECTION_ORDER) {
      if (sections[name] == null || (only != null && name !in only)) continue
      fill(doc, name, sectionPrompt(brief, name, sections[name]!!.jsonObject, doc), 2200, listOf(name))
    }
    doc["review"] = buildJsonObject { put("status", JsonPrimitive("draft")); put("reviewer", JsonPrimitive("")); put("date", JsonPrimitive("")) }
    // 3. validate; first complete the glossary for key terms it lacks (one targeted call), then regenerate failing sections once
    var problems = validate(doc, brief)
    val missing = problems.filter { it.message.endsWith("is not defined in glossary") }.mapNotNull { Regex("\"([^\"]+)\"").find(it.message)?.groupValues?.get(1) }.distinct()
    if (missing.isNotEmpty() && (only == null || "glossary" in only || "core" in only)) {
      log("glossary: defining ${missing.size} missing key term(s)")
      val extra = extractJson(model.complete(SYSTEM, "Experiment brief:\n$brief\n\nWrite the object {\"glossary\": [{\"term\": \"...\", \"meaning\": \"...\"}]} defining EXACTLY these terms, one short sentence each, in simple words: ${missing.joinToString("; ")}", 1500))?.get("glossary") as? JsonArray
      if (extra != null) doc["glossary"] = JsonArray((doc["glossary"] as? JsonArray ?: JsonArray(emptyList())) + extra)
      problems = validate(doc, brief)
    }
    val failing = problems.mapNotNull { targetSection(it) }.filter { it in SECTION_ORDER || it == "phases" || it == "quiz" }.toSet()
    if (failing.isNotEmpty()) {
      log("retry once for: ${failing.joinToString()}")
      for (name in failing) {
        val msgs = problems.filter { targetSection(it) == name }.joinToString("\n") { "- ${it.path}: ${it.message}" }
        if (name in SECTION_ORDER) fill(doc, name, sectionPrompt(brief, name, sections[name]?.jsonObject ?: JsonObject(emptyMap()), doc) + "\n\nYour previous answer had these problems, fix them:\n$msgs", 2200, listOf(name))
        else fill(doc, "core", corePrompt(brief) + "\n\nYour previous answer had these problems, fix them:\n$msgs", 3500, listOf(name))
      }
      problems = validate(doc, brief)
    }
    return Result(JsonObject(doc), problems)
  }

  data class Result(val spec: JsonObject, val problems: List<SchemaViolation>)

  private suspend fun fill(doc: MutableMap<String, JsonElement>, label: String, user: String, maxTokens: Int, keys: List<String>) {
    val reply = model.complete(SYSTEM, user, maxTokens)
    val obj = extractJson(reply)
    if (obj == null) {
      log("$label: no JSON in the reply")
      return
    }
    for (k in keys) obj[k]?.let { doc[k] = it }
    log("$label: ok")
  }

  fun validate(doc: Map<String, JsonElement>, brief: JsonObject): List<SchemaViolation> {
    val json = JsonObject(doc).toString()
    return ContentRules.validateExperiment(schema, json, brief.str("id"), strict = true)
  }

  private fun corePrompt(brief: JsonObject): String =
    "Experiment brief:\n$brief\n\nWrite the object {\"phases\": [...], \"quiz\": [...]}. The brief's results, inputs and AR/measurement ids are fixed and are NOT yours to change.\n" +
      "phases: exactly 9 objects with kind in this order: ${ContentRules.PHASE_ORDER.joinToString()}. Each has \"tutor\" (the line the tutor says, 1 to 3 short sentences; use {key} placeholders only for keys in results). " +
      "predict has \"choices\" (3 strings) and \"predictionId\"; measure and any phase that measures has \"sensor\" (one of the brief's inputs); setup and apply have \"steps\". " +
      "quiz: 4 questions {q, options (exactly 3), answer (0-2), explain}. " +
      "Use only numbers from the brief."

  private fun sectionPrompt(brief: JsonObject, name: String, rule: JsonObject, doc: Map<String, JsonElement>): String {
    val range = "${rule["min"]} to ${rule["max"]} items"
    val context = doc.filterKeys { it in SECTION_ORDER }.mapValues { summarise(it.value) }
    return "Experiment brief:\n$brief\n\nAlready written (stay consistent with it): $context\n\n" +
      "Write the object {\"$name\": [...]} with $range. Every item must have EXACTLY these keys (no others, none renamed; ids are lowercase_with_underscores; text values are non-empty, answers are under 80 characters): ${(skeleton[name] as? JsonArray)?.firstOrNull() ?: "{}"}\nGuidance: ${rule["guidance"]?.jsonPrimitive?.contentOrNull}\n" +
      (if (name == "worked_examples") "Each example must carry calc {expression, expect, tolerancePct}: expression uses only numbers, + - * / ^, brackets, sqrt(), pi and sin()/cos()/tan() that take DEGREES; expect is the value it gives; the answer text must contain that number. Use g = 9.8 only if the brief says so.\n" else "") +
      (if (name == "formulas") "expression is ASCII (pi, sqrt, ^); every symbol in it must be listed in symbols with meaning and unit, and every listed symbol must be used. For a chemical equation set \"kind\": \"chemical\" and list the reacting substances in symbols.\n" else "") +
      (if (name == "practice") "Mix easy, medium and hard. Medium and hard need a hint.\n" else "") +
      (if (name == "glossary") "Include every key term used in concepts.\n" else "")
  }

  private fun summarise(e: JsonElement): String = if (e is JsonArray) "${e.size} items: " + e.take(8).joinToString("; ") { (it as? JsonObject)?.let { o -> o.str("title") ?: o.str("name") ?: o.str("term") ?: o.str("question") ?: o.str("where") ?: o.str("wrong_idea") } ?: it.toString().take(60) } else e.toString().take(80)

  companion object {
    /** Copied from the brief as they are: the generator never invents these. */
    val BRIEF_FIELDS = listOf("id", "version", "subject", "classLevel", "title", "summary", "conceptTags", "assetPack", "measurement", "arScene", "inputs", "offlineReady", "results", "sceneKeys", "params")

    /** "$.practice[2].hint" -> "practice". */
    /** The section to regenerate for a problem: a key term missing from the glossary is the glossary's job, not the concept's. */
    fun targetSection(v: SchemaViolation): String? = if (v.message.endsWith("is not defined in glossary")) "glossary" else sectionOf(v.path)

    fun sectionOf(path: String): String? = path.removePrefix("$.").takeIf { it != path }?.substringBefore('[')?.substringBefore('.')
  }
}

/** The self-check: a second call that reads the finished lesson and reports anything a human must verify. Never edits content. */
suspend fun selfCheck(model: TextModel, spec: JsonObject, problems: List<SchemaViolation>): String {
  val teaching = JsonObject(spec.filterKeys { it in SECTION_ORDER || it in setOf("title", "summary", "subject") })
  val reply =
    model.complete(
      "You are a careful science teacher checking a lesson for a 6th-7th standard class. Reply with ONE JSON object and nothing else.",
      "Check this lesson. For every formula, every unit, every worked example (redo the arithmetic yourself), every factual claim and every misconception, say if it is correct. " +
        "Return {\"findings\": [{\"section\": \"...\", \"item\": \"...\", \"verdict\": \"ok|wrong|unsure\", \"note\": \"...\"}]}. Be strict; use unsure when in doubt.\n\n$teaching",
      3000,
    )
  val findings = extractJson(reply)?.get("findings") as? JsonArray
  val id = spec.str("id") ?: "?"
  val sb = StringBuilder("# Review notes: $id (generated draft)\n\nStatus: **draft**. A human must tick every box before `review.status` becomes `reviewed`.\n\n")
  sb.append("## Validator\n")
  if (problems.isEmpty()) sb.append("- No problems.\n") else problems.forEach { sb.append("- ${it.path}: ${it.message}\n") }
  sb.append("\n## Second-model check (not authoritative)\n")
  if (findings == null) sb.append("- The check call did not return usable JSON. Review everything by hand.\n")
  else findings.forEach { f ->
    val o = f as? JsonObject ?: return@forEach
    sb.append("- [${if (o.str("verdict") == "ok") "x" else " "}] ${o.str("section")}: ${o.str("item")} -> **${o.str("verdict")}** ${o.str("note").orEmpty()}\n")
  }
  sb.append("\n## Human checklist\n- [ ] Every formula is correct and every symbol has the right unit.\n- [ ] Every worked example: redo the arithmetic.\n- [ ] Every practice answer is right.\n- [ ] Misconceptions are real and the quick tests work.\n- [ ] Reading level and sentence length are right for the class.\n- [ ] No board or exam is named. English only.\n- [ ] Safety notes are enough.\n")
  return sb.toString()
}

private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull

private fun JsonObject?.orEmpty(): Map<String, JsonElement> = this ?: emptyMap()

private val JsonElement.jsonPrimitive get() = this as JsonPrimitive

fun main(args: Array<String>) {
  fun arg(name: String) = args.indexOf(name).takeIf { it >= 0 }?.let { args.getOrNull(it + 1) }
  val briefFile = arg("--brief")?.let(::File) ?: run { System.err.println("usage: generate.sh --brief <brief.json> [--only a,b] [--no-check]"); exitProcess(2) }
  val only = arg("--only")?.split(',')?.map { it.trim() }?.toSet()
  val root = File(".").absoluteFile
  val brief = Json.parseToJsonElement(briefFile.readText()).jsonObject
  val id = brief.str("id") ?: error("brief needs an id")
  // Keys come only from server/.env or the environment and are never printed.
  val config = Config.fromEnv().copy(textTimeoutMs = 180_000L)
  val chain = ServerDeps.real(config).chainFor(Modality.TEXT)
  if (chain.order(Modality.TEXT).isEmpty()) { System.err.println("no AI provider configured: put GROQ_API_KEY or GEMINI_API_KEY in server/.env"); exitProcess(2) }
  val model = TextModel { system, user, maxTokens ->
    val sb = StringBuilder()
    val r = chain.stream(ProviderRequest(Modality.TEXT, system, user, maxTokens = maxTokens, temperature = 0.4, json = true)) { sb.append(it) }
    println("  [${r.provider}/${r.model}] ${r.tokensIn} in, ${r.tokensOut} out")
    sb.toString()
  }
  val schema = JsonSchemaLite(File(root, "content/schemas/experiment.schema.json").readText())
  val out = File(root, "content/experiments/$id.json")
  val invalid = File(root, "content/review/$id.invalid.json")
  val baseFile = if (out.exists()) out else invalid
  val base = if (only != null && baseFile.exists()) Json.parseToJsonElement(baseFile.readText()).jsonObject else null
  val gen = Generator(model, schema, File(root, "content/templates")) { println("  $it") }
  val result = runBlocking { gen.generate(brief, base, only) }
  // A draft that still fails validation never goes into content/experiments (it would break CI); it is kept for a human to fix.
  val target = if (result.problems.isEmpty()) out else invalid
  if (result.problems.isEmpty()) invalid.delete()
  File(root, "content/review").mkdirs()
  target.writeText(PRETTY.encodeToString(JsonObject.serializer(), result.spec) + "\n")
  println("wrote ${target.relativeTo(root)} (${target.length() / 1024} KB), ${result.problems.size} validator problem(s)")
  result.problems.forEach { println("  ${it.path}: ${it.message}") }
  if ("--no-check" !in args) {
    val review = runBlocking { selfCheck(model, result.spec, result.problems) }
    File(root, "content/review").mkdirs()
    File(root, "content/review/$id.md").writeText(review)
    println("wrote content/review/$id.md")
  }
  TeachingRules.warnings(result.spec, id).forEach { println("warning: $it") }
  exitProcess(0)
}
