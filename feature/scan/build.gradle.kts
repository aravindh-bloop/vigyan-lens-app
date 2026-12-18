// Scan a page / upload a PDF / type a topic -> lesson.
// Owner: BRAIN. See docs/CONTRACTS.md and CLAUDE.md.
plugins {
  alias(libs.plugins.vigyan.android.library)
  alias(libs.plugins.vigyan.android.compose)
  alias(libs.plugins.vigyan.android.hilt)
}

android { namespace = "in.synacle.vigyanlens.feature.scan" }

dependencies {
  implementation(project(":domain:experiments"))
  implementation(project(":core:designsystem"))
  implementation(project(":core:common"))
  implementation(project(":ai:cloud"))
  implementation(project(":platform:camera"))
}
