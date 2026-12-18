#!/usr/bin/env bash
# Validate every file in content/ (experiment specs and Show & Learn packs).
#   tools/validate-content/validate.sh
# Prints "content OK" or one line per problem (file: path: message) and exits 1.
set -euo pipefail
cd "$(dirname "$0")/../.."
exec ./gradlew -q :tools:validate-content:run
