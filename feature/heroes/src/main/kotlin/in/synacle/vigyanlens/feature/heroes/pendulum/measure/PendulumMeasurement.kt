package `in`.synacle.vigyanlens.feature.heroes.pendulum.measure

import android.util.Log
import `in`.synacle.vigyanlens.core.common.api.AppDispatchers
import `in`.synacle.vigyanlens.core.common.api.AppError
import `in`.synacle.vigyanlens.core.common.api.MonotonicClock
import `in`.synacle.vigyanlens.core.common.api.Outcome
import `in`.synacle.vigyanlens.domain.experiments.api.GateStatus
import `in`.synacle.vigyanlens.domain.experiments.api.GraphSpec
import `in`.synacle.vigyanlens.domain.experiments.api.MeasurementInput
import `in`.synacle.vigyanlens.domain.experiments.api.Measurement
import `in`.synacle.vigyanlens.domain.experiments.api.MeasurementResult
import `in`.synacle.vigyanlens.domain.experiments.api.Reading
import `in`.synacle.vigyanlens.domain.experiments.api.SceneState
import `in`.synacle.vigyanlens.domain.experiments.api.StudentAction
import `in`.synacle.vigyanlens.platform.sensors.api.SensorService
import `in`.synacle.vigyanlens.platform.sensors.api.SensorType
import javax.inject.Inject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** One measured trial (string length from the student, period from the gyro). */
data class PendulumTrial(val lengthM: Double?, val analysis: PendulumAnalysis, val gatesPassed: Boolean, val accel: AccelAnalysis = AccelAnalysis.NONE)

/**
 * Pendulum (phys-pendulum): the phone swings on a string; the gyro at ~50 Hz gives the period
 * (see [PendulumAnalyzer]). Trial 1 = the long string (MEASURE), trial 2 = the short string
 * (APPLY). Gates: amplitude <= maxAmplitudeDeg (small-angle rule), >= minSwings timed, the phone
 * is swinging, little twist. Results: length, period, swings, shortLength, shortPeriod,
 * periodRatio, gEstimate (fit T = k·sqrt(L) through the origin, g = 4π²/k²). Sensors are used
 * only between [start] and [stop].
 */
