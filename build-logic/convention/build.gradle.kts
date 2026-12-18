plugins { `kotlin-dsl` }

group = "in.synacle.vigyanlens.buildlogic"

java {
  sourceCompatibility = JavaVersion.VERSION_17
  targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
  compileOnly(libs.android.gradlePlugin)
  compileOnly(libs.kotlin.gradlePlugin)
  compileOnly(libs.compose.gradlePlugin)
  compileOnly(libs.ksp.gradlePlugin)
}

gradlePlugin {
  plugins {
    register("androidApplication") {
      id = "vigyan.android.application"
      implementationClass = "AndroidApplicationConventionPlugin"
    }
    register("androidLibrary") {
      id = "vigyan.android.library"
      implementationClass = "AndroidLibraryConventionPlugin"
    }
    register("androidCompose") {
      id = "vigyan.android.compose"
      implementationClass = "AndroidComposeConventionPlugin"
    }
    register("androidHilt") {
      id = "vigyan.android.hilt"
      implementationClass = "AndroidHiltConventionPlugin"
    }
    register("jvmLibrary") {
      id = "vigyan.jvm.library"
      implementationClass = "JvmLibraryConventionPlugin"
    }
  }
}
