"""The app's locked test (292, written before any training) - ONCE per model version, at the end.
Checks the SHA-256 first, like nlu/python/eval_locked.py. Maps the first call to the schema_v2 intent; none -> OUT_OF_SCOPE.
In the same single run it also gets the shipped classifier's intent and confidence per row (NluProbe through coretest.sh,
the same model as nlu/python/eval_locked.py) and scores the app's order: the classifier answers when its intent is in scope
and its confidence >= execute; otherwise the model (LlmFallback runs only then). Per-row results are kept without texts.
Usage: eval_locked_llm.py MODEL_DIR TAG [--lite FILE]   (writes runs/locked_TAG.json; refuses to run twice for one TAG)"""
import hashlib, json, os, sys, collections, subprocess, tempfile
sys.path.insert(0, "/home/user/ozer-llm")
import evaluate, tools

D = "/home/user/src/ozer-ishi-android/ozer13/nlu/data/"
MAP = {"departures": "GET_DEPARTURES", "route": "FIND_ROUTE", "nearby_stops": "NEARBY_STOPS", "search_stop": "SEARCH_STOP",
       "line_info": "LINE_INFO", "schedule": "LINE_SCHEDULE", "transit_dial": "TRANSIT_DIAL", "open_app": "OPEN_APP",
       "camera": "OPEN_APP", "call": "MAKE_CALL", "sms": "SEND_SMS", "whatsapp": "SEND_SMS", "alarm": "SET_ALARM",
       "reminder": "SET_REMINDER", "timer": "SET_TIMER", "time": "GET_TIME_DATE", "date": "GET_TIME_DATE",
       "zmanim": "GET_TIME_DATE", "wifi": "TOGGLE_WIFI", "bluetooth": "TOGGLE_BLUETOOTH", "volume": "SET_VOLUME",
       "sound_mode": "SET_VOLUME", "flashlight": "FLASHLIGHT", "battery": "BATTERY_STATUS", "weather": "WEATHER_QUERY",
       "web_search": "WEB_SEARCH", "wiki": "WEB_SEARCH"}


def main():
    model, tag = sys.argv[1], sys.argv[2]
    out = f"/home/user/ozer-llm/runs/locked_{tag}.json"
    if os.path.exists(out): sys.exit(f"already ran for {tag}: {out}")
    # like nlu/python/eval_locked.py: the digest is of source/test_locked_v2.txt, the rows come from the jsonl built from it
    want = open(D + "test_locked_v2.sha256").read().split()[0]
    if hashlib.sha256(open(D + "source/test_locked_v2.txt", "rb").read()).hexdigest() != want: sys.exit("sha256 mismatch")
    raw = open(D + "test_locked_v2.jsonl", "rb").read()
    rows = [json.loads(l) for l in raw.decode("utf-8").splitlines() if l.strip()]
    texts = [r["text"] for r in rows]
    tdir = tempfile.mkdtemp(); fin, fout = tdir + "/in.txt", tdir + "/out.jsonl"
    open(fin, "w", encoding="utf-8").write("\n".join(texts) + "\n")
    subprocess.run(["bash", ".claude/skills/ozer13/scripts/lint/coretest.sh", "NluProbe"], cwd="/home/user/src/ozer-ishi-android",
                   env=dict(os.environ, EXTRA="/home/user/work/probe5/NluProbe.java", JOPTS=f"-Dprobe.in={fin} -Dprobe.out={fout}"),
                   check=True, stdout=subprocess.DEVNULL)
    clf = [json.loads(l) for l in open(fout, encoding="utf-8")]
    os.remove(fin); os.remove(fout); os.rmdir(tdir)
    assert len(clf) == len(rows), (len(clf), len(rows))
    if "--lite" in sys.argv:
        evaluate.LITE = sys.argv[sys.argv.index("--lite") + 1]
        outs = evaluate.lite_generate(texts)
    else:
        import torch, sentencepiece as spm
        from transformers import Gemma3ForCausalLM
        torch.set_num_threads(4)
        sp = spm.SentencePieceProcessor(model_file="/home/user/ext/tok/tokenizer_gemma3.model")
        m = Gemma3ForCausalLM.from_pretrained(model, torch_dtype=torch.float32).eval()
        outs = evaluate.generate(m, sp, texts)
    ok, conf, per = 0, collections.Counter(), collections.defaultdict(lambda: [0, 0])
    clf_ok = casc_ok = 0; casc_conf = collections.Counter(); per_row = []
    for r, o, c in zip(rows, outs, clf):
        calls = evaluate.parse_out(o)
        pred = "OUT_OF_SCOPE" if not calls else MAP.get(calls[0][0], "OUT_OF_SCOPE")
        per[r["intent"]][1] += 1
        if pred == r["intent"]:
            ok += 1; per[r["intent"]][0] += 1
        else:
            conf[(r["intent"], pred)] += 1
        clf_ok += c["intent"] == r["intent"]
        use_clf = c["intent"] != "OUT_OF_SCOPE" and c["conf"] >= c["exec"]
        casc = c["intent"] if use_clf else pred
        casc_ok += casc == r["intent"]
        if casc != r["intent"]: casc_conf[(r["intent"], casc)] += 1
        per_row.append({"gold": r["intent"], "clf": c["intent"], "clf_conf": round(c["conf"], 4), "model": pred,
                        "model_out": o, "cascade": casc})
    res = {"n": len(rows), "sha256": want, "accuracy": ok / len(rows), "classifier_accuracy": 0.952054794520548,
           "per_intent": {k: v[0] / v[1] for k, v in sorted(per.items())},
           "confusions": [[a, b, c] for (a, b), c in conf.most_common()],
           "classifier_here": clf_ok / len(rows), "cascade_accuracy": casc_ok / len(rows),
           "cascade_confusions": [[a, b, c] for (a, b), c in casc_conf.most_common()], "rows": per_row}
    json.dump(res, open(out, "w"), ensure_ascii=False, indent=1)
    print(json.dumps({k: res[k] for k in ("n", "accuracy", "classifier_accuracy", "classifier_here", "cascade_accuracy")}),
          "\nmodel confusions:", res["confusions"][:12], "\ncascade confusions:", res["cascade_confusions"][:12])


if __name__ == "__main__":
    main()
