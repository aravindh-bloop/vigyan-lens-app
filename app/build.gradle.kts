import java.net.URI
import java.security.MessageDigest
import java.util.Properties

// Entry point, navigation and DI wiring only. Owner: SHARED.
plugins {
  alias(libs.plugins.vigyan.android.application)
  alias(libs.plugins.vigyan.android.compose)
  alias(libs.plugins.vigyan.android.hilt)
}

// Two small MediaPipe models ship inside the APK so hand tracking and the Show & Learn fan spotter work on a fresh install. They are fetched at
// build time (checked by SHA-256, cached under the Gradle user home), never committed. The 2.5 GB language model is downloaded by the user.
val visionModels = listOf(
  Triple("hand_landmarker.task", "https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/1/hand_landmarker.task", "fbc2a30080c3c557093b5ddfc334698132eb341044ccee322ccf8bcf3607cde1"),
  Triple("efficientnet_lite0.tflite", "https://storage.googleapis.com/mediapipe-models/image_classifier/efficientnet_lite0/float32/1/efficientnet_lite0.tflite", "6c7ab0a6e5dcbf38a8c33b960996a55a3b4300b36a018c4545801de3a3c8bde0"),
)
val visionAssetsDir = layout.buildDirectory.dir("generated/visionAssets").get().asFile
val fetchVisionModels = tasks.register("fetchVisionModels") {
  val out = layout.buildDirectory.dir("generated/visionAssets")
  val cache = File(gradle.gradleUserHomeDir, "vigyan-models")
  outputs.dir(out)
  doLast {
    fun sha(f: File) = MessageDigest.getInstance("SHA-256").let { d -> f.inputStream().use { s -> val b = ByteArray(1 shl 16); while (true) { val n = s.read(b); if (n < 0) break; d.update(b, 0, n) } }; d.digest().joinToString("") { "%02x".format(it) } }
    cache.mkdirs()
    val dir = out.get().asFile.resolve("vision").also { it.mkdirs() }
    for ((name, url, hash) in visionModels) {
      val cached = File(cache, name)
      if (!cached.isFile || sha(cached) != hash) {
        logger.lifecycle("Downloading $name")
        val tmp = File(cache, "$name.part")
        URI(url).toURL().openStream().use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
        check(sha(tmp) == hash) { "SHA-256 mismatch for $name" }
        tmp.renameTo(cached)
      }
      cached.copyTo(File(dir, name), overwrite = true)
    }
  }
}

android {
  namespace = "in.synacle.vigyanlens"

  defaultConfig {
    applicationId = "in.synacle.vigyanlens"
    versionCode = 1
    versionName = "0.1.0"
    // Our server. No API keys ever live in the app; the server holds them. Empty = cloud off
    // (release until a deploy target is chosen).
    // Public URL of our server (holds the AI keys; the app never does). Set `vigyan.serverUrl` in gradle.properties or with -Pvigyan.serverUrl=...
    buildConfigField("String", "SERVER_BASE_URL", "\"${providers.gradleProperty("vigyan.serverUrl").getOrElse("")}\"")
  }

  buildFeatures { buildConfig = true }

  // Release signing. The key never lives in the repo: point VIGYAN_KEYSTORE_PROPERTIES at a file with storeFile, storePassword, keyAlias and
  // keyPassword (default ~/.vigyan-release/keystore.properties). Without it (CI, a fresh clone) the release build is signed with the debug key,
  // so `./gradlew assembleRelease` still works for anyone; only a key holder can publish an update.
  val keystoreProps = Properties().also { props ->
    val f = file(System.getenv("VIGYAN_KEYSTORE_PROPERTIES") ?: "${System.getProperty("user.home")}/.vigyan-release/keystore.properties")
    if (f.isFile) f.inputStream().use { props.load(it) }
  }
  signingConfigs {
    if (keystoreProps.containsKey("storeFile")) {
      create("release") {
        storeFile = file(keystoreProps.getProperty("storeFile"))
        storePassword = keystoreProps.getProperty("storePassword")
        keyAlias = keystoreProps.getProperty("keyAlias")
        keyPassword = keystoreProps.getProperty("keyPassword")
      }
    }
  }

  buildTypes {
    getByName("debug") {
      applicationIdSuffix = ".debug"
      // Local server through `adb reverse tcp:8080 tcp:8080` (cleartext allowed for localhost only).
      buildConfigField("String", "SERVER_BASE_URL", "\"http://127.0.0.1:8080\"")
    }
    getByName("release") {
      signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
    }
    // Release-like build for Macrobenchmark (non-debuggable, debug-signed).
    create("benchmark") {
      initWith(getByName("release"))
      signingConfig = signingConfigs.getByName("debug")
      matchingFallbacks += listOf("release")
      isDebuggable = false
      proguardFiles("benchmark-rules.pro")
    }
  }
  packaging { jniLibs { pickFirsts.add("**/liblitertlm_jni.so") } }

  // content/ (specs, schemas, bench prompts) ships as assets; our synthetic test images only in
  // debug builds (LLM bench).
  sourceSets {
    getByName("main") { assets.srcDir(rootProject.file("content")); assets.srcDir(visionAssetsDir) }
    getByName("debug") { assets.srcDir(rootProject.file("tools/test-images")) }
  }
  androidResources { ignoreAssetsPatterns += listOf("!*.py", "!README.md"); noCompress += listOf("task", "tflite") }
}

dependencies {
  implementation(project(":core:common"))
  implementation(project(":core:designsystem"))
  implementation(project(":core:perf"))
  implementation(project(":platform:camera"))
  implementation(project(":platform:sensors"))
  implementation(project(":platform:ar"))
  implementation(project(":platform:assets"))
  implementation(project(":platform:speech"))
  implementation(project(":ai:llm"))
  implementation(project(":ai:vision"))
  implementation(project(":ai:rag"))
  implementation(project(":ai:cloud"))
  implementation(project(":ai:router"))
  implementation(project(":domain:experiments"))
  implementation(project(":domain:showlearn"))
  implementation(project(":feature:home"))
  implementation(project(":feature:lab"))
  implementation(project(":feature:heroes"))
  implementation(project(":feature:showlearn"))
  implementation(project(":feature:scan"))

  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.hilt.navigation.compose)
  implementation(libs.androidx.profileinstaller)
}

// Every variant needs the vision models in its assets.
tasks.configureEach { if ((name.startsWith("merge") && name.endsWith("Assets")) || name.contains("lint", ignoreCase = true) || name.contains("Lint")) dependsOn(fetchVisionModels) }
