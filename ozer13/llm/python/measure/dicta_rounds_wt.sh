#!/bin/bash
# usage: dicta_rounds_wt.sh WORKTREE MODEL_DIR OVERRIDE_TSV NAME "extra -D options"
# CorpusEval with a DictaBERT override (measurement-only hook in Nlu.kt), predicting new misses, up to 3 rounds
WT=$1; M=$2; O=$3; N=$4; shift 4; D=$(dirname $O)
for r in 1 2 3; do
  rm -f $D/miss_$N.txt
  /home/user/ozer-llm/measure/run_corpus_wt.sh $WT $N -Dnlu.override=$O -Dnlu.misses=$D/miss_$N.txt "$@" || exit 1
  m=$(cat $D/miss_$N.txt 2>/dev/null | wc -l); echo "$N round $r misses $m"
  [ "$m" -le 40 ] && break
  [ "$r" -lt 3 ] && THREADS=1 /home/user/venv/bin/python -I /home/user/ozer-llm/measure/dicta_predict.py $M $D/miss_$N.txt $O $O
done
