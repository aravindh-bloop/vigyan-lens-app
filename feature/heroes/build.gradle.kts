// The four hero experiments: Pendulum, Lime Water Lab, Pulse Lab, Clinometer.
// Owner: BRAIN (measure, specs) / WORLD (scene). See docs/CONTRACTS.md and CLAUDE.md.
plugins {
  alias(libs.plugins.vigyan.android.library)
  alias(libs.plugins.vigyan.android.compose)
  alias(libs.plugins.vigyan.android.hilt)
}

android { namespace = "in.synacle.vigyanlens.feature.heroes" }

dependencies {
  implementation(project(":domain:experiments"))
  implementation(project(":core:perf"))
  implementation(project(":core:designsystem"))
  implementation(project(":core:common"))
  implementation(project(":platform:sensors"))
  implementation(project(":platform:camera"))
  implementation(project(":platform:ar"))
}

dependencies { testImplementation(project(":core:testing")) }

dependencies {
  implementation(project(":ai:llm"))
  implementation(project(":ai:router"))
  implementation(libs.hilt.navigation.compose)
  implementation(libs.androidx.activity.compose)
}
