package `in`.synacle.vigyanlens.server.providers

import kotlinx.coroutines.delay

/**
 * Scripted provider for tests and key-less local runs (FAKE_PROVIDER=true). [script] returns the
 * reply for a request or throws a [ProviderException] to simulate 429s, outages and timeouts.
 */
class FakeProvider(
  override val id: String = "fake",
  var chunkDelayMs: Long = 0,
  var script: (ProviderRequest, Int) -> String = { r, _ -> defaultReply(r) },
) : AiProvider {
  override val enabled = true
  var calls = 0
    private set
  val requests = mutableListOf<ProviderRequest>()

  override fun supports(modality: Modality) = true

  override fun model(modality: Modality) = "fake-${modality.name.lowercase()}"

  override suspend fun stream(request: ProviderRequest, onDelta: suspend (String) -> Unit): ProviderResult {
    val n = ++calls
    requests += request
    val reply = script(request, n)
    for (chunk in reply.chunked(12)) {
      if (chunkDelayMs > 0) delay(chunkDelayMs)
      onDelta(chunk)
    }
    return ProviderResult(id, model(request.modality), reply, request.user.length / 4, reply.length / 4)
  }

  companion object {
    fun defaultReply(r: ProviderRequest): String =
      when {
        !r.json -> "A pendulum swings because gravity keeps pulling the bob back to the middle."
        r.system.contains("showlearn-parts") ->
          """{"object":"table fan","parts":[{"name":"blade","role":"pushes air forward","box":[0.25,0.15,0.75,0.55]},{"name":"motor","role":"turns the blades","box":[0.55,0.45,0.7,0.58]}]}"""
        r.system.contains("showlearn-details") ->
          """{"xray":[{"id":"motor","label":"motor","shape":"cylinder","pos":[0,0,0],"size":[0.3,0.3,0.4],"motion":"spin","axis":"z"}],"steps":["Electricity reaches the motor.","The motor spins the shaft.","The blades push air."]}"""
        r.system.contains("concepts") -> """{"topic":"Light","subject":"physics","tags":["reflection","plane mirror","lens"]}"""
        else ->
          """{"title":"Light and shadows","subject":"physics","tags":["light","shadow"],"scene":"kit-diagram","hook":"Why do shadows change length?","predict":{"q":"What happens to a shadow when the torch moves closer?","choices":["Bigger","Smaller","Same"]},"setup":"Place a toy and a torch.","measure":"Move the torch and watch.","visualize":"See the light rays.","analyze":"Closer light makes a bigger shadow.","compare":"Check your guess.","apply":"Shadow puppets use this.","quiz":[{"q":"Light travels in?","options":["Straight lines","Curves","Circles"],"answer":0},{"q":"A shadow forms when light is?","options":["Blocked","Reflected","Bent"],"answer":0},{"q":"Closer torch makes the shadow?","options":["Bigger","Smaller","Vanish"],"answer":0}]}"""
      }
  }
}
