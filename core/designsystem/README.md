# :core:designsystem

**Owner:** WORLD

**What it does:** Theme, colours, type scale, spacing, shared Compose components.

**Public API (`api/`):** `VigyanTheme`, `VlColors`, `VlPalette`, `VlSpacing`, `VlStroke`,
`VlShadow`, `VlShapes`, `VlTypography`, `VlPrimaryButton`, `VlSecondaryButton`, `VlIconButton`,
`VlPill`, `VlCard`, `VlChoiceRow`, `VlBottomSheet`, `Modifier.vlHardShadow`. All student-visible
colours, shapes, spacing and text scales come from here; feature modules do not hard-code colours.

**Assets:** bundled Fredoka (SIL Open Font License; see `src/main/res/font/OFL.txt`) for the
rounded display voice (license at `FONT_LICENSE.txt`).

**Lifecycle:** stateless Compose tokens and components. No sensors, camera, models or heavy assets.

**Budgets:** see `docs/PERFORMANCE_RULES.md`.
