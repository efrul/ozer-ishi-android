"""The log (146 requests, 129 scored) with DictaBERT-tiny, end to end through the combined app (LlmProbe + hook_nlu override).
Verdicts: the reference verdicts of logscore.py (today's app, or classifier + Gemma v2), and hand verdicts (15.12 ~20:20) for the
rows whose reply changed. The script checks that the hand verdicts cover exactly the scored rows whose reply changed.
Runs: d = DictaBERT instead of the classifier (threshold 0.56 / 0.97); a = the classifier first, DictaBERT only where it would
not act (threshold 0.56 / 0.9 / 0.97); g = with Gemma v2 after them."""
import json, sys, io, runpy, contextlib, collections
with contextlib.redirect_stdout(io.StringIO()):
    g = runpy.run_path("/home/user/ozer-llm/measure/logscore.py", run_name="logscore")
L, SCORED, base, gemma = g["L"], g["SCORED"], g["base"], g["gemma"]
P, D = "/home/user/work/probe4/", "/home/user/work/dz/"
ld = lambda f: [json.loads(l) for l in open(f, encoding="utf-8")]
s = lambda r: (r["title"], r["ask"], tuple(r["actions"][:4]), r["hero"], r["text"][:70])
W, U, A, R, O = "W", "U", "A", "R", "O"
HAND = {
    "d56": {8: W, 15: W, 17: W, 34: W, 38: W, 46: W, 50: U, 90: U, 96: O, 97: W, 132: W},
    "d97": {8: A, 15: W, 17: W, 34: W, 38: W, 46: A, 50: U, 90: U, 96: O, 132: U},
    "a56": {8: W, 15: W, 17: W, 97: W, 132: W},
    "a90": {15: W, 17: W},
    "a97": {},
    "d56g": {8: W, 15: W, 17: W, 34: W, 38: W, 46: W, 50: R, 90: U, 97: W, 132: W},
    "d97g": {15: W, 17: W, 34: W, 38: W, 46: A, 50: R, 90: U},
    "a56g": {8: W, 15: W, 17: W, 97: W, 132: W},
    "a90g": {15: W, 17: W},
}
NAMES = {"d56": "DictaBERT-tiny במקום המסווג, סף 0.56", "d97": "DictaBERT-tiny במקום המסווג, סף 0.97",
         "a56": "המסווג, ואחריו DictaBERT-tiny (סף 0.56)", "a90": "המסווג, ואחריו DictaBERT-tiny (סף 0.9)",
         "a97": "המסווג, ואחריו DictaBERT-tiny (סף 0.97)",
         "d56g": "DictaBERT-tiny (0.56) במקום המסווג, ואחריו Gemma v2", "d97g": "DictaBERT-tiny (0.97) במקום המסווג, ואחריו Gemma v2",
         "a56g": "המסווג, DictaBERT-tiny (0.56), ואחריו Gemma v2", "a90g": "המסווג, DictaBERT-tiny (0.9), ואחריו Gemma v2"}
refB, refG = ld(P + "c_base.jsonl"), ld(P + "c_gemma.jsonl")
rows = [("2. הכללים והמסווג (האפליקציה היום)", lambda i: base(i, True)),
        ("3. הכללים, המסווג ו-Gemma v2", lambda i: gemma(i, True))]
for n, h in HAND.items():
    ref, rv = (refG, lambda i: gemma(i, True)) if n.endswith("g") else (refB, lambda i: base(i, True))
    x = ld(D + f"c_{n}.jsonl")
    changed = {i for i in SCORED if s(x[i]) != s(ref[i])}
    assert changed == set(h), (n, sorted(changed ^ set(h)))
    rows.append((NAMES[n], lambda i, h=h, rv=rv: h.get(i, rv(i))))
print("| צירוף | נכון | בהקשה אחת | לא הבין | שגוי | הציע משהו על משפט שאינו בקשה | מתוך 35 שהאפליקציה פספסה: נכון / בהקשה |")
print("|---|---|---|---|---|---|---|")
for name, f in rows:
    c = collections.Counter(f(i) for i in SCORED)
    fx = collections.Counter(f(i) for i in SCORED if L[i][0] == "fix")
    assert sum(c.values()) == len(SCORED)
    print(f"| {name} | {c['R']} | {c['A']} | {c['U']} | {c['W']} | {c['O']} | {fx['R']} / {fx['A']} |")
