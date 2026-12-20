package `in`.synacle.vigyanlens.feature.lab.impl

import kotlin.math.abs

internal enum class LimeTool { NONE, BEAKER, FLASK, TUBE, CARD, STIR }

/** Normalised square worktop coordinates, shared by drawing and hit testing. */
internal data class LimeTouchState(
  val beakerX: Float = 0.34f,
  val beakerBottom: Float = 0.82f,
  val flaskX: Float = 0.79f,
  val flaskY: Float = 0.65f,
  val held: LimeTool = LimeTool.NONE,
) {
  val pourTargetX: Float get() = beakerX + 0.154f
  val pourTargetY: Float get() = beakerBottom - 0.55f
  /** Where the tube/card belong; the ghost hand carries them exactly here. */
  val tubeTargetX: Float get() = beakerX - 0.05f
  val tubeTargetY: Float get() = beakerBottom - 0.15f
  val cardTargetX: Float get() = beakerX
  val cardTargetY: Float get() = beakerBottom - 0.23f
  val cardTargetHalfSize: Float get() = 0.32f * 1.15f / 2f

  fun canPour(bench: LimeBenchState, running: Boolean): Boolean =
    !running && bench.step == LimeBenchStep.POUR && held == LimeTool.FLASK &&
      abs(flaskX - pourTargetX) < 0.095f && abs(flaskY - pourTargetY) < 0.10f

  fun hit(x: Float, y: Float, bench: LimeBenchState): LimeTool = when {
    // The object the current step needs wins, so glassware parked on top of it cannot steal the grab.
    bench.step == LimeBenchStep.TUBE && !bench.tubeInserted && x in 0.84f..1f && y in 0.08f..0.62f -> LimeTool.TUBE
    bench.step == LimeBenchStep.CARD && !bench.cardPlaced && abs(x - CARD_HOME_X) < 0.15f && abs(y - CARD_HOME_Y) < 0.15f -> LimeTool.CARD
    abs(x - flaskX) < 0.14f && abs(y - flaskY) < 0.19f -> LimeTool.FLASK
    !bench.tubeInserted && x in 0.88f..0.99f && y in 0.19f..0.56f -> LimeTool.TUBE
    !bench.cardPlaced && x in 0.65f..0.89f && y in 0.06f..0.25f -> LimeTool.CARD
    abs(x - beakerX) < 0.20f && y in (beakerBottom - 0.50f)..(beakerBottom + 0.03f) ->
      if (bench.tubeInserted && abs(x - beakerX) < 0.12f && y > beakerBottom - 0.32f) LimeTool.STIR else LimeTool.BEAKER
    else -> LimeTool.NONE
  }

  fun move(dx: Float, dy: Float): LimeTouchState {
    if (!dx.isFinite() || !dy.isFinite()) return this
    return when (held) {
      LimeTool.BEAKER -> copy(beakerX = (beakerX + dx).coerceIn(0.22f, 0.55f), beakerBottom = (beakerBottom + dy).coerceIn(0.66f, 0.87f))
      LimeTool.FLASK -> copy(flaskX = (flaskX + dx).coerceIn(0.16f, 0.85f), flaskY = (flaskY + dy).coerceIn(0.22f, 0.68f))
      else -> this
    }
  }

  fun acceptsDrop(x: Float, y: Float): Boolean =
    x.isFinite() && y.isFinite() && abs(x - beakerX) < 0.22f && y in (beakerBottom - 0.62f)..beakerBottom

  /** Magnetic placement: the needed tube/card clicks in as soon as it reaches the beaker, no release needed. */
  fun snapsInto(tool: LimeTool, x: Float, y: Float, bench: LimeBenchState): Boolean =
    x.isFinite() && y.isFinite() && when (tool) {
      LimeTool.CARD -> bench.step == LimeBenchStep.CARD &&
        abs(x - cardTargetX) <= cardTargetHalfSize && abs(y - cardTargetY) <= cardTargetHalfSize
      LimeTool.TUBE -> bench.step == LimeBenchStep.TUBE &&
        abs(x - beakerX) < 0.16f && y in (beakerBottom - 0.55f)..(beakerBottom - 0.02f)
      else -> false
    }

  companion object {
    const val TUBE_HOME_X = 0.94f
    const val TUBE_HOME_Y = 0.36f
    const val CARD_HOME_X = 0.77f
    const val CARD_HOME_Y = 0.17f
  }
}
