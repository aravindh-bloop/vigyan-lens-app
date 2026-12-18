import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

/** The app module: arm64-v8a only, R8 full mode + resource shrinking on release. */
class AndroidApplicationConventionPlugin : Plugin<Project> {
  override fun apply(target: Project) {
    with(target) {
      pluginManager.apply("com.android.application")
      extensions.configure<ApplicationExtension> {
        compileSdk = libs.int("compileSdk")
        defaultConfig {
          minSdk = libs.int("minSdk")
          targetSdk = libs.int("targetSdk")
          testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
          ndk { abiFilters += "arm64-v8a" }
        }
        compileOptions {
          sourceCompatibility = JavaVersion.VERSION_17
          targetCompatibility = JavaVersion.VERSION_17
        }
        buildTypes {
          getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
          }
        }
        testOptions { unitTests.isReturnDefaultValues = true }
        lint {
          abortOnError = true
          checkReleaseBuilds = false
          disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
        }
      }
      configureKotlin()
      dependencies.add("implementation", libs.lib("kotlinx-coroutines-core"))
      dependencies.add("implementation", libs.lib("kotlinx-coroutines-android"))
      addUnitTestDependencies()
    }
  }
}
