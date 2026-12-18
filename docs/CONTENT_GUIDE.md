# Content guide: writing experiment specs and Show & Learn packs

For the CONTENT owner. You write JSON files only; no code. Anything that passes the validator runs in
the app without code changes. Complete examples to copy:

- Experiment: [`content/experiments/phys-pendulum.json`](../content/experiments/phys-pendulum.json)
- Show & Learn pack: [`content/showlearn/ceiling-fan.json`](../content/showlearn/ceiling-fan.json)

Every field is described inside the schemas (`"description"`):
[`experiment.schema.json`](../content/schemas/experiment.schema.json),
[`showlearn-pack.schema.json`](../content/schemas/showlearn-pack.schema.json).

## Workflow

1. `git checkout main && git pull`, then `git checkout -b feat/content-<thing>`.
2. Copy an example, rename it to the new id (`content/experiments/<id>.json` or
   `content/showlearn/<id>.json`; the file name must equal the `"id"`).
3. Write it, then run the validator (below) until it says `content OK`.
4. Commit (one file or one fix per commit, e.g. `content: add bicycle Show & Learn pack`), push,
   open a PR titled `content: ...`. CI runs the validator again; merge only when it is green.

## Run the validator

```bash
tools/validate-content/validate.sh
```

Success prints `content OK: N files valid`. Otherwise one line per problem:

```
content/experiments/phys-pendulum.json: $.phases[5].tutor: placeholder {perod} is not a declared result (add it to $.results or fix the spelling)
content/showlearn/ceiling-fan.json: $.quiz[0].answer: is 3 but there are only 3 options (answers count from 0)
```

The part after the file name is the JSON path: `$.phases[5]` is the 6th phase (counting from 0).
Shape errors (missing or misspelled fields, text too long) are reported first; the content rules
(phase order, placeholders, quiz answers, box corners) run once the shape is right.

## Experiment specs

**The 9 phases**, always all nine, in this order:

| # | `kind` | What happens | You write |
|---|---|---|---|
| 1 | `hook` | A question or surprise that sets up the idea | `tutor` |
| 2 | `predict` | The student picks a guess | `tutor`, 2-5 `choices`, `predictionId` (ask BRAIN which ids the measurement knows) |
| 3 | `setup` | Get the apparatus ready | `tutor`, numbered `steps` |
| 4 | `measure` | The phone measures | `tutor`, `sensor` (must be in `inputs`), `qualityGates` (from BRAIN) |
| 5 | `visualize` | The AR scene shows what the numbers mean | `tutor` |
| 6 | `analyze` | Code computes the result; the tutor explains it | `tutor` with `{placeholders}`, `explanations.default` |
| 7 | `compare` | Guess vs result | `explanations`: `correct`, `incorrect`, `default` |
| 8 | `apply` | Real-world link or a second trial | `tutor`, `steps`, `explanations.default` |
| 9 | `quiz_record` | Quiz, then the lab record | `tutor` |

**Numbers: never invent them.** Measured values appear only as placeholders, e.g.
`"With a {length} m string, one full swing took {period} s."`. Each placeholder must be a `key` in
`results`, which also sets its label, unit and decimals; code fills in the real number. Do not
write example readings ("about 1.4 s") in any text. Facts that are not measurements are fine
("4 times the length gives about 2 times the swing time"), but only when they are true; check them.

**`results`, `sceneKeys`, `params`, `measurement`, `qualityGates`, `predictionId`** connect the spec to
code. BRAIN defines them for each measurement; copy them from the example or ask, don't make them up.

**`personalize: true`** lets the on-device tutor swap in a line about the student's own numbers when
it is ready. The pre-written `tutor` line always shows first, so it must make sense on its own.

**Quiz:** 3-5 questions, 2-5 options each, `answer` is the index of the right option counting from
0, and `explain` says why it is right.

## Show & Learn packs

One pack per common object (fan, bicycle, tap, bulb, leaf, clock, ...). It opens instantly and
offline when the classifier recognises the object.

- `aliases`: the lower-case names the classifier may say (`"fan"`, `"ceiling fan"`).
- `parts` (up to 8): `name`, one-line `role`, and optionally a rough `box` `[x0, y0, x1, y1]` on a
  typical view (0..1, left/top first). Live detection replaces it on the real object.
- `xray` (up to 12 shapes): the insides as boxes, cylinders, spheres, cones, tori and capsules in a
  -1..1 space around the object (y is up). Moving shapes (`spin`, `oscillate`, `slide`, `pulse`) need
  an `axis`. Keep it simple: it is a diagram, not a 3D model.
- `steps` (3-5): how it works, in order, one idea per step.
- `links` (up to 4): one subject idea each; add `experimentId` to start a matching experiment.
- `quiz`: exactly 3 questions with exactly 3 options.

## Tone

- Class 6-8 students, English only. Short sentences (aim for under 15 words), everyday words,
  one idea per sentence. Explain a science word the first time you use it.
- Talk to the student ("you", "your phone"). Friendly, never babyish; praise effort, not luck.
- No jokes that need cultural context, no emojis, no markdown, no lists inside a text field.
- Safety first: no flames, no tasting, no mains electricity; say "ask an adult" where it matters.

## Checklist before you open a PR

- [ ] File name equals `"id"`; the id prefix matches the subject (`phys-`, `chem-`, `bio-`, `math-`).
- [ ] All 9 phases, in order; the `predict` phase has choices and a `predictionId`.
- [ ] No invented numbers: every measured value is a `{placeholder}` declared in `results`.
- [ ] Every science statement checked against the NCERT textbook or a teacher.
- [ ] Every `tutor` line makes sense without the AI (it is what offline students see).
- [ ] Quiz answers point at the right option (counting from 0) and each has an `explain`.
- [ ] Short sentences; no Tamil or other languages (the app is English only).
- [ ] `tools/validate-content/validate.sh` says `content OK`.
