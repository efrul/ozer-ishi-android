"""Gemma (lite file) on every test row of the benchmark, once: text -> output, for scoring any configuration offline.
Usage: allrows.py LITE_FILE OUT.json [CORPUS_DIR]"""
import sys, json
sys.path.insert(0, "/home/user/ozer-llm"); sys.path.insert(0, "/home/user/work/cwt/.claude/skills/ozer13/scripts/research")
import nlu_data, evaluate
lite, out = sys.argv[1], sys.argv[2]
corpus = sys.argv[3] if len(sys.argv) > 3 else "/home/user/work/corpus_base"
_, test = nlu_data.splits(corpus)
texts = sorted({r["text"] for r in test})
evaluate.LITE = lite
outs = evaluate.lite_generate(texts)
json.dump(dict(zip(texts, outs)), open(out, "w", encoding="utf-8"), ensure_ascii=False)
print(len(texts), "texts")
