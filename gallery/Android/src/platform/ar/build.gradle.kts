import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.android.library)
  alias(libs.plugins.kotlin.compose)
}

android {
  namespace = "in.synacle.vigyanlens.platform.ar"
  compileSdk { this.version = release(37) { minorApiLevel = 1 } }
  defaultConfig { minSdk = 26 }
  buildFeatures { compose = true }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
  }
}

kotlin {
  compilerOptions { jvmTarget.set(JvmTarget.JVM_21) }
}

dependencies {
  api(project(":core:common"))
  api(project(":domain:laboratory"))
  implementation(libs.arcore)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.sceneview.ar)
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.material3)
  implementation(libs.camerax.camera2)
  implementation(libs.camerax.lifecycle)
  implementation(libs.camerax.view)
  testImplementation(libs.junit)
}
