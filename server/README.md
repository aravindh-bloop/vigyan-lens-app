# :server

**Owner:** BRAIN · Kotlin + Ktor · the only place API keys live.

**What it does:** proxies AI providers with failover, validates JSON against the shared schemas in
`content/schemas` (one repair retry), caches by content hash (memory LRU + `server/data/cache`),
rate-limits per session, enforces a global spend cap, and logs every request (task, provider,
model, tokens in/out, latency, estimated cost; no prompts, images or student data) to
`server/data/requests.csv` and `GET /stats`.

**Providers (DECISIONS D-018):** text = Groq → Gemini; vision = Gemini → Groq vision. The
hackathon credits provider is wired but off (`CREDITS_ENABLED=false`). 429 / 5xx / network errors
get exponential backoff with jitter (Retry-After honoured if ≤ 3 s), then failover, all inside the
deadline: **8 s text, 12 s vision**. No failover after text has started streaming.

## API (all task endpoints stream server-sent events)

| Endpoint | Body | Events |
|---|---|---|
| `POST /tutor/stream` | `{system, user, maxTokens≤120}` | `delta {text}` … `done` |
| `POST /vision/showlearn` | `{imageJpegBase64, stage: parts\|details, objectHint?, language}` | `delta`… `result <json>` `done` |
| `POST /vision/scan` | `{imageJpegBase64?, text?}` | `delta`… `result <concepts json>` `done` |
| `POST /plan/lesson` | `{topic, tags?, language}` | `delta`… `result <lesson-plan json>` `done` |
| `GET /packs/{id}/manifest` | — | `server/packs/<id>/manifest.json` |
| `GET /health`, `GET /stats` | — | JSON |

Errors: `event: error` with `{code: unavailable|timeout|invalid, message}`; `429` + JSON when a
session exceeds `RATE_LIMIT_PER_MINUTE`; `400` for bad input (images > 600 KB are rejected —
the app downscales to ≤ 768 px JPEG q≈70). Optional header `X-Session-Id`.

## Run locally

```
cp server/.env.example server/.env      # add GROQ_API_KEY and GEMINI_API_KEY
./gradlew :server:run                   # http://localhost:8080
adb reverse tcp:8080 tcp:8080           # the phone's debug build talks to 127.0.0.1:8080
FAKE_PROVIDER=true ./gradlew :server:run   # no keys needed
```

Docker: `docker build -f server/Dockerfile -t vigyan-server . && docker run --env-file server/.env -p 8080:8080 vigyan-server`.
Deploy target (Railway / Render / Fly) is decided later; the image needs only the env vars above.

## Tests

`./gradlew :server:test` — every test uses `FakeProvider`; nothing calls a real API. The only
script that hits real APIs is `tools/live-check/live-check.sh` (opt-in, uses our own test images).
