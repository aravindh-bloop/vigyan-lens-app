# domain/showlearn (BRAIN)

Show & Learn, app side. `ShowLearnService.identify(photo, objectHint)` -> `state: StateFlow<ShowLearnState>`.

1. Pack first: the classifier's label is matched against the aliases of `content/showlearn/*.json` (offline, instant).
2. Otherwise the router decides for `ObjectParts`; CLOUD calls `/vision/showlearn` (`parts` -> shown at once, then `details` -> quiz).
3. No pack and no internet: `NeedsInternet`. Never an endless spinner.

Every cloud reply is validated against the shared schemas plus box sanity (inside the photo, not inverted); a part with a bad box is dropped, a lesson with none is `Failed`. The on-device vision model (ai/vision, WORLD) is not used here. The photo is sent only for a cloud request and never stored. UI developers use `FakeShowLearnService` from core/testing.
