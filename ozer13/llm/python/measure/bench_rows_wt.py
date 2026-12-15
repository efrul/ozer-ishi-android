"""Bench rows (research bench, test rows) for CorpusEval runs on a given worktree's scoring code.
Offers ("did you mean") count as not understood. "אין לי עדיין יכולת כזו" (no_skill) counts as right for out-of-scope
requests (the research session's correction; nlu_data.judge on the combined branch does not know it).
EXCLUDE=<file>: leave out MASSIVE test rows whose text is in the file (sentences that are also in MASSIVE train).
Usage: bench_rows_wt.py RESEARCH_SCRIPTS_DIR NAME=corpus_dir [...]"""
import sys, os, collections
sys.path.insert(0, sys.argv[1])
import nlu_data
_pred, _judge = nlu_data.predict, nlu_data.judge
OFF = collections.Counter(); CUR = [None]
def p(r):
    if r["title"].startswith("התכוונת"):
        OFF[CUR[0]] += 1; return "nu"
    return _pred(r)
def j(label, row):
    if label == "no_skill" and "oos" in nlu_data.expected(row)[0]:
        return "right"
    return _judge(label, row)
nlu_data.predict = p; nlu_data.judge = j
ref = None
print(nlu_data.HEADER); print(nlu_data.SEP)
for a in sys.argv[2:]:
    name, d = a.split("=", 1)
    CUR[0] = name
    test = nlu_data.splits(d)[1]
    if os.environ.get("EXCLUDE"):
        ex = {l.strip() for l in open(os.environ["EXCLUDE"], encoding="utf-8") if l.strip()}
        test = [r for r in test if not (r["src"] == "massive" and r["text"].strip() in ex)]
    if ref is None: ref = [r["text"] for r in test]
    assert [r["text"] for r in test] == ref, name
    print(nlu_data.summarize(name, [r["rules"] for r in test], test))
print(f"test rows {len(ref)}; offers counted as not understood: {dict(OFF)}")
