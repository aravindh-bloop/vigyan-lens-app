// ARCore session, SceneView rendering, overlay mode, the AR kit building blocks.
// Owner: WORLD. See docs/CONTRACTS.md and CLAUDE.md.
plugins {
  alias(libs.plugins.vigyan.android.library)
  alias(libs.plugins.vigyan.android.compose)
  alias(libs.plugins.vigyan.android.hilt)
}

android { namespace = "in.synacle.vigyanlens.platform.ar" }

dependencies {
  api(project(":core:common"))
  implementation(project(":core:perf"))
}
