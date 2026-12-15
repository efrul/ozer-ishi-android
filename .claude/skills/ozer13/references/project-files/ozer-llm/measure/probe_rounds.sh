#!/bin/bash
# usage: probe_rounds.sh IN OUT "extra -D options"  - LlmProbe with the DictaBERT override; predicts misses and reruns (up to 3 rounds)
D=/home/user/work/dz; IN=$1; OUT=$2; shift 2
cd /home/user/work/cwt
for r in 1 2 3; do
  rm -f $D/miss_probe.txt
  EXTRA=/home/user/work/probe4/LlmProbe.java JOPTS="-Dprobe.in=$IN -Dprobe.out=$OUT -Dnlu.override=$D/override.tsv -Dnlu.misses=$D/miss_probe.txt $*" \
    bash .claude/skills/ozer13/scripts/lint/coretest.sh LlmProbe > $D/probe.log 2>&1 || { echo FAIL; tail -20 $D/probe.log; exit 1; }
  m=$(cat $D/miss_probe.txt 2>/dev/null | wc -l); echo "$(basename $OUT) round $r misses $m"
  [ "$m" -eq 0 ] && break
  [ "$r" -lt 3 ] && THREADS=1 /home/user/venv/bin/python -I /home/user/ozer-llm/measure/dicta_predict.py /home/user/work/dicta_ext/ozer13/nlu/dictabert-tiny $D/miss_probe.txt $D/override.tsv $D/override.tsv
done
