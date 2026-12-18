// Fakes for every public interface, simulated signals, synthetic hand landmarks.
// Owner: SHARED. See docs/CONTRACTS.md and CLAUDE.md.
plugins {
  alias(libs.plugins.vigyan.android.library)
}

android { namespace = "in.synacle.vigyanlens.core.testing" }

dependencies {
  api(project(":core:common"))
  api(project(":core:perf"))
  api(project(":platform:camera"))
  api(project(":platform:sensors"))
  api(project(":platform:speech"))
  api(project(":ai:llm"))
  api(project(":ai:vision"))
  api(project(":ai:rag"))
  api(project(":ai:cloud"))
  api(project(":ai:router"))
  api(project(":domain:experiments"))
  api(project(":domain:showlearn"))
}

dependencies {
  api(libs.kotlinx.coroutines.test)
  api(libs.junit)
}
