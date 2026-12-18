# content/ (BRAIN)

Pre-written content that makes the hero experiments run with zero AI calls.

- `experiments/<id>.json` — one spec per experiment (schema: `schemas/experiment.schema.json`),
  English + Tamil for all 9 phases, choices, quiz and pre-written explanations.
- `bench/prompts.json` — fixed tutor prompts for the LLM benchmark (English + Tamil).
- `models/` — the on-device model catalogue (ids, URLs, sizes, SHA-256).
