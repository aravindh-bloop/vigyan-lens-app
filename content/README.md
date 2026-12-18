# content/ (CONTENT, with BRAIN owning the schemas)

Data only, no code. The app loads any file here that passes the validator, without code changes.
How to write files: [`docs/CONTENT_GUIDE.md`](../docs/CONTENT_GUIDE.md).

| Folder | What | Schema |
|---|---|---|
| `experiments/<id>.json` | One spec per experiment: 9 phases, choices, pre-written explanations, quiz | `schemas/experiment.schema.json` |
| `showlearn/<id>.json` | One offline Show & Learn pack per common object | `schemas/showlearn-pack.schema.json` |
| `bench/prompts.json` | Fixed prompts for the on-device LLM benchmark | — |
| `schemas/` | Shared JSON schemas (app, server, validator). Change only by agreement. | — |

Check everything: `tools/validate-content/validate.sh` (CI runs it on every push).
