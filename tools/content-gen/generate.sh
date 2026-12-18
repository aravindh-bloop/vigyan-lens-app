#!/usr/bin/env bash
# Generate a DRAFT experiment from a brief (needs GROQ_API_KEY and/or GEMINI_API_KEY in server/.env).
#   tools/content-gen/generate.sh --brief tools/content-gen/briefs/phys-pendulum.json [--only concepts,practice]
set -euo pipefail
cd "$(dirname "$0")/../.."
exec ./gradlew -q :tools:content-gen:run --args="$*"
