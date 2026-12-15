#!/bin/bash
# usage: dicta_rounds.sh NAME "extra -D options"  - runs CorpusEval with the DictaBERT override, predicting new misses, up to 3 rounds
D=/home/user/work/dz; N=$1; shift
for r in 1 2 3; do
  rm -f $D/miss_$N.txt
  /home/user/ozer-llm/measure/run_corpus.sh $N -Dnlu.override=$D/override.tsv -Dnlu.misses=$D/miss_$N.txt "$@" || exit 1
  m=$(cat $D/miss_$N.txt 2>/dev/null | wc -l); echo "$N round $r misses $m"
  [ "$m" -le 40 ] && break
  [ "$r" -lt 3 ] && THREADS=1 /home/user/venv/bin/python -I /home/user/ozer-llm/measure/dicta_predict.py /home/user/work/dicta_ext/ozer13/nlu/dictabert-tiny $D/miss_$N.txt $D/override.tsv $D/override.tsv
done
