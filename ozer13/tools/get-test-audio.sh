#!/usr/bin/env bash
# הקלטות קצרות בעברית מוויקישיתוף (Lingua Libre, רישיון חופשי) לבדיקת ההכתבה ב-CI בלבד - לא נשמרות במאגר.
# כל קובץ נשמר בשם המילים שנאמרו בו (מה שהמודל אמור לזהות), WAV מונו 16kHz.
set -uo pipefail
OUT="${1:?usage: get-test-audio.sh <dir>}"
mkdir -p "$OUT"
UA="ozer13-ci-asr-test/1.0 (GitHub Actions; test audio fetch)"
FILES=(
  "LL-Q9288 (heb)-YaronSh-שלום עליכם.wav"
  "LL-Q9288 (heb)-YaronSh-שלום.wav"
  "LL-Q9288 (heb)-Uziel302-בוקר טוב.wav"
  "LL-Q9288 (heb)-Uziel302-נווה שלום.wav"
  "LL-Q9288 (heb)-Yuvalyan-ברית שלום.wav"
)
for f in "${FILES[@]}"; do
  words="${f##*-}"; words="${words%.wav}"
  enc=$(python3 -c 'import sys,urllib.parse; print(urllib.parse.quote(sys.argv[1]))' "$f")
  if curl -fsSL --retry 3 --retry-delay 5 -A "$UA" -o "$OUT/raw.wav" "https://commons.wikimedia.org/wiki/Special:FilePath/$enc"; then
    ffmpeg -loglevel error -y -i "$OUT/raw.wav" -ac 1 -ar 16000 -sample_fmt s16 "$OUT/$words.wav" && echo "ok: $words"
  else
    echo "skip: $f"
  fi
  sleep 2
done
rm -f "$OUT/raw.wav"
ls -la "$OUT"
