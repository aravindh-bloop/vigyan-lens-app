// TutorEngine over LiteRT-LM (wraps the reused Gallery runtime); ModelManager.
// Owner: BRAIN. See docs/CONTRACTS.md and CLAUDE.md.
plugins {
  alias(libs.plugins.vigyan.android.library)
  alias(libs.plugins.vigyan.android.hilt)
}

android { namespace = "in.synacle.vigyanlens.ai.llm" }

dependencies {
  api(project(":core:common"))
  implementation(project(":core:perf"))
  implementation(project(":third_party:gallery"))
}
