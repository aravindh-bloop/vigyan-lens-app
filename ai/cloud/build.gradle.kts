// The app's only client for our server: streaming, timeouts, image downscale, cache.
// Owner: BRAIN. See docs/CONTRACTS.md and CLAUDE.md.
plugins {
  alias(libs.plugins.vigyan.android.library)
  alias(libs.plugins.vigyan.android.hilt)
  alias(libs.plugins.kotlin.serialization)
}

android { namespace = "in.synacle.vigyanlens.ai.cloud" }

dependencies {
  api(project(":core:common"))
  implementation(libs.kotlinx.serialization.json)
}
