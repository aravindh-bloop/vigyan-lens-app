# :feature:heroes

**Owner:** BRAIN (`*/measure`, specs, debug lab) / WORLD (`*/scene`).

**What it does:** The four hero experiments. Each has a spec in `content/experiments`, a BRAIN
`Measurement`, a WORLD `ArScene` and a demo-mode script.

## Pendulum (`phys-pendulum`): `pendulum/measure`
- **`PendulumAnalyzer`** (pure, preallocated; hardened in D-053):
  - PCA on the 3-axis gyro finds the swing axis; projecting onto it rejects twist about the string (reported as `twistRatio`).
  - 3 Hz low-pass; what it removes is reported as `wobbleRatio`.
  - Zero crossings with hysteresis and timestamp interpolation. Swing numbers come from the gaps (a missed crossing is inferred, outliers are dropped), and the period is a least-squares fit over the latest 10 swings.
  - A parabolic-peak cross-check; amplitude from the latest 3 peaks; `periodJitter`.
  - Limit: a twist stronger than the swing itself is not recognised (D-053).
- **`PendulumMeasurement`:**
  - Gyro at the spec's `sampleRateHz` (50), registered only between `start` and `stop`.
  - Checks (label, detail and a fix text each): swinging, enough swings, swing size (blocking), no twist, steady hanging point. Thresholds are untuned on a real swing.
  - Trial 1 = long string (MEASURE), trial 2 = short string (APPLY).
  - Results: `length`, `period`, `swings`, `shortLength`, `shortPeriod`, `periodRatio`, `gEstimate` (T = k·√L fit through the origin, g = 4π²/k²).
  - `correctChoice("length_x4")` uses content factors and the student's own exponent (D-047).
- **Demo mode:**
  - `DemoPendulumSensors` is an ideal pendulum for the typed length; it is labelled DEMO in the debug UI.
  - `PendulumDemoScript` plays a full run.
- **Tests:**
  - Period < 1 % error at 0.9–2.84 s, with phone tilt, noise, timestamp jitter and torsion.
  - Gates (wide, too few swings, still).
  - Two-trial results, g, and the prediction judgement.

## Debug lab (`debug/`, BuildConfig.DEBUG only)
A developer screen, not the student lab UI (WORLD builds that). It runs a spec through all 9 phases with real sensors or the demo signal, the on-device tutor via the router, and a text dump of SceneState.

```
adb shell am start -S -n in.synacle.vigyanlens.debug/in.synacle.vigyanlens.MainActivity --es lab_debug phys-pendulum
#   add --ez lab_demo true      to use the simulated swing
#   add --ez lab_autoplay true  to play the demo script and log every phase (logcat VL_DebugLab)
```
