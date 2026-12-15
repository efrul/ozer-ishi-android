#!/bin/bash
# The new model in place of the classifier; in the transit code the gate (transit mass) comes from the new model and the choice
# among the transit intents from today's classifier (-Dnlu.transitsplit=1, measurement-only patch in TransitSkills.kt and Nlu.kt)
W=/home/user/work/fwt; M=/home/user/work/dicta2_ext/ozer13/nlu/dictabert-tiny-massive; O=/home/user/work/dz2/override.tsv
L=/home/user/ozer-llm/bench/all_r2lite.json; LG=/home/user/work/probe4/log_llm_r2all.json; CX=/home/user/work/probe4/cx_llm_r2lite.json
B=/home/user/ozer-llm/measure/dicta_rounds_wt.sh; P=/home/user/ozer-llm/measure/probe_rounds_wt.sh; D=/home/user/work/dz2
LI=/home/user/work/probe/log_in.txt; CI=/home/user/work/probe4/cx_in.txt
$P $W $M $O $LI $D/c_nds.jsonl -Dnlu.transitsplit=1 || exit 1
$P $W $M $O $LI $D/c_ndsg.jsonl -Dnlu.transitsplit=1 -Dprobe.llm=$LG -Dprobe.llmmiss=$D/gmiss_c_ndsg.txt || exit 1
$P $W $M $O $CI $D/cx_nds.jsonl -Dnlu.transitsplit=1 || exit 1
$B $W $M $O m_nds -Dnlu.transitsplit=1 || exit 1
$B $W $M $O m_ndsg -Dnlu.transitsplit=1 -Dprobe.llm=$L -Dprobe.llmmiss=$D/gmiss_ndsg.txt || exit 1
echo ALLDONE
