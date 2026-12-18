// Validates every content file (experiment specs, Show & Learn packs) against the shared schemas
// and ContentRules. Owner: BRAIN (CONTENT runs it). Run: tools/validate-content/validate.sh
plugins {
  alias(libs.plugins.vigyan.jvm.library)
  alias(libs.plugins.kotlin.serialization)
  application
}

application { mainClass.set("in.synacle.vigyanlens.tools.content.ValidateContentKt") }

// Same pure-Kotlin validator the app and the server use (core/common api, no Android imports).
sourceSets.main {
  kotlin.srcDir(rootProject.file("core/common/src/main/kotlin/in/synacle/vigyanlens/core/common/api"))
}

tasks.named<JavaExec>("run") { workingDir = rootProject.projectDir }

tasks.withType<Test>().configureEach { workingDir = rootProject.projectDir }

dependencies { implementation(libs.kotlinx.serialization.json) }
