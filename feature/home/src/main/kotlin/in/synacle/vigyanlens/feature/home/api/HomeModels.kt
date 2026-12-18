package `in`.synacle.vigyanlens.feature.home.api

import androidx.annotation.StringRes
import `in`.synacle.vigyanlens.feature.home.R

/** The five shelves in the science workshop. */
enum class HomeSubject(
  @param:StringRes val labelRes: Int,
  @param:StringRes val hintRes: Int,
  /** Horizontal position around the 360-degree panorama, in degrees. */
  val yawDeg: Float,
) {
  PHYSICS(R.string.subject_physics, R.string.subject_physics_hint, -70f),
  CHEMISTRY(R.string.subject_chemistry, R.string.subject_chemistry_hint, -35f),
  BIOLOGY(R.string.subject_biology, R.string.subject_biology_hint, 0f),
  MATHS(R.string.subject_maths, R.string.subject_maths_hint, 35f),
  SHOW_LEARN(R.string.subject_show_learn, R.string.subject_show_learn_hint, 70f),
}
