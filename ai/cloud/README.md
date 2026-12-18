# :ai:cloud

**Owner:** BRAIN · the app's only link to our server (`server/`).

**Public API (`api/`):** `CloudAi.stream(CloudRequest): Flow<CloudPartial>` with requests
`Tutor`, `ShowLearn(parts|details)`, `Scan(image or OCR text)`, `PlanLesson`; partials `Text`
(streamed), `Json` (validated by the server against `content/schemas`), `Done`. `CloudAi.health()`.
Failures are `CloudException(AppError)`: `Offline`, `Timeout`, `Unavailable` (rate limited,
server error), `Invalid`.

**Rules:** timeouts 8 s text / 12 s vision per call; images downscaled to ≤ 768 px long side,
JPEG q 70; final results cached on the device by a hash of the request (repeat < 100 ms, no
network); a random per-install session id for the server's rate limiter; no keys in the app.

**Config:** `CloudConfig(BuildConfig.SERVER_BASE_URL)`: debug = `http://127.0.0.1:8080`
(run `adb reverse tcp:8080 tcp:8080`), release = empty (cloud off) until we deploy.
On-device first (DECISIONS D-019): the router only picks CLOUD on low tiers, under thermal
pressure, or when the student turns on "Use cloud for better answers".
