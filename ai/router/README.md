# :ai:router

**Owner:** BRAIN

**What it does:** Decides, per AI task, whether it runs on the phone (DEVICE), on our server
(CLOUD) or from pre-written content (PREWRITTEN). These are rules, not a model. Every decision
has fallbacks that end in PREWRITTEN, so the student always gets something.

**Public API (`api/`):**
- `AiRouter`: `decide(task)`, `route(task)`, `report(...)`, `lastDecision`.
- `AiSettings.useCloudForBetterAnswers`: default off.

**Rules (`RoutingPolicy`, D-019 / D-035 / D-043):**

| Task | First choice |
|---|---|
| Built-in content | PREWRITTEN, always |
| Narration, explain result, follow-up, page concepts, lesson plan | DEVICE when the tier runs an LLM, the model is on the phone and the device is healthy |
| Object name | DEVICE (classifier) |
| Object parts / X-ray | DEVICE only on HIGH with a vision model loaded; otherwise CLOUD for objects without a pack |

- **Healthy device:** the QualityTier allows the LLM, and the battery is not at 15 % or less while unplugged.
- **Model on the phone but not loaded:** use CLOUD meanwhile if it is reachable; offline, load the model.
- **"Use cloud for better answers":** puts CLOUD first and keeps DEVICE as the fallback.
- **Offline:** never CLOUD.
- **No server configured:** release builds without a server never use CLOUD.

**Inputs:** a validated network (NetworkCallback), battery (sticky intent; no receiver, no
polling), DeviceProfile tier, QualityTier, model download/load state, the setting and the
server URL.

**Log:** every decision and report goes to logcat `VL_ROUTER` (task, target, fallbacks, reason,
latency, tokens, cost), and the last 200 entries are kept in memory.

**Fakes:** `FakeAiRouter`, `FakeAiSettings` in `core/testing`.

**Tests:** every task under every combination of online state, model loaded, tier, quality
tier and cloud setting. Covers airplane mode, low battery, thermal, LOW tier, and the HIGH-only
vision path.
