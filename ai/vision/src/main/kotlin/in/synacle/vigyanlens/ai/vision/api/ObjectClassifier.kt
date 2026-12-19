package `in`.synacle.vigyanlens.ai.vision.api

import `in`.synacle.vigyanlens.core.common.api.Outcome
import `in`.synacle.vigyanlens.platform.camera.api.Frame

data class Classification(val label: String, val score: Float)

/** Show & Learn first result: names the object when the camera is steady. Implemented by WORLD. */
interface ObjectClassifier {
  suspend fun classify(frame: Frame): Outcome<List<Classification>>
}
