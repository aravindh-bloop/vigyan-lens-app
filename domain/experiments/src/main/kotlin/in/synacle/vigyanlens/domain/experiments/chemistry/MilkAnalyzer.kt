package `in`.synacle.vigyanlens.domain.experiments.chemistry

import kotlin.math.abs

enum class MilkState { READY, BLOWING, MILKY, NO_CHANGE }

enum class MilkFlag { TOO_DARK, CROSS_LOST, HAND_IN_WAY, NO_CHANGE }

data class MilkSample(
  val contrast: Float,
  val meanLuma: Float,
  val edgeEnergy: Float = 0.5f,
)

data class MilkUpdate(
  val state: MilkState,
  val clarityPct: Float,
  val flags: Set<MilkFlag>,
  val justTurnedMilky: Boolean = false,
)

data class ClarityPoint(val breaths: Float, val clarityPct: Float)

/**
 * Pure Kotlin analyzer for the "disappearing cross" lime water test.
 * Measures contrast between the dark cross and the white card beside it **within the same frame**
 * so camera auto-exposure and room brightness changes cancel out.
 *
 * NOTE: All thresholds below are initial **design values — untested on device** until calibrated
 * on real glasses (docs/CHEMISTRY_PLAN.md §4.1, §9 step 10).
 */
