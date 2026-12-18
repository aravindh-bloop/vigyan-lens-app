// Small on-device lesson index and retrieval.
// Owner: BRAIN. See docs/CONTRACTS.md and CLAUDE.md.
plugins {
  alias(libs.plugins.vigyan.android.library)
  alias(libs.plugins.vigyan.android.hilt)
}

android { namespace = "in.synacle.vigyanlens.ai.rag" }

dependencies {
  implementation(libs.kotlinx.serialization.json)
  api(project(":core:common"))
}

dependencies { testImplementation(project(":core:testing")) }
