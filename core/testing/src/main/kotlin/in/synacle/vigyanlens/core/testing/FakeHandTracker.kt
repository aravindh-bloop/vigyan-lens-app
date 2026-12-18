package `in`.synacle.vigyanlens.core.testing

import `in`.synacle.vigyanlens.ai.vision.api.Classification
import `in`.synacle.vigyanlens.ai.vision.api.Hand
import `in`.synacle.vigyanlens.ai.vision.api.HandTracker
import `in`.synacle.vigyanlens.ai.vision.api.Handedness
import `in`.synacle.vigyanlens.ai.vision.api.Hands
import `in`.synacle.vigyanlens.ai.vision.api.ObjectClassifier
import `in`.synacle.vigyanlens.core.common.api.Outcome
import `in`.synacle.vigyanlens.platform.camera.api.Frame
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** Plays a scripted list of [Hands] at [hz] (virtual time in tests), once or looping. */
class FakeHandTracker(var script: List<Hands> = emptyList(), var hz: Int = 15, var loop: Boolean = false) : HandTracker {
  override fun hands(): Flow<Hands> = flow {
    val periodMs = 1000L / hz
    do {
      for (h in script) {
        delay(periodMs)
        emit(h)
      }
    } while (loop && script.isNotEmpty())
  }
}

/** Returns [result] for every frame. */
class FakeObjectClassifier(var result: List<Classification> = listOf(Classification("fan", 0.9f))) : ObjectClassifier {
  var calls = 0

  override suspend fun classify(frame: Frame): Outcome<List<Classification>> {
    calls++
    return Outcome.Ok(result)
  }
}

/**
 * Synthetic hand landmark sequences for interaction tests (MASTER.md: grab, pour angle, stir
 * circle, hand lost, left and right hands). Coordinates are normalised image coordinates.
 *
 * Geometry: a flat open hand centred on the wrist, fingers pointing up (-y). [rollDeg] rotates the
 * hand in the image plane about the wrist, which is the proxy the WORLD side uses for wrist roll
 * when tilting a vessel.
 */
object SyntheticHands {
  private const val SCALE = 0.12f

  // Canonical open right hand, wrist at origin, units of SCALE; x right, y down.
  private val OPEN =
    arrayOf(
      0f to 0f, // 0 wrist
      -0.35f to -0.25f, -0.55f to -0.5f, -0.7f to -0.75f, -0.8f to -1.0f, // thumb 1-4
      -0.25f to -0.95f, -0.28f to -1.35f, -0.3f to -1.6f, -0.32f to -1.8f, // index 5-8
      0f to -1.0f, 0f to -1.45f, 0f to -1.7f, 0f to -1.95f, // middle 9-12
      0.22f to -0.95f, 0.24f to -1.35f, 0.26f to -1.58f, 0.27f to -1.78f, // ring 13-16
      0.42f to -0.85f, 0.46f to -1.15f, 0.48f to -1.35f, 0.5f to -1.5f, // pinky 17-20
    )

  fun hand(
    wristX: Float,
    wristY: Float,
    handedness: Handedness = Handedness.RIGHT,
    pinch: Boolean = false,
    rollDeg: Float = 0f,
  ): Hand {
    val lm = FloatArray(Hand.LANDMARK_COUNT * 3)
    val mirror = if (handedness == Handedness.LEFT) -1f else 1f
    val c = cos(rollDeg * PI / 180).toFloat()
    val s = sin(rollDeg * PI / 180).toFloat()
    for (i in 0 until Hand.LANDMARK_COUNT) {
      var (x, y) = OPEN[i]
      if (pinch && i == Hand.THUMB_TIP) {
        x = OPEN[Hand.INDEX_TIP].first + 0.05f
        y = OPEN[Hand.INDEX_TIP].second + 0.05f
      }
      x *= mirror
      val rx = x * c - y * s
      val ry = x * s + y * c
      lm[i * 3] = wristX + rx * SCALE
      lm[i * 3 + 1] = wristY + ry * SCALE
      lm[i * 3 + 2] = 0f
    }
    return Hand(handedness, lm, score = 0.95f)
  }

  private fun frames(n: Int, hz: Int, block: (Int) -> List<Hand>): List<Hands> =
    List(n) { i -> Hands(timestampNs = i * 1_000_000_000L / hz, hands = block(i)) }

  /** Hand moves to (x, y), then pinches for [holdFrames]. */
  fun grab(x: Float, y: Float, approachFrames: Int = 5, holdFrames: Int = 10, hz: Int = 15, side: Handedness = Handedness.RIGHT): List<Hands> =
    frames(approachFrames + holdFrames, hz) { i ->
      val t = (i.toFloat() / approachFrames).coerceAtMost(1f)
      listOf(hand(x - 0.2f * (1 - t), y + 0.1f * (1 - t), side, pinch = i >= approachFrames))
    }

  /** Pinched hand rolls from [fromDeg] to [toDeg] over [frames] frames (pour). */
  fun pour(x: Float, y: Float, fromDeg: Float = 0f, toDeg: Float = 110f, frames: Int = 30, hz: Int = 15, side: Handedness = Handedness.RIGHT): List<Hands> =
    frames(frames, hz) { i -> listOf(hand(x, y, side, pinch = true, rollDeg = fromDeg + (toDeg - fromDeg) * i / (frames - 1))) }

  /** Index fingertip circles (centre, radius) [turns] times (stir). */
  fun stirCircle(cx: Float, cy: Float, radius: Float = 0.05f, turns: Int = 2, framesPerTurn: Int = 20, hz: Int = 15): List<Hands> =
    frames(turns * framesPerTurn, hz) { i ->
      val a = 2 * PI * i / framesPerTurn
      // Place the wrist so the index tip (offset from wrist) traces the circle.
      val tipDx = OPEN[Hand.INDEX_TIP].first * SCALE
      val tipDy = OPEN[Hand.INDEX_TIP].second * SCALE
      listOf(hand(cx + radius * cos(a).toFloat() - tipDx, cy + radius * sin(a).toFloat() - tipDy))
    }

  /** No hand visible for [frames] frames (tests the 300 ms freeze-upright rule). */
  fun lost(frames: Int, hz: Int = 15): List<Hands> = frames(frames, hz) { emptyList() }

  /** One left and one right hand at once (one pours, the other holds the receiving vessel). */
  fun twoHands(leftX: Float, rightX: Float, y: Float, frames: Int = 10, hz: Int = 15): List<Hands> =
    frames(frames, hz) {
      listOf(hand(leftX, y, Handedness.LEFT, pinch = true), hand(rightX, y, Handedness.RIGHT, pinch = true))
    }
}
