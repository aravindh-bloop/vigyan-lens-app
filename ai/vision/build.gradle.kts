// Hand landmarker (MediaPipe) and gesture recognition.
// Owner: WORLD (Mukesh's branch, imported 2026-12-19). See docs/CONTRACTS.md and CLAUDE.md.
plugins {
  alias(libs.plugins.vigyan.android.library)
  alias(libs.plugins.vigyan.android.hilt)
}

android { namespace = "in.synacle.vigyanlens.ai.vision" }

dependencies {
  api(project(":core:common"))
  api(project(":platform:camera"))
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.tasks.vision)
}
