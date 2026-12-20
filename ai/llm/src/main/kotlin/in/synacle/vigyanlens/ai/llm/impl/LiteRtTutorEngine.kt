package `in`.synacle.vigyanlens.ai.llm.impl

import android.content.ComponentCallbacks2
import android.graphics.Bitmap
import android.util.Log
import `in`.synacle.vigyanlens.ai.llm.api.GenerationStats
import `in`.synacle.vigyanlens.ai.llm.api.LlmBackend
import `in`.synacle.vigyanlens.ai.llm.api.LlmException
import `in`.synacle.vigyanlens.ai.llm.api.LlmLoadState
import `in`.synacle.vigyanlens.ai.llm.api.LlmModel
import `in`.synacle.vigyanlens.ai.llm.api.ModelManager
import `in`.synacle.vigyanlens.ai.llm.api.TutorEngine
import `in`.synacle.vigyanlens.core.common.api.AppDispatchers
import `in`.synacle.vigyanlens.core.common.api.AppError
import `in`.synacle.vigyanlens.core.common.api.DedicatedDispatcher
import `in`.synacle.vigyanlens.core.common.api.MonotonicClock
import `in`.synacle.vigyanlens.core.common.api.Outcome
import `in`.synacle.vigyanlens.core.perf.api.ThermalMonitor
import `in`.synacle.vigyanlens.core.perf.api.ThermalStatus
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Load timings of the current model, for the bench (internal; not part of the contract). */
internal data class LoadTimings(val loadMs: Long, val warmupMs: Long, val backend: LlmBackend)

internal data class EngineConfig(
  val idleUnloadMs: Long = 30_000,
  /** After the last [TutorEngine.hold] closes: long enough to move between lab screens. */
  val releaseGraceMs: Long = 3_000,
  val maxContextTokens: Int = 2048,
  val maxContextTokensWithImage: Int = 3072,
  val stopDrainTimeoutMs: Long = 3_000,
)

/**
 * [TutorEngine] over LiteRT-LM (PERFORMANCE_RULES.md §8–9):
 * - one generation at a time: a new request (or [cancel]) stops the running one, which then
 *   completes normally; native calls never overlap (mutex + one dedicated model thread);
 * - warm-up inference after load; GPU first, CPU fallback;
 * - tutor replies capped at 120 tokens, structured at 768, plus stop sequences;
 * - stays loaded while any [hold] is open; unloads [EngineConfig.releaseGraceMs] after the last
 *   hold closes, after [EngineConfig.idleUnloadMs] idle when never held, on
 *   `onTrimMemory(RUNNING_LOW+)`, and when thermal status reaches SEVERE (D-033).
 *
 * Callers pass the user part of a [PromptBuilder] prompt; the engine applies the fixed system
 * prefix itself. LiteRT-LM keeps history per conversation, so each turn starts a fresh
 * conversation with that prefix (turns stay independent; see DECISIONS D-022).
 *
 * Tokens are counted as streamed chunks: LiteRT-LM emits one chunk per decoded token.
 */
