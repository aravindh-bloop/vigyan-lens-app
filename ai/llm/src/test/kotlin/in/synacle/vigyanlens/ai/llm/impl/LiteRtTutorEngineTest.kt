package `in`.synacle.vigyanlens.ai.llm.impl

import android.content.ComponentCallbacks2
import android.graphics.Bitmap
import `in`.synacle.vigyanlens.ai.llm.api.LlmBackend
import `in`.synacle.vigyanlens.ai.llm.api.LlmException
import `in`.synacle.vigyanlens.ai.llm.api.LlmLoadState
import `in`.synacle.vigyanlens.ai.llm.api.LlmModels
import `in`.synacle.vigyanlens.core.perf.api.ThermalStatus
import `in`.synacle.vigyanlens.core.testing.FakeModelManager
import `in`.synacle.vigyanlens.core.testing.FakeThermalMonitor
import `in`.synacle.vigyanlens.core.testing.TestAppDispatchers
import `in`.synacle.vigyanlens.core.testing.TestClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** A runtime that streams "w0 w1 w2 ..." one word per [chunkMs], with no real model. */
private class FakeLlmRuntime(private val scope: CoroutineScope, var chunks: Int = 10, var chunkMs: Long = 50) : LlmRuntime {
  var failBackends = setOf<LlmBackend>()
  val loads = mutableListOf<LlmBackend>()
  var unloads = 0
  var sends = 0
  var active = 0
  var maxConcurrent = 0
  val sentTexts = mutableListOf<String>()
  val caps = mutableListOf<Int>()
  private var job: Job? = null
  private var listener: LlmRuntime.Listener? = null

  override fun load(path: String, backend: LlmBackend, supportImage: Boolean, maxContextTokens: Int): String? {
    loads += backend
    return if (backend in failBackends) "no $backend" else null
  }

  override fun usePrefix(systemPrompt: String, structured: Boolean) {}

  override fun send(text: String, image: Bitmap?, maxOutputTokens: Int, jsonSchema: String?, listener: LlmRuntime.Listener) {
    sends++
    if (text != "Hi") sentTexts += text
    caps += maxOutputTokens
    active++
    maxConcurrent = maxOf(maxConcurrent, active)
    this.listener = listener
    job =
      scope.launch {
        for (i in 0 until chunks) {
          delay(chunkMs)
          listener.onChunk(if (i == 0) "w$i" else " w$i")
        }
        finish()
      }
  }

  private fun finish() {
    val l = listener ?: return
    listener = null
    active--
    l.onDone()
  }

  override fun stop() {
    job?.cancel()
    finish()
  }

  override fun unload() {
    unloads++
  }
}

private class FakeBackends(var ramGb: Float = 8f) : BackendPolicy {
  val reports = mutableListOf<Pair<LlmBackend, Boolean>>()

  override fun order(model: `in`.synacle.vigyanlens.ai.llm.api.LlmModel) = DeviceBackendPolicy.order(model, ramGb, gpuBad = false)

  override fun report(model: `in`.synacle.vigyanlens.ai.llm.api.LlmModel, backend: LlmBackend, ok: Boolean, loadMs: Long) {
    reports += backend to ok
  }
}

private class FakeMemory : MemoryPressure {
  override val trimLevels = MutableSharedFlow<Int>(extraBufferCapacity = 4)
}

class LiteRtTutorEngineTest {
  private val model = LlmModels.QWEN35_2B

  private class Rig(scope: TestScope) {
    val dispatcher = StandardTestDispatcher(scope.testScheduler)
    val runtime = FakeLlmRuntime(scope.backgroundScope)
    val thermal = FakeThermalMonitor()
    val memory = FakeMemory()
    val dispatchers = TestAppDispatchers(dispatcher)
    val backends = FakeBackends()
    val engine =
      LiteRtTutorEngine(runtime, FakeModelManager(ready = setOf(LlmModels.QWEN35_2B.id)), backends, dispatchers, TestClock(scope.testScheduler), thermal, memory)
  }

  @Test
  fun loadWarmsUpAndReportsLoaded() = runTest {
    val r = Rig(this)
    assertTrue(r.engine.load(model).isOk)
    assertTrue(r.engine.isLoaded)
    assertEquals(1, r.runtime.sends) // warm-up
    assertEquals(LlmBackend.GPU, r.engine.lastLoadTimings!!.backend)
    r.engine.unload()
  }

  @Test
  fun gpuFailureFallsBackToCpu() = runTest {
    val r = Rig(this)
    r.runtime.failBackends = setOf(LlmBackend.GPU)
    assertTrue(r.engine.load(model).isOk)
    assertEquals(listOf(LlmBackend.GPU, LlmBackend.CPU), r.runtime.loads)
    assertEquals(LlmBackend.CPU, (r.engine.state.value as LlmLoadState.Loaded).backend)
    assertEquals(listOf(LlmBackend.GPU to false, LlmBackend.CPU to true), r.backends.reports)
    r.engine.unload()
  }

  @Test
  fun phonesBelow8GbNeverTryGpu() = runTest {
    val r = Rig(this)
    r.backends.ramGb = 5.5f
    assertTrue(r.engine.load(model).isOk)
    assertEquals(listOf(LlmBackend.CPU), r.runtime.loads)
    r.engine.unload()
  }

  @Test
  fun notDownloadedModelFailsAsValue() = runTest {
    val r = Rig(this)
    val out = r.engine.load(LlmModels.GEMMA4_E2B)
    assertFalse(out.isOk)
    assertTrue(r.engine.state.value is LlmLoadState.Failed)
  }

