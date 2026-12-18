import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

internal val Project.libs: VersionCatalog
  get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

internal fun VersionCatalog.lib(alias: String) = findLibrary(alias).get()

internal fun VersionCatalog.int(alias: String) = findVersion(alias).get().requiredVersion.toInt()

/** Same Kotlin settings for every module: JVM 17, opt-ins we use everywhere. */
internal fun Project.configureKotlin() {
  tasks.withType<KotlinCompile>().configureEach {
    compilerOptions {
      jvmTarget.set(JvmTarget.JVM_17)
      freeCompilerArgs.addAll(
        "-opt-in=kotlinx.coroutines.ExperimentalCoroutinesApi",
        "-Xskip-metadata-version-check",
      )
    }
  }
}

/** Unit-test dependencies every module gets. */
internal fun Project.addUnitTestDependencies() {
  dependencies.add("testImplementation", libs.lib("junit"))
  dependencies.add("testImplementation", libs.lib("kotlinx-coroutines-test"))
  dependencies.add("testImplementation", libs.lib("turbine"))
}
