// Result types, dispatchers, logging, DeviceProfile, JSON schema validation.
// Owner: SHARED. See docs/CONTRACTS.md and CLAUDE.md.
plugins {
  alias(libs.plugins.vigyan.android.library)
  alias(libs.plugins.vigyan.android.hilt)
}

android { namespace = "in.synacle.vigyanlens.core.common" }

dependencies {
  api(libs.kotlinx.serialization.json)
}
