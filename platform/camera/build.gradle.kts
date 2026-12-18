// The only camera owner (CameraX, or the ARCore session when AR is on); frame fan-out; torch.
// Owner: BRAIN. See docs/CONTRACTS.md and CLAUDE.md.
plugins {
  alias(libs.plugins.vigyan.android.library)
  alias(libs.plugins.vigyan.android.hilt)
}

android { namespace = "in.synacle.vigyanlens.platform.camera" }

dependencies {
  api(project(":core:common"))
  api(libs.androidx.lifecycle.runtime.ktx)
  implementation(project(":core:perf"))
}

dependencies {
  implementation(libs.camerax.core)
  implementation(libs.camerax.camera2)
  implementation(libs.camerax.lifecycle)
}
