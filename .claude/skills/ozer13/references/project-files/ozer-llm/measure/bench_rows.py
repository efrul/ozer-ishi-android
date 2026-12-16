"""Bench rows (research bench, test rows) for finished CorpusEval runs. Offers ("did you mean") count as not understood.
Usage: bench_rows.py NAME=corpus_dir [...]"""
import sys, collections
sys.path.insert(0, "/home/user/work/cwt/.claude/skills/ozer13/scripts/research")
import nlu_data
_pred = nlu_data.predict
OFF = collections.Counter(); CUR = [None]
def p(r):
    if r["title"] == "התכוונת ל…?":
        OFF[CUR[0]] += 1; return "nu"
    return _pred(r)
nlu_data.predict = p
ref = None
print(nlu_data.HEADER); print(nlu_data.SEP)
for a in sys.argv[1:]:
    name, d = a.split("=", 1)
    CUR[0] = name
    test = nlu_data.splits(d)[1]
    if ref is None: ref = [r["text"] for r in test]
    assert [r["text"] for r in test] == ref, name
    print(nlu_data.summarize(name, [r["rules"] for r in test], test))
print(f"test rows {len(ref)}; offers counted as not understood: {dict(OFF)}")
