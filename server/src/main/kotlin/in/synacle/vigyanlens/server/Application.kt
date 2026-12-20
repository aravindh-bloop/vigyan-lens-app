package `in`.synacle.vigyanlens.server

import `in`.synacle.vigyanlens.server.providers.AiProvider
import `in`.synacle.vigyanlens.server.providers.FakeProvider
import `in`.synacle.vigyanlens.server.providers.GeminiProvider
import `in`.synacle.vigyanlens.server.providers.Modality
import `in`.synacle.vigyanlens.server.providers.OpenAiCompatibleProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.server.application.Application
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.routing.routing
import java.io.File
import org.slf4j.LoggerFactory

/**
 * Everything the routes need; tests build it with FakeProviders. Provider order = failover order:
 * text = credits (if enabled) -> Groq -> Gemini; vision = credits (if enabled) -> Gemini -> Groq.
 */
class ServerDeps(
  val config: Config,
  val textProviders: List<AiProvider>,
  val visionProviders: List<AiProvider> = textProviders,
  val schemas: Schemas = Schemas(config.schemaDir),
  val cache: ResponseCache = ResponseCache(File(config.dataDir, "cache")),
  val log: RequestLog = RequestLog(File(config.dataDir, "requests.csv")),
  val limiter: RateLimiter = RateLimiter(config.rateLimitPerMinute),
  backoffBaseMs: Long = 400,
) {
  val providers: List<AiProvider> = (textProviders + visionProviders).distinct()

  private val spendAllowed: (AiProvider) -> Boolean = { p ->
    (p.costPer1kIn == 0.0 && p.costPer1kOut == 0.0) || log.totalCostUsd() < config.spendCapUsd
  }
  private val textChain = ProviderChain(textProviders, config.textTimeoutMs, config.visionTimeoutMs, baseBackoffMs = backoffBaseMs, spendAllowed = spendAllowed)
  private val visionChain = ProviderChain(visionProviders, config.textTimeoutMs, config.visionTimeoutMs, baseBackoffMs = backoffBaseMs, spendAllowed = spendAllowed)

  fun chainFor(modality: Modality): ProviderChain = if (modality == Modality.VISION) visionChain else textChain

  companion object {
    fun real(config: Config): ServerDeps {
      if (config.fakeProvider) return ServerDeps(config, listOf(FakeProvider()))
      val http = HttpClient(CIO) { install(HttpTimeout) { requestTimeoutMillis = 30_000 } }
      val credits =
        OpenAiCompatibleProvider("credits", config.creditsBaseUrl ?: "", config.creditsApiKey, config.creditsTextModel, config.creditsVisionModel, config.creditsEnabled, http, config.creditsCostInPer1k, config.creditsCostOutPer1k)
      val groq = OpenAiCompatibleProvider("groq", "https://api.groq.com/openai/v1", config.groqApiKey, config.groqTextModel, config.groqVisionModel, true, http)
      val gemini = GeminiProvider(config.geminiApiKey, config.geminiTextModel, config.geminiVisionModel, http)
      return ServerDeps(config, textProviders = listOf(credits, groq, gemini), visionProviders = listOf(credits, gemini, groq))
    }
  }
}

fun main() {
  val config = Config.fromEnv()
  val deps = ServerDeps.real(config)
  LoggerFactory.getLogger("VigyanServer")
    .info(
      "providers: {} (text: {}, vision: {})",
      deps.providers.joinToString { "${it.id}=${if (it.enabled) "on" else "off"}" },
      deps.chainFor(Modality.TEXT).order(Modality.TEXT).joinToString { it.id },
      deps.chainFor(Modality.VISION).order(Modality.VISION).joinToString { it.id },
    )
  embeddedServer(Netty, port = config.port) { module(deps) }.start(wait = true)
}

fun Application.module(deps: ServerDeps = ServerDeps.real(Config.fromEnv())) {
  routing { apiRoutes(deps) }
}
