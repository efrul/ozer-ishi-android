#!/bin/bash
# LlmProbe on the rule-fixes worktree: log + cx, 4 configs each
cd /home/user/work/fwt; P=/home/user/work/probe6
run() { # IN OUT opts
  EXTRA=/home/user/work/probe4/LlmProbe.java JOPTS="-Dprobe.in=$1 -Dprobe.out=$2 $3" bash .claude/skills/ozer13/scripts/lint/coretest.sh LlmProbe > $P/probe.log 2>&1 || { echo FAIL $2; tail -20 $P/probe.log; exit 1; }
  echo DONE $(basename $2) $(wc -l < $2)
}
LG=/home/user/work/probe4/log_llm_r2all.json; CX=/home/user/work/probe4/cx_llm_r2lite.json
run /home/user/work/probe/log_in.txt $P/c_base.jsonl ""
run /home/user/work/probe/log_in.txt $P/c_gemma.jsonl "-Dprobe.llm=$LG"
run /home/user/work/probe/log_in.txt $P/c_nonlu.jsonl "-Dnlu.off=1"
run /home/user/work/probe/log_in.txt $P/c_gemma_nonlu.jsonl "-Dnlu.off=1 -Dprobe.llm=$LG"
run /home/user/work/probe4/cx_in.txt $P/cx_base.jsonl ""
run /home/user/work/probe4/cx_in.txt $P/cx_gemma.jsonl "-Dprobe.llm=$CX"
run /home/user/work/probe4/cx_in.txt $P/cx_nonlu.jsonl "-Dnlu.off=1"
run /home/user/work/probe4/cx_in.txt $P/cx_gemma_nonlu.jsonl "-Dnlu.off=1 -Dprobe.llm=$CX"
echo ALLDONE
