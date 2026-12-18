// AiRouter: decides device vs cloud vs pre-written for each task.
// Owner: BRAIN. See docs/CONTRACTS.md and CLAUDE.md.
plugins {
  alias(libs.plugins.vigyan.android.library)
  alias(libs.plugins.vigyan.android.hilt)
}

android { namespace = "in.synacle.vigyanlens.ai.router" }

dependencies {
  api(project(":core:common"))
  implementation(project(":core:perf"))
  implementation(project(":ai:llm"))
  implementation(project(":ai:cloud"))
  implementation(libs.androidx.datastore.preferences)
}
