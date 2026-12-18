// Home, subject tiles, onboarding, settings.
// Owner: WORLD. See docs/CONTRACTS.md and CLAUDE.md.
plugins {
  alias(libs.plugins.vigyan.android.library)
  alias(libs.plugins.vigyan.android.compose)
  alias(libs.plugins.vigyan.android.hilt)
}

android { namespace = "in.synacle.vigyanlens.feature.home" }

dependencies {
  implementation(project(":domain:experiments"))
  implementation(project(":core:designsystem"))
  implementation(project(":core:common"))
}
