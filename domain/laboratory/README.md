# Laboratory simulation

Pure deterministic command/state engine with no camera, renderer, MediaPipe, AI or network dependency. Amounts are simulated mL and mmol. Fill/transfer mix homogeneously, preserve calcium species, and account for all excess as spilled liquid. Removing vessels counts their contents as spill. Reset clears the ledger. Use typed commands for deterministic fake orchestration; hardware is unnecessary for domain tests.

Lime-water model uses 0.01 mmol Ca(OH)2 per mL. CO2 reacts with available hydroxide first, then dissolves precipitate one mmol per mmol to calcium hydrogencarbonate. This staged stoichiometric approximation omits equilibria, gas dissolution kinetics, temperature, settling and volume changes due to solutes. Turbidity is a bounded visualization index, not a measured unit. Sources: https://www.ncert.nic.in/pdf/publication/sciencelaboratorymanuals/classX/science/jelm102.pdf and https://chemed.chem.purdue.edu/genchem/demosheets/18.2.html .

Pouring uses a cylindrical freeboard threshold and a capped educational flow rate, not a calibrated hydrodynamic model. Renderer resolves stream/receiver geometry; domain transfer validates IDs and conserves volume. No reaction outcomes come from AI.
