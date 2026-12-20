package `in`.synacle.vigyanlens.feature.home.api

import androidx.annotation.StringRes
import `in`.synacle.vigyanlens.feature.home.R

/** A chapter rendered as a book spine on a subject bookshelf. */
data class HomeChapter(
  val title: String,
  val spineLabel: String,
  val ready: Boolean = false,
  val progress: Float = 0f,
  /** The experiment this book opens (content/experiments/<id>.json); null while the chapter is coming soon. */
  val experimentId: String? = null,
)

/** A developer or settings action shown in the Home settings sheet (the app decides which exist). */
data class HomeToolAction(val title: String, val subtitle: String, val onClick: () -> Unit)

/** The five bookshelves arranged 360 degrees around the science workshop. */
enum class HomeSubject(
  @param:StringRes val labelRes: Int,
  @param:StringRes val hintRes: Int,
  /** Horizontal position around the 360-degree panorama, in degrees. */
  val yawDeg: Float,
  /** How many books stand on this shelf. */
  val bookCount: Int = 6,
  /** Chapters shown as books inside the shelf. */
  val chapters: List<HomeChapter> = emptyList(),
) {
  PHYSICS(
    labelRes = R.string.subject_physics,
    hintRes = R.string.subject_physics_hint,
    yawDeg = 0f,
    bookCount = 12,
    chapters = listOf(
      HomeChapter("Simple Pendulum", "PENDULUM", ready = true, progress = 0.8f, experimentId = "phys-pendulum"),
      HomeChapter("Motion & Speed", "MOTION"),
      HomeChapter("Force & Laws", "FORCES"),
      HomeChapter("Light & Optics", "LIGHT"),
      HomeChapter("Sound Waves", "SOUND"),
      HomeChapter("Electricity", "CIRCUITS"),
      HomeChapter("Magnetism", "MAGNETS"),
      HomeChapter("Work & Energy", "ENERGY"),
    ),
  ),
  CHEMISTRY(
    labelRes = R.string.subject_chemistry,
    hintRes = R.string.subject_chemistry_hint,
    yawDeg = 72f,
    bookCount = 10,
    chapters = listOf(
      HomeChapter("Lime Water: catching CO₂", "LIME WATER", ready = true, progress = 0f, experimentId = "chem-limewater"),
      HomeChapter("Acids & Bases", "ACIDS"),
      HomeChapter("Atoms & Molecules", "ATOMS"),
      HomeChapter("Chemical Reactions", "REACTIONS"),
      HomeChapter("Metals & Non-Metals", "METALS"),
      HomeChapter("Periodic Table", "ELEMENTS"),
      HomeChapter("States of Matter", "MATTER"),
    ),
  ),
  BIOLOGY(
    labelRes = R.string.subject_biology,
    hintRes = R.string.subject_biology_hint,
    yawDeg = 144f,
    bookCount = 11,
    chapters = listOf(
      HomeChapter("Pulse & Heart", "PULSE"),
      HomeChapter("The Cell", "CELLS"),
      HomeChapter("Photosynthesis", "PLANTS"),
      HomeChapter("Human Body", "BODY"),
      HomeChapter("Microorganisms", "MICROBES"),
      HomeChapter("Ecosystems", "ECOLOGY"),
    ),
  ),
  MATHS(
    labelRes = R.string.subject_maths,
    hintRes = R.string.subject_maths_hint,
    yawDeg = -144f,
    bookCount = 10,
    chapters = listOf(
      HomeChapter("Triangles", "ANGLES"),
      HomeChapter("Algebra", "ALGEBRA"),
      HomeChapter("Mensuration", "AREA"),
      HomeChapter("Probability", "CHANCE"),
      HomeChapter("Fractions", "RATIOS"),
      HomeChapter("Graphs", "GRAPHS"),
    ),
  ),
  SHOW_LEARN(
    labelRes = R.string.subject_show_learn,
    hintRes = R.string.subject_show_learn_hint,
    yawDeg = -72f,
    bookCount = 9,
    chapters = listOf(
      HomeChapter("Ceiling Fan", "FAN"),
      HomeChapter("Light Bulb", "BULB"),
      HomeChapter("Textbook Page", "SCAN"),
      HomeChapter("Everyday Objects", "EXPLORE"),
    ),
  ),
  ;

  val readyLabCount: Int get() = chapters.count { it.ready }
  val featuredChapter: HomeChapter? get() = chapters.firstOrNull { it.ready } ?: chapters.firstOrNull()
}
