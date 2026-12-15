"""Locked test for DictaBERT-tiny (intent_v2, int8 ONNX) and its combinations, from saved results only:
the research session's one locked run (metrics.json, onnx_int8_normalized: accuracy + list of errors with label and prob)
and runs/locked_r2lite.json (the classifier and Gemma v2, one run each). Nothing is run on the locked test here.
The rows DictaBERT got right have no saved prob. metrics.json says 3 in-scope rows were not acted on at 0.56: two are in
the errors list (181, 245); the third (X) is a row it got right with prob < 0.56, unknown which. Cascades that depend on X
are given as a range over every candidate.
Usage: locked_dicta.py <metrics.json>"""
import sys, json
sys.path.insert(0, "/home/user/ozer-llm/bench"); sys.path.insert(0, "/home/user/ozer-llm")
import bench, tools
R = json.load(open("/home/user/ozer-llm/runs/locked_r2lite.json", encoding="utf-8"))["rows"]
M = json.load(open(sys.argv[1], encoding="utf-8"))["onnx_int8_normalized"]
EXEC, OOS = 0.56, "OUT_OF_SCOPE"
assert M["n"] == len(R) == 292
ERR = {i: (lab, p) for i, gold, lab, p in M["errors"]}
for i, gold, lab, p in M["errors"]:
    assert R[i]["gold"] == gold, (i, gold, R[i]["gold"])
assert round(1 - len(ERR) / len(R), 4) == M["accuracy"]
def gemma_app(r):
    calls = tools.normalize(tools.parse_all(r["model_out"])) if r["model_out"] else None
    return OOS if calls and calls[0][0] in bench.OFFER else r["model"]
GA = [gemma_app(r) for r in R]
CLF = [r["clf"] if r["clf"] != OOS and r["clf_conf"] >= EXEC else OOS for r in R]
inscope_ok = [i for i, r in enumerate(R) if r["gold"] != OOS and i not in ERR]
def dicta(x):  # DictaBERT as in the app (acts only in scope and >= 0.56); x = the unknown low-prob right row
    out = []
    for i, r in enumerate(R):
        if i in ERR:
            lab, p = ERR[i]; out.append(lab if lab != OOS and p >= EXEC else OOS)
        elif i == x: out.append(OOS)
        else: out.append(r["gold"])
    return out
# check against metrics.json: in-scope acted share and accuracy, OOS acted as something else
d0 = dicta(inscope_ok[0]); ins = [i for i, r in enumerate(R) if r["gold"] != OOS]
acted = [i for i in ins if d0[i] != OOS]
assert len(acted) == round(M["in_scope_executed_share"] * len(ins)), len(acted)
assert round(sum(d0[i] == R[i]["gold"] for i in acted) / len(acted), 4) == M["in_scope_executed_accuracy"]
assert sum(d0[i] != OOS for i, r in enumerate(R) if r["gold"] == OOS) == M["oos"]["executed_as_something_else"]
def chain(*layers):
    return [next((l[i] for l in layers if l[i] != OOS), OOS) for i in range(len(R))]
def stats(p, rows):
    ok = sum(p[i] == R[i]["gold"] for i in rows)
    wrong = sum(p[i] != R[i]["gold"] and p[i] != OOS for i in rows)
    oosr = [i for i in rows if R[i]["gold"] == OOS]
    return ok, wrong, sum(p[i] == OOS for i in oosr), len(oosr)
def row(name, f, rows):
    vals = [stats(f(x), rows) for x in inscope_ok]
    lo, hi = min(vals), max(vals)
    oks = sorted({v[0] for v in vals}); ws = sorted({v[1] for v in vals}); os_ = sorted({v[2] for v in vals})
    rng = lambda s: str(s[0]) if len(s) == 1 else f"{s[0]}–{s[-1]}"
    n = len(rows)
    pc = rng([round(100 * o / n, 1) for o in oks])
    return f"| {name} | {rng(oks)}/{n} ({pc}%) | {rng(ws)} | {rng(os_)}/{vals[0][3]} |"
ALL = list(range(len(R)))
NT = [i for i, r in enumerate(R) if r["gold"] not in bench.TRANSIT_INTENTS] if hasattr(bench, "TRANSIT_INTENTS") else \
     [i for i, r in enumerate(R) if r["gold"] not in {"GET_DEPARTURES", "FIND_ROUTE", "NEARBY_STOPS", "SEARCH_STOP", "LINE_INFO", "LINE_SCHEDULE", "TRANSIT_DIAL"}]
CONF = [
    ("המסווג של היום, כמו באפליקציה", lambda x: CLF),
    ("DictaBERT-tiny במקום המסווג, כמו באפליקציה (סף 0.56)", lambda x: dicta(x)),
    ("Gemma v2 לבד (הצעה לא נספרת)", lambda x: GA),
    ("המסווג, ואחריו DictaBERT-tiny כשהמסווג לא פועל", lambda x: chain(CLF, dicta(x))),
    ("המסווג, ואחריו Gemma v2", lambda x: chain(CLF, GA)),
    ("DictaBERT-tiny, ואחריו Gemma v2", lambda x: chain(dicta(x), GA)),
    ("המסווג, אחריו DictaBERT-tiny, ואחריו Gemma v2", lambda x: chain(CLF, dicta(x), GA)),
]
for title, rows in (("כל הבדיקה הנעולה (292)", ALL), (f"בלי בקשות תחבורה ({len(NT)})", NT)):
    print(f"\n### {title}\n\n| שילוב | נכון | פעולה שגויה | oos שנשאר בלי פעולה |\n|---|---|---|---|")
    for name, f in CONF: print(row(name, f, rows))
