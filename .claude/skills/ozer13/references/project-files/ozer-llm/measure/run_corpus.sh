#!/bin/bash
# usage: run_corpus.sh NAME "extra -D options"   (MASSIVE test rows only; outputs copied to /home/user/work/corpus_NAME)
set -e
cd /home/user/work/cwt
N=$1; shift
rm -rf ozer13/app/build/reports/tests/testDebugUnitTest/corpus
JOPTS="-Dmassive.dir=/home/user/work/massive_test $*" bash .claude/skills/ozer13/scripts/lint/coretest.sh CorpusEval > /home/user/work/log_$N.txt 2>&1 || { echo FAIL; tail -30 /home/user/work/log_$N.txt; exit 1; }
rm -rf /home/user/work/corpus_$N; mkdir -p /home/user/work/corpus_$N
cp ozer13/app/build/reports/tests/testDebugUnitTest/corpus/out-*.tsv /home/user/work/corpus_$N/
echo DONE $N; wc -l /home/user/work/corpus_$N/*.tsv
