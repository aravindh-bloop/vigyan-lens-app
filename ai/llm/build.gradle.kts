// TutorEngine over LiteRT-LM (wraps the reused Gallery runtime); ModelManager; PromptBuilder;
// debug LLM bench. Owner: BRAIN. The only module allowed to depend on :third_party:gallery.
plugins {
  alias(libs.plugins.vigyan.android.library)
  alias(libs.plugins.vigyan.android.hilt)
}

android { namespace = "in.synacle.vigyanlens.ai.llm" }

dependencies {
  api(project(":core:common"))
  implementation(project(":core:perf"))
  implementation(project(":third_party:gallery"))
  implementation(libs.androidx.work.runtime)
  testImplementation(project(":core:testing"))
}
