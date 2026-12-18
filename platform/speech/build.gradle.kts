// On-device speech to text and text to speech (English, en-IN).
// Owner: BRAIN. See docs/CONTRACTS.md and CLAUDE.md.
plugins {
  alias(libs.plugins.vigyan.android.library)
  alias(libs.plugins.vigyan.android.hilt)
}

android { namespace = "in.synacle.vigyanlens.platform.speech" }

dependencies {
  api(project(":core:common"))
}

dependencies { testImplementation(libs.junit) }
