#!/bin/bash
# הקלטים של train_dictabert.py, מהקוד של core (בלי Gradle):
#   norm.tsv           = לכל משפט ב-train_v2 ובבדיקה הנעולה: טקסט<TAB>Txt.normalize(טקסט)
#   lr_locked_norm.tsv = ההסתברויות של intent_v2 (המסווג של היום) לבדיקה הנעולה המנורמלת, להשוואה
# שימוש (משורש המאגר): bash ozer13/nlu/dictabert-tiny/tools/make_inputs.sh <תיקיית פלט> [classes]
# classes = המחלקות המהודרות של האפליקציה; ברירת המחדל - מה ש-coretest.sh השאיר (להריץ אותו קודם פעם אחת).
set -euo pipefail
OUT=$1
ROOT=$(git rev-parse --show-toplevel)
CLS=${2:-$HOME/.cache/ozer13-coretest/out}
LIB=$HOME/.cache/ozer13-coretest/lib
HERE=$ROOT/ozer13/nlu/dictabert-tiny/tools
DATA=$ROOT/ozer13/nlu/data
mkdir -p "$OUT/classes"
CP="$CLS:$(ls $LIB/kotlin-stdlib-*.jar | head -n1):$LIB/json-20240303.jar:$ROOT/ozer13/app/src/main/resources"
javac -encoding UTF-8 -cp "$CP" -d "$OUT/classes" "$HERE/NormLines.java" "$HERE/LrPredict.java"
J="java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp $OUT/classes:$CP"
python3 -I -c 'import json,sys
for p in sys.argv[1:]:
    for l in open(p, encoding="utf-8"):
        if l.strip(): print(json.loads(l)["text"])' "$DATA/train_v2.jsonl" "$DATA/test_locked_v2.jsonl" > "$OUT/texts.txt"
$J NormLines < "$OUT/texts.txt" > "$OUT/normed.txt"
paste "$OUT/texts.txt" "$OUT/normed.txt" > "$OUT/norm.tsv"
N=$(grep -c . "$DATA/test_locked_v2.jsonl")
tail -n "$N" "$OUT/normed.txt" | $J LrPredict > "$OUT/lr_locked_norm.tsv"
wc -l "$OUT/norm.tsv" "$OUT/lr_locked_norm.tsv"
