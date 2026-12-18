// Asset packs: manifest, resumable download, SHA-256 check, cache.
// Owner: WORLD. See docs/CONTRACTS.md and CLAUDE.md.
plugins {
  alias(libs.plugins.vigyan.android.library)
  alias(libs.plugins.vigyan.android.hilt)
}

android { namespace = "in.synacle.vigyanlens.platform.assets" }

dependencies {
  api(project(":core:common"))
}
