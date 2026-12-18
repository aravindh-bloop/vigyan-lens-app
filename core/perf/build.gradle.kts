// Thermal monitor, ADPF hints, quality tiers, debug HUD data, trace helpers.
// Owner: BRAIN (thermal) / WORLD (HUD rendering). See docs/CONTRACTS.md and CLAUDE.md.
plugins {
  alias(libs.plugins.vigyan.android.library)
  alias(libs.plugins.vigyan.android.hilt)
}

android { namespace = "in.synacle.vigyanlens.core.perf" }

dependencies {
  api(project(":core:common"))
}
