# :server

**Owner:** BRAIN

**What it does:** the only holder of API keys. Proxies the hackathon credits model, Groq and
Gemini with failover; caches by content hash; per-session rate limit; global spend cap; logs
tokens and cost per request. Endpoints (Phase 1.3): `POST /tutor/stream` (SSE),
`POST /vision/showlearn`, `POST /vision/scan`, `POST /plan/lesson`,
`GET /packs/{id}/manifest`, `GET /health`, `GET /stats`.

**Run locally:** `./gradlew :server:run` (port from `$PORT`, default 8080).

**Keys:** environment variables only; `.env.example` lists them; `.env` is git-ignored.
