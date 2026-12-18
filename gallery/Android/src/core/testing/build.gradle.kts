plugins { alias(libs.plugins.android.library) }
android {
  namespace = "in.synacle.vigyanlens.core.testing"
  compileSdk { version = release(37) { minorApiLevel = 1 } }
  defaultConfig { minSdk = 26 }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
}
dependencies {
  api(project(":ai:vision"))
  implementation(libs.kotlinx.coroutines.core)
  testImplementation(libs.junit)
}