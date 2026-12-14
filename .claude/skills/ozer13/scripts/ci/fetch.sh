#!/usr/bin/env bash
# מוריד artifact של ריצה ופותח אותו לתיקייה (עם ניסיונות חוזרים - הרשת מתנתקת לפעמים):
#   bash .claude/skills/ozer13/scripts/ci/fetch.sh <run> <ozer13-apk|ozer13-apk-lite|ozer13-asr-model|ozer13-shots|ozer13-test-report> <תיקייה>
# תיקייה - ב-scratchpad, לא במאגר.
set -euo pipefail
R=efrul/ozer-ishi-android
run=$1; name=$2; dest=$3
id=$(gh api "repos/$R/actions/runs/$run/artifacts" --jq ".artifacts[] | select(.name==\"$name\") | .id" | head -1)
[ -n "$id" ] || { echo "no artifact $name in run $run"; exit 1; }
mkdir -p "$dest"
ok=""
for i in 1 2 3 4; do
  if gh api "repos/$R/actions/artifacts/$id/zip" > "$dest/.artifact.zip"; then ok=1; break; fi
  sleep $((2 ** i))
done
[ -n "$ok" ] || { echo "download failed"; exit 1; }
unzip -q -o "$dest/.artifact.zip" -d "$dest"
rm -f "$dest/.artifact.zip"
ls -la "$dest"
