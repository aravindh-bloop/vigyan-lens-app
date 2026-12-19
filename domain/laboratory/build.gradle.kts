// The virtual laboratory model (vessels, liquids, pouring) used by the AR lab renderer. Pure logic, no UI.
// Owner: WORLD (Mukesh's branch, imported 2026-12-19). See docs/CONTRACTS.md and CLAUDE.md.
plugins { alias(libs.plugins.vigyan.android.library) }

android { namespace = "in.synacle.vigyanlens.domain.laboratory" }

dependencies { implementation(libs.kotlinx.coroutines.core) }
