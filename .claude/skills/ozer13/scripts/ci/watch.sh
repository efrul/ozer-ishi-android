#!/usr/bin/env bash
# מחכה לריצת ozer13.yml של commit, מדווח על כל job שהסתיים, ובסוף מציג את ה-artifacts.
# רק ברקע (run_in_background או Monitor) - sleep בחזית חסום:
#   bash .claude/skills/ozer13/scripts/ci/watch.sh [sha] [ענף]     (ברירת מחדל: HEAD והענף הנוכחי)
# ריצה מופיעה רק אם ה-commit נוגע ב-ozer13/ או ב-ozer13.yml. push חדש לאותו ענף מבטל ריצה שרצה (concurrency).
set -uo pipefail
R=efrul/ozer-ishi-android
SHA=${1:-$(git rev-parse --short HEAD)}
BR=${2:-$(git rev-parse --abbrev-ref HEAD)}
run=""
for _ in $(seq 1 40); do
  run=$(gh api "repos/$R/actions/runs?branch=$BR&per_page=10" \
    --jq ".workflow_runs[] | select(.head_sha|startswith(\"$SHA\")) | select(.path|endswith(\"ozer13.yml\")) | .id" 2>/dev/null | head -1)
  [ -n "$run" ] && break
  sleep 15
done
[ -n "$run" ] || { echo "no run for $SHA on $BR (does the commit touch ozer13/?)"; exit 1; }
echo "run $run https://github.com/$R/actions/runs/$run"
prev=""
st=""
while true; do
  if js=$(gh api "repos/$R/actions/runs/$run/jobs" --jq '.jobs[] | [.name, .status, (.conclusion // "")] | @tsv' 2>/dev/null); then
    now=$(printf '%s\n' "$js" | awk -F'\t' '$2=="completed"' | sort)
    comm -13 <(printf '%s\n' "$prev") <(printf '%s\n' "$now") | grep . | sed 's/^/job /'
    prev=$now
  fi
  st=$(gh api "repos/$R/actions/runs/$run" --jq '.status + " " + (.conclusion // "")' 2>/dev/null) || st=""
  case "$st" in completed*) break ;; esac
  sleep 30
done
echo "RUN $run $st"
gh api "repos/$R/actions/runs/$run/artifacts" --jq '.artifacts[] | [.id, .name, .size_in_bytes] | @tsv'
