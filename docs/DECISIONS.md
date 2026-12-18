# Decisions log

Numbered, append-only. Every decision, assumption about the WORLD half, deviation from
`MASTER.md` / `PERFORMANCE_RULES.md`, and new dependency (with size and reason) goes here.

| # | Date | Area | Decision | Why |
|---|---|---|---|---|
| D-001 | 2026-12-18 | git | Gallery imported at upstream `8f9a716b` as the first commit of an orphan `main`. Upstream history kept on remote `upstream` (local branch `upstream-main`). | Our history starts at the import, so every later commit is ours and readable by judges; upstream diffs stay possible (`git diff upstream-main`). |
| D-002 | 2026-12-18 | docs | `docs/MASTER.md` is a text extraction of `docs/MASTER.pdf`; the PDF is authoritative. | The source was delivered as a PDF; agents need a greppable copy. |
| D-003 | 2026-12-18 | device | Development phone: Redmi Note 12 (`23027RAD4I`, Snapdragon 685 / SM6225, 5.5 GB usable RAM, Android 15 / API 35) → **MID tier** by MASTER's table. | Read via `adb getprop` and `/proc/meminfo`. |
