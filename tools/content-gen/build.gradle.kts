// Offline content generator (runs on the PC, never in the app). Owner: BRAIN.
// Fills a subject template section by section through the server's provider chain (Groq, Gemini backup),
// validates, retries once, and writes content/experiments/<id>.json as a DRAFT plus content/review/<id>.md.
// Run: tools/content-gen/generate.sh --brief tools/content-gen/briefs/<id>.json
plugins {
  alias(libs.plugins.vigyan.jvm.library)
  alias(libs.plugins.kotlin.serialization)
  application
}

application { mainClass.set("in.synacle.vigyanlens.tools.contentgen.ContentGenKt") }

tasks.named<JavaExec>("run") { workingDir = rootProject.projectDir }

tasks.withType<Test>().configureEach { workingDir = rootProject.projectDir }

dependencies {
  implementation(project(":server")) // Config, providers, ProviderChain and the shared validator sources
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.logback.classic)
}
