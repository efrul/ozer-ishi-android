#!/bin/bash
# usage: probe_rounds_wt.sh WORKTREE MODEL_DIR OVERRIDE_TSV IN OUT "extra -D options"  - LlmProbe with a DictaBERT override, up to 3 rounds
WT=$1; M=$2; O=$3; IN=$4; OUT=$5; shift 5; D=$(dirname $O)
cd $WT
for r in 1 2 3; do
  rm -f $D/miss_probe.txt
  EXTRA=/home/user/work/probe4/LlmProbe.java JOPTS="-Dprobe.in=$IN -Dprobe.out=$OUT -Dnlu.override=$O -Dnlu.misses=$D/miss_probe.txt $*" \
    bash .claude/skills/ozer13/scripts/lint/coretest.sh LlmProbe > $D/probe.log 2>&1 || { echo FAIL; tail -20 $D/probe.log; exit 1; }
  m=$(cat $D/miss_probe.txt 2>/dev/null | wc -l); echo "$(basename $OUT) round $r misses $m"
  [ "$m" -eq 0 ] && break
  [ "$r" -lt 3 ] && THREADS=1 /home/user/venv/bin/python -I /home/user/ozer-llm/measure/dicta_predict.py $M $D/miss_probe.txt $O $O
done
