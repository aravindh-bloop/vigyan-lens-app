# :feature:lab

**Owner:** WORLD (UI) / BRAIN (lab record export)

**What it does:** The experiment player screen. Draws one `LabUiState` for whichever phase the
lab is in and calls back into a `LabController`. No experiment logic, no number formatting and no
invented numbers live here — `docs/UI_CONTRACT.md` is the spec.

**Public API (`api/`):** `src/main/kotlin/.../feature/lab/api/` (package marker only; the screen
takes `domain.experiments.api.LabController` and `LabUiState` directly).

**Implementation (`impl/`):**
- `LabRoute(experimentId, lab)` — thin route: starts the experiment, collects `state` with
  `collectAsStateWithLifecycle()`, forwards actions.
- `LabScreen(state, live, lab)` — stateless. Header + phase progress, tutor bubble (crossfades to
  the AI line, never a spinner), steps, answer choices, number input, live graph, checks, results,
  quiz, saved card, and a Back/Retry/Next bar that honours `nextEnabled` / `nextBlockedReason`.
- `GraphCard` is the **only** place `live` is collected, so the ~15 Hz updates recompose the graph
  and nothing else. The screen keeps itself on only while `state.measuring`.

**Debug:** `src/debug/.../preview/LabPreviewActivity` opens straight at any phase with
`FakeLabViewModel` (no sensors) for screenshots:

```
adb shell am start -n in.synacle.vigyanlens.debug/in.synacle.vigyanlens.feature.lab.preview.LabPreviewActivity \
  --ei phase 5 --ei swing 1
```

`phase` = `PhaseKind` ordinal, `swing` = `FakeSwing` ordinal, `aiDelayMs` = when the personalised
line swaps in. Every number the fake produces is made up.

**Wiring:** Home → Physics shelf → `Routes.LAB` (D-051).

**Lifecycle:** Hilt scopes `LabViewModel` to the nav entry; leaving the screen clears the
controller (sensors, model hold, speech). No own state survives navigation.

**Budgets:** see `docs/PERFORMANCE_RULES.md`.