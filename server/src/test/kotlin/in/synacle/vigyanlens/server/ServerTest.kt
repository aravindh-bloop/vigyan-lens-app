package `in`.synacle.vigyanlens.server

import `in`.synacle.vigyanlens.server.providers.FakeProvider
import `in`.synacle.vigyanlens.server.providers.ProviderException
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import java.nio.file.Files
import java.util.Base64
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** All server tests use FakeProviders: no real API is ever called from tests (DECISIONS D-018). */
class ServerTest {
  private fun config(textTimeoutMs: Long = 2_000, perMinute: Int = 100) =
    Config(dataDir = Files.createTempDirectory("vl-server").toFile(), textTimeoutMs = textTimeoutMs, visionTimeoutMs = textTimeoutMs, rateLimitPerMinute = perMinute)

  private fun deps(vararg providers: FakeProvider, cfg: Config = config(), vision: List<FakeProvider>? = null) =
    ServerDeps(cfg, providers.toList(), vision ?: providers.toList(), backoffBaseMs = 5)

  private fun ApplicationTestBuilder.app(d: ServerDeps) = application { routing(d) }

  private fun io.ktor.server.application.Application.routing(d: ServerDeps) = module(d)

  /** Parses an SSE body into (event, data) pairs. */
  private fun events(body: String): List<Pair<String, String>> =
    body.split("\n\n").filter { it.isNotBlank() }.map { block ->
      val lines = block.lines()
      lines.first { it.startsWith("event: ") }.removePrefix("event: ") to lines.first { it.startsWith("data: ") }.removePrefix("data: ")
    }

  private val tutorBody = """{"system":"You are a tutor.","user":"Why does a pendulum swing?","maxTokens":60}"""
  private val image = Base64.getEncoder().encodeToString(ByteArray(2000) { it.toByte() })

  @Test
  fun healthAndStats() = testApplication {
    app(deps(FakeProvider()))
    assertEquals("""{"status":"ok"}""", client.get("/health").bodyAsText())
    assertTrue(client.get("/stats").bodyAsText().contains("\"requests\":0"))
  }

  @Test
  fun tutorStreamsDeltasThenDoneAndCachesRepeats() = testApplication {
    val fake = FakeProvider()
    val d = deps(fake)
    app(d)
    val first = events(client.post("/tutor/stream") { setBody(tutorBody) }.bodyAsText())
    assertTrue(first.count { it.first == "delta" } > 1)
    assertEquals("done", first.last().first)
    assertTrue(first.last().second.contains("\"cached\":false"))
    val second = events(client.post("/tutor/stream") { setBody(tutorBody) }.bodyAsText())
    assertTrue(second.last().second.contains("\"cached\":true"))
    assertEquals(1, fake.calls)
    assertEquals(2, d.log.stats().requests)
    assertEquals(1, d.log.stats().cached)
  }

  @Test
  fun rateLimitedProviderIsRetriedWithBackoffThenFailsOver() = testApplication {
    val groq = FakeProvider("groq") { _, _ -> throw ProviderException("429", 429, retryable = true) }
    val gemini = FakeProvider("gemini")
    app(deps(groq, gemini))
    val ev = events(client.post("/tutor/stream") { setBody(tutorBody) }.bodyAsText())
    assertEquals("done", ev.last().first)
    assertTrue(ev.last().second.contains("\"provider\":\"gemini\""))
    assertEquals(3, groq.calls) // first try + 2 retries
    assertEquals(1, gemini.calls)
  }

  @Test
  fun nonRetryableErrorFailsOverImmediately() = testApplication {
    val groq = FakeProvider("groq") { _, _ -> throw ProviderException("400 bad model", 400, retryable = false) }
    val gemini = FakeProvider("gemini")
    app(deps(groq, gemini))
    events(client.post("/tutor/stream") { setBody(tutorBody) }.bodyAsText())
    assertEquals(1, groq.calls)
  }

  @Test
  fun allProvidersDownGivesErrorEvent() = testApplication {
    val a = FakeProvider("groq") { _, _ -> throw ProviderException("503", 503, retryable = true) }
    val b = FakeProvider("gemini") { _, _ -> throw ProviderException("503", 503, retryable = true) }
    val d = deps(a, b)
    app(d)
    val ev = events(client.post("/tutor/stream") { setBody(tutorBody) }.bodyAsText())
    assertEquals("error", ev.last().first)
    assertTrue(ev.last().second.contains("\"code\":\"unavailable\""))
    assertEquals(1, d.log.stats().errors)
  }

  @Test
  fun slowProviderHitsTheDeadline() = testApplication {
    val slow = FakeProvider("groq", chunkDelayMs = 100) { _, _ -> "x".repeat(400) }
    app(deps(slow, cfg = config(textTimeoutMs = 300)))
    val ev = events(client.post("/tutor/stream") { setBody(tutorBody) }.bodyAsText())
    assertEquals("error", ev.last().first)
    assertTrue(ev.last().second.contains("\"code\""))
  }

