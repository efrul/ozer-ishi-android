"""ההסתברויות של המודל המיוצא (model.int8.onnx) לרשימת משפטים - לקובץ override של hook_nlu.py.

שימוש: python -I predict_onnx.py <תיקיית הייצוא> <משפטים.txt (שורה למשפט)> <פלט.tsv> [קובץ override קיים להמשך]
הפלט: משפט<TAB>22 הסתברויות בסדר של labels.json (= סדר intent_v2). משפט שכבר בקובץ הקיים לא מחושב שוב.
"""
import json
import os
import sys
import time

import numpy as np
import onnxruntime as ort
from transformers import AutoTokenizer


def main():
    d, src, out = sys.argv[1:4]
    prev = sys.argv[4] if len(sys.argv) > 4 else None
    meta = json.load(open(os.path.join(d, "labels.json"), encoding="utf-8"))
    tok = AutoTokenizer.from_pretrained(d)
    have = {}
    if prev and os.path.exists(prev):
        for line in open(prev, encoding="utf-8"):
            p = line.rstrip("\n").split("\t")
            if len(p) > 1:
                have[p[0]] = line.rstrip("\n")
    texts = []
    seen = set(have)
    for line in open(src, encoding="utf-8"):
        t = line.rstrip("\n")
        if t and t not in seen and "\t" not in t:
            seen.add(t)
            texts.append(t)
    so = ort.SessionOptions()
    so.intra_op_num_threads = int(os.environ.get("THREADS", "2"))
    s = ort.InferenceSession(os.path.join(d, "model.int8.onnx"), so, providers=["CPUExecutionProvider"])
    order = sorted(range(len(texts)), key=lambda i: len(texts[i]))
    probs = [None] * len(texts)
    t0 = time.time()
    for i in range(0, len(order), 64):
        idx = order[i:i + 64]
        enc = tok([texts[j] for j in idx], padding=True, truncation=True, max_length=meta["max_len"], return_tensors="np")
        P = s.run(["probs"], {"input_ids": enc["input_ids"].astype(np.int64),
                              "attention_mask": enc["attention_mask"].astype(np.int64)})[0]
        for j, p in zip(idx, P):
            probs[j] = p
    with open(out, "w", encoding="utf-8") as f:
        for line in have.values():
            f.write(line + "\n")
        for t, p in zip(texts, probs):
            f.write(t + "\t" + "\t".join(repr(float(x)) for x in p) + "\n")
    print(f"{len(texts)} new, {len(have)} kept, {time.time() - t0:.1f}s", file=sys.stderr)


if __name__ == "__main__":
    main()
