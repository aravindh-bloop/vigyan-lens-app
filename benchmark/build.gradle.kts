// Macrobenchmarks (cold start, opening each hero, AR scenes) + Baseline Profile generator.
// Owner: BRAIN. Runs on a real phone: ./gradlew :benchmark:connectedBenchmarkAndroidTest
import com.android.build.api.dsl.TestExtension

plugins { alias(libs.plugins.android.test) }

extensions.configure<TestExtension> {
  namespace = "in.synacle.vigyanlens.benchmark"
  compileSdk = libs.versions.compileSdk.get().toInt()
  defaultConfig {
    minSdk = 28
    targetSdk = libs.versions.targetSdk.get().toInt()
    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  buildTypes {
    create("benchmark") {
      isDebuggable = true
      signingConfig = signingConfigs.getByName("debug")
      matchingFallbacks += listOf("release")
    }
  }
  targetProjectPath = ":app"
  experimentalProperties["android.experimental.self-instrumenting"] = true
}

dependencies {
  implementation(libs.androidx.benchmark.macro.junit4)
  implementation(libs.androidx.test.ext.junit)
  implementation(libs.androidx.test.runner)
  implementation(libs.androidx.test.uiautomator)
}
