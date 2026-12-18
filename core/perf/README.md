# :core:perf

**Owner:** BRAIN (thermal, ADPF, quality tiers). WORLD renders the debug HUD from this data.

**Public API (`api/`):**
- `ThermalMonitor`:
  - The thermal status listener is always on (API 29+).
  - `getThermalHeadroom` is polled every 3 s, only between `startPolling()` and `stopPolling()`; heavy screens call these from their lifecycle.
- `QualityTierSource.tier`:
  - Tiers are HIGH / MEDIUM / LOW / CRITICAL, with knobs for fps, particles, depth, hand-tracking Hz, on-device LLM and AR effects (PERFORMANCE_RULES §13).
- `PerformanceHints.createSession(name, tids, targetNs)`:
  - ADPF hint sessions (API 31+, otherwise `null`). Report actual work durations per frame or work unit.

- `DeviceProfileProvider` (contract in core/common): detected once (RAM, ARCore availability, SoC,
  API level), stored in DataStore, `profile` StateFlow; tier rules in `DeviceTiering` (D-042).

**Tier rules (`QualityTierPolicy`):**

| Tier | When |
|---|---|
| CRITICAL | status CRITICAL or worse |
| LOW | status SEVERE |
| MEDIUM | status MODERATE, or headroom > 0.7 |
| HIGH | otherwise |

- **Worse tiers** apply at once.
- **Better tiers** come one step at a time, each after 10 s of steady better readings.
- **Hysteresis:** leaving MEDIUM for HIGH needs headroom ≤ 0.6, so the tier does not flap.

**ADPF and the LLM:** LiteRT-LM 0.21 runs decoding on its own native worker threads and does not
expose their thread ids, so an ADPF session on our Kotlin model thread would report work that
thread does not do (D-041). The render thread (WORLD) and any heavy Kotlin DSP loop should use
`PerformanceHints`.

**Fakes:** `FakeThermalMonitor`, `FakeQualityTierSource`, `FakePerformanceHints` in `core/testing`.

**Tests:** tier mapping, immediate downgrade, delayed one-step upgrades, reset on a worse reading,
headroom hysteresis.
