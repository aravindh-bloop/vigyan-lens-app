package `in`.synacle.vigyanlens.ai.llm.impl

import `in`.synacle.vigyanlens.ai.llm.api.BenchModelResult
import `in`.synacle.vigyanlens.ai.llm.api.BenchPromptKind
import `in`.synacle.vigyanlens.ai.llm.api.BenchPromptResult
import `in`.synacle.vigyanlens.ai.llm.api.LlmBackend
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BenchAndVerifierTest {
  private fun root(): File {
    var d = File("").absoluteFile
    while (!File(d, "settings.gradle.kts").exists()) d = d.parentFile
    return d
  }

  @Test
  fun shippedBenchPromptsParse() {
    val prompts = DefaultLlmBench.parsePrompts(File(root(), "content/bench/prompts.json").readText())
    val tutor = prompts.filter { it.kind == BenchPromptKind.TUTOR }
    assertEquals(5, tutor.size)
    assertEquals(3, prompts.count { it.kind == BenchPromptKind.IMAGE_JSON })
    assertEquals(1, prompts.count { it.kind == BenchPromptKind.PAGE_JSON })
    prompts.filter { it.kind != BenchPromptKind.TUTOR }.forEach { p ->
      assertTrue(File(root(), "content/schemas/${p.jsonSchemaAsset}").exists())
      p.imageAsset?.let { assertTrue("missing image $it", File(root(), "tools/test-images/$it").exists()) }
    }
  }

  @Test
  fun csvHasOneRowPerPromptAndEscapesAnswers() {
    val r =
      BenchModelResult(
        "m", 10, LlmBackend.GPU, 1000, 200, 900, "NONE", "LIGHT",
        listOf(
          BenchPromptResult("p1", 300, 12.5, 40, 3500, "He said \"hi\",\nthen left."),
          BenchPromptResult("p2", 400, 10.0, 80, 9000, "{}", BenchPromptKind.IMAGE_JSON, jsonValid = false),
        ),
      )
    val rows = DefaultLlmBench.toCsv(listOf(r), "Redmi Note 12", 35)
    assertEquals(3, rows.size)
    assertTrue(rows[1].endsWith("\"He said \"\"hi\"\", then left.\""))
    assertTrue(rows[2].contains(",false,"))
    assertEquals(0.0, r.jsonValidityRate!!, 0.0)
  }

  @Test
  fun verifierChecksSizeAndSha() {
    val f = File.createTempFile("model", ".bin").apply { writeText("abc") }
    val sha = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
    assertNull(FileVerifier.check(f, 3, sha))
    assertTrue(FileVerifier.check(f, 4, sha)!!.startsWith("size"))
    assertEquals("sha256 mismatch", FileVerifier.check(f, 3, "00"))
    assertNull(FileVerifier.check(f, 3, null))
    f.delete()
  }

  @Test
  fun commitIsParsedFromPinnedUrl() {
    assertEquals("abc123", GalleryModelManager.commitOf("https://huggingface.co/x/y/resolve/abc123/f.litertlm?download=true"))
  }
}

class BackendPolicyTest {
  private val m = `in`.synacle.vigyanlens.ai.llm.api.LlmModels.QWEN35_2B

  @Test
  fun gpuOnlyOnBigPhonesAndNotAfterABadGpu() {
    assertEquals(listOf(LlmBackend.GPU, LlmBackend.CPU), DeviceBackendPolicy.order(m, 11.5f, gpuBad = false))
    assertEquals(listOf(LlmBackend.CPU), DeviceBackendPolicy.order(m, 5.5f, gpuBad = false))
    assertEquals(listOf(LlmBackend.CPU), DeviceBackendPolicy.order(m, 11.5f, gpuBad = true))
    // A.7: a 12 GB phone with too little free memory right now must not initialise the GPU.
    val need = DeviceBackendPolicy.gpuNeedBytes(m)
    assertEquals(listOf(LlmBackend.CPU), DeviceBackendPolicy.order(m, 11.5f, gpuBad = false, availableBytes = need - 1))
    assertEquals(listOf(LlmBackend.GPU, LlmBackend.CPU), DeviceBackendPolicy.order(m, 11.5f, gpuBad = false, availableBytes = need))
  }

  @Test
  fun tierModelIdsExistInTheCatalogue() {
    val ids = `in`.synacle.vigyanlens.ai.llm.api.LlmModels.ALL.map { it.id }
    assertTrue(`in`.synacle.vigyanlens.core.common.api.DeviceTiering.HIGH_LLM in ids)
    assertTrue(`in`.synacle.vigyanlens.core.common.api.DeviceTiering.MID_LLM in ids)
  }
}
