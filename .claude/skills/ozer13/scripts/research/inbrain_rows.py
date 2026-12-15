"""שורה בפורמט של perfect-measurements-nlu.md על חלק אחד: dev (לבחירת סף) או test (לדיווח).

שימוש: [EXCLUDE=<כפילויות.txt>] python3 -I inbrain_rows.py <scripts/research> <dev|test> <שם> <corpus dir> [<שם> <corpus dir> ...]
dev = הבקשות שלנו שסומנו dev ו-MASSIVE dev; test = שלנו test ו-MASSIVE test. תיקיות corpus - פלט של CorpusEval, גם עם
המודל דרך tools/hook_nlu.py (ענף claude/dictabert-tiny). הכפילויות - הארגומנט השלישי של massive_extra.py.
"""
import os
import sys

sys.path.insert(0, sys.argv[1])
from nlu_data import expected, load, predict, summarize  # noqa: E402

part = sys.argv[2]
a = sys.argv[3:]
# EXCLUDE=<קובץ>: משפטי MASSIVE שמופיעים גם בחלק האימון (כפילויות של MASSIVE עצמו) - לא נספרים
EX = set(l.rstrip("\n") for l in open(os.environ["EXCLUDE"], encoding="utf-8")) if os.environ.get("EXCLUDE") else set()
for name, d in zip(a[0::2], a[1::2]):
    rows = []
    for src, f in (("ozer", "out-ozer.tsv"), ("massive", "out-massive.tsv")):
        for r in load(os.path.join(d, f)):
            if r["part"] != part or (src == "massive" and r["text"] in EX):
                continue
            row = {"src": src, "text": r["text"], "label": r["expect"], "expect": r["expect"], "part": r["part"],
                   "rules": predict(r), "id": r["id"]}
            row["group"] = expected(row)[1]
            rows.append(row)
    print(summarize(name, [r["rules"] for r in rows], rows, f" {len(rows)} |"))
