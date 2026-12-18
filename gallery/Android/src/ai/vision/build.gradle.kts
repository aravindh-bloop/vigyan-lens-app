plugins { alias(libs.plugins.android.library) }
android {
  namespace = "in.synacle.vigyanlens.ai.vision"
  compileSdk { version = release(37) { minorApiLevel = 1 } }
  defaultConfig { minSdk = 26 }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
}
dependencies {
  api(project(":core:common"))
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.tasks.vision)
  testImplementation(libs.junit)
}