package `in`.synacle.vigyanlens.domain.experiments.impl

import `in`.synacle.vigyanlens.domain.experiments.api.SpecValidation
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The shipped Pendulum loads through the app's own validator and exposes every teaching section. */
class ShippedLessonTest {
  @Test
  fun pendulumLessonDecodesWithAllSections() {
    val validator = DefaultSpecValidator { File("../../content/schemas/experiment.schema.json").readText() }
    val result = validator.validate(File("../../content/experiments/phys-pendulum.json").readText())
    val spec = (result as? SpecValidation.Valid)?.spec ?: error("invalid: $result")
    assertEquals(8, spec.concepts.size)
    assertEquals(7, spec.explore.size)
    assertTrue(spec.explore.all { it.more.isNotBlank() && it.quickCheck != null })
    assertEquals(4, spec.sensors.size)
    assertTrue(spec.textbook!!.paragraphs.size >= 6)
    assertEquals(5, spec.why!!.remember.size)
    assertEquals(2, spec.formulas.size)
    assertEquals("T = 2*pi*sqrt(L/g)", spec.formulas[0].expression)
    assertEquals(3, spec.workedExamples.size)
    assertEquals(8, spec.practice.size)
    assertTrue(spec.glossary.any { it.term == "period" })
    assertEquals("draft", spec.review?.status)
    val lesson = LabUiMapper.lessonOf(spec)!!
    assertEquals(spec.concepts, lesson.concepts)
    assertEquals("draft", lesson.reviewStatus)
  }

  @Test
  fun everyShippedExperimentDecodesInTheApp() {
    val validator = DefaultSpecValidator { File("../../content/schemas/experiment.schema.json").readText() }
    val files = File("../../content/experiments").listFiles { f -> f.extension == "json" }!!
    assertTrue(files.size >= 4)
    for (f in files) {
      val spec = (validator.validate(f.readText()) as? SpecValidation.Valid)?.spec ?: error("${f.name} does not load in the app")
      assertTrue("${f.name}: lesson sections", spec.concepts.size in 3..8 && spec.practice.size in 6..8 && spec.takeaways.isNotEmpty())
    }
  }
}
