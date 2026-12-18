# :ai:llm

**Owner:** BRAIN · the only module that may depend on `:third_party:gallery` (LiteRT-LM).

**What it does:** the on-device tutor and structured generator (`TutorEngine`), model files
(`ModelManager`), budgeted prompts (`PromptBuilder`), the model catalogue (`LlmModels`) and the
debug benchmark (`LlmBench`).

**Public API (`api/`):** `TutorEngine.load/unload/generate/generateStructured/cancel`,
`ModelManager.download/cancel/delete/refresh/localPath`, `PromptBuilder.build(TutorRequest)`,
`LlmModels`, `LlmBench.run`.

**Lifecycle:** the screen that needs the tutor calls `load()` (e.g. on the experiment intro);
the engine warms up, then unloads by itself after 30 s without use, on
`onTrimMemory(RUNNING_LOW+)` (includes going to the background) and at thermal SEVERE.
One generation at a time on a dedicated model thread; a new request cancels the old one.

**Budgets (PERFORMANCE_RULES §9):** system ≤ 300 tokens, snippets ≤ 500, prompt ≤ 1000; tutor
replies 60 default / 120 cap; structured JSON 384 / 768 (DECISIONS D-020); stop sequences.

**Backends:** GPU only on phones with ≥ 7.5 GB RAM and never again for a model whose GPU load
failed or took > 60 s; otherwise CPU (XNNPACK). Measured reason in DECISIONS D-022.

**Storage:** models live in internal app storage (no FUSE). LiteRT-LM writes a CPU weight cache
(~0.8× the model) next to the file on first load; `delete()` removes it too.

**Sideload (debug):** `tools/models/sideload.sh <model-id>` downloads on the PC (HF_TOKEN from
env for gated models), verifies SHA-256, pushes over USB; the app moves it into internal storage.

**Bench:** Developer tools → LLM Bench, or
`adb shell am start -S -n in.synacle.vigyanlens.debug/in.synacle.vigyanlens.MainActivity --es bench_models <id>[,<id>]`.
CSV in `Android/data/<pkg>/files/bench/`, rows in logcat tag `VL_BENCH`.
