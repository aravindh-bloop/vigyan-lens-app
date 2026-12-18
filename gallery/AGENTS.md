# VIGYAN LENS engineering instructions

Before work, read [MASTER_BUILD.md](MASTER_BUILD.md), [PERFORMANCE_RULES.md](PERFORMANCE_RULES.md), [DECISIONS.md](DECISIONS.md), and [PROGRESS.md](PROGRESS.md). Inspect the checkout and preserve concurrent work. Use a dedicated feature branch.

Use native Kotlin, Compose, Coroutines/Flow, Hilt, ARCore, SceneView/Filament and MediaPipe. Keep the app as the composition root. Feature modules use domain APIs, domain uses AI/platform APIs, and those depend on core. No cross-feature imports. Each module needs an API, internal implementation, fakes, tests and a README. Use immutable StateFlow UI state, sealed events and lifecycle-bound workloads.

Current scope is reusable AR, asset packs, hand tracking, Show & Learn rendering and Lime Water Lab. Coordinate shared CameraHub and experiment API changes with their owners. The AI developer owns LiteRT-LM, models, tutoring, curriculum grounding, function calling and routing. Preserve their code, models and infrastructure. Use deterministic commands or fakes when verifying AR contracts. Validate typed, approved actions against experiment state. Keep science deterministic and independent of AI or network. Microphone input in Lime Water Lab is a simulated dose trigger only.

Use optional ARCore with an overlay fallback and one camera owner. ARCore supplies CameraHub frames when active, CameraX otherwise. Bound frame processing, close acquired images, and release workloads on exit. Keep core science usable under fallbacks.

The AR sequence is foundation, world-anchored placement, hand tracking, gestures, then Lime Water Lab through the nine-phase runtime. Stay within the requested milestone. Build and run relevant tests for implementation changes. Record device verification gaps, decisions, dependencies and progress. Only measured performance belongs in PERF.md. Preserve upstream license notices and distinguish Gallery from VIGYAN LENS work.
