#!/usr/bin/env bash
# Opt-in check against the REAL providers through a running server. Costs free-tier quota, so it
# is never run by tests or CI. Uses only our own synthetic images (tools/test-images), never
# student photos (DECISIONS D-018).
#
#   ./gradlew :server:run      (in another terminal, with server/.env filled in)
#   tools/live-check/live-check.sh [http://localhost:8080]
set -euo pipefail
BASE="${1:-http://localhost:8080}"
DIR="$(cd "$(dirname "$0")/../.." && pwd)"
IMG="$(base64 -w0 "$DIR/tools/test-images/fan.jpg")"

echo "== health";  curl -fsS "$BASE/health"; echo
echo "== tutor (streamed)"
curl -fsSN -X POST "$BASE/tutor/stream" -H 'X-Session-Id: live-check' -H 'Content-Type: application/json' \
  -d '{"system":"You are a friendly science tutor for Class 6-8. Reply in 2 short sentences. Use only the numbers given.","user":"Measured: period 1.42 s at 50 cm. Why does a longer string swing more slowly?","maxTokens":60}'
echo
echo "== show & learn parts (vision)"
curl -fsSN -X POST "$BASE/vision/showlearn" -H 'X-Session-Id: live-check' -H 'Content-Type: application/json' \
  -d "{\"imageJpegBase64\":\"$IMG\",\"stage\":\"parts\"}" | grep -E '^event: (result|done|error)' -A1
echo "== page to concepts (text)"
curl -fsSN -X POST "$BASE/vision/scan" -H 'X-Session-Id: live-check' -H 'Content-Type: application/json' \
  -d '{"text":"Chapter 15: Light. Light travels in a straight line. A plane mirror forms an erect image."}' | grep -E '^event: (result|done|error)' -A1
echo "== stats"; curl -fsS "$BASE/stats"; echo
