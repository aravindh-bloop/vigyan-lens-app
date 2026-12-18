// Hand landmarker and object classifier.
// Owner: WORLD. See docs/CONTRACTS.md and CLAUDE.md.
plugins {
  alias(libs.plugins.vigyan.android.library)
  alias(libs.plugins.vigyan.android.hilt)
}

android { namespace = "in.synacle.vigyanlens.ai.vision" }

dependencies {
  api(project(":core:common"))
  api(project(":platform:camera"))
}
