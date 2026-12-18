package `in`.synacle.vigyanlens.platform.sensors.api

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Signal-processing building blocks for the measurements (PERFORMANCE_RULES.md §4, §6): every
 * buffer is allocated once in the constructor; the per-sample / per-window calls allocate nothing
 * (checked by DspAllocationTest). Plain tested code; no AI is involved in any measurement.
 */

/** Fixed-capacity ring of floats; when full, a push overwrites the oldest value. */
class FloatRingBuffer(val capacity: Int) {
  private val data = FloatArray(capacity)
  private var head = 0 // next write position

  init {
    require(capacity > 0)
  }

  var size: Int = 0
    private set

  val isFull: Boolean
    get() = size == capacity

  fun push(v: Float) {
    data[head] = v
    head = if (head + 1 == capacity) 0 else head + 1
    if (size < capacity) size++
  }

  /** Value [i] counting from the oldest (0) to the newest (size - 1). */
  operator fun get(i: Int): Float {
    if (i < 0 || i >= size) throw IndexOutOfBoundsException("$i of $size")
    val start = if (size < capacity) 0 else head
    val j = start + i
    return data[if (j >= capacity) j - capacity else j]
  }

  /** The newest value. */
  fun last(): Float = get(size - 1)

  /** Copies the contents oldest-first into [dst] (length >= size); returns the count. */
  fun copyTo(dst: FloatArray): Int {
    for (i in 0 until size) dst[i] = get(i)
    return size
  }

  fun clear() {
    size = 0
    head = 0
  }
}

/**
 * Second-order IIR section (RBJ audio-EQ cookbook), direct form I. Use the factory functions;
 * cascade a high-pass and a low-pass for a band (see [BandPass]).
 */
class Biquad private constructor(
  private val b0: Float,
  private val b1: Float,
  private val b2: Float,
  private val a1: Float,
  private val a2: Float,
) {
  private var x1 = 0f
  private var x2 = 0f
  private var y1 = 0f
  private var y2 = 0f

  fun process(x: Float): Float {
    val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
    x2 = x1
    x1 = x
    y2 = y1
    y1 = y
    return y
  }

  fun reset() {
    x1 = 0f
    x2 = 0f
    y1 = 0f
    y2 = 0f
  }

  companion object {
    const val BUTTERWORTH_Q = 0.70710678f

    fun lowPass(sampleRateHz: Float, cutoffHz: Float, q: Float = BUTTERWORTH_Q): Biquad {
      val (cw, alpha) = prep(sampleRateHz, cutoffHz, q)
      val a0 = 1 + alpha
      return Biquad((1 - cw) / 2 / a0, (1 - cw) / a0, (1 - cw) / 2 / a0, -2 * cw / a0, (1 - alpha) / a0)
    }

    fun highPass(sampleRateHz: Float, cutoffHz: Float, q: Float = BUTTERWORTH_Q): Biquad {
      val (cw, alpha) = prep(sampleRateHz, cutoffHz, q)
      val a0 = 1 + alpha
      return Biquad((1 + cw) / 2 / a0, -(1 + cw) / a0, (1 + cw) / 2 / a0, -2 * cw / a0, (1 - alpha) / a0)
    }

    /** Constant 0 dB peak gain band-pass around [centerHz]. */
    fun bandPass(sampleRateHz: Float, centerHz: Float, q: Float): Biquad {
      val (cw, alpha) = prep(sampleRateHz, centerHz, q)
      val a0 = 1 + alpha
      return Biquad(alpha / a0, 0f, -alpha / a0, -2 * cw / a0, (1 - alpha) / a0)
    }

    private fun prep(fs: Float, f: Float, q: Float): Pair<Float, Float> {
      require(fs > 0 && f > 0 && f < fs / 2) { "cutoff $f Hz must be between 0 and Nyquist (${fs / 2} Hz)" }
      val w = 2 * PI * f / fs
      return cos(w).toFloat() to (sin(w) / (2 * q)).toFloat()
    }
  }
}

/** Butterworth band-pass [lowHz]..[highHz]: second-order high-pass then second-order low-pass. */
class BandPass(sampleRateHz: Float, lowHz: Float, highHz: Float) {
  private val hp = Biquad.highPass(sampleRateHz, lowHz)
  private val lp = Biquad.lowPass(sampleRateHz, highHz)

  init {
    require(lowHz < highHz)
  }

  fun process(x: Float): Float = lp.process(hp.process(x))

  fun reset() {
    hp.reset()
    lp.reset()
  }
}

/** Mean of the last [window] values (fewer at the start). */
class MovingAverage(window: Int) {
  private val ring = FloatRingBuffer(window)
  private var sum = 0.0

  fun process(x: Float): Float {
    if (ring.isFull) sum -= ring[0]
    ring.push(x)
    sum += x
    return (sum / ring.size).toFloat()
  }

  fun reset() {
    ring.clear()
    sum = 0.0
  }
}

/**
 * In-place radix-2 FFT of a fixed size [n] (a power of two); twiddles and bit-reversal are
 * precomputed. Fixed size per experiment (PERFORMANCE_RULES §6).
 */
class Fft(val n: Int) {
  private val cosT = FloatArray(n / 2)
  private val sinT = FloatArray(n / 2)
  private val rev = IntArray(n)

