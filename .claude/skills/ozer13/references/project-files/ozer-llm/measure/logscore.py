"""Scores the 146 requests of the 15.12 log end to end, per configuration.
Verdicts were judged by hand from the app's own replies (probe4/c_*.jsonl on the combined version, 15.12 ~17:00):
R = did or answered the right thing; A = the right thing is one tap away (an offer, a clarifying question, or a
"did you mean" chip that is right); U = not understood, nothing right offered; W = did or answered something wrong;
O = (noise only) offered something nobody asked for. missing / unclear rows are left out (17), as in log_labels.
Usage: logscore.py [DICTA_LOG_TSV]"""
import sys, json, collections
sys.path.insert(0, "/home/user/ozer-llm/eval"); sys.path.insert(0, "/home/user/ozer-llm/bench"); sys.path.insert(0, "/home/user/ozer-llm")
from log_labels import L
sys.path.insert(0, "/home/user/work/cwt/.claude/skills/ozer13/scripts/research")
import bench, tools, nlu_data
P = "/home/user/work/probe4/"
texts = [json.loads(l)["in"] for l in open(P + "c_base.jsonl", encoding="utf-8")]
BASE = {0: "A", 8: "A", 14: "R", 16: "R", 18: "R", 83: "A", 110: "A", 114: "A", 120: "A", 121: "A", 127: "A", 129: "A", 142: "R",
        71: "W", 136: "W", 32: "R", 47: "R", 85: "R", 86: "R", 143: "R"}
DEFAULT = {"ok": "R", "noise": "R", "transit": "R", "fix": "U", "grab": "W"}
GEMMA = {1: "A", 8: "R", 11: "A", 15: "R", 17: "R", 48: "O", 60: "R", 61: "R", 70: "A", 83: "A", 91: "R", 96: "O", 97: "R",
         99: "O", 107: "R", 109: "R", 110: "R", 114: "R", 115: "R", 122: "A", 123: "R", 127: "R", 132: "A", 138: "A",
         140: "R", 141: "R"}
CLASSIFIER_ONLY = {46: "R"}  # a short headset request: only the classifier gets it (bluetooth settings); without it: nu (wrong chip)
SCORED = [i for i in range(146) if L[i][0] not in ("missing", "unclear", "bug")]
def base(i, clf):
    if i == 46: return "R" if clf else "U"
    return BASE.get(i, DEFAULT[L[i][0]])
def gemma(i, clf):
    if i == 46: return "R" if clf else "A"
    return GEMMA.get(i, base(i, clf))
def gold_label(i):
    k, acc = L[i]
    if k == "noise": return "nu"
    return bench.label(tools.normalize(tools.parse_all("\n".join(acc[0])))) if acc else None
dicta = {}
if len(sys.argv) > 1:
    for l in open(sys.argv[1], encoding="utf-8"):
        p = l.rstrip("\n").split("\t")
        if len(p) >= 3 and p[0] != "text": dicta[p[0]] = (p[1], float(p[2]))
def dicta_v(i, t, then):
    """DictaBERT runs only where the rules did not understand (base verdict U/A from a nu reply, or noise)."""
    b = base(i, False)
    nu = b in ("U", "A") and i not in (0, 120, 121) or L[i][0] == "noise"  # 0/120/121: the rules ask a question, nothing falls through
    if not nu: return b
    lab, pr = dicta[texts[i]]
    if pr < t or "oos" in nlu_data.to_ozer(lab): return then(i)
    if L[i][0] == "noise": return "W"
    return "R*" if gold_label(i) in nlu_data.to_ozer(lab) else "W"
CONF = [("1. הכללים בלי מסווג", lambda i: base(i, False)),
        ("2. הכללים + המסווג (האפליקציה היום)", lambda i: base(i, True)),
        ("3. הכללים + המסווג + Gemma v2", lambda i: gemma(i, True)),
        ("4. הכללים + Gemma v2 במקום המסווג", lambda i: gemma(i, False))]
if dicta:
    for t in (0.5, 0.8):
        CONF.append((f"5. הכללים + DictaBERT-tiny במקום המסווג (סף {t})", lambda i, t=t: dicta_v(i, t, lambda j: base(j, False))))
    for t in (0.5, 0.8):
        CONF.append((f"6. הכללים + DictaBERT-tiny (סף {t}) + Gemma v2", lambda i, t=t: dicta_v(i, t, lambda j: gemma(j, False))))
print("| צירוף | נכון | בהקשה אחת | לא הבין | שגוי | הציע סתם (רעש) | מתוך 35 שהאפליקציה פספסה אתמול: נכון / בהקשה |")
print("|---|---|---|---|---|---|---|")
for name, f in CONF:
    c = collections.Counter(f(i)[0] for i in SCORED)
    fx = collections.Counter(f(i)[0] for i in SCORED if L[i][0] == "fix")
    print(f"| {name} | {c['R']} | {c['A']} | {c['U']} | {c['W']} | {c['O']} | {fx['R']} / {fx['A']} |")
print(f"\n{len(SCORED)} בקשות נספרו (בלי 5 שאין לאפליקציה יכולת כזאת ו-12 בלי תשובה אחת נכונה).")
if dicta: print("אצל DictaBERT 'נכון' פירושו שהכוונה נכונה; הפרטים (שם, מקום, שעה) לא נבדקו, כי הוא מחזיר רק כוונה.")
