import org.gradle.api.Plugin
import org.gradle.api.Project

/**
 * Hilt via KSP. Library modules only need the runtime + compiler; the app module also gets the
 * Hilt Gradle plugin (aggregation + bytecode transform).
 */
class AndroidHiltConventionPlugin : Plugin<Project> {
  override fun apply(target: Project) {
    with(target) {
      pluginManager.apply("com.google.devtools.ksp")
      pluginManager.withPlugin("com.android.application") {
        pluginManager.apply("com.google.dagger.hilt.android")
      }
      dependencies.add("implementation", libs.lib("hilt-android"))
      dependencies.add("ksp", libs.lib("hilt-compiler"))
      dependencies.add("ksp", libs.lib("kotlin-metadata-jvm"))
    }
  }
}
