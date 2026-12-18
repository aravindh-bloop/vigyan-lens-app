package `in`.synacle.vigyanlens.domain.experiments.api

/**
 * What the AR scene should show right now, as a small immutable key/value map. The BRAIN side
 * (runtime + measurement) writes it; the WORLD side's [ArScene] reads it every frame. Values are
 * Float, Int, Boolean or String only. Keys per experiment are listed in the spec's `sceneKeys`
 * and in docs/CONTRACTS.md.
 */
class SceneState private constructor(private val values: Map<String, Any>) {
  val keys: Set<String>
    get() = values.keys

  fun float(key: String, default: Float = 0f): Float = (values[key] as? Number)?.toFloat() ?: default

  fun int(key: String, default: Int = 0): Int = (values[key] as? Number)?.toInt() ?: default

  fun bool(key: String, default: Boolean = false): Boolean = values[key] as? Boolean ?: default

  fun string(key: String, default: String = ""): String = values[key] as? String ?: default

  operator fun contains(key: String): Boolean = key in values

  fun with(key: String, value: Float): SceneState = put(key, value)

  fun with(key: String, value: Int): SceneState = put(key, value)

  fun with(key: String, value: Boolean): SceneState = put(key, value)

  fun with(key: String, value: String): SceneState = put(key, value)

  /** Returns a new state with [other]'s entries written over this one's. */
  fun merge(other: SceneState): SceneState =
    if (other.values.isEmpty()) this else SceneState(values + other.values)

  fun asMap(): Map<String, Any> = values

  private fun put(key: String, value: Any): SceneState =
    if (values[key] == value) this else SceneState(values + (key to value))

  override fun equals(other: Any?): Boolean = other is SceneState && other.values == values

  override fun hashCode(): Int = values.hashCode()

  override fun toString(): String = "SceneState$values"

  companion object {
    val EMPTY = SceneState(emptyMap())

    /** Builds a state; values that are not Float/Int/Boolean/String are rejected. */
    fun of(vararg pairs: Pair<String, Any>): SceneState {
      pairs.forEach { (k, v) ->
        require(v is Float || v is Int || v is Boolean || v is String) {
          "SceneState value for '$k' must be Float, Int, Boolean or String, was ${v::class.simpleName}"
        }
      }
      return SceneState(mapOf(*pairs))
    }
  }
}

/** Well-known keys every experiment's scene understands. Per-experiment keys live in specs. */
object SceneKeys {
  /** Current phase as its JSON name, e.g. "measure". */
  const val PHASE = "phase"
  /** Experiment-defined bench layout name, e.g. "setup", "blowing". */
  const val BENCH = "bench"
  /** True while the measurement is running. */
  const val MEASURING = "measuring"
  /** True when the scene should show the prediction ghost / overlay. */
  const val SHOW_PREDICTION = "showPrediction"
}