class PendulumMeasurement
@Inject
constructor(private val sensors: SensorService, private val dispatchers: AppDispatchers, private val clock: MonotonicClock) : Measurement {
  override val id = "PendulumMeasurement"
  override val readings = MutableSharedFlow<Reading>(extraBufferCapacity = 8)
  override val gates = MutableStateFlow<List<GateStatus>>(emptyList())
  override val scene = MutableStateFlow(SceneState.EMPTY)
  override val inputs = listOf(MeasurementInput("length", "String length", "m", min = 0.1, max = 3.0))
  override val graph = GraphSpec("angle_deg", "Swing angle", "°", axisMin = -20.0, axisMax = 20.0, windowSeconds = 10f)

  private var scope: CoroutineScope? = null
  private var job: Job? = null
  private var analyzer = PendulumAnalyzer()
  private var accelAnalyzer = AccelAnalyzer()
  private var accelJob: Job? = null
  @Volatile private var lastAccelMs2 = 0f
  private val trials = ArrayList<PendulumTrial>()
  private var currentLength: Double? = null
  private var params: Map<String, Double> = emptyMap()
  private var choiceFactors: List<Double> = DEFAULT_FACTORS
  private var lastAnalysis: PendulumAnalysis? = null

  // Live angle for the scene: leaky integration of the swing-axis rate (display only).
  private var angleRad = 0.0
  private var lastTs = 0L

  override suspend fun start(params: Map<String, Double>): Outcome<Unit> {
    if (!sensors.isAvailable(SensorType.GYROSCOPE)) return Outcome.Err(AppError.Unavailable("this phone has no gyroscope"))
    stop()
    this.params = params
    // Swing-time factor of each "length_x4" choice, from spec params factor_length_x4_0..n.
    choiceFactors =
      params.filterKeys { it.startsWith(FACTOR_PREFIX) }.entries.sortedBy { it.key.removePrefix(FACTOR_PREFIX).toIntOrNull() ?: 99 }.map { it.value }
        .ifEmpty { DEFAULT_FACTORS }
    // A second trial with the same typed length means the student did not enter the new one yet.
    params["length"]?.let { l -> currentLength = if (trials.isNotEmpty() && trials.last().lengthM?.let { abs(it - l) < 0.001 } == true) null else l }
    val rate = (params["sampleRateHz"] ?: 50.0).toInt()
    analyzer = PendulumAnalyzer(capacity = rate * 60, sampleRateHz = rate.toFloat())
    accelAnalyzer = AccelAnalyzer(capacity = rate * 60, sampleRateHz = rate.toFloat())
    lastAnalysis = null
    angleRad = 0.0
    lastTs = 0L
    val s = CoroutineScope(SupervisorJob() + dispatchers.default)
    scope = s
    publishScene(null)
    var nextAnalysis = 0L
    var nextReading = 0L
    job =
      s.launch {
        sensors.stream(SensorType.GYROSCOPE, rate).collect { e ->
          val x = e.values[0]; val y = e.values[1]; val z = e.values[2]
          analyzer.add(x, y, z, e.timestampNs)
          if (lastTs != 0L) {
            val dt = (e.timestampNs - lastTs) / 1e9
            val w = x * analyzer.axis(0) + y * analyzer.axis(1) + z * analyzer.axis(2)
            angleRad = angleRad * LEAK + w * dt
          }
          lastTs = e.timestampNs
          val now = clock.nowMillis()
          if (now >= nextAnalysis) {
            nextAnalysis = now + ANALYSIS_INTERVAL_MS
            update(analyzer.analyze())
          }
          if (now >= nextReading) {
            nextReading = now + READING_INTERVAL_MS
            val a = lastAnalysis
            readings.tryEmit(
              Reading(
                now,
                mapOf(
                  "angle_deg" to Math.toDegrees(angleRad),
                  "swings" to (a?.swings ?: 0).toDouble(),
                  "period_s" to (a?.periodS ?: Double.NaN),
                  // standard error of the period: spread of single-swing times / sqrt(number of swings)
                  "period_se_s" to if (a == null || a.periodS.isNaN() || a.swings < 2) Double.NaN else a.periodJitter * a.periodS / sqrt(a.swings.toDouble()),
                  "accel_ms2" to lastAccelMs2.toDouble(),
                ),
              ),
            )
            publishScene(a)
          }
        }
      }
    // The accelerometer is a second, independent view of the same swing (period, and how hard the string pulls at the bottom).
    if (sensors.isAvailable(SensorType.ACCELEROMETER)) {
      accelJob =
        s.launch {
          sensors.stream(SensorType.ACCELEROMETER, rate).collect { e ->
            accelAnalyzer.add(e.values[0], e.values[1], e.values[2], e.timestampNs)
            lastAccelMs2 = sqrt(e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2])
          }
        }
    }
    Log.i(TAG, "trial ${trials.size + 1} started at $rate Hz, length=$currentLength")
    return Outcome.Unit
  }

  override fun stop() {
    val s = scope ?: return
    s.cancel()
    scope = null
    job = null
    accelJob?.cancel()
    accelJob = null
    val a = analyzer.analyze()
    update(a)
    if (analyzer.size > 0) {
      val passed = gates.value.all { it.passed }
      val acc = accelAnalyzer.analyze()
      trials += PendulumTrial(currentLength, a, passed, acc)
      if (acc.usable) Log.i(TAG, "accelerometer: T=${acc.periodS} s, bottom=${acc.bottomMs2} m/s2, top=${acc.topMs2} m/s2 over ${acc.halfSwings} half swings (gyro T=${a.periodS} s)")
      Log.i(TAG, "trial ${trials.size}: T=${a.periodS} s over ${a.swings} swings (total ${a.totalSwings}, missed ${a.missedCrossings}), amp=${a.amplitudeDeg} deg, twist=${a.twistRatio}, jitter=${a.periodJitter}, wobble=${a.wobbleRatio}, gates=$passed ${gates.value.filter { !it.passed }.map { it.id }}")
    }
  }

  override fun onAction(action: StudentAction) {
    when (action) {
      is StudentAction.SetInput ->
        if (action.key == "length" && action.value > 0) {
          currentLength = action.value
          // A length typed after a trial ended belongs to that trial if it had none yet.
          val last = trials.lastOrNull()
          if (scope == null && last != null && last.lengthM == null) trials[trials.lastIndex] = last.copy(lengthM = action.value)
        }
      StudentAction.Retry -> analyzer.reset()
      else -> Unit
    }
  }

  private fun update(a: PendulumAnalysis) {
    lastAnalysis = a
    val maxAmp = params["maxAmplitudeDeg"] ?: 15.0
    val minSwings = (params["minSwings"] ?: 4.0).toInt()
    val swinging = a.rmsOmega >= PendulumAnalyzer.STILL_RMS
    val amp = a.amplitudeDeg
    val twistOk = a.twistRatio <= MAX_TWIST
    val steadyOk = a.periodJitter <= MAX_JITTER && a.wobbleRatio <= MAX_WOBBLE
    gates.value =
      listOf(
        GateStatus(
          "swinging", swinging, if (swinging) "swinging" else "the phone is hanging still",
          label = "Phone is swinging", fix = "Pull the phone a little to one side and let it go. Don't push it.", blocking = true,
        ),
        GateStatus(
          "minSwings:$minSwings", a.swings >= minSwings, "${a.swings} of $minSwings swings",
          label = "Enough swings", fix = "Keep it swinging a little longer.", blocking = true,
        ),
        GateStatus(
          "maxAmplitude:${maxAmp.toInt()}deg", !swinging || amp <= maxAmp, "swing ${"%.0f".format(amp)}° (max ${maxAmp.toInt()}°)",
          label = "Swing size",
          fix = "The swing is too big. Press Retry and let go from about a hand's width to the side (under ${maxAmp.toInt()}°).", blocking = true,
        ),
        GateStatus(
          "twist", twistOk, if (twistOk) "no twist" else "the phone is twisting",
          label = "No twist", fix = "There is too much twist. Press Retry, let go without turning the phone, and use a firmer pouch or a thinner string.",
        ),
        GateStatus(
          "steadyPivot", steadyOk, if (steadyOk) "steady" else "the swing is uneven",
          label = "Steady hanging point", fix = "The hanging point is wobbling. Hang the string from something that does not move, like a door handle you are not touching.",
        ),
      )
  }

  private fun publishScene(a: PendulumAnalysis?) {
    val failing = gates.value.firstOrNull { !it.passed }?.id
    scene.value =
      SceneState.EMPTY
        .with("angleDeg", Math.toDegrees(angleRad).toFloat())
        .with("swingCount", a?.swings ?: 0)
        .with("periodS", (a?.periodS?.takeIf { !it.isNaN() } ?: 0.0).toFloat())
        .with("lengthM", (currentLength ?: 0.0).toFloat())
        .with("trial", trials.size + 1)
        .with(
          "gate",
          when {
            failing == null -> ""
            failing == "swinging" -> "notSwinging"
            failing.startsWith("minSwings") -> "tooFewSwings"
            failing.startsWith("maxAmplitude") -> "tooWide"
            failing == "steadyPivot" -> "wobbling"
            else -> "twisting"
          },
        )
  }

  override fun result(): MeasurementResult? {
    val first = trials.firstOrNull { !it.analysis.periodS.isNaN() } ?: return null
    val values = LinkedHashMap<String, Double>()
    first.lengthM?.let { values["length"] = it }
    values["period"] = first.analysis.periodS
    values["swings"] = first.analysis.swings.toDouble()
    val second = trials.drop(trials.indexOf(first) + 1).lastOrNull { !it.analysis.periodS.isNaN() }
    if (second != null) {
      second.lengthM?.let { values["shortLength"] = it }
      values["shortPeriod"] = second.analysis.periodS
      values["periodRatio"] = first.analysis.periodS / second.analysis.periodS
    }
    gEstimate(listOfNotNull(first, second))?.let { values["gEstimate"] = it }
    if (first.accel.usable) {
      values["accelPeriod"] = first.accel.periodS
      values["bottomAccel"] = first.accel.bottomMs2
      values["topAccel"] = first.accel.topMs2
    }
    val trusted = first.gatesPassed && (second?.gatesPassed ?: true)
    val sensorsDisagree = trials.filter { it.accel.usable && !it.analysis.periodS.isNaN() && abs(it.accel.periodS - it.analysis.periodS) / it.analysis.periodS > SENSOR_AGREE_TOL }.map { "sensors_disagree" }
    val notes = trials.filter { it.analysis.estimatesDisagree }.map { "estimates_disagree" } + trials.filter { !it.gatesPassed }.map { "gates_failed" } + sensorsDisagree
    return MeasurementResult(values, UNITS, trusted, notes)
  }

  /** Least-squares k in T = k·sqrt(L) over trials with a length; g = 4π²/k². */
  internal fun gEstimate(ts: List<PendulumTrial>): Double? {
    val pts = ts.filter { it.lengthM != null && it.lengthM > 0 && !it.analysis.periodS.isNaN() }
    if (pts.isEmpty()) return null
    var num = 0.0
    var den = 0.0
    for (p in pts) {
      num += p.analysis.periodS * sqrt(p.lengthM!!)
      den += p.lengthM
    }
    val k = num / den
    return 4 * PI * PI / (k * k)
  }

  /**
   * "length_x4": which choice factor matches the swing-time factor for a 4x longer string. With
   * two trials the exponent comes from the student's own data (T ∝ L^p); with one, from theory
   * (p = 1/2).
   */
  override fun correctChoice(predictionId: String): Int? {
    if (predictionId != "length_x4") return null
    val r = result()
    val l1 = r?.values?.get("length"); val l2 = r?.values?.get("shortLength")
    val t1 = r?.values?.get("period"); val t2 = r?.values?.get("shortPeriod")
    val p = if (l1 != null && l2 != null && t1 != null && t2 != null && l1 != l2) ln(t1 / t2) / ln(l1 / l2) else 0.5
    val target = 4.0.pow(p)
    return choiceFactors.indices.minByOrNull { abs(choiceFactors[it] - target) }
  }

  override fun reset() {
    stop()
    trials.clear()
    currentLength = null
    gates.value = emptyList()
  }

  internal fun trialsForTest(): List<PendulumTrial> = trials

  companion object {
    private const val TAG = "VL_Pendulum"
    private const val ANALYSIS_INTERVAL_MS = 500L
    private const val READING_INTERVAL_MS = 66L // ~15 Hz to the UI
    private const val LEAK = 0.995 // display-only drift removal
    /** Design thresholds, not yet tuned on a real swing (D-053). */
    const val MAX_TWIST = 0.6
    const val MAX_JITTER = 0.06
    const val MAX_WOBBLE = 0.8
    private val DEFAULT_FACTORS = listOf(1.0, 2.0, 4.0, 0.5)
    private const val FACTOR_PREFIX = "factor_length_x4_"
    /** The gyro period and the accelerometer period must agree within this fraction. */
    const val SENSOR_AGREE_TOL = 0.05
    private val UNITS = mapOf("length" to "m", "period" to "s", "shortLength" to "m", "shortPeriod" to "s", "gEstimate" to "m/s²", "accelPeriod" to "s", "bottomAccel" to "m/s²", "topAccel" to "m/s²")
  }
}
