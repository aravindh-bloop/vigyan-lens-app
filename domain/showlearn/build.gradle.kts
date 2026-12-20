// Show & Learn service (app side): photo -> lesson model. Owner: BRAIN. See docs/CONTRACTS.md.
plugins {
  alias(libs.plugins.vigyan.android.library)
  alias(libs.plugins.vigyan.android.hilt)
  alias(libs.plugins.kotlin.serialization)
}

android { namespace = "in.synacle.vigyanlens.domain.showlearn" }

dependencies {
  api(project(":core:common"))
  api(project(":ai:router"))
  implementation(project(":ai:cloud"))
  api(project(":ai:llm"))
  api(project(":platform:speech"))
  api(libs.androidx.lifecycle.viewmodel.ktx)
  implementation(libs.kotlinx.serialization.json)
}

dependencies { testImplementation(project(":core:testing")) }
