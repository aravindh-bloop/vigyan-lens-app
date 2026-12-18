// Our backend: holds every API key, proxies the AI providers with failover, caches, logs cost.
// Owner: BRAIN. Kotlin + Ktor. Run: ./gradlew :server:run
plugins {
  alias(libs.plugins.vigyan.jvm.library)
  alias(libs.plugins.kotlin.serialization)
  application
}

application { mainClass.set("in.synacle.vigyanlens.server.ApplicationKt") }

dependencies {
  implementation(libs.ktor.server.core)
  implementation(libs.ktor.server.netty)
  implementation(libs.ktor.server.content.negotiation)
  implementation(libs.ktor.server.status.pages)
  implementation(libs.ktor.server.sse)
  implementation(libs.ktor.serialization.kotlinx.json)
  implementation(libs.ktor.client.core)
  implementation(libs.ktor.client.cio)
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.logback.classic)
  testImplementation(libs.ktor.server.test.host)
  testImplementation(libs.ktor.client.mock)
}
