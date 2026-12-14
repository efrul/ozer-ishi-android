#!/usr/bin/env bash
# מוריד את MASSIVE 1.1 (Amazon, רישיון CC BY 4.0) - בקשות לעוזר קולי ב-52 שפות, בהן עברית (he-IL) -
# בודק SHA256, ומכין את העברית כ-TSV ל"מבחן העוזר" (CorpusEval). לא נשמר במאגר; ב-CI יורד לתיקייה זמנית.
# שימוש: bash tools/get-massive.sh <תיקייה>   ->   <תיקייה>/he-IL.tsv: id, partition, intent, utt, annot_utt
set -euo pipefail
OUT="${1:?usage: get-massive.sh <dir>}"
mkdir -p "$OUT"
cd "$OUT"
curl -fsSL --retry 4 --retry-delay 5 -o massive.tar.gz \
  https://amazon-massive-nlu-dataset.s3.amazonaws.com/amazon-massive-dataset-1.1.tar.gz
echo "4cba5faa11c71437928e17cb1b9b3d8b8e727e7ea363a3a9a8045e19c0491577  massive.tar.gz" | sha256sum -c -
tar -xzf massive.tar.gz 1.1/data/he-IL.jsonl
python3 -I - 1.1/data/he-IL.jsonl he-IL.tsv <<'PY'
import json, sys
with open(sys.argv[1], encoding="utf-8") as f, open(sys.argv[2], "w", encoding="utf-8") as o:
    for line in f:
        r = json.loads(line)
        cells = [r["id"], r["partition"], r["intent"], r["utt"], r["annot_utt"]]
        o.write("\t".join(c.replace("\t", " ").replace("\n", " ") for c in cells) + "\n")
PY
rm -rf massive.tar.gz 1.1
wc -l he-IL.tsv
