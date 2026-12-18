/*
 * Reused Google AI Edge Gallery code (Apache-2.0): model download manager and LiteRT-LM runtime.
 * Only ai/llm (and ai/rag for the embedder) may depend on this module. Feature modules never do.
 */
plugins {
  alias(libs.plugins.vigyan.android.library)
  alias(libs.plugins.vigyan.android.hilt)
  alias(libs.plugins.vigyan.android.compose)
  alias(libs.plugins.protobuf)
}

android {
  namespace = "in.synacle.vigyanlens.gallery"
}

dependencies {
  api(libs.litertlm)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.process)
  implementation(libs.androidx.work.runtime)
  implementation(libs.androidx.datastore)
  implementation(libs.gson)
  implementation(libs.androidx.exifinterface)
  implementation(libs.moshi.kotlin)
  implementation(libs.protobuf.javalite)
  implementation(libs.protobuf.kotlin.lite)
  implementation(libs.kotlinx.serialization.json)
}

protobuf {
  protoc { artifact = "com.google.protobuf:protoc:4.26.1" }
  generateProtoTasks {
    all().forEach { task ->
      task.builtins {
        create("java") { option("lite") }
        create("kotlin") { option("lite") }
      }
    }
  }
}
