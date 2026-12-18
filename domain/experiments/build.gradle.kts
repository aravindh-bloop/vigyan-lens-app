// Experiment spec, validator, 9-phase runtime, Measurement and ArScene contracts.
// Owner: BRAIN. See docs/CONTRACTS.md and CLAUDE.md.
plugins {
  alias(libs.plugins.vigyan.android.library)
  alias(libs.plugins.vigyan.android.hilt)
  alias(libs.plugins.kotlin.serialization)
}

android { namespace = "in.synacle.vigyanlens.domain.experiments" }

dependencies {
  api(project(":core:common"))
  api(project(":platform:sensors"))
  api(project(":platform:camera"))
  api(project(":ai:llm"))
  api(project(":ai:router"))
  implementation(project(":core:perf"))
  implementation(project(":ai:cloud"))
  implementation(project(":ai:rag"))
  implementation(project(":platform:speech"))
  api(libs.androidx.lifecycle.viewmodel.ktx)
  implementation(libs.kotlinx.serialization.json)
}

dependencies { testImplementation(project(":core:testing")) }

// Content is validated at build time too (CI also runs it as its own step).
tasks.named("preBuild") { dependsOn(":tools:validate-content:run") }
