package `in`.synacle.vigyanlens.ai.cloud.impl

import `in`.synacle.vigyanlens.ai.cloud.api.CloudConfig
import `in`.synacle.vigyanlens.ai.cloud.api.CloudException
import `in`.synacle.vigyanlens.ai.cloud.api.CloudPartial
import `in`.synacle.vigyanlens.ai.cloud.api.CloudRequest
import `in`.synacle.vigyanlens.core.common.api.AppDispatchers
import `in`.synacle.vigyanlens.core.common.api.AppError
import `in`.synacle.vigyanlens.core.common.api.DedicatedDispatcher
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/** Cloud client against a fake server (MockWebServer). Real network I/O, so runBlocking here. */
class OkHttpCloudAiTest {
  private lateinit var server: MockWebServer
  private val io =
    object : AppDispatchers {
      override val main = Dispatchers.Unconfined
      override val default = Dispatchers.Default
      override val io = Dispatchers.IO

      override fun dedicated(name: String) = DedicatedDispatcher(name, Dispatchers.Default) {}
    }
  private val storage =
    object : CloudStorage {
      override val cacheDir = Files.createTempDirectory("cloud").toFile()
      override val sessionId = "test-session"
    }

  private fun client(base: String = server.url("/").toString()) = OkHttpCloudAi(CloudConfig(base), io, { ByteArray(10) }, storage)

  private fun sse(vararg events: Pair<String, String>) =
    MockResponse().setHeader("Content-Type", "text/event-stream").setBody(events.joinToString("") { "event: ${it.first}\ndata: ${it.second}\n\n" })

  @Before fun start() { server = MockWebServer().apply { start() } }

  @After fun stop() { server.shutdown() }

  @Test
  fun tutorStreamsDeltasAndDone() = runBlocking {
    server.enqueue(sse("delta" to """{"text":"Gravity "}""", "delta" to """{"text":"pulls."}""", "done" to """{"provider":"groq","model":"m","cached":false,"latencyMs":420}"""))
    val parts = client().stream(CloudRequest.Tutor("sys", "why?")).toList()
    assertEquals(listOf(CloudPartial.Text("Gravity "), CloudPartial.Text("pulls."), CloudPartial.Done("groq", false, 420)), parts)
    val req = server.takeRequest()
    assertEquals("/tutor/stream", req.path)
    assertEquals("test-session", req.getHeader("X-Session-Id"))
    assertTrue(req.body.readUtf8().contains("\"maxTokens\":60"))
  }

  @Test
  fun repeatRequestIsServedFromDeviceCacheWithoutNetwork() = runBlocking {
    server.enqueue(sse("delta" to """{"text":"Hi"}""", "done" to """{"provider":"groq","model":"m","cached":false,"latencyMs":1}"""))
    val c = client()
    c.stream(CloudRequest.Tutor("s", "same question")).toList()
    val again = c.stream(CloudRequest.Tutor("s", "same question")).toList()
    assertEquals(CloudPartial.Text("Hi"), again.first())
    assertTrue((again.last() as CloudPartial.Done).cached)
    assertTrue((again.last() as CloudPartial.Done).latencyMs < 100)
    assertEquals(1, server.requestCount)
  }

  @Test
  fun jsonTaskEmitsValidatedResult() = runBlocking {
    val json = """{"topic":"Light","subject":"physics","tags":["mirror"]}"""
    server.enqueue(sse("delta" to """{"text":"{\"topic\""}""", "result" to json, "done" to """{"provider":"gemini","model":"m","cached":false,"latencyMs":900}"""))
    val parts = client().stream(CloudRequest.Scan(text = "Chapter 15: Light")).toList()
    assertEquals(CloudPartial.Json(json), parts.filterIsInstance<CloudPartial.Json>().single())
  }

  @Test
  fun serverErrorEventBecomesCloudException() = runBlocking {
    server.enqueue(sse("error" to """{"code":"invalid","message":"failed validation"}"""))
    try {
      client().stream(CloudRequest.PlanLesson("Light")).toList()
      fail()
    } catch (e: CloudException) {
      assertTrue(e.error is AppError.Invalid)
    }
  }

  @Test
  fun rateLimitIsUnavailable() = runBlocking {
    server.enqueue(MockResponse().setResponseCode(429).setBody("{}"))
    try {
      client().stream(CloudRequest.Tutor("s", "q")).toList()
      fail()
    } catch (e: CloudException) {
      assertTrue(e.error.message.contains("rate limited"))
    }
  }

  @Test
  fun stalledServerTimesOut() = runBlocking {
    server.enqueue(sse("delta" to """{"text":"x"}""").setSocketPolicy(SocketPolicy.NO_RESPONSE))
    val c = OkHttpCloudAi(CloudConfig(server.url("/").toString()), io, { ByteArray(1) }, storage)
    val t0 = System.nanoTime()
    try {
      c.stream(CloudRequest.Tutor("s", "slow")).toList()
      fail()
    } catch (e: CloudException) {
      assertTrue("${e.error}", e.error is AppError.Timeout)
    }
    val ms = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - t0)
    assertTrue("took $ms ms", ms in 7_000..10_000) // 8 s text budget
  }

  @Test
  fun unreachableServerIsOffline() = runBlocking {
    val port = server.port
    server.shutdown()
    try {
      client("http://127.0.0.1:$port/").stream(CloudRequest.Tutor("s", "q")).toList()
      fail()
    } catch (e: CloudException) {
      assertTrue("${e.error}", e.error is AppError.Offline)
    }
  }

  @Test
  fun notConfiguredFailsFast() = runBlocking {
    try {
      client("").stream(CloudRequest.Tutor("s", "q")).toList()
      fail()
    } catch (e: CloudException) {
      assertTrue(e.error is AppError.Unavailable)
    }
  }

  @Test
  fun sseParserAndDownscale() {
    val p = SseParser()
    assertEquals(null, p.line("event: delta"))
    assertEquals(null, p.line("data: {\"text\":\"a\"}"))
    assertEquals("delta" to "{\"text\":\"a\"}", p.line(""))
    assertEquals(768 to 576, downscaledSize(4000, 3000, 768))
    assertEquals(432 to 768, downscaledSize(1080, 1920, 768))
    assertEquals(640 to 480, downscaledSize(640, 480, 768))
  }
}
