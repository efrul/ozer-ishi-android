"""Gate study (bench + log only, never the locked test): skip the model when the app's classifier says OUT_OF_SCOPE with
confidence >= G. Usage: gate.py TAG  (needs /tmp/gate_in.txt + /tmp/gate_out.jsonl from NluProbe)"""
import sys, json, collections
sys.path.insert(0, "/home/user/ozer-llm/bench"); sys.path.insert(0, "/home/user/ozer-llm")
import bench, nlu_data, tools
tag = sys.argv[1]
_, test = nlu_data.splits("/home/user/work/rwt/ozer13/app/build/reports/tests/testDebugUnitTest/corpus")
got = {json.loads(l)["text"]: json.loads(l)["out"] for l in open(f"/home/user/ozer-llm/bench/out_{tag}.jsonl", encoding="utf-8")}
ins = open("/tmp/gate_in.txt", encoding="utf-8").read().split("\n")
clf = {t: json.loads(l) for t, l in zip(ins, open("/tmp/gate_out.jsonl", encoding="utf-8"))}
log = json.load(open("/home/user/work/probe4/log_llm_lite.json", encoding="utf-8"))
cats = {}
for l in open("/home/user/work/probe4/log_with_lite.jsonl", encoding="utf-8"):
    r = json.loads(l); cats[r.get("text") or r.get("in")] = r.get("cat")
lines = [nlu_data.HEADER, nlu_data.SEP, nlu_data.summarize("הכללים לבד", [r["rules"] for r in test], test)]
for G in [None, 0.95, 0.9, 0.85, 0.8, 0.7, 0.6, 0.5]:
    preds = []
    for r in test:
        if r["rules"] != "nu": preds.append(r["rules"]); continue
        c = clf[r["text"].replace("\n", " ")]
        if G is not None and c["intent"] == "OUT_OF_SCOPE" and c["conf"] >= G: preds.append("nu"); continue
        o = got[r["text"]]; calls = tools.normalize(tools.parse_all(o)) if o else None
        if calls and any(n in bench.OFFER for n, _ in calls): calls = None
        preds.append(bench.label(calls))
    blocked = sorted(t for t in log if G is not None and clf[t]["intent"] == "OUT_OF_SCOPE" and clf[t]["conf"] >= G
                     and not (log[t] or "").startswith("none"))
    lines.append(nlu_data.summarize(f"r2lite + הצעות, שער {G}", preds, test, f" נחסמים בלוג: {len(blocked)} {blocked[:6]}"))
print("\n".join(lines))
