# CLAUDE.md — instructions for coding agents on VIGYAN LENS

## Read first, every session
1. `docs/MASTER.md` (product + architecture; `docs/MASTER.pdf` is authoritative).
2. `docs/PERFORMANCE_RULES.md` (binding budgets — "MUST" means no exceptions without a
   `docs/DECISIONS.md` entry).
3. `docs/CONTRACTS.md` (the interfaces between the two halves) and `docs/DECISIONS.md`.

## Ownership
| Half | Owner | Modules |
|---|---|---|
| BRAIN | Aravindh | `ai/llm`, `ai/rag`, `ai/cloud`, `ai/router`, `platform/sensors`, `platform/camera`, `platform/speech`, `domain/experiments`, `feature/scan`, `server`, `tools/`, `core/perf` (thermal part), `feature/heroes/*/measure` |
| WORLD | teammate | `platform/ar`, `platform/assets`, `ai/vision`, `feature/showlearn`, `feature/heroes/*/scene`, `feature/home`, `feature/lab` UI, `core/designsystem` |
| CONTENT | third teammate | `content/experiments/`, `content/showlearn/`, `content/bench/`, `docs/pitch/` — data only, no Kotlin; branches `feat/content-*`; guide: `docs/CONTENT_GUIDE.md` |
| SHARED | all | every `api/` contract, `core/common`, `core/testing`, `app` wiring, `third_party/gallery`, `content/schemas/` |

## Rules
- **Only edit modules owned by the person running you.** For the other side, use its `api/`
  interface and its Fake in `core/testing`. Anything you need from the other side goes in
  `docs/REQUESTS.md` (who, what, why, by when).
- **Shared contracts change only with both people agreeing**; log the change in `DECISIONS.md`.
- Module shape: public interface in `api/`, implementation `internal` in `impl/`, a Fake in
  `core/testing`, unit tests in `src/test`, a one-page `README.md`.
- No feature module imports `in.synacle.vigyanlens.gallery.*` or `com.google.ai.edge.litertlm.*`.
  Only `ai/llm` talks to the reused Gallery code.
- All maths and measurement in plain tested code, never by an AI model.
- No invented numbers. Performance figures come from a real phone and go in `docs/PERF.md` with
  device, build and date; anything unmeasured is labelled "untested on device".
- Never commit API keys, `.env`, model files or large assets. Keys live only on our server.
- Errors are values (`Outcome`), no `GlobalScope`, no `runBlocking` outside tests, no per-sample /
  per-frame allocation in hot paths, lifecycle-bound `start()`/`stop()` for anything using a
  sensor, the camera, the mic, a model or the renderer.
- Student-visible strings in resources. **English only** (no Tamil / no `values-ta`; D-037).
- Small commits, one feature or fix each, clear messages (`llm: add TutorEngine streaming with
  cancel`). Work on `feat/<half>-<thing>` branches and merge by PR with CI green.
- Log every decision, assumption about the other half, and deviation in `docs/DECISIONS.md`
  (numbered). Every new dependency gets a line there with its size and reason.

## Content
- Content is data only: the runtime loads any spec or pack that passes `tools/validate-content/validate.sh`
  (CI runs it) without code changes. Schemas in `content/schemas/` change only by agreement.

## Build
- JDK 21, Android SDK platform 37. `./gradlew assembleDebug testDebugUnitTest lint`.
- Kotlin package root is `in.synacle.vigyanlens`; `in` is a Kotlin keyword, so write
  `` package `in`.synacle.vigyanlens.x `` and `` import `in`.synacle... ``.
- Server: `./gradlew :server:run`.
