package `in`.synacle.vigyanlens.domain.experiments.impl

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.synacle.vigyanlens.core.common.api.ContentRules
import `in`.synacle.vigyanlens.core.common.api.JsonSchemaLite
import `in`.synacle.vigyanlens.domain.experiments.api.ExperimentSpec
import `in`.synacle.vigyanlens.domain.experiments.api.SpecError
import `in`.synacle.vigyanlens.domain.experiments.api.SpecValidation
import `in`.synacle.vigyanlens.domain.experiments.api.SpecValidator
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.Json

/**
 * The same checks as `tools/validate-content` (CI): the shared schema (`schemas/experiment.schema.json`,
 * shipped as an asset) plus [ContentRules]. A file that passes CI loads here.
 */
@Singleton
internal class DefaultSpecValidator internal constructor(schemaJson: () -> String) : SpecValidator {
  @Inject constructor(@ApplicationContext context: Context) : this({ context.assets.open(SCHEMA_ASSET).bufferedReader().use { it.readText() } })

  private val schema by lazy { JsonSchemaLite(schemaJson()) }

  override fun validate(json: String): SpecValidation {
    val problems = ContentRules.validateExperiment(schema, json)
    if (problems.isNotEmpty()) return SpecValidation.Invalid(problems.map { SpecError(it.path, it.message) })
    return try {
      SpecValidation.Valid(JSON.decodeFromString(ExperimentSpec.serializer(), json))
    } catch (e: Exception) {
      SpecValidation.Invalid(listOf(SpecError("$", "does not decode: ${e.message}")))
    }
  }

  override fun validate(spec: ExperimentSpec): SpecValidation = validate(JSON.encodeToString(ExperimentSpec.serializer(), spec))

  companion object {
    const val SCHEMA_ASSET = "schemas/experiment.schema.json"
    internal val JSON = Json {
      encodeDefaults = true
      explicitNulls = false
    }
  }
}
