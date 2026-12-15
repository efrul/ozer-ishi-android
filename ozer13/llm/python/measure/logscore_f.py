"""The 15.12 log on the rule-fixes version (claude/ozer-combined 503915c = rule fixes 46271e8 + the rest), per configuration.
Rows whose reply did not change from the 218764e run keep their verdict from logscore.py; the rows that changed were judged
by hand from probe6/c_*.jsonl (row numbers only, no log text here). Verdicts as in logscore.py.
Usage: logscore_f.py [DICTA_VARIANTS_JSON]  (DictaBERT rows: {name: {row: verdict}} for rows that differ from the classifier run)"""
import sys, io, contextlib, json
with contextlib.redirect_stdout(io.StringIO()):
    sys.argv, _a = ["logscore.py"], sys.argv
    sys.path.insert(0, "/home/user/ozer-llm/measure")
    import logscore as S
    sys.argv = _a
# changed rows on the rule-fixes version, same in all four configurations except where noted
NEW = {1: "A", 8: "R", 11: "R", 45: "R", 46: "A", 53: "R", 70: "R", 91: "U", 92: "R", 102: "R", 104: "R", 107: "R",
       109: "R", 110: "R", 114: "R", 115: "R", 122: "A", 123: "R", 127: "R", 136: "R", 138: "R", 140: "R", 141: "R"}
def base(i, clf):
    if i == 46 and not clf: return "U"          # unchanged: without the classifier, not understood
    return NEW.get(i, S.base(i, clf))
def gemma(i, clf):
    if i == 46: return "A"                       # an offer of bluetooth settings (with the classifier: now an offer, not done)
    if i == 91: return "R"                       # unchanged: Gemma answers it
    return NEW.get(i, S.gemma(i, clf))
FIX = [i for i in S.SCORED if S.L[i][0] == "fix"]
def row(name, f):
    v = [f(i) for i in S.SCORED]
    c = {k: v.count(k) for k in "RAUWO"}
    fx = [f(i) for i in FIX]
    return f"| {name} | {c['R']} | {c['A']} | {c['U']} | {c['W']} | {c['O']} | {fx.count('R')} / {fx.count('A')} |"
print("| צירוף | נכון | בהקשה אחת | לא הבין | שגוי | הציע משהו על משפט שאינו בקשה | מתוך 35 שהאפליקציה פספסה: נכון / בהקשה |")
print("|---|---|---|---|---|---|---|")
print(row("1. הכללים בלי מסווג", lambda i: base(i, False)))
print(row("2. הכללים והמסווג (האפליקציה היום)", lambda i: base(i, True)))
print(row("3. הכללים, המסווג ו-Gemma v2", lambda i: gemma(i, True)))
print(row("4. הכללים ו-Gemma v2 במקום המסווג", lambda i: gemma(i, False)))
if len(sys.argv) > 1:
    for name, d in json.load(open(sys.argv[1], encoding="utf-8")).items():
        ref = gemma if d.get("_gemma") else base
        print(row(name, lambda i, d=d, ref=ref: d.get(str(i), ref(i, True))))
print(f"\n{len(S.SCORED)} בקשות נספרו; {len(FIX)} מהן לא הובנו באפליקציה של 14.12.")
