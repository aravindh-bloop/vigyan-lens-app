# :ai:rag

**Owner:** BRAIN

**What it does:** Retrieves our own lesson content on the device, offline, to ground the tutor.

**Public API (`api/`):** `LessonIndex.search(query, k)` returns `LessonHit(chunk, score)`. It is an interface, so an embedding index can replace BM25 without changing callers.

**Implementation:**
- **`Bm25LessonIndex`:** Okapi BM25 (k1 1.2, b 0.75) over the shipped assets `experiments/*.json` and `showlearn/*.json`.
- **Build:** built lazily on the first search and kept in memory. Build time is logged to `VL_RAG` (untested on device).
- **`ContentChunker`:** keeps only student-facing text (summary, tutor lines, steps, explanations, quiz explanations, parts, links) in chunks of ≤ 60 words.
  - **It drops every sentence with a `{placeholder}`, so retrieved text never carries a number slot.**
- **`Tokenizer`:** lower case, stop words, and a light plural/verb-ending stemmer.

**Used by:** `ExperimentRuntime`, which passes the top 3 snippets in each `TutorRequest`; `PromptBuilder` trims them to the 500-token budget.

**Fakes:** `FakeLessonIndex` in `core/testing`.

**Tests:** stemming and stop words, BM25 ranking (rare terms, length normalisation), shipped content answers everyday questions, no placeholders in chunks, chunk size.
