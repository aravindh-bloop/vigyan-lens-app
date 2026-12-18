// Experiment player screen.
// Owner: WORLD (UI) / BRAIN (lab record export). See docs/CONTRACTS.md and CLAUDE.md.
plugins {
  alias(libs.plugins.vigyan.android.library)
  alias(libs.plugins.vigyan.android.compose)
  alias(libs.plugins.vigyan.android.hilt)
}

android { namespace = "in.synacle.vigyanlens.feature.lab" }

dependencies {
  implementation(project(":domain:experiments"))
  implementation(project(":core:designsystem"))
  implementation(project(":core:common"))
  implementation(project(":platform:ar"))
  implementation(project(":platform:speech"))
}
