#!/usr/bin/env python3
# כמה בקשות יש בכל כוונה של MASSIVE בעברית, לפי המיפוי של מבחן העוזר (yes / part / no).
#   python3 -I massive_freq.py <he-IL.jsonl> <התיקייה של corpus_labels.py>
# he-IL.jsonl מתוך amazon-massive-dataset-1.1.tar.gz (CC BY 4.0). אין כאן שום דבר מיומן הבקשות של המשתמש.
import collections
import json
import sys

sys.path.insert(0, sys.argv[2])
from corpus_labels import MASSIVE  # noqa: E402

rows = [json.loads(line) for line in open(sys.argv[1], encoding="utf-8")]
print(len(rows), dict(collections.Counter(r["partition"] for r in rows)))
count = collections.Counter(r["intent"] for r in rows)
print(len(count), "intents,", len({k.split("_")[0] for k in count}), "domains")
print("unmapped:", [k for k in count if k not in MASSIVE])
total = len(rows)
for group in ("yes", "part", "no"):
    s = sum(n for k, n in count.items() if MASSIVE[k][1] == group)
    print(f"== {group}: {s} ({100 * s / total:.1f}%)")
    for k, n in count.most_common():
        if MASSIVE[k][1] == group:
            print(f"  {k:28s} {n:5d} {100 * n / total:4.1f}%  -> {sorted(MASSIVE[k][0])}")
