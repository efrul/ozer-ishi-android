#!/usr/bin/env bash
# הלוג של job בריצה, ושורות השגיאה ממנו:
#   bash .claude/skills/ozer13/scripts/ci/log.sh <run> <test|apk|shots> [regex] [תיקיית פלט]
# הלוג המלא נשמר לקובץ (ברירת מחדל ב-$TMPDIR או /tmp); מודפסות רק השורות שתואמות.
set -euo pipefail
R=efrul/ozer-ishi-android
run=$1; job=$2
pat=${3:-'error:|warning: \[|FAILED|What went wrong|BUILD (SUCCESSFUL|FAILED)|tests completed|Exception|SKIPPED'}
dir=${4:-${TMPDIR:-/tmp}}
id=$(gh api "repos/$R/actions/runs/$run/jobs" --jq ".jobs[] | select(.name==\"$job\") | .id" | head -1)
[ -n "$id" ] || { echo "no job $job in run $run"; exit 1; }
out="$dir/ozer13-$job-$run.log"
gh api "repos/$R/actions/jobs/$id/logs" > "$out"
echo "log: $out ($(wc -l < "$out") lines)"
grep -nE "$pat" "$out" | cut -c1-300 | head -80 || true