  @Test
  fun generateWithoutModelFailsWithLlmException() = runTest {
    val r = Rig(this)
    try {
      r.engine.generate("hi").toList()
      fail("expected LlmException")
    } catch (e: LlmException) {
      assertTrue(e.error.message.contains("no model"))
    }
  }

  @Test
  fun streamsAndCapsTutorTokensAt120() = runTest {
    val r = Rig(this)
    r.engine.load(model)
    r.runtime.chunks = 500
    val out = r.engine.generate("p", maxTokens = 1000).toList().joinToString("")
    assertEquals(120, out.split(" ").size)
    assertEquals(120, r.runtime.caps.last())
    assertEquals(120, r.engine.lastStats.value!!.outputTokens)
    r.engine.unload()
  }

  @Test
  fun defaultTutorCapIs60AndStructuredCapIs768() = runTest {
    val r = Rig(this)
    r.engine.load(model)
    r.runtime.chunks = 3
    r.engine.generate("p").toList()
    assertEquals(60, r.runtime.caps.last())
    r.engine.generateStructured("p", "{}", null, maxTokens = 5000).toList()
    assertEquals(768, r.runtime.caps.last())
    r.engine.unload()
  }

  @Test
  fun newRequestSupersedesTheOldOneAndNeverOverlaps() = runTest {
    val r = Rig(this)
    r.engine.load(model)
    r.runtime.chunks = 20
    val first = mutableListOf<String>()
    val second = mutableListOf<String>()
    val a = launch { r.engine.generate("first").collect { first += it } }
    advanceTimeBy(160) // ~3 chunks of the first
    val b = launch { r.engine.generate("second").collect { second += it } }
    advanceUntilIdle()
    a.join()
    b.join()
    assertTrue("first got ${first.size}", first.size in 1..5)
    assertEquals(20, second.joinToString("").split(" ").size)
    assertEquals(1, r.runtime.maxConcurrent)
    assertEquals(listOf("first", "second"), r.runtime.sentTexts)
    r.engine.unload()
  }

  @Test
  fun cancelStopsTheRunningGeneration() = runTest {
    val r = Rig(this)
    r.engine.load(model)
    r.runtime.chunks = 50
    val got = mutableListOf<String>()
    val job = launch { r.engine.generate("p").collect { got += it } }
    advanceTimeBy(260)
    r.engine.cancel()
    job.join()
    assertTrue(got.size < 10)
    assertTrue(r.engine.lastStats.value!!.cancelled)
    assertEquals(0, r.runtime.active)
    r.engine.unload()
  }

  @Test
  fun collectorCancellationStopsNativeWork() = runTest {
    val r = Rig(this)
    r.engine.load(model)
    r.runtime.chunks = 50
    val job = launch { r.engine.generate("p").collect {} }
    advanceTimeBy(120)
    job.cancel()
    advanceUntilIdle()
    assertEquals(0, r.runtime.active)
    r.engine.unload()
  }

  @Test
  fun unloadsAfter30SecondsIdle() = runTest {
    val r = Rig(this)
    r.engine.load(model)
    r.runtime.chunks = 2
    r.engine.generate("p").toList()
    advanceTimeBy(29_000)
    runCurrent()
    assertTrue(r.engine.isLoaded)
    advanceTimeBy(2_000)
    runCurrent()
    assertFalse(r.engine.isLoaded)
    assertEquals(1, r.runtime.unloads)
    assertEquals(listOf("llm-${model.id}"), r.dispatchers.dedicatedClosed)
  }

  @Test
  fun holdKeepsModelLoadedAndLastReleaseUnloadsAfterGrace() = runTest {
    val r = Rig(this)
    r.engine.load(model)
    val intro = r.engine.hold("intro")
    val lab = r.engine.hold("lab")
    advanceTimeBy(120_000)
    runCurrent()
    assertTrue(r.engine.isLoaded)
    intro.close()
    intro.close() // double close is a no-op
    advanceTimeBy(60_000)
    runCurrent()
    assertTrue(r.engine.isLoaded)
    lab.close()
    advanceTimeBy(2_000)
    runCurrent()
    assertTrue(r.engine.isLoaded)
    advanceTimeBy(1_500)
    runCurrent()
    assertFalse(r.engine.isLoaded)
  }

  @Test
  fun thermalCriticalUnloadsEvenWhileHeld() = runTest {
    val r = Rig(this)
    r.engine.load(model)
    val h = r.engine.hold("lab")
    r.thermal.set(ThermalStatus.CRITICAL)
    advanceTimeBy(10)
    runCurrent()
    assertFalse(r.engine.isLoaded)
    h.close()
  }

  @Test
  fun unloadsAtThermalCritical() = runTest {
    val r = Rig(this)
    r.engine.load(model)
    r.thermal.set(ThermalStatus.MODERATE)
    runCurrent()
    assertTrue(r.engine.isLoaded)
    r.thermal.set(ThermalStatus.CRITICAL)
    advanceTimeBy(10)
    runCurrent()
    assertFalse(r.engine.isLoaded)
  }

  @Test
  fun unloadsOnTrimMemoryRunningLow() = runTest {
    val r = Rig(this)
    r.engine.load(model)
    runCurrent()
    r.memory.trimLevels.emit(ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE)
    runCurrent()
    assertTrue(r.engine.isLoaded)
    r.memory.trimLevels.emit(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
    advanceTimeBy(10)
    runCurrent()
    assertFalse(r.engine.isLoaded)
  }

}
