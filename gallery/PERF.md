# Measured performance

## Step 5 build/install - 2026-12-19

:platform:ar:testDebugUnitTest, :ai:vision:testDebugUnitTest, :core:testing:testDebugUnitTest and :app:assembleDebug succeeded: 33 JVM tests, zero failures (26 prior plus 7 gesture/manipulation tests). Final debug APK: 464,030,655 bytes. Installed successfully on SM-A325F Android 13 and cold launched via ADB; am start reported TotalTime 3949 ms (single launch, not a startup benchmark). Live AR screen showed Hand interaction/Move mode controls, zero tracked planes at inspection and unsupported Depth. No matched fatal exception in the inspected latest 250 Logcat lines. Physical gesture session and Step 5 performance remain unmeasured.


## Step 4 follow-up — 2026-12-18, SM-A325F Android 13, debug

- Severe-pressure snapshot before benchmark: Android thermal status **3**, reported SKIN **45.8°C**, AP **55.7°C**, battery **37.9°C**; tracking UI showed THERMAL_PAUSED. Later moderate snapshot: status **2**, SKIN **41.3°C**. Final install snapshot: status **1**. These are device-reported sensors, not external measurements.
- Short GPU/ARCore probe with beaker placed (user confirmed simultaneous skeleton): **13.375 s** host capture, **60 inference results, all 60 hand-positive**, output **4.486 Hz** under moderate thermal limiting. Task callback latency median **73 ms**, mean **75.28 ms**, p95 **84 ms**, range **51–201 ms**. Copy+conversion median **70.20 ms**, mean **72.12 ms**, p95 **85.93 ms**, range **62.89–91.38 ms**. No matched application inference/frame errors in probe log.
- SceneView SurfaceView actual presentation timestamps: **470 unique presentations**, average interval **32.11 ms**, p95 interval **81.43 ms**, **31.14 presented FPS** across retained timestamps. **Method limitation:** this initial probe included up to 128 pre-capture ring entries; presentation span therefore differs from 13.375 s inference capture. This is a short presentation sample, not five-minute/same-window renderer performance. Script now excludes baseline entries, but that correction has not been device-retested.
- Final build APK **464,027,451 bytes**; **26 JVM tests, zero failures**.

Five-minute controlled benchmark NOT run; user requested stopping further testing after functional confirmation. Final timing-fix build has no newly measured sustained GPU, memory or renderer statistics. No battery/power/NPU-utilization claims.

| Device | Build | Date | Scenario | Measured result |
| --- | --- | --- | --- | --- |
| Build artifact | feature/ar-lab debug, Gallery 1.0.25 | 2026-12-18 | Multi-ABI debug APK | 460,188,752 bytes |
| Build artifact | feature/ar-lab Step 2 debug, Gallery 1.0.25 | 2026-12-18 | Multi-ABI debug APK | 464,012,648 bytes |
| Build artifact | feature/ar-lab Step 3 debug | 2026-12-18 | Multi-ABI debug APK | 464,021,524 bytes |
| SM-A325F Android 13 | Step 4 optimized debug | 2026-12-18 | ARCore CPU, one hand, Logcat samples 22:58:40–22:58:46 | Callback latency 151–221 ms; copy+conversion 59.0–82.9 ms; per-result cadence 3.12–4.26 Hz |
| SM-A325F Android 13 | Step 4 optimized debug | 2026-12-18 | ARCore GPU, one hand, Logcat samples 22:59:11–22:59:13 | Callback latency 41–66 ms; copy+conversion 58.9–77.1 ms; per-result cadence 6.41–9.26 Hz |
| SM-A325F Android 13 | Step 4 debug | 2026-12-18 | GPU snapshot approximately 22:59:14 | PSS 623,686 KiB; RSS 782,344 KiB; thermal status 1 |
| SM-A325F Android 13 | Step 4 overlay-fix debug | 2026-12-18 | Explicit CameraX overlay GPU, no hands, samples 23:04:49–23:04:50 | Callback latency 53–76 ms; copy+conversion 58.4–81.5 ms; per-result cadence 5.85–8.06 Hz |
| Build artifact | Step 4 overlay-fix debug | 2026-12-18 | Multi-ABI APK, task provisioned separately | 464,027,451 bytes |

Step 4 ranges are short Logcat samples, not sustained benchmark averages. Callback latency excludes separately reported copy/conversion and includes scheduling. Output cadence is not renderer FPS. No battery, NPU utilization, Filament FPS or production APK compliance measured.

Compact-panel follow-up (2026-12-19): :app:assembleDebug passed; APK 464034987 bytes installed successfully on A32 and cold launched. No new inference/performance measurement or test rerun for this UI-only change. Final on-screen compact-panel inspection deferred because the phone switched to a different app during navigation; no visual verification claim.

Grip-feedback follow-up 2026-12-19: app debug build and all 16 AR JVM tests passed; APK 464036991 bytes installed successfully on SM-A325F through ADB. New visual/haptic cues not physically verified; no new performance measurements.

## Step 6 build results - 2026-12-19

Final debug APK: 464044774 bytes. 38 JVM tests passed across domain/laboratory, platform/ar, ai/vision and core/testing. No new runtime FPS, latency, memory or thermal measurements: device system/lock screen blocked sandbox interaction at this point. No physical liquid/stream or gesture-pouring verification claim.

Step 6 corrected build APK 464044774 bytes. SM-A325F native sandbox snapshot: TOTAL PSS 651700 KiB, TOTAL RSS 817200 KiB, thermal status 1. Single snapshot, not sustained compliance; hand-toggle state was not synchronized with collection. Earlier native liquid initialization caused SIGABRT; corrected route opened without that startup abort in the inspected sample. Renderer FPS and liquid/hand interaction timings remain unmeasured.

Direct-target/aiming-cursor build passed and installed successfully on A32; APK 464044774 bytes. 31 AR/vision regression tests passed. No fresh interaction-latency or targeting-accuracy measurement; physical multi-vessel check requested.

Liquid visibility fix: final build/install succeeded, 22 laboratory/AR tests passed, APK 464047698 bytes. Overlay 10 mL fill reading and visible blue liquid layer confirmed through device screenshot. Subsequent reaction probe was not controlled: selected slot and quantities changed during capture, so no milky/clear or bubble success claim from that probe. Requested untouched-phone interval before further testing. No new performance metrics.

Controlled post-fix A32 overlay verification completed with phone untouched: placed one beaker, added exactly 10.0 mL; volume/spill stayed 10.0/0.0 through four 0.05 mmol CO2 test doses. Turbidity readings were 0.00 -> 0.50 -> 1.00 -> 0.50 -> 0.00. Screenshot inspection confirmed distinguishable blue liquid, white milky layer and small gas-bubble dots. Native AR appearance, larger fill/tilt, multi-vessel chemistry and sustained performance are not verified by this overlay probe. 22 laboratory/AR tests passed and final build installed. Left the filled beaker in overlay with controls collapsed for user inspection.
