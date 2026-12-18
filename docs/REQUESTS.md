# Requests between BRAIN and WORLD

One row per request. The asking side adds it; the owning side answers and closes it.

| # | From | To | Request | Why | Status |
|---|---|---|---|---|---|
| R-001 | BRAIN | WORLD | Implement `ArFrameSource` (platform/camera api) in the ARCore session so CameraHub consumers get ARCore CPU images while AR is on. | One camera owner (PERFORMANCE_RULES §5); hand tracking + classifier need frames during AR. | open |
| R-002 | BRAIN | WORLD | Emit `StudentAction.Pour(fromId, toId, amountMl)` with the amount computed from pour angle x time in the Lime Water scene. | The reaction model conserves volume per vessel from these amounts. | open |
