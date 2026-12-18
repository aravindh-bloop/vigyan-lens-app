package `in`.synacle.vigyanlens.domain.experiments.impl

import `in`.synacle.vigyanlens.ai.llm.api.MeasuredValue
import `in`.synacle.vigyanlens.domain.experiments.api.ExperimentSpec
import `in`.synacle.vigyanlens.domain.experiments.api.LabRecordRow
import `in`.synacle.vigyanlens.domain.experiments.api.MeasurementResult
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

/**
 * Turns code-computed results into text, per the spec's `results` (label, unit, decimals): fills
 * `{key}` placeholders, builds the tutor's DATA lines and the lab record rows. A placeholder
 * whose value is missing becomes "?" (never a made-up number).
 */
internal class ResultText(private val spec: ExperimentSpec) {
  private val decimals = spec.results.associate { it.key to it.decimals }

  fun format(key: String, value: Double): String =
    String.format(Locale.US, "%.${(decimals[key] ?: 2).coerceIn(0, 6)}f", value)

  /** Formatted value for every result key present in [result] and [inputs]. */
  fun values(result: MeasurementResult?, inputs: Map<String, Double>): Map<String, String> = buildMap {
    for (r in spec.results) {
      val v = result?.values?.get(r.key) ?: inputs[r.key] ?: continue
      if (!v.isNaN() && !v.isInfinite()) put(r.key, format(r.key, v))
    }
  }

  fun fill(text: String, values: Map<String, String>): String =
    PLACEHOLDER.replace(text) { m -> values[m.groupValues[1]] ?: "?" }

  fun measured(values: Map<String, String>): List<MeasuredValue> =
    spec.results.mapNotNull { r -> values[r.key]?.let { MeasuredValue(r.label, it, r.unit) } }

  fun rows(values: Map<String, String>): List<LabRecordRow> =
    spec.results.mapNotNull { r -> values[r.key]?.let { LabRecordRow(r.label, it, r.unit) } }

  companion object {
    val PLACEHOLDER = Regex("\\{([A-Za-z][A-Za-z0-9_]*)\\}")
  }
}

/**
 * "No invented numbers" for AI text: every number in a personalised line must be one the app
 * measured (as formatted, or with trailing zeros dropped), one that appears in the spec's own text,
 * or a small counting number (0-10). Otherwise the line is rejected and the pre-written one stays.
 */
internal class NumberGuard(spec: ExperimentSpec, measured: Collection<String>) {
  private val allowed: Set<String>

  init {
    val fromSpec = buildList {
      add(spec.title)
      add(spec.summary)
      for (p in spec.phases) {
        add(p.tutor)
        addAll(p.steps)
        addAll(p.choices)
        addAll(p.explanations.values)
      }
    }
    allowed = (measured + fromSpec.flatMap { NUMBER.findAll(it).map { m -> m.value }.toList() }).map(::normal).toSet()
  }

  /** Numbers in [text] that are not allowed (empty = OK). */
  fun violations(text: String): List<String> =
    NUMBER.findAll(text).map { it.value }.filter { n ->
      val v = normal(n)
      v !in allowed && !(v.toBigDecimalOrNull()?.let { it.scale() <= 0 && it >= BigDecimal.ZERO && it <= BigDecimal.TEN } ?: false)
    }.toList()

  private fun normal(n: String): String =
    n.replace(",", "").toBigDecimalOrNull()?.setScale(6, RoundingMode.HALF_UP)?.stripTrailingZeros()?.toPlainString() ?: n

  companion object {
    private val NUMBER = Regex("\\d+(?:[.,]\\d+)?")
  }
}