class MilkAnalyzer(
  private val milkyThresholdPct: Float = DEFAULT_MILKY_THRESHOLD_PCT,
  private val maxBreaths: Int = DEFAULT_MAX_BREATHS,
  private val tooDarkLuma: Float = DEFAULT_TOO_DARK_LUMA,
  private val handSpikeDelta: Float = DEFAULT_HAND_SPIKE_DELTA,
  private val crossLostContrast: Float = DEFAULT_CROSS_LOST_CONTRAST,
) {
  var state: MilkState = MilkState.READY
    private set
  var baselineContrast: Float = 0f
    private set
  var clarityPct: Float = 100f
    private set
  var breaths: Int = 0
    private set
  var flags: Set<MilkFlag> = emptySet()
    private set

  private val curvePoints = ArrayList<ClarityPoint>()
  val curve: List<ClarityPoint> get() = curvePoints.toList()

  private var prevLuma: Float = -1f
  private var consecutiveMilky = 0
  private var consecutiveLost = 0
  private var smoothedClarity = 100f

  fun reset() {
    state = MilkState.READY
    baselineContrast = 0f
    clarityPct = 100f
    breaths = 0
    flags = emptySet()
    curvePoints.clear()
    prevLuma = -1f
    consecutiveMilky = 0
    consecutiveLost = 0
    smoothedClarity = 100f
  }

  /** Student tapped "I see the cross": locks the starting contrast as 100% clarity. */
  fun lockBaseline(sample: MilkSample): Boolean {
    if (sample.meanLuma < tooDarkLuma) {
      flags = setOf(MilkFlag.TOO_DARK)
      return false
    }
    if (sample.contrast < crossLostContrast) {
      flags = setOf(MilkFlag.CROSS_LOST)
      return false
    }
    baselineContrast = sample.contrast
    clarityPct = 100f
    smoothedClarity = 100f
    prevLuma = sample.meanLuma
    state = MilkState.BLOWING
    flags = emptySet()
    consecutiveMilky = 0
    consecutiveLost = 0
    curvePoints.clear()
    curvePoints.add(ClarityPoint(0f, 100f))
    return true
  }

  /** Feed one contrast measurement from a camera frame. */
  fun addSample(sample: MilkSample): MilkUpdate {
    val currentFlags = mutableSetOf<MilkFlag>()
    if (sample.meanLuma < tooDarkLuma) {
      currentFlags += MilkFlag.TOO_DARK
    }

    if (state == MilkState.READY) {
      if (sample.contrast < crossLostContrast && MilkFlag.TOO_DARK !in currentFlags) {
        currentFlags += MilkFlag.CROSS_LOST
      }
      flags = currentFlags
      prevLuma = sample.meanLuma
      return MilkUpdate(state, clarityPct, flags)
    }

    if (state == MilkState.MILKY || state == MilkState.NO_CHANGE) {
      if (state == MilkState.NO_CHANGE) currentFlags += MilkFlag.NO_CHANGE
      flags = currentFlags
      return MilkUpdate(state, clarityPct, flags)
    }

    // Detect sudden obstruction (hand passing in front of the glass).
    val suddenDip = prevLuma >= 0f && abs(sample.meanLuma - prevLuma) > handSpikeDelta && sample.contrast < baselineContrast * 0.25f
    prevLuma = sample.meanLuma
    if (suddenDip) {
      currentFlags += MilkFlag.HAND_IN_WAY
      flags = currentFlags
      return MilkUpdate(state, clarityPct, flags)
    }

    // Sudden loss of cross structure (card moved out of the box) when room is bright.
    if (sample.contrast < crossLostContrast && MilkFlag.TOO_DARK !in currentFlags) {
      val bigJump = smoothedClarity > milkyThresholdPct + 15f
      if (bigJump) {
        consecutiveLost++
        if (consecutiveLost >= LOST_FRAMES_TO_FLAG) {
          currentFlags += MilkFlag.CROSS_LOST
        }
        flags = currentFlags
        return MilkUpdate(state, clarityPct, flags)
      }
    } else {
      consecutiveLost = 0
    }

    if (MilkFlag.TOO_DARK in currentFlags) {
      flags = currentFlags
      return MilkUpdate(state, clarityPct, flags)
    }

    val rawClarity = if (baselineContrast > 1e-4f) (sample.contrast / baselineContrast * 100f).coerceIn(0f, 100f) else 100f
    // Gentle smoothing avoids single-frame noise triggering MILKY early.
    smoothedClarity += (rawClarity - smoothedClarity) * CLARITY_ALPHA
    clarityPct = smoothedClarity

    var justMilky = false
    if (clarityPct < milkyThresholdPct) {
      consecutiveMilky++
      if (consecutiveMilky >= MILKY_CONFIRM_FRAMES) {
        state = MilkState.MILKY
        justMilky = true
        recordPoint(breaths.toFloat(), clarityPct)
      }
    } else {
      consecutiveMilky = 0
    }

    flags = currentFlags
    return MilkUpdate(state, clarityPct, flags, justTurnedMilky = justMilky)
  }

  /** Record one completed breath (from [BreathCounter] or the manual "+1 breath" button). */
  fun recordBreath(): MilkUpdate {
    if (state == MilkState.READY) {
      state = MilkState.BLOWING
      if (curvePoints.isEmpty()) curvePoints.add(ClarityPoint(0f, clarityPct))
    }
    if (state == MilkState.MILKY || state == MilkState.NO_CHANGE) {
      return MilkUpdate(state, clarityPct, flags)
    }
    breaths++
    recordPoint(breaths.toFloat(), clarityPct)
    if (breaths >= maxBreaths && state == MilkState.BLOWING) {
      state = MilkState.NO_CHANGE
      flags = flags + MilkFlag.NO_CHANGE
    }
    return MilkUpdate(state, clarityPct, flags)
  }

  /** Manual fallback: student taps "It is milky now". */
  fun markMilkyManual(): MilkUpdate {
    if (state == MilkState.NO_CHANGE) return MilkUpdate(state, clarityPct, flags)
    if (clarityPct > milkyThresholdPct) clarityPct = milkyThresholdPct - 5f
    state = MilkState.MILKY
    recordPoint(breaths.toFloat(), clarityPct)
    return MilkUpdate(state, clarityPct, flags - MilkFlag.NO_CHANGE, justTurnedMilky = true)
  }

  /** Manual control finish: liquid stayed clear through the trial (valid Trial 1 outcome). */
  fun markNoChange(): MilkUpdate {
    state = MilkState.NO_CHANGE
    flags = flags + MilkFlag.NO_CHANGE
    recordPoint(breaths.toFloat(), clarityPct)
    return MilkUpdate(state, clarityPct, flags)
  }

  private fun recordPoint(b: Float, c: Float) {
    val last = curvePoints.lastOrNull()
    if (last != null && last.breaths == b) curvePoints[curvePoints.lastIndex] = ClarityPoint(b, c)
    else curvePoints.add(ClarityPoint(b, c))
  }

  companion object {
    // Design values — untested on device (calibrate on real glasses in docs/PERF.md).
    const val DEFAULT_MILKY_THRESHOLD_PCT = 50f
    const val DEFAULT_MAX_BREATHS = 40
    const val DEFAULT_TOO_DARK_LUMA = 38f
    const val DEFAULT_HAND_SPIKE_DELTA = 45f
    const val DEFAULT_CROSS_LOST_CONTRAST = 0.08f
    private const val CLARITY_ALPHA = 0.45f
    private const val MILKY_CONFIRM_FRAMES = 3
    private const val LOST_FRAMES_TO_FLAG = 2

    /**
     * Zero-allocation contrast extractor over an upright grayscale (Y) plane.
     * Samples the box `[boxX ± boxSize/2, boxY ± boxSize/2]` (normalised 0..1) and compares the
     * average of the darkest 20% pixels (the black cross) with the brightest 30% pixels (the white
     * card beside it). Returns contrast = (bright - dark) / bright so exposure cancels out.
     */
    private val hist = IntArray(256)

    @Synchronized
    fun sampleFromLuma(
      luma: ByteArray,
      width: Int,
      height: Int,
      rowStride: Int,
      pixelStride: Int,
      boxX: Float,
      boxY: Float,
      boxSize: Float,
    ): MilkSample {
      if (width <= 0 || height <= 0 || luma.isEmpty()) return MilkSample(0f, 0f, 0f)
      hist.fill(0)
      val half = (boxSize / 2f).coerceIn(0.05f, 0.45f)
      val x0 = ((boxX - half) * width).toInt().coerceIn(0, width - 1)
      val x1 = ((boxX + half) * width).toInt().coerceIn(x0 + 1, width)
      val y0 = ((boxY - half) * height).toInt().coerceIn(0, height - 1)
      val y1 = ((boxY + half) * height).toInt().coerceIn(y0 + 1, height)
      var total = 0
      var sum = 0L
      val stepX = maxOf(1, (x1 - x0) / 32)
      val stepY = maxOf(1, (y1 - y0) / 32)
      var y = y0
      while (y < y1) {
        val rowOffset = y * rowStride
        var x = x0
        while (x < x1) {
          val idx = rowOffset + x * pixelStride
          if (idx in luma.indices) {
            val v = luma[idx].toInt() and 0xFF
            hist[v]++
            sum += v
            total++
          }
          x += stepX
        }
        y += stepY
      }
      if (total == 0) return MilkSample(0f, 0f, 0f)
      val mean = sum.toFloat() / total
      val darkTarget = maxOf(1, (total * 0.20f).toInt())
      val brightTarget = maxOf(1, (total * 0.30f).toInt())
      var seen = 0
      var darkSum = 0L
      for (v in 0..255) {
        val take = minOf(hist[v], darkTarget - seen)
        if (take > 0) {
          darkSum += take.toLong() * v
          seen += take
          if (seen >= darkTarget) break
        }
      }
      val darkMean = darkSum.toFloat() / darkTarget

      seen = 0
      var brightSum = 0L
      for (v in 255 downTo 0) {
        val take = minOf(hist[v], brightTarget - seen)
        if (take > 0) {
          brightSum += take.toLong() * v
          seen += take
          if (seen >= brightTarget) break
        }
      }
      val brightMean = brightSum.toFloat() / brightTarget
      val contrast = if (brightMean > 1f) ((brightMean - darkMean) / brightMean).coerceIn(0f, 1f) else 0f
      return MilkSample(contrast = contrast, meanLuma = mean, edgeEnergy = contrast)
    }
  }
}
