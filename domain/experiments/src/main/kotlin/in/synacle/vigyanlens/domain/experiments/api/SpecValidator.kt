package `in`.synacle.vigyanlens.domain.experiments.api

/** One problem found in a spec, with a JSON-path-like location, e.g. "phases[3].kind". */
data class SpecError(val path: String, val message: String)

sealed interface SpecValidation {
  data class Valid(val spec: ExperimentSpec) : SpecValidation

  data class Invalid(val errors: List<SpecError>) : SpecValidation
}

/**
 * Validates a spec against the shared schema rules (9 phases in order, Tamil for built-ins, quiz
 * answers in range, ...). Used at load time and by the unit test that checks every file in
 * content/experiments. Implemented by BRAIN.
 */
interface SpecValidator {
  fun validate(json: String): SpecValidation

  fun validate(spec: ExperimentSpec): SpecValidation
}
