package `in`.synacle.vigyanlens.tools.content

import `in`.synacle.vigyanlens.core.common.api.ContentRules
import `in`.synacle.vigyanlens.core.common.api.JsonSchemaLite
import java.io.File
import kotlin.system.exitProcess

/** One problem in one file, printed as `file: path: message`. */
data class ContentProblem(val file: String, val path: String, val message: String) {
  override fun toString() = "$file: $path: $message"
}

/**
 * Checks every file under [root]/content: experiment specs (content/experiments) and Show & Learn
 * packs (content/showlearn) against their schema and [ContentRules], and that every schema in
 * content/schemas parses. Returns the problems and the number of files checked.
 */
fun validateContent(root: File): Pair<List<ContentProblem>, Int> {
  val problems = ArrayList<ContentProblem>()
  var checked = 0
  val schemas = File(root, "content/schemas")
  schemas.listFiles { f -> f.extension == "json" }.orEmpty().sorted().forEach { f ->
    checked++
    runCatching { JsonSchemaLite(f.readText()) }.onFailure { problems += ContentProblem(rel(root, f), "$", "schema does not parse: ${it.message}") }
  }
  val experiment = JsonSchemaLite(File(schemas, "experiment.schema.json").readText())
  val pack = JsonSchemaLite(File(schemas, "showlearn-pack.schema.json").readText())
  fun each(dir: String, check: (String, String) -> List<`in`.synacle.vigyanlens.core.common.api.SchemaViolation>) {
    File(root, dir).listFiles().orEmpty().sorted().forEach { f ->
      if (f.extension != "json") {
        if (f.isFile && f.name != "README.md") problems += ContentProblem(rel(root, f), "$", "only .json files belong in $dir")
        return@forEach
      }
      checked++
      check(f.readText(), f.nameWithoutExtension).forEach { problems += ContentProblem(rel(root, f), it.path, it.message) }
    }
  }
  each("content/experiments") { json, name -> ContentRules.validateExperiment(experiment, json, name) }
  each("content/showlearn") { json, name -> ContentRules.validatePack(pack, json, name) }
  return problems to checked
}

private fun rel(root: File, f: File) = f.relativeTo(root).path

fun main(args: Array<String>) {
  val root = File(args.firstOrNull() ?: ".").absoluteFile
  val (problems, checked) = validateContent(root)
  if (problems.isEmpty()) {
    println("content OK: $checked files valid")
    return
  }
  problems.forEach { System.err.println(it) }
  System.err.println("content INVALID: ${problems.size} problem(s) in ${problems.map { it.file }.distinct().size} file(s); see docs/CONTENT_GUIDE.md")
  exitProcess(1)
}
