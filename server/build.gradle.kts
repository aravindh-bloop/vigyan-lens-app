// Our backend: holds every API key, proxies the AI providers with failover, caches, logs cost.
// Owner: BRAIN. Kotlin + Ktor. Run: ./gradlew :server:run   (reads server/.env if present)
plugins {
  alias(libs.plugins.vigyan.jvm.library)
  alias(libs.plugins.kotlin.serialization)
  application
}

application { mainClass.set("in.synacle.vigyanlens.server.ApplicationKt") }

// One JSON-schema validator for app and server: compile core/common's pure-Kotlin api package
// (no Android imports) into the server too. The schema files themselves live in content/schemas.
sourceSets.main {
  kotlin.srcDir(rootProject.file("core/common/src/main/kotlin/in/synacle/vigyanlens/core/common/api"))
}

tasks.named<JavaExec>("run") {
  workingDir = rootProject.projectDir
}

tasks.withType<Test>().configureEach { workingDir = rootProject.projectDir }

dependencies {
  implementation(libs.ktor.server.core)
  implementation(libs.ktor.server.netty)
  implementation(libs.ktor.server.content.negotiation)
  implementation(libs.ktor.server.status.pages)
  implementation(libs.ktor.serialization.kotlinx.json)
  implementation(libs.ktor.client.core)
  implementation(libs.ktor.client.cio)
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.logback.classic)
  testImplementation(libs.ktor.server.test.host)
  testImplementation(libs.ktor.client.mock)
}
