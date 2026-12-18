// The app's only client for our server: streaming, timeouts, image downscale, on-device cache.
// Owner: BRAIN. See docs/CONTRACTS.md and server/README.md.
plugins {
  alias(libs.plugins.vigyan.android.library)
  alias(libs.plugins.vigyan.android.hilt)
  alias(libs.plugins.kotlin.serialization)
}

android { namespace = "in.synacle.vigyanlens.ai.cloud" }

dependencies {
  api(project(":core:common"))
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.okhttp)
  testImplementation(libs.okhttp.mockwebserver)
}
