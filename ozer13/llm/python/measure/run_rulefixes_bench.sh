#!/bin/bash
R=/home/user/ozer-llm/measure/run_corpus_wt.sh; W=/home/user/work/fwt; L=/home/user/ozer-llm/bench/all_r2lite.json
$R $W f_base ""
$R $W f_gemma "-Dprobe.llm=$L -Dprobe.llmmiss=/home/user/work/f_miss_gemma.txt"
$R $W f_nonlu "-Dnlu.off=1"
$R $W f_gemma_nonlu "-Dnlu.off=1 -Dprobe.llm=$L -Dprobe.llmmiss=/home/user/work/f_miss_gemma_nonlu.txt"
echo ALLDONE
