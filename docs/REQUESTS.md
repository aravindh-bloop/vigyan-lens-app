# Requests between BRAIN and WORLD

One row per request. The asking side adds it; the owning side answers and closes it.

| # | From | To | Request | Why | Status |
|---|---|---|---|---|---|
| R-001 | BRAIN | WORLD | Implement `ArFrameSource` (platform/camera api) in the ARCore session so CameraHub consumers get ARCore CPU images while AR is on. | One camera owner (PERFORMANCE_RULES §5); hand tracking + classifier need frames during AR. | open |
| R-002 | BRAIN | WORLD | Emit `StudentAction.Pour(fromId, toId, amountMl)` with the amount computed from pour angle x time in the Lime Water scene. | The reaction model conserves volume per vessel from these amounts. | open |
| R-003 | BRAIN | WORLD | Settings toggle "Use cloud for better answers" (default off) bound to `AiSettings` (ai/router api); show the current router target in the debug HUD from `AiRouter.lastDecision`. | On-device-first priority: cloud is opt-in. | open |
| R-004 | BRAIN | WORLD | Generic AR kit scenes for planned lessons: `kit-bench`, `kit-particles`, `kit-forces`, `kit-circuit`, `kit-graph`, `kit-diagram` (ids in `content/schemas/lesson-plan.schema.json`). | Planned lessons (Phase 4) reference these scene ids. | open |
| R-005 | BRAIN | WORLD | Render Show & Learn from `showlearn-parts` (labels at normalised boxes) and `showlearn-details` (flat X-ray shapes, steps) JSON; both are bounded by schema. | On-device Show & Learn returns exactly these shapes. | open |
