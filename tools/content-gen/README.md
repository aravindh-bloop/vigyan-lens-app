# tools/content-gen (BRAIN, runs on the PC, never in the app)

Fills a subject template (`content/templates/<subject>.json`) from an experiment brief, section by section, through the
server's provider chain (Groq first, Gemini as backup). Keys come only from `server/.env` (git-ignored) and are never printed.

```
tools/content-gen/generate.sh --brief tools/content-gen/briefs/math-clinometer.json
tools/content-gen/generate.sh --brief ... --only glossary,practice     # redo some sections of an existing draft
tools/content-gen/generate.sh --brief ... --no-check                   # skip the second-model self-check
```

What it does: copies the fixed fields from the brief (ids, measurement, AR scene, inputs, results: never invented) -> asks for
the 9 phases and quiz -> asks for each teaching section with the exact key names from the template skeleton -> validates with
the strict validator -> defines any key term the glossary lacks -> regenerates only the failing sections once -> writes
`content/experiments/<id>.json` with `review.status = draft`. If it still fails validation the file goes to
`content/review/<id>.invalid.json` instead, so it can never break CI. A second model call re-checks every formula, unit and
worked example and writes `content/review/<id>.md` (a checklist for a human; not authoritative).

The brief: `id, version, subject, classLevel, title, summary, conceptTags, measurement?, arScene, inputs, offlineReady, results,
goals, measurements, notes` (`goals`, `measurements` and `notes` guide the model and are not copied into the lesson).
Free-tier limits: Groq and Gemini both hit rate or daily limits on long runs; re-run with `--only <section>`.
