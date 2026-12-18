package `in`.synacle.vigyanlens.core.common.api

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TeachingRulesTest {
  private fun spec(json: String): JsonObject = Json.parseToJsonElement(json).jsonObject

  private fun problems(json: String, strict: Boolean = false) = TeachingRules.check(spec(json), strict).map { "${it.path}: ${it.message}" }

  @Test
  fun arithmeticEvaluatesTheFormsLessonsUse() {
    assertEquals(2.0071, Arithmetic.eval("2*pi*sqrt(1/9.8)")!!, 1e-3)
    assertEquals(0.5585, Arithmetic.eval("9.8*1.5^2/(4*pi^2)")!!, 1e-3)
    assertEquals(-3.0, Arithmetic.eval("-(1+2)")!!, 1e-9)
    assertEquals(512.0, Arithmetic.eval("2^3^2")!!, 1e-9) // right-associative
    assertNull(Arithmetic.eval("2 +"))
    assertNull(Arithmetic.eval("system(1)"))
    assertNull(Arithmetic.eval("1/0"))
  }

  @Test
  fun aWrongWorkedExampleIsCaught() {
    val ok = """{"worked_examples":[{"problem":"p","steps":["a","b"],"answer":"T = 2.01 s","calc":{"expression":"2*pi*sqrt(1/9.8)","expect":2.007}}]}"""
    assertEquals(emptyList<String>(), problems(ok))
    val wrong = ok.replace("2.007", "2.5")
    assertTrue(problems(wrong).any { it.contains("is 2.00709") && it.contains("2.5") })
    val answerMismatch = ok.replace("T = 2.01 s", "T = 3.2 s")
    assertTrue(problems(answerMismatch).any { it.contains("does not contain the computed value") })
    val noCalc = """{"worked_examples":[{"problem":"p","steps":["a","b"],"answer":"5"}]}"""
    assertTrue(problems(noCalc).any { it.contains("needs calc") })
    assertEquals(emptyList<String>(), problems("""{"worked_examples":[{"problem":"p","steps":["a","b"],"answer":"x","qualitative":true}]}"""))
  }

  @Test
  fun everyFormulaSymbolMustBeDefinedAndUsed() {
    val f = """{"formulas":[{"name":"n","expression":"T = 2*pi*sqrt(L/g)","symbols":[{"symbol":"T"},{"symbol":"L"}]}]}"""
    assertTrue(problems(f).any { it.contains("\"g\"") && it.contains("not defined") })
    val unused = """{"formulas":[{"name":"n","expression":"T = 2*pi","symbols":[{"symbol":"T"},{"symbol":"Z"}]}]}"""
    assertTrue(problems(unused).any { it.contains("\"Z\"") && it.contains("not used") })
  }

  @Test
  fun englishOnlyAndNoBoardNames() {
    assertTrue(problems("""{"summary":"இது தமிழ்"}""").any { it.contains("non-English script") })
    assertTrue(problems("""{"summary":"say it in English or Tamil"}""").any { it.contains("Tamil") })
    assertTrue(problems("""{"summary":"As in the NCERT book"}""").any { it.contains("board") })
    assertEquals(emptyList<String>(), problems("""{"summary":"π, √ and ° are fine: 15° swing, T = 2π√(L/g)"}"""))
  }

  @Test
  fun strictModeRequiresTheSubjectsSections() {
    val bare = """{"subject":"physics"}"""
    assertEquals(emptyList<String>(), problems(bare, strict = false))
    val p = problems(bare, strict = true).joinToString("\n")
    for (s in listOf("concepts", "formulas", "worked_examples", "misconceptions", "real_life", "practice", "glossary", "takeaways", "review")) assertTrue("$s missing in:\n$p", p.contains("$.$s"))
    assertTrue(!problems("""{"subject":"biology"}""", strict = true).any { it.contains("formulas") }) // optional in biology
    assertTrue(problems("""{"subject":"chemistry"}""", strict = true).any { it.contains("$.safety") })
  }

  @Test
  fun practiceNeedsAllLevelsAndHints() {
    val q = { d: String, hint: String -> """{"difficulty":"$d","question":"q","answer":"a","explanation":"e"$hint}""" }
    val six = List(6) { q("easy", "") }.joinToString(",")
    assertTrue(problems("""{"practice":[$six]}""").any { it.contains("easy, medium and hard") })
    assertTrue(problems("""{"practice":[${q("medium", "")}]}""").any { it.contains("need a hint") })
  }

  @Test
  fun keyTermsMustBeInTheGlossaryAndSentencesStayShort() {
    val c = """{"concepts":[{"id":"a","title":"t","simple_explanation":"Short one.","key_terms":["period","Zebra"]}],"glossary":[{"term":"Period","meaning":"m"}]}"""
    assertEquals(listOf("$.concepts[0].key_terms: \"Zebra\" is not defined in glossary"), problems(c))
    val long = "word ".repeat(30).trim() + "."
    assertTrue(problems("""{"concepts":[{"id":"a","title":"t","simple_explanation":"$long"}]}""").any { it.contains("30 words") })
  }

  @Test
  fun draftLessonsWarnAndNeverFail() {
    val w = TeachingRules.warnings(spec("""{"concepts":[],"review":{"status":"draft"}}"""), "phys-x")
    assertEquals(1, w.size)
    assertTrue(w[0].contains("draft"))
    assertEquals(emptyList<String>(), TeachingRules.warnings(spec("""{"concepts":[],"review":{"status":"reviewed"}}"""), "phys-x"))
  }
}
