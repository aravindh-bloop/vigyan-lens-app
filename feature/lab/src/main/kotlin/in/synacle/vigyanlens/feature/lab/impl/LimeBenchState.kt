package `in`.synacle.vigyanlens.feature.lab.impl

/** Apparatus preparation only; reaction data belongs to JourneyController. */
internal enum class LimeBenchStep { POUR, TUBE, CARD, READY }

internal data class LimeBenchState(
  val fill: Float = 0f,
  val tubeInserted: Boolean = false,
  val cardPlaced: Boolean = false,
) {
  val step: LimeBenchStep
    get() = when {
      fill < TARGET_FILL -> LimeBenchStep.POUR
      !tubeInserted -> LimeBenchStep.TUBE
      !cardPlaced -> LimeBenchStep.CARD
      else -> LimeBenchStep.READY
    }

  fun pour(amount: Float): LimeBenchState =
    if (step != LimeBenchStep.POUR || !amount.isFinite() || amount <= 0f) this
    else copy(fill = (fill + amount).coerceAtMost(TARGET_FILL))

  fun prepareNext(): LimeBenchState = when (step) {
    LimeBenchStep.POUR -> pour(TARGET_FILL)
    LimeBenchStep.TUBE -> copy(tubeInserted = true)
    LimeBenchStep.CARD -> copy(cardPlaced = true)
    LimeBenchStep.READY -> this
  }

  companion object { const val TARGET_FILL = 0.62f }
}