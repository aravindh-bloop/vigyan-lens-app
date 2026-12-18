# :feature:home

**Owner:** WORLD

**What it does:** Science Island look-around home screen. Public contract is `HomeSubject`
and the `HomeScreen(onSubjectSelected)` callback. Navigation is owned by `app`.

**Public API (`api/`):** `HomeSubject`, `HomeScreen`, `HomeViewModel` (impl package).

**Lifecycle:** `HomeScreen` registers the rotation sensor through a lifecycle observer and
unregisters on pause/dispose. Rotation updates are low-pass filtered and published at <=30 Hz;
the Canvas draws from one animation clock. No bitmaps; all art is vector Canvas code.

**Fallbacks:** `TYPE_GAME_ROTATION_VECTOR` -> `TYPE_ROTATION_VECTOR` -> drag look; a
`Motion look: on/off` toggle and a big-card subject picker provide non-motion access.

**Debug preview:** launch `HomePreviewActivity` (debug builds):
`adb shell am start -n in.synacle.vigyanlens.debug/in.synacle.vigyanlens.feature.home.preview.HomePreviewActivity --ef yaw 0.54`
(yaw: 0.54 Physics, 0.27 Chemistry, 0 Biology, -0.27 Maths, -0.54 Show and Learn). Drag also pans.

**Budgets:** see `docs/PERFORMANCE_RULES.md`.
