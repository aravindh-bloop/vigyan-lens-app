package `in`.synacle.vigyanlens.ai.llm.impl

import java.io.File
import java.security.MessageDigest

/** Size + SHA-256 checks for model files. Streams with one reused 1 MiB buffer. */
internal object FileVerifier {
  fun sha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(1 shl 20)
    file.inputStream().use { input ->
      while (true) {
        val n = input.read(buffer)
        if (n < 0) break
        digest.update(buffer, 0, n)
      }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
  }

  /** Null when the file is good; otherwise why not. A null [expectedSha] skips the hash check. */
  fun check(file: File, expectedSize: Long, expectedSha: String?): String? {
    if (!file.exists()) return "missing"
    if (file.length() != expectedSize) return "size ${file.length()} != expected $expectedSize"
    if (expectedSha != null) {
      val actual = sha256(file)
      if (!actual.equals(expectedSha, ignoreCase = true)) return "sha256 mismatch"
    }
    return null
  }
}
