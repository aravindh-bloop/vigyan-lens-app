// ARCore session, SceneView rendering, overlay mode, the AR kit building blocks, the virtual lab renderer.
// Owner: WORLD (Mukesh's branch, imported 2026-12-19). See docs/CONTRACTS.md and CLAUDE.md.
plugins {
  alias(libs.plugins.vigyan.android.library)
  alias(libs.plugins.vigyan.android.compose)
}

android { namespace = "in.synacle.vigyanlens.platform.ar" }

dependencies {
  api(project(":core:common"))
  api(project(":domain:laboratory"))
  implementation(project(":core:perf"))
  implementation(libs.arcore)
  implementation(libs.sceneview.ar)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.camerax.camera2)
  implementation(libs.camerax.lifecycle)
  implementation(libs.camerax.view)
}