@Singleton
internal class LiteRtTutorEngine
@Inject
constructor(
  private val runtime: LlmRuntime,
  private val modelManager: ModelManager,
  private val backends: BackendPolicy,
  private val dispatchers: AppDispatchers,
  private val clock: MonotonicClock,
  thermal: ThermalMonitor,
  memory: MemoryPressure,
) : TutorEngine {
  internal var config = EngineConfig()
  private val scope = CoroutineScope(SupervisorJob() + dispatchers.default)

  private val _state = MutableStateFlow<LlmLoadState>(LlmLoadState.Unloaded)
  override val state: StateFlow<LlmLoadState> = _state
  override val isLoaded: Boolean
    get() = _state.value is LlmLoadState.Loaded

  private val _lastStats = MutableStateFlow<GenerationStats?>(null)
  override val lastStats: StateFlow<GenerationStats?> = _lastStats

  @Volatile internal var lastLoadTimings: LoadTimings? = null
    private set

  private val lifecycle = Mutex() // serialises load / unload / generation
  private val generationIds = AtomicLong(0)
  @Volatile private var running = false
  private var modelThread: DedicatedDispatcher? = null
  private var idleJob: Job? = null
  private val holders = AtomicInteger(0)

  init {
    scope.launch {
      thermal.state.collect { s ->
        if (s.status.atLeast(ThermalStatus.CRITICAL) && isLoaded) {
          Log.i(TAG, "thermal ${s.status}: unloading")
          cancel()
          unload()
        }
      }
    }
    scope.launch {
      memory.trimLevels.collect { level ->
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW && isLoaded) {
          Log.i(TAG, "onTrimMemory($level): unloading")
          cancel()
          unload()
        }
      }
    }
  }

  override suspend fun load(model: LlmModel): Outcome<Unit> {
    val current = _state.value
    if (current is LlmLoadState.Loaded && current.model.id == model.id) {
      touch()
      return Outcome.Unit
    }
    cancel()
    return lifecycle.withLock {
      if (isLoaded) unloadLocked()
      val path =
        modelManager.localPath(model.id)
          ?: return@withLock fail(model, AppError.Unavailable("model ${model.id} is not downloaded"))
      _state.value = LlmLoadState.Loading(model)
      val thread = dispatchers.dedicated("llm-${model.id}")
      modelThread = thread
      val ctx = if (model.supportsImage) config.maxContextTokensWithImage else config.maxContextTokens
      var t0 = clock.nowMillis()
      var backend = LlmBackend.CPU
      var error: String? = "no backend"
      for (candidate in backends.order(model)) {
        backend = candidate
        t0 = clock.nowMillis()
        error = withContext(thread.dispatcher) { runtime.load(path, candidate, model.supportsImage, ctx) }
        backends.report(model, candidate, ok = error == null, loadMs = clock.nowMillis() - t0)
        if (error == null) break
        Log.w(TAG, "$candidate load failed ($error); trying the next backend")
      }
      if (error != null) {
        thread.close()
        modelThread = null
        return@withLock fail(model, AppError.Unavailable(error))
      }
      val loadMs = clock.nowMillis() - t0
      val w0 = clock.nowMillis()
      warmUp(thread)
      val warmupMs = clock.nowMillis() - w0
      lastLoadTimings = LoadTimings(loadMs, warmupMs, backend)
      _state.value = LlmLoadState.Loaded(model, backend, loadMs)
      touchLocked()
      Outcome.Unit
    }
  }

  private fun fail(model: LlmModel, error: AppError): Outcome<Unit> {
    _state.value = LlmLoadState.Failed(model, error)
    return Outcome.Err(error)
  }

  /** One tiny inference so the first real request does not pay one-time init costs. */
  private suspend fun warmUp(thread: DedicatedDispatcher) {
    val done = Channel<Unit>(1)
    withContext(thread.dispatcher) {
      // Prefill both fixed prefixes once (D-032); later turns start from copies of them.
      runtime.usePrefix(DefaultPromptBuilder.STRUCTURED_SYSTEM, structured = true)
      runtime.usePrefix(DefaultPromptBuilder.SYSTEM, structured = false)
      runtime.send(
        "Hi",
        null,
        1,
        null,
        object : LlmRuntime.Listener {
          override fun onChunk(text: String) {}

          override fun onDone() {
            done.trySend(Unit)
          }

          override fun onError(message: String) {
            done.trySend(Unit)
          }
        },
      )
    }
    withTimeoutOrNull(WARMUP_TIMEOUT_MS) { done.receive() } ?: runtime.stop()
  }

  override suspend fun unload() {
    cancel()
    lifecycle.withLock { unloadLocked() }
  }

  private suspend fun unloadLocked() {
    idleJob?.cancel()
    val thread = modelThread ?: run {
      _state.value = LlmLoadState.Unloaded
      return
    }
    withContext(thread.dispatcher) { runtime.unload() }
    thread.close()
    modelThread = null
    _state.value = LlmLoadState.Unloaded
  }

  override fun generate(prompt: String, maxTokens: Int): Flow<String> =
    run(prompt, null, null, maxTokens.coerceIn(1, TutorEngine.MAX_TOKENS_CAP), DefaultPromptBuilder.SYSTEM, StopSequenceFilter.TUTOR)

  override fun generateStructured(prompt: String, jsonSchema: String, image: Bitmap?, maxTokens: Int): Flow<String> =
    run(
      prompt,
      image,
      jsonSchema,
      maxTokens.coerceIn(1, TutorEngine.STRUCTURED_MAX_TOKENS_CAP),
      DefaultPromptBuilder.STRUCTURED_SYSTEM,
      StopSequenceFilter.STRUCTURED,
    )

  override fun hold(owner: String): AutoCloseable {
    val n = holders.incrementAndGet()
    Log.i(TAG, "hold by $owner ($n open)")
    touch()
    val closed = AtomicBoolean(false)
    return AutoCloseable {
      if (closed.compareAndSet(false, true)) {
        val left = holders.decrementAndGet()
        Log.i(TAG, "release by $owner ($left open)")
        if (left == 0) touch(config.releaseGraceMs)
      }
    }
  }

  override fun cancel() {
    generationIds.incrementAndGet()
    if (running) runtime.stop()
  }

  private sealed interface Event {
    class Chunk(val text: String) : Event

    data object Done : Event

    class Error(val message: String) : Event
  }

  private fun run(
    text: String,
    image: Bitmap?,
    schema: String?,
    cap: Int,
    system: String,
    stops: List<String>,
  ): Flow<String> = flow {
    // Single flight: claim an id and stop whatever is running; it completes normally.
    val myId = generationIds.incrementAndGet()
    if (running) runtime.stop()
    lifecycle.withLock {
      if (myId != generationIds.get()) return@withLock // superseded while waiting
      val thread = modelThread
      val loaded = _state.value as? LlmLoadState.Loaded
      if (thread == null || loaded == null) throw LlmException(AppError.Unavailable("no model loaded"))
      if (image != null && !loaded.model.supportsImage) {
        throw LlmException(AppError.Invalid("${loaded.model.id} does not accept images"))
      }
      idleJob?.cancel()
      val events = Channel<Event>(Channel.UNLIMITED)
      val filter = StopSequenceFilter(stops)
      var chunks = 0
      var firstAt = 0L
      var lastAt = 0L
      var finished = false
      var cancelled = false
      val t0 = clock.nowMillis()
      running = true
      try {
        withContext(thread.dispatcher) {
          runtime.usePrefix(system, structured = schema != null)
          runtime.send(
            text,
            image,
            cap,
            schema,
            object : LlmRuntime.Listener {
              override fun onChunk(text: String) {
                events.trySend(Event.Chunk(text))
              }

              override fun onDone() {
                events.trySend(Event.Done)
              }

              override fun onError(message: String) {
                events.trySend(Event.Error(message))
              }
            },
          )
        }
        loop@ for (ev in events) {
          when (ev) {
            is Event.Chunk -> {
              if (chunks == 0) firstAt = clock.nowMillis()
              lastAt = clock.nowMillis()
              chunks++
              val out = filter.accept(ev.text)
              if (out.isNotEmpty()) emit(out)
              if (filter.stopped || chunks >= cap || myId != generationIds.get()) {
                cancelled = myId != generationIds.get()
                runtime.stop()
              }
            }
            Event.Done -> {
              finished = true
              break@loop
            }
            is Event.Error -> {
              finished = true
              throw LlmException(AppError.Unknown(ev.message))
            }
          }
        }
        val rest = filter.flush()
        if (rest.isNotEmpty() && !cancelled) emit(rest)
      } catch (e: CancellationException) {
        cancelled = true
        throw e
      } finally {
        if (!finished) {
          // Collector cancelled or failed: stop native work and wait for its end callback so the
          // next request never races a running native generation.
          withContext(NonCancellable) {
            runtime.stop()
            withTimeoutOrNull(config.stopDrainTimeoutMs) {
              for (ev in events) if (ev !is Event.Chunk) break
            }
          }
        }
        running = false
        val total = clock.nowMillis() - t0
        val decodeMs = (lastAt - firstAt).coerceAtLeast(1)
        _lastStats.value =
          GenerationStats(
            promptChars = text.length,
            outputTokens = chunks,
            timeToFirstTokenMs = if (chunks > 0) firstAt - t0 else total,
            totalMs = total,
            tokensPerSecond = if (chunks > 1) (chunks - 1) * 1000.0 / decodeMs else 0.0,
            cancelled = cancelled || myId != generationIds.get(),
          )
        touchLocked()
      }
    }
  }

  private fun touch(afterMs: Long = config.idleUnloadMs) {
    scope.launch { lifecycle.withLock { touchLocked(afterMs) } }
  }

  /** Restarts the unload timer, or stops it while a hold is open. Caller holds [lifecycle]. */
  private fun touchLocked(afterMs: Long = config.idleUnloadMs) {
    idleJob?.cancel()
    idleJob = null
    if (holders.get() > 0 || !isLoaded) return
    idleJob =
      scope.launch {
        delay(afterMs)
        lifecycle.withLock {
          idleJob = null // unloadLocked() cancels idleJob; that must not be this coroutine
          if (!running && holders.get() == 0) {
            Log.i(TAG, "unused for $afterMs ms: unloading")
            unloadLocked()
          }
        }
      }
  }

  companion object {
    private const val TAG = "VL_TutorEngine"
    private const val WARMUP_TIMEOUT_MS = 30_000L
  }
}