  @Test
  fun invalidJsonIsRepairedOnce() = testApplication {
    val fake = FakeProvider { r, n -> if (n == 1) """{"object":"fan"}""" else FakeProvider.defaultReply(r) }
    app(deps(fake))
    val ev = events(client.post("/vision/showlearn") { setBody("""{"imageJpegBase64":"$image","stage":"parts"}""") }.bodyAsText())
    assertTrue(ev.any { it.first == "repair" })
    val result = ev.first { it.first == "result" }.second
    assertTrue(result.contains("\"parts\""))
    assertTrue(ev.last().second.contains("\"repaired\":true"))
    assertEquals(2, fake.calls)
  }

  @Test
  fun jsonStillInvalidAfterRepairIsAnError() = testApplication {
    val fake = FakeProvider { _, _ -> "not json at all" }
    app(deps(fake))
    val ev = events(client.post("/vision/scan") { setBody("""{"text":"Chapter 15: Light"}""") }.bodyAsText())
    assertEquals("error", ev.last().first)
    assertTrue(ev.last().second.contains("\"code\":\"invalid\""))
    assertEquals(2, fake.calls)
  }

  @Test
  fun visionUsesItsOwnFailoverOrder() = testApplication {
    val groq = FakeProvider("groq")
    val gemini = FakeProvider("gemini")
    app(deps(groq, gemini, vision = listOf(gemini, groq)))
    val ev = events(client.post("/vision/showlearn") { setBody("""{"imageJpegBase64":"$image","stage":"details","objectHint":"table fan"}""") }.bodyAsText())
    assertTrue(ev.last().second.contains("\"provider\":\"gemini\""))
    assertEquals(0, groq.calls)
  }

  @Test
  fun planAndScanReturnSchemaValidResults() = testApplication {
    app(deps(FakeProvider()))
    val plan = events(client.post("/plan/lesson") { setBody("""{"topic":"Light and shadows"}""") }.bodyAsText())
    assertTrue(plan.first { it.first == "result" }.second.contains("\"scene\":\"kit-diagram\""))
    val scan = events(client.post("/vision/scan") { setBody("""{"imageJpegBase64":"$image"}""") }.bodyAsText())
    assertTrue(scan.first { it.first == "result" }.second.contains("\"tags\""))
  }

  @Test
  fun perSessionRateLimit() = testApplication {
    app(deps(FakeProvider(), cfg = config(perMinute = 2)))
    repeat(2) { i -> client.post("/tutor/stream") { header("X-Session-Id", "s1"); setBody("""{"system":"s","user":"q$i"}""") } }
    val third = client.post("/tutor/stream") { header("X-Session-Id", "s1"); setBody("""{"system":"s","user":"q3"}""") }
    assertEquals(HttpStatusCode.TooManyRequests, third.status)
    val other = client.post("/tutor/stream") { header("X-Session-Id", "s2"); setBody("""{"system":"s","user":"q4"}""") }
    assertEquals(HttpStatusCode.OK, other.status)
  }

  @Test
  fun rejectsOversizedImagesAndBadInput() = testApplication {
    app(deps(FakeProvider()))
    val big = Base64.getEncoder().encodeToString(ByteArray(700_000))
    assertEquals(HttpStatusCode.BadRequest, client.post("/vision/showlearn") { setBody("""{"imageJpegBase64":"$big"}""") }.status)
    assertEquals(HttpStatusCode.BadRequest, client.post("/vision/scan") { setBody("{}") }.status)
    assertEquals(HttpStatusCode.BadRequest, client.post("/tutor/stream") { setBody("nope") }.status)
    assertEquals(HttpStatusCode.BadRequest, client.get("/packs/../etc/manifest").status.let { if (it == HttpStatusCode.NotFound) HttpStatusCode.BadRequest else it })
    assertEquals(HttpStatusCode.NotFound, client.get("/packs/pack-phys-pendulum@1/manifest").status)
  }

  @Test
  fun tutorTokensAreCappedAt120() = testApplication {
    val fake = FakeProvider()
    app(deps(fake))
    client.post("/tutor/stream") { setBody("""{"system":"s","user":"u","maxTokens":4000}""") }.bodyAsText()
    assertEquals(120, fake.requests.single().maxTokens)
  }

  @Test
  fun backoffIsBoundedJitterAndHonoursRetryAfter() {
    val chain = ProviderChain(emptyList(), 1000, 1000, baseBackoffMs = 400, maxBackoffMs = 3000, random = Random(7))
    repeat(20) { a ->
      val b = chain.backoffMs(a % 5, null)
      val cap = (400L shl (a % 5)).coerceAtMost(3000)
      assertTrue("$b vs $cap", b in cap / 2..cap)
    }
    assertEquals(1200, chain.backoffMs(0, 1200))
    assertTrue(chain.backoffMs(0, 60_000) <= 400) // long Retry-After: fail over instead of waiting
  }

  @Test
  fun dotEnvParsing() {
    val f = Files.createTempFile("env", ".env").toFile()
    f.writeText("# keys\nGROQ_API_KEY=abc\nCREDITS_ENABLED=false\nGEMINI_API_KEY=\"x y\"\n")
    val cfg = Config.fromEnv(Config.dotEnv(f))
    assertEquals("abc", cfg.groqApiKey)
    assertEquals("x y", cfg.geminiApiKey)
    assertEquals(false, cfg.creditsEnabled)
  }
}
