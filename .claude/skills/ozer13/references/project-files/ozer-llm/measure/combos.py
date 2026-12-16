"""Bench rows for every combination, at label level, from finished runs (no model is run here).
Usage: combos.py [DICTA_TSV]   (DICTA_TSV: text<TAB>label<TAB>prob[...] from nlu_finetune NLU_EXTRA, optional)"""
import sys, json, os, collections
sys.path.insert(0, "/home/user/ozer-llm/bench"); sys.path.insert(0, "/home/user/ozer-llm")
sys.path.insert(0, "/home/user/work/cwt/.claude/skills/ozer13/scripts/research")
import bench, nlu_data, tools
W = "/home/user/work"
_pred = nlu_data.predict
OFFERS = collections.Counter()
def _pred_offer_nu(r):  # a "did you mean" offer from the model does nothing until tapped: same as not understood
    if r["title"] == "התכוונת ל…?":
        OFFERS[CUR] += 1
        return "nu"
    return _pred(r)
nlu_data.predict = _pred_offer_nu
CUR = None
def test_of(d):
    global CUR
    CUR = d
    return nlu_data.splits(f"{W}/{d}")[1]
base, nonlu = test_of("corpus_base"), test_of("corpus_nonlu")
assert [r["text"] for r in base] == [r["text"] for r in nonlu]
gem = json.load(open("/home/user/ozer-llm/bench/all_r2lite.json", encoding="utf-8"))
OFFER = bench.OFFER | {"web_search", "weather"}  # as in the app: offered, or a reply with a search button
def gemma(text):
    o = gem.get(text)
    calls = tools.normalize(tools.parse_all(o)) if o else None
    if calls and any(n in OFFER for n, _ in calls): calls = None
    return bench.label(calls)
dicta = {}
if len(sys.argv) > 1:
    for l in open(sys.argv[1], encoding="utf-8"):
        p = l.rstrip("\n").split("\t")
        if len(p) >= 3 and p[0] != "text": dicta[p[0]] = (p[1], float(p[2]))
def d_or(text, t, else_=lambda x: "nu"):
    """DictaBERT acts like the classifier in the app: only above its threshold, and never on out-of-scope."""
    lab, pr = dicta[text]
    return lab if pr >= t and "oos" not in nlu_data.to_ozer(lab) else else_(text)
rows = []
def add(name, preds):
    rows.append(nlu_data.summarize(name, preds, base))
pick = lambda first, then: [f["rules"] if f["rules"] != "nu" else then(f["text"]) for f in first]
add("1. הכללים בלי מסווג", [r["rules"] for r in nonlu])
add("2. הכללים + המסווג של היום (האפליקציה היום)", [r["rules"] for r in base])
add("3. הכללים + המסווג + Gemma v2", pick(base, gemma))
add("4. הכללים + Gemma v2 במקום המסווג", pick(nonlu, gemma))
for d, name in (("corpus_gemma", "3א. כמו 3, דרך האפליקציה עצמה"), ("corpus_gemma_nonlu", "4א. כמו 4, דרך האפליקציה עצמה")):
    if os.path.exists(f"{W}/{d}/out-massive.tsv") and os.path.getsize(f"{W}/{d}/out-massive.tsv") > 2_000_000:
        add(name, [r["rules"] for r in test_of(d)])
if dicta:
    for t in (0.5, 0.8):
        add(f"5. הכללים + DictaBERT-tiny במקום המסווג (סף {t})", pick(nonlu, lambda x: d_or(x, t)))
    for t in (0.5, 0.8):
        add(f"6. הכללים + DictaBERT-tiny (סף {t}) + Gemma v2 כשהוא לא בטוח", pick(nonlu, lambda x: d_or(x, t, gemma)))
    add("7. הכללים + המסווג + DictaBERT-tiny (סף 0.8)", pick(base, lambda x: d_or(x, 0.8)))
print(nlu_data.HEADER); print(nlu_data.SEP); print("\n".join(rows))
print("\nהצעות 'התכוונת ל…?' של Gemma דרך האפליקציה (נספרו כ'לא הבנתי'):", dict(OFFERS))
