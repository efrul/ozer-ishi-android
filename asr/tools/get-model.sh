#!/usr/bin/env bash
# מוריד את מודל ההכתבה (ivrit-ai/zipformer2-66m-streaming-he, CC-BY-4.0) מגרסה קבועה ב-Hugging Face,
# בודק SHA256 ושם אותו ב-app/src/main/assets/asr (נארז בתוך ה-APK, לא נשמר במאגר).
set -euo pipefail
cd "$(dirname "$0")/.."
REV="${ASR_REV:-ee769a2a13b887f91572eec349458bfb0fe79e7a}"
DIR=app/src/main/assets/asr
mkdir -p "$DIR"
cd "$DIR"
BASE="https://huggingface.co/ivrit-ai/zipformer2-66m-streaming-he/resolve/$REV/sherpa-onnx"
for f in encoder.int8.onnx decoder.int8.onnx joiner.int8.onnx tokens.txt; do
  curl -fsSL --retry 4 --retry-delay 5 -o "$f" "$BASE/$f"
done
sha256sum -c <<'SUMS'
6c6febcb74a09435315a1d872a6539f6e7fc2c333533f14c74edc0e85c49ffcd  encoder.int8.onnx
feb03e7c8aa761593a9284a6fa1e91259be3702de75f630062256c1a59c5a906  decoder.int8.onnx
1d2c6d8e6dabc5eb52de52e95718e9bdfbffbfe7ead3808fb5ffd74e83bd9cae  joiner.int8.onnx
e4ebb5e72a6aeef47437a55fa2308ebbedb7c51c557de7a89bf965c23ea9af4a  tokens.txt
SUMS
# Silero VAD (MIT, 644KB) מהגרסה הקבועה של sherpa-onnx: מבדיל בין דיבור לרעש
curl -fsSL --retry 4 --retry-delay 5 -o silero_vad.onnx \
  https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/silero_vad.onnx
echo "9e2449e1087496d8d4caba907f23e0bd3f78d91fa552479bb9c23ac09cbb1fd6  silero_vad.onnx" | sha256sum -c
ls -la