  init {
    require(n >= 2 && n and (n - 1) == 0) { "FFT size must be a power of two, was $n" }
    for (i in 0 until n / 2) {
      cosT[i] = cos(2 * PI * i / n).toFloat()
      sinT[i] = -sin(2 * PI * i / n).toFloat()
    }
    val bits = Integer.numberOfTrailingZeros(n)
    for (i in 0 until n) rev[i] = Integer.reverse(i) ushr (32 - bits)
  }

  /** Transforms [re] + i[im] (both length [n]) in place. */
  fun transform(re: FloatArray, im: FloatArray) {
    for (i in 0 until n) {
      val j = rev[i]
      if (j > i) {
        var t = re[i]; re[i] = re[j]; re[j] = t
        t = im[i]; im[i] = im[j]; im[j] = t
      }
    }
    var size = 2
    while (size <= n) {
      val half = size / 2
      val step = n / size
      var start = 0
      while (start < n) {
        var k = 0
        for (j in start until start + half) {
          val wr = cosT[k]
          val wi = sinT[k]
          val l = j + half
          val tr = wr * re[l] - wi * im[l]
          val ti = wr * im[l] + wi * re[l]
          re[l] = re[j] - tr
          im[l] = im[j] - ti
          re[j] += tr
          im[j] += ti
          k += step
        }
        start += size
      }
      size *= 2
    }
  }

  /** |X[k]| for k in 0..n/2 into [out] (length >= n/2 + 1), after [transform]. */
  fun magnitudes(re: FloatArray, im: FloatArray, out: FloatArray) {
    for (k in 0..n / 2) out[k] = sqrt(re[k] * re[k] + im[k] * im[k])
  }
}

/** Peak and zero-crossing finding with sub-sample (fractional index) precision. */
object Peaks {
  /**
   * Offset in -0.5..0.5 of the true extremum from the middle of three equally spaced samples
   * (parabolic interpolation). 0 when the three points are collinear.
   */
  fun parabolicOffset(y0: Float, y1: Float, y2: Float): Float {
    val d = y0 - 2 * y1 + y2
    if (d == 0f) return 0f
    return (0.5f * (y0 - y2) / d).coerceIn(-0.5f, 0.5f)
  }

  /**
   * Local maxima of x[0 until n] that are >= [threshold] and at least [minDistance] samples
   * apart (the higher one wins), written as fractional indices into [out]. Returns the count
   * (at most out.size).
   */
  fun findMaxima(x: FloatArray, n: Int, threshold: Float, minDistance: Int, out: FloatArray): Int {
    var count = 0
    var lastIdx = -minDistance - 1
    var lastVal = 0f
    for (i in 1 until n - 1) {
      val v = x[i]
      if (v < threshold || v < x[i - 1] || v <= x[i + 1]) continue
      val pos = i + parabolicOffset(x[i - 1], v, x[i + 1])
      if (count > 0 && i - lastIdx < minDistance) {
        if (v > lastVal) {
          out[count - 1] = pos
          lastIdx = i
          lastVal = v
        }
        continue
      }
      if (count == out.size) break
      out[count++] = pos
      lastIdx = i
      lastVal = v
    }
    return count
  }

  /**
   * Rising zero crossings (negative to non-negative) of x[0 until n] as fractional indices
   * (linear interpolation between the two samples), at least [minDistance] samples apart.
   * Returns the count.
   */
  fun risingZeroCrossings(x: FloatArray, n: Int, minDistance: Int, out: FloatArray): Int {
    var count = 0
    var last = -1e9f
    for (i in 1 until n) {
      val a = x[i - 1]
      val b = x[i]
      if (a < 0f && b >= 0f) {
        val pos = (i - 1) + a / (a - b)
        if (pos - last < minDistance) continue
        if (count == out.size) break
        out[count++] = pos
        last = pos
      }
    }
    return count
  }
}

/**
 * One-Euro filter (Casiez et al., CHI 2012): low lag when the signal moves fast, smooth when it
 * is still. Time in seconds; [minCutoffHz] sets jitter at rest, [beta] the speed response.
 */
class OneEuroFilter(
  private val minCutoffHz: Float = 1.0f,
  private val beta: Float = 0.007f,
  private val derivativeCutoffHz: Float = 1.0f,
) {
  private var hasPrev = false
  private var prevX = 0f
  private var prevDx = 0f
  private var prevT = 0.0

  fun filter(x: Float, tSeconds: Double): Float {
    if (!hasPrev) {
      hasPrev = true
      prevX = x
      prevDx = 0f
      prevT = tSeconds
      return x
    }
    val dt = (tSeconds - prevT).toFloat()
    if (dt <= 0f) return prevX // no boxing: takeIf on a Float would allocate in the interpreter
    prevT = tSeconds
    val dx = (x - prevX) / dt
    val edx = lerp(prevDx, dx, alpha(derivativeCutoffHz, dt))
    prevDx = edx
    val cutoff = minCutoffHz + beta * abs(edx)
    prevX = lerp(prevX, x, alpha(cutoff, dt))
    return prevX
  }

  fun reset() {
    hasPrev = false
  }

  private fun alpha(cutoffHz: Float, dt: Float): Float {
    val tau = 1f / (2f * PI.toFloat() * cutoffHz)
    return 1f / (1f + tau / dt)
  }

  private fun lerp(a: Float, b: Float, t: Float) = a + t * (b - a)
}
