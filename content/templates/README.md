# Subject templates

One skeleton per subject (`physics`, `chemistry`, `biology`, `maths`). Each file has:

- `journey`: the order of the lesson pages for that subject (what the UI shows, in order).
- `sections`: which teaching sections the experiment JSON must carry, with `min`/`max` counts and
  guidance. `required: false` sections are optional.
- `skeleton`: an empty example of every section, to copy from.

The experiment JSON itself is `content/schemas/experiment.schema.json` (the teaching sections are
top-level fields: `concepts`, `formulas`, `worked_examples`, `misconceptions`, `real_life`,
`practice`, `glossary`, `takeaways`, `safety`, `review`). The 9-phase runtime is unchanged; the
journey pages are drawn from these sections plus the phases.

## Fields

| Section | Fields |
|---|---|
| `concepts` (3-8) | `id`, `title`, `simple_explanation`, `analogy`, `diagram_hint`, `key_terms[]` |
| `formulas` | `name`, `expression` (ASCII), `display` (pretty), `symbols[{symbol, meaning, unit}]`, `derivation_or_origin`, `when_it_applies`, `limits` |
| `worked_examples` (2-3) | `problem`, `steps[]`, `answer`, `unit`, `calc{expression, expect, tolerancePct}` or `qualitative: true` |
| `misconceptions` (2-5) | `wrong_idea`, `why_students_think_it`, `why_wrong`, `quick_test` |
| `real_life` (2-5) | `where`, `how_it_connects` |
| `practice` (6-8) | `difficulty` (easy / medium / hard), `question`, `hint`, `answer`, `explanation` |
| `glossary` (4-30) | `term`, `meaning` |
| `takeaways` (4-6) | one-line strings |
| `safety` | short imperative strings |
| `journey` (physics, exactly 10) | `kind` (learn, predict, setup, measure, ghost, discover, explore, why, quiz, record in this order), `title`, `subtitle` |
| `chapter`, `minutes`, `trial_lengths_cm` (physics) | hub tag, time in minutes, the 3 string lengths in cm |
| `predictions` (physics) | `direction{question, choices[3], answer, explain}`, `period{question, lengthM, unit, min, max, tolerancePct, expect{expression, expect}, explain}` |
| `setup_guide` (physics, 3-6) | `id`, `title`, `text`, `tip` |
| `explore` (physics, 5-7) | `id`, `title`, `idea`, `fact`, `try_it`, `go_deeper` (a worked example with `calc`) |
| `record` (physics) | `aim`, `apparatus`, `theory`, `procedure[]`, `precautions[]`, `sources_of_error[]` |
| `review` | `status` (`draft` / `reviewed`), `reviewer`, `date` |

`summary` is still the one-sentence description of the experiment (not the takeaways).

## Quality rules (the validator checks the mechanical ones)

1. **Reading level:** a 6th-7th standard student. Sentences of 20 words or fewer, most about 12. Simple verbs.
2. **No jargon without a definition:** every technical word used must be in `glossary`.
3. **Units always shown** next to every quantity: `1.00 m`, `2.01 s`, `9.8 m/s^2`.
4. **Every number is given or computed:** a number in a worked example is either in the problem or comes from a step. The validator recomputes every `calc`.
5. **Every symbol in a formula is defined** in `symbols` with a unit (use `1` for no unit).
6. **English only.** No Tamil or other scripts. Do not name a textbook board or exam.
7. **Tell stories, not proofs:** `derivation_or_origin` says where the idea comes from in everyday words.
8. **Stay small:** all experiment JSON together stays under 400 KB.
9. `review.status` stays `draft` until a human has checked every formula, unit and number. CI prints a warning for each draft; it does not fail.
