// Entry point, navigation and DI wiring only. Owner: SHARED.
plugins {
  alias(libs.plugins.vigyan.android.application)
  alias(libs.plugins.vigyan.android.compose)
  alias(libs.plugins.vigyan.android.hilt)
}

android {
  namespace = "in.synacle.vigyanlens"

  defaultConfig {
    applicationId = "in.synacle.vigyanlens"
    versionCode = 1
    versionName = "0.1.0"
    // Our server. No API keys ever live in the app; the server holds them. Empty = cloud off
    // (release until a deploy target is chosen).
    buildConfigField("String", "SERVER_BASE_URL", "\"\"")
  }

  buildFeatures { buildConfig = true }

  buildTypes {
    getByName("debug") {
      applicationIdSuffix = ".debug"
      // Local server through `adb reverse tcp:8080 tcp:8080` (cleartext allowed for localhost only).
      buildConfigField("String", "SERVER_BASE_URL", "\"http://127.0.0.1:8080\"")
    }
    // Release-like build for Macrobenchmark (non-debuggable, debug-signed).
    create("benchmark") {
      initWith(getByName("release"))
      signingConfig = signingConfigs.getByName("debug")
      matchingFallbacks += listOf("release")
      isDebuggable = false
      proguardFiles("benchmark-rules.pro")
    }
  }
  packaging { jniLibs { pickFirsts.add("**/liblitertlm_jni.so") } }

  // content/ (specs, schemas, bench prompts) ships as assets; our synthetic test images only in
  // debug builds (LLM bench).
  sourceSets {
    getByName("main") { assets.srcDir(rootProject.file("content")) }
    getByName("debug") { assets.srcDir(rootProject.file("tools/test-images")) }
  }
  androidResources { ignoreAssetsPatterns += listOf("!*.py", "!README.md") }
}

dependencies {
  implementation(project(":core:common"))
  implementation(project(":core:designsystem"))
  implementation(project(":core:perf"))
  implementation(project(":platform:camera"))
  implementation(project(":platform:sensors"))
  implementation(project(":platform:ar"))
  implementation(project(":platform:assets"))
  implementation(project(":platform:speech"))
  implementation(project(":ai:llm"))
  implementation(project(":ai:vision"))
  implementation(project(":ai:rag"))
  implementation(project(":ai:cloud"))
  implementation(project(":ai:router"))
  implementation(project(":domain:experiments"))
  implementation(project(":domain:showlearn"))
  implementation(project(":feature:home"))
  implementation(project(":feature:lab"))
  implementation(project(":feature:heroes"))
  implementation(project(":feature:showlearn"))
  implementation(project(":feature:scan"))

  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.hilt.navigation.compose)
  implementation(libs.androidx.profileinstaller)
}
