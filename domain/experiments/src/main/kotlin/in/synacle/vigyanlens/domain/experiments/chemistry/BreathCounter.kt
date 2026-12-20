package `in`.synacle.vigyanlens.domain.experiments.chemistry

import `in`.synacle.vigyanlens.platform.sensors.api.AudioLevelSample

/**
 * Counts gentle blows from ~10 Hz [AudioLevelSample] readings.
 * A breath is a sustained burst of low-frequency noise (roughly 0.4 s to 2.5 s+).
 * Short coughs are ignored, high-frequency talking is ignored, and a long steady blow counts as 1.
 *
 * Privacy: processes only loudness and low-band ratio numbers; no audio is saved or sent.
 * NOTE: Thresholds below are initial **design values — untested on device** until calibrated
 * on real phones in quiet and noisy rooms (docs/CHEMISTRY_PLAN.md §4.2, §9 step 10).
 */
class BreathCounter(
  private val minMarginDb: Float = DEFAULT_MIN_MARGIN_DB,
  private val minLowBandRatio: Float = DEFAULT_MIN_LOW_BAND_RATIO,
  private val minDurationMs: Long = DEFAULT_MIN_DURATION_MS,
  private val cooldownMs: Long = DEFAULT_COOLDOWN_MS,
) {
  var count: Int = 0
    private set
  var isBlowing: Boolean = false
    private set
  var noiseFloorDb: Float = INITIAL_NOISE_FLOOR_DB
    private set

  private var candidateStartMs: Long = -1L
  private var lastBreathEndMs: Long = -10_000L
  private var countedCurrentBurst = false
  private var lastBelowMs: Long = -1L

  fun reset() {
    count = 0
    isBlowing = false
    noiseFloorDb = INITIAL_NOISE_FLOOR_DB
    candidateStartMs = -1L
    lastBreathEndMs = -10_000L
    countedCurrentBurst = false
    lastBelowMs = -1L
  }

  /** Processes one ~10 Hz sample. Returns true on the exact sample a new breath is counted. */
  fun process(sample: AudioLevelSample): Boolean {
    val active = sample.rmsDbfs >= noiseFloorDb + minMarginDb && sample.lowBandRatio >= minLowBandRatio
    val quiet = sample.rmsDbfs < noiseFloorDb + minMarginDb * 0.55f

    if (quiet && candidateStartMs < 0L) {
      // Gently track room noise floor when not blowing.
      noiseFloorDb += (sample.rmsDbfs.coerceIn(-75f, -32f) - noiseFloorDb) * FLOOR_ALPHA
    }

    if (active) {
      lastBelowMs = -1L
      if (candidateStartMs < 0L) {
        if (sample.timestampMs - lastBreathEndMs < cooldownMs) return false
        candidateStartMs = sample.timestampMs
        countedCurrentBurst = false
      }
      isBlowing = true
      val dur = sample.timestampMs - candidateStartMs
      if (!countedCurrentBurst && dur >= minDurationMs) {
        countedCurrentBurst = true
        count++
        return true
      }
      return false
    }

    // Require brief quiet confirmation so tiny dips during a long steady blow do not split it.
    if (candidateStartMs >= 0L) {
      if (lastBelowMs < 0L) lastBelowMs = sample.timestampMs
      if (sample.timestampMs - lastBelowMs >= RELEASE_GAP_MS) {
        if (countedCurrentBurst) lastBreathEndMs = sample.timestampMs
        candidateStartMs = -1L
        lastBelowMs = -1L
        countedCurrentBurst = false
        isBlowing = false
      }
    }
    return false
  }

  companion object {
    // Design values — untested on device.
    const val INITIAL_NOISE_FLOOR_DB = -52f
    const val DEFAULT_MIN_MARGIN_DB = 10f
    const val DEFAULT_MIN_LOW_BAND_RATIO = 0.55f
    const val DEFAULT_MIN_DURATION_MS = 400L
    const val DEFAULT_COOLDOWN_MS = 180L
    private const val RELEASE_GAP_MS = 150L
    private const val FLOOR_ALPHA = 0.08f
  }
}
