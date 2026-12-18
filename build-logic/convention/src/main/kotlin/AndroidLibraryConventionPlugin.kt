import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

/**
 * Every Android library module: compileSdk/minSdk from the catalog, Java/Kotlin 17,
 * JVM unit tests with Android stubs returning defaults, lint, coroutines.
 */
class AndroidLibraryConventionPlugin : Plugin<Project> {
  override fun apply(target: Project) {
    with(target) {
      pluginManager.apply("com.android.library")
      extensions.configure<LibraryExtension> {
        compileSdk = libs.int("compileSdk")
        defaultConfig {
          minSdk = libs.int("minSdk")
          testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
          consumerProguardFiles("consumer-rules.pro")
        }
        compileOptions {
          sourceCompatibility = JavaVersion.VERSION_17
          targetCompatibility = JavaVersion.VERSION_17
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
