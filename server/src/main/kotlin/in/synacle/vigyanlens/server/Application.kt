package `in`.synacle.vigyanlens.server

import io.ktor.http.ContentType
import io.ktor.server.application.Application
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing

fun main() {
  val port = System.getenv("PORT")?.toIntOrNull() ?: 8080
  embeddedServer(Netty, port = port, module = Application::module).start(wait = true)
}

/** Ktor module. Endpoints are added in Phase 1.3; only /health exists in the skeleton. */
fun Application.module() {
  routing { get("/health") { call.respondText("""{"status":"ok"}""", ContentType.Application.Json) } }
}
