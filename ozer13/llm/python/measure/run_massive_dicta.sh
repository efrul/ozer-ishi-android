#!/bin/bash
# Joint measurement on the rule-fixes worktree with the MASSIVE-trained DictaBERT-tiny (research branch claude/dictabert-tiny 1dd5f2b)
# nd = DictaBERT in place of the classifier; na = classifier first, DictaBERT where the classifier is below 0.56 or out of scope;
# g = with Gemma v2 (fixed outputs) after them. Bench: MASSIVE test rows + ours; then the log and the complex requests (LlmProbe).
W=/home/user/work/fwt; M=/home/user/work/dicta2_ext/ozer13/nlu/dictabert-tiny-massive; O=/home/user/work/dz2/override.tsv
L=/home/user/ozer-llm/bench/all_r2lite.json; LG=/home/user/work/probe4/log_llm_r2all.json; CX=/home/user/work/probe4/cx_llm_r2lite.json
B=/home/user/ozer-llm/measure/dicta_rounds_wt.sh; P=/home/user/ozer-llm/measure/probe_rounds_wt.sh; D=/home/user/work/dz2
$B $W $M $O m_nd || exit 1
$B $W $M $O m_na -Dnlu.after=0.56 || exit 1
$B $W $M $O m_ndg -Dprobe.llm=$L -Dprobe.llmmiss=$D/gmiss_ndg.txt || exit 1
$B $W $M $O m_nag -Dnlu.after=0.56 -Dprobe.llm=$L -Dprobe.llmmiss=$D/gmiss_nag.txt || exit 1
LI=/home/user/work/probe/log_in.txt; CI=/home/user/work/probe4/cx_in.txt
$P $W $M $O $LI $D/c_nd.jsonl || exit 1
$P $W $M $O $LI $D/c_na.jsonl -Dnlu.after=0.56 || exit 1
$P $W $M $O $LI $D/c_ndg.jsonl -Dprobe.llm=$LG -Dprobe.llmmiss=$D/gmiss_c_ndg.txt || exit 1
$P $W $M $O $LI $D/c_nag.jsonl -Dnlu.after=0.56 -Dprobe.llm=$LG -Dprobe.llmmiss=$D/gmiss_c_nag.txt || exit 1
$P $W $M $O $CI $D/cx_nd.jsonl || exit 1
$P $W $M $O $CI $D/cx_na.jsonl -Dnlu.after=0.56 || exit 1
$P $W $M $O $CI $D/cx_ndg.jsonl -Dprobe.llm=$CX -Dprobe.llmmiss=$D/gmiss_cx_ndg.txt || exit 1
$P $W $M $O $CI $D/cx_nag.jsonl -Dnlu.after=0.56 -Dprobe.llm=$CX -Dprobe.llmmiss=$D/gmiss_cx_nag.txt || exit 1
echo ALLDONE
