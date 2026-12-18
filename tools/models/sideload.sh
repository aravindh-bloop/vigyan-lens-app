#!/usr/bin/env bash
# Download an on-device model on this PC and push it to the phone over USB (debug builds).
#
#   tools/models/sideload.sh <model-id> [package]
#
# model-id: qwen3.5-2b-int8 | qwen3.5-2b-vl-int8 | gemma-4-e2b-it | gemma3-1b-it-int4 | qwen3.5-0.8b-int8
# package : default in.synacle.vigyanlens.debug
#
# Gated models (Gemma 3 1B) need HF_TOKEN in the environment after accepting the licence on
# huggingface.co. The token is only sent to huggingface.co and is never stored in the repo.
# Files are cached in ~/.cache/vigyan-models and verified (size, and SHA-256 when known).
set -euo pipefail

ID="${1:?usage: sideload.sh <model-id> [package]}"
PKG="${2:-in.synacle.vigyanlens.debug}"
ADB="${ADB:-$(command -v adb || echo "$HOME/Android/Sdk/platform-tools/adb")}"
CACHE="${HOME}/.cache/vigyan-models"
mkdir -p "$CACHE"

# id | repo | commit | file | size | sha256 (must match ai/llm LlmModels.kt)
case "$ID" in
  qwen3.5-2b-int8)    REPO=litert-community/Qwen3.5-2B; COMMIT=35ec147741659e16b156be7b46c35b2a624cb80a; FILE=Qwen3.5-2B_int8.litertlm; SIZE=2119843840; SHA=c2438cb9c050220e667366b4beeca4daac56e693b226420674f53fc40f007c49 ;;
  qwen3.5-2b-vl-int8) REPO=litert-community/Qwen3.5-2B; COMMIT=35ec147741659e16b156be7b46c35b2a624cb80a; FILE=Qwen3.5-2B-VL_int8.litertlm; SIZE=3152429056; SHA=90ece8de37537b757ef21075a7d17c14bc11ac29793dada058a5be7c3fe03ccc ;;
  gemma-4-e2b-it)     REPO=litert-community/gemma-4-E2B-it-litert-lm; COMMIT=c6a1202a829ddd234650c1adaebfa7215c935c8b; FILE=gemma-4-E2B-it.litertlm; SIZE=2481831936; SHA=3bbd6af6e175fec302cf1a0ebbbf13a0dd15a446215e20abec980042d9f27415 ;;
  gemma3-1b-it-int4)  REPO=litert-community/Gemma3-1B-IT; COMMIT=a9bd85643f05cdb1e5cd5af7ba4e74b0e8210ca0; FILE=gemma3-1b-it-int4.litertlm; SIZE=584417280; SHA=1325ae366d31950f137c9c357b9fa89448b176d76998180c08ceaca78bba98be ;;
  qwen3.5-0.8b-int8)  REPO=litert-community/Qwen3.5-0.8B; COMMIT=3c9bcc8abb15bb26e89ed2b046b9cc800a606760; FILE=Qwen3.5-0.8B_int8.litertlm; SIZE=964657152; SHA=d6702088983b3a997db5299558a37d2fd924a94daf2b09bd42c4e618c6f694a4 ;;
  *) echo "unknown model id: $ID" >&2; exit 2 ;;
esac

OUT="$CACHE/$FILE"
URL="https://huggingface.co/$REPO/resolve/$COMMIT/$FILE?download=true"
if [ ! -f "$OUT" ] || [ "$(stat -c %s "$OUT")" != "$SIZE" ]; then
  echo "Downloading $FILE ($((SIZE / 1048576)) MB)…"
  AUTH=()
  if [ -n "${HF_TOKEN:-}" ]; then AUTH=(-H "Authorization: Bearer $HF_TOKEN"); fi
  curl -fL --retry 5 -C - "${AUTH[@]}" -o "$OUT" "$URL"
fi
[ "$(stat -c %s "$OUT")" = "$SIZE" ] || { echo "size mismatch for $OUT" >&2; exit 1; }
if [ -n "$SHA" ]; then
  echo "Verifying SHA-256…"
  echo "$SHA  $OUT" | sha256sum -c - >/dev/null || { echo "SHA-256 mismatch for $OUT" >&2; exit 1; }
fi

DEST="/sdcard/Android/data/$PKG/files/sideload"
echo "Pushing to $DEST/$FILE …"
"$ADB" shell mkdir -p "$DEST"
"$ADB" push "$OUT" "$DEST/$FILE"
echo "Done. Open Developer tools > LLM Bench and tap Refresh."
