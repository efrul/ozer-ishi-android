"""Re-scores a finished bench run (out_TAG.jsonl) under several app policies, without running the model again.
Usage: policy.py TAG"""
import sys, json
sys.path.insert(0, "/home/user/ozer-llm/bench"); sys.path.insert(0, "/home/user/ozer-llm")
import bench, nlu_data, tools
tag = sys.argv[1]
_, test = nlu_data.splits("/home/user/work/rwt/ozer13/app/build/reports/tests/testDebugUnitTest/corpus")
got = {}
for l in open(f"/home/user/ozer-llm/bench/out_{tag}.jsonl", encoding="utf-8"):
    r = json.loads(l); got[r["text"]] = r["out"]
BUTTON = {"web_search", "weather"}  # in the app these are a reply with a search button, nothing opens by itself
POL = {
    "בלי מדיניות": set(),
    "שינוי במכשיר רק מוצע (כמו באפליקציה)": bench.OFFER | BUTTON,
    "וגם פתיחת אפליקציה וניווט רק מוצעים": bench.OFFER | BUTTON | {"open_app", "navigate", "route", "camera"},
}
lines = [nlu_data.HEADER, nlu_data.SEP, nlu_data.summarize("הכללים לבד", [r["rules"] for r in test], test)]
for name, offer in POL.items():
    preds = []
    for r in test:
        if r["rules"] != "nu": preds.append(r["rules"]); continue
        o = got[r["text"]]
        calls = tools.normalize(tools.parse_all(o)) if o else None
        if calls and any(n in offer for n, _ in calls): calls = None
        preds.append(bench.label(calls))
    lines.append(nlu_data.summarize(f"הכללים ואז {tag}, {name}", preds, test))
print("\n".join(lines))
