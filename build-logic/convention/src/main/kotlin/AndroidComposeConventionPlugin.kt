import com.android.build.api.dsl.CommonExtension
import org.gradle.api.Plugin
import org.gradle.api.Project

/** Adds Jetpack Compose (compiler plugin, BOM, material3, tooling) to an Android module. */
class AndroidComposeConventionPlugin : Plugin<Project> {
  override fun apply(target: Project) {
    with(target) {
      pluginManager.apply("org.jetbrains.kotlin.plugin.compose")
      val android = extensions.getByName("android") as CommonExtension
      android.buildFeatures.compose = true
      val bom = dependencies.platform(libs.lib("androidx-compose-bom"))
      dependencies.add("implementation", bom)
      dependencies.add("implementation", libs.lib("androidx-compose-ui"))
      dependencies.add("implementation", libs.lib("androidx-compose-ui-graphics"))
      dependencies.add("implementation", libs.lib("androidx-compose-material3"))
      dependencies.add("implementation", libs.lib("androidx-compose-ui-tooling-preview"))
      dependencies.add("implementation", libs.lib("androidx-lifecycle-runtime-compose"))
      dependencies.add("debugImplementation", libs.lib("androidx-compose-ui-tooling"))
    }
  }
}
