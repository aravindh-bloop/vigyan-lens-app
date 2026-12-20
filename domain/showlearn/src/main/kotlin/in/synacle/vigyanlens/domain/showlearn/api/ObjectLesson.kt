package `in`.synacle.vigyanlens.domain.showlearn.api

/** A labelled part of the real object: what it does, and where it sits in the pack's reference picture (fractions 0..1). */
data class LessonPart(val name: String, val role: String, val x0: Float, val y0: Float, val x1: Float, val y1: Float)

/** What an x-ray part does on screen. */
enum class XrayMotion { NONE, SPIN, PULSE }

/** One piece of the "inside view": its shape, position and size in the pack's own units (y is up), colour as ARGB. */
data class XrayPart(
  val id: String,
  val label: String,
  val shape: String,
  val x: Float,
  val y: Float,
  val width: Float,
  val height: Float,
  val argb: Long,
  val motion: XrayMotion,
)

/** A whole offline lesson about one real object (content/showlearn/<id>.json), validated on load. */
data class ObjectLesson(
  val id: String,
  val objectName: String,
  val summary: String,
  val aliases: List<String>,
  val parts: List<LessonPart>,
  val xray: List<XrayPart>,
  /** "How it works", one short sentence per step. */
  val steps: List<String>,
  /** Links to other subjects ("physics: electric current in a coil makes a magnet"). */
  val links: List<String>,
  val quiz: List<QuizItemModel>,
)

/** The offline object lessons shipped with the app. */
interface ObjectLessons {
  fun all(): List<ObjectLesson>

  /** The lesson whose alias matches a classifier label such as "electric fan", or null. */
  fun find(label: String?): ObjectLesson?
}

/** Where an answer came from. [LESSON] = no AI could answer, so it is the best-matching passage of the lesson itself. */
enum class AnswerSource { DEVICE, CLOUD, LESSON }

data class ObjectAnswer(val text: String, val source: AnswerSource)

/** Answers a student's question about the object in front of them, grounded in its lesson. Never returns nothing. */
interface ObjectTutor {
  suspend fun ask(lesson: ObjectLesson, question: String, onPartial: (text: String, source: AnswerSource) -> Unit = { _, _ -> }): ObjectAnswer

  /** Starts loading the on-device model (if it is on the phone and not loaded), so the first answer is quicker. Returns at once. */
  fun warmUp() {}
}
