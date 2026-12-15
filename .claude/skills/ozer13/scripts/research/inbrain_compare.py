"""שתי ריצות של CorpusEval (למשל המסווג של היום מול DictaBERT דרך hook_nlu.py) - בקשה מול בקשה.

שימוש: python3 -I inbrain_compare.py <scripts/research> <תיקייה א> <תיקייה ב> <פלט.md>
       PARTS=dev,test python3 -I inbrain_compare.py ...  - רק החלקים האלה של MASSIVE (למשל כשהמודל אומן על train)
       EXCLUDE=<כפילויות.txt> - בלי משפטי MASSIVE שמופיעים גם ב-train (הארגומנט השלישי של massive_extra.py)
לכל סט (ozer, massive, dialogs): כמה בקשות עברו מתוצאה לתוצאה (נכון / לא הבנתי / שגוי / פעולה שגויה), ודוגמאות
(לא מ-MASSIVE: המשפטים שלו לא נכנסים למאגר).
"""
import collections
import os
import sys

sys.path.insert(0, sys.argv[1])
import corpus_score as cs  # noqa: E402
from corpus_labels import MASSIVE  # noqa: E402

A, B, out = sys.argv[2], sys.argv[3], sys.argv[4]
PARTS = set(filter(None, os.environ.get("PARTS", "").split(",")))
# EXCLUDE=<קובץ>: משפטי MASSIVE שמופיעים גם בחלק האימון (כפילויות של MASSIVE עצמו) - לא נספרים
EXCL = set(l.rstrip("\n") for l in open(os.environ["EXCLUDE"], encoding="utf-8")) if os.environ.get("EXCLUDE") else set()
BAD = {"acted": "פעולה שגויה", "propose": "פעולה שגויה (לאישור)", "wrong": "שגוי", "nu": "לא הבנתי", "right": "נכון"}


def rows(d, name):
    p = os.path.join(d, name)
    return cs.load(p) if os.path.exists(p) else []


def expect_of(src, r):
    if src == "massive":
        labels, grp = MASSIVE.get(r["expect"], ({"oos"}, "no"))
        return labels, grp
    return r["expect"], ("oos" if r["expect"] == "oos" else "in")


md = ["# DictaBERT-tiny במקום המסווג של היום - בתוך המוח (CorpusEval)", "",
      f"א = `{A}`", f"ב = `{B}`", ""] + ([f"MASSIVE: רק {', '.join(sorted(PARTS))}", ""] if PARTS else [])
for src, name in (("ozer", "out-ozer.tsv"), ("massive", "out-massive.tsv"), ("dialogs", "out-dialogs.tsv")):
    ra, rb = rows(A, name), rows(B, name)
    if src == "massive" and PARTS:
        ra = [r for r in ra if r["part"] in PARTS and r["text"] not in EXCL]
    if not ra or not rb:
        continue
    key = (lambda r: (r["id"], r.get("turn", ""))) if src == "dialogs" else (lambda r: r["id"])
    mb = {key(r): r for r in rb}
    trans = collections.Counter()
    by_grp = collections.defaultdict(collections.Counter)
    ex = collections.defaultdict(list)
    for r in ra:
        s = mb.get(key(r))
        if s is None:
            continue
        exp, grp = expect_of(src, r)
        oa = cs.outcome(r, cs.predict(r), exp)
        ob = cs.outcome(s, cs.predict(s), exp)
        trans[(oa, ob)] += 1
        by_grp[grp][("a", oa)] += 1
        by_grp[grp][("b", ob)] += 1
        # משפטים של MASSIVE לא נכנסים למאגר (backlog.md) - שם רק המספרים
        if oa != ob and src != "massive" and len(ex[(oa, ob)]) < 12:
            ex[(oa, ob)].append((r["id"], r["expect"], r["text"], r["reply"][:60], s["reply"][:60]))
    n = sum(trans.values())
    md += [f"## {src} ({n} בקשות)", "", "| קבוצה | בקשות | נכון א | נכון ב | לא הבנתי א | לא הבנתי ב | שגוי א | שגוי ב | פעולה שגויה א | פעולה שגויה ב |",
           "|---|---|---|---|---|---|---|---|---|---|"]
    for g in sorted(by_grp):
        c = by_grp[g]
        m = sum(v for (w, _), v in c.items() if w == "a")
        cell = lambda w, k: cs.pct(sum(c[(w, x)] for x in k), m)  # noqa: E731
        md.append(f"| {g} | {m} | {cell('a', ['right'])} | {cell('b', ['right'])} | {cell('a', ['nu'])} | {cell('b', ['nu'])} | "
                  f"{cell('a', ['wrong'])} | {cell('b', ['wrong'])} | {cell('a', ['acted', 'propose'])} | {cell('b', ['acted', 'propose'])} |")
    changed = sum(v for (x, y), v in trans.items() if x != y)
    md += ["", f"השתנו {changed} מתוך {n}:", ""]
    for (x, y), v in sorted(trans.items(), key=lambda kv: -kv[1]):
        if x != y:
            md.append(f"- {BAD[x]} -> {BAD[y]}: {v}")
    md += [""]
    for (x, y), lst in sorted(ex.items(), key=lambda kv: -trans[kv[0]]):
        md += [f"### {BAD[x]} -> {BAD[y]} (דוגמאות)", "", "| id | צפוי | בקשה | תשובה א | תשובה ב |", "|---|---|---|---|---|"]
        for i, e, t, a, b in lst:
            md.append(f"| {i} | {e} | {t} | {a.replace('|', '/')} | {b.replace('|', '/')} |")
        md += [""]
open(out, "w", encoding="utf-8").write("\n".join(md) + "\n")
print(out)
