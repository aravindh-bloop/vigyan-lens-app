# :platform:speech

**Owner:** BRAIN

**What it does:** English (en-IN) text to speech and speech to text for the tutor (D-037: English only).

**Public API (`api/`):**
- `Speaker`: `prepare`, `speakStream(flow)`, `speak`, `skip`, `setMuted`, `release`, `state`, `muted`.
- `SpeechInput`: `listen()` returns `Flow<HeardSpeech>` (Partial / Final / Level / Failed); `capabilities()`.

**Rules (PERFORMANCE_RULES §9):**
- **Streaming:** `speakStream` starts with the first complete sentence of a streamed reply (`SentenceSplitter`: no split inside decimals like "1.42", "e.g." or capital initials).
- **Skip and mute:** `skip()` / `setMuted(true)` stop speech at once and drop the queue.
- **Voices:** only offline voices, preferring en-IN. A network voice is never used.
- **Recognition:** the on-device recogniser is used when available (API 31+); otherwise the platform recogniser with "prefer offline".
  - It listens only while `listen()` is collected.
  - It needs `RECORD_AUDIO`.

**Measured on the Redmi Note 12 (Android 15, 2026-12-18, `--es speech_check 1`):**
- **TTS engine:** Google TTS.
- **Offline en-IN voices:** `en-in-x-ena/enc/end/ene-local`; the chosen voice is `en-in-x-enc-local`.
- **Speech recognition:** available, including on-device.

**Fakes:** `FakeSpeaker`, `FakeSpeechInput` in `core/testing`.

**Tests:** sentence splitting (streaming token by token, decimals, abbreviations, initials, units).
