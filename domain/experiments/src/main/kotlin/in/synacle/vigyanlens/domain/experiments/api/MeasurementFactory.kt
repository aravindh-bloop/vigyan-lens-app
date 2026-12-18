package `in`.synacle.vigyanlens.domain.experiments.api

/**
 * Builds the [Measurement] a spec names (`measurement` field). Implemented where the measurements
 * live (feature/heroes); used by the lab controller, so the UI never needs to know which
 * experiment it is showing.
 */
fun interface MeasurementFactory {
  /**
   * @param demo use a simulated signal instead of the real sensors (stage fallback; the UI must say "demo").
   * @param lengthM current typed string length, for demo signals that depend on it.
   * @return null when the id is unknown.
   */
  fun create(id: String, demo: Boolean, lengthM: () -> Double): Measurement?
}
