"""Lite model on a file of texts (one per line) -> JSON text -> output.  Usage: lite_texts.py LITE IN.txt OUT.json"""
import sys, json
sys.path.insert(0, "/home/user/ozer-llm")
import evaluate
lite, fin, fout = sys.argv[1:4]
texts = list(dict.fromkeys(l.rstrip("\n") for l in open(fin, encoding="utf-8") if l.strip()))
evaluate.LITE = lite
json.dump(dict(zip(texts, evaluate.lite_generate(texts))), open(fout, "w", encoding="utf-8"), ensure_ascii=False)
print(len(texts))
