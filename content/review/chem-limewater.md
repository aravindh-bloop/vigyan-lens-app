# Review notes: chem-limewater (generated draft)

Status: **draft**. A human must tick every box before `review.status` becomes `reviewed`.

## Validator
- $.formulas[0].expression: symbol "Ca" is used in "Ca(OH)2 + CO2 = CaCO3 + H2O" but not defined in symbols
- $.formulas[0].expression: symbol "OH" is used in "Ca(OH)2 + CO2 = CaCO3 + H2O" but not defined in symbols
- $.concepts[0].key_terms: "Lime water" is not defined in glossary
- $.concepts[0].key_terms: "Carbon dioxide" is not defined in glossary
- $.concepts[1].key_terms: "Chemical reaction" is not defined in glossary
- $.concepts[1].key_terms: "Calcium carbonate" is not defined in glossary
- $.concepts[2].key_terms: "Respiration" is not defined in glossary
- $.concepts[2].key_terms: "Waste gas" is not defined in glossary
- $.concepts[3].key_terms: "Calcium hydroxide" is not defined in glossary
- $.concepts[3].key_terms: "Reactants" is not defined in glossary
- $.concepts[3].key_terms: "Products" is not defined in glossary

## Second-model check (not authoritative)
- [x] formulas: Ca(OH)2 + CO2 = CaCO3 + H2O -> **ok** The chemical equation is balanced and factually correct.
- [ ] worked_examples: If 5 breaths turn the water milky, how many total breaths are 12? -> **wrong** The problem is nonsensical; the answer provided (5 breaths) does not address the question of 'total breaths' in a logical way, and the arithmetic '5+0' is trivial and irrelevant to the context.
- [ ] worked_examples: Calculate the total number of breaths if 3 breaths turn it milky. -> **wrong** This is not a valid worked example; it lacks a clear mathematical relationship or pedagogical purpose.
- [x] real_life: Fire extinguishers -> **ok** Carbon dioxide extinguishers work by displacing oxygen and cooling the fuel.
- [x] practice: How many oxygen atoms are in one carbon dioxide molecule? -> **ok** Correct interpretation of the chemical formula CO2.

## Human checklist
- [ ] Every formula is correct and every symbol has the right unit.
- [ ] Every worked example: redo the arithmetic.
- [ ] Every practice answer is right.
- [ ] Misconceptions are real and the quick tests work.
- [ ] Reading level and sentence length are right for the class.
- [ ] No board or exam is named. English only.
- [ ] Safety notes are enough.
