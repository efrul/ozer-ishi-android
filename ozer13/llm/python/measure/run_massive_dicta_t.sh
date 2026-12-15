#!/bin/bash
# Same as run_massive_dicta.sh, with -Dnlu.transitclf=1: the new model in place of the classifier everywhere except the transit code
W=/home/user/work/fwt; M=/home/user/work/dicta2_ext/ozer13/nlu/dictabert-tiny-massive; O=/home/user/work/dz2/override.tsv
L=/home/user/ozer-llm/bench/all_r2lite.json; LG=/home/user/work/probe4/log_llm_r2all.json; CX=/home/user/work/probe4/cx_llm_r2lite.json
B=/home/user/ozer-llm/measure/dicta_rounds_wt.sh; P=/home/user/ozer-llm/measure/probe_rounds_wt.sh; D=/home/user/work/dz2
LI=/home/user/work/probe/log_in.txt; CI=/home/user/work/probe4/cx_in.txt
$P $W $M $O $LI $D/c_ndt.jsonl -Dnlu.transitclf=1 || exit 1
$P $W $M $O $LI $D/c_ndtg.jsonl -Dnlu.transitclf=1 -Dprobe.llm=$LG -Dprobe.llmmiss=$D/gmiss_c_ndtg.txt || exit 1
$P $W $M $O $CI $D/cx_ndt.jsonl -Dnlu.transitclf=1 || exit 1
$B $W $M $O m_ndt -Dnlu.transitclf=1 || exit 1
$B $W $M $O m_ndtg -Dnlu.transitclf=1 -Dprobe.llm=$L -Dprobe.llmmiss=$D/gmiss_ndtg.txt || exit 1
echo ALLDONE
