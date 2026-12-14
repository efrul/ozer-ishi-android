"""Final evaluation, run ONCE after all development: the locked test set and the original v1 holdout/challenge.

  python eval_locked.py            -> prints the summary, writes results/locked_eval.json

1. Locked test (data/test_locked_v2.jsonl, written before any training; its SHA-256 is checked first):
   intent accuracy / macro-F1 / per-intent F1, out-of-scope P/R/F1, transit-vs-device-vs-OOS domain accuracy,
   the execute/ask/reject bands of the shipped thresholds, slots given the gold intent, and end-to-end
   (predicted intent correct AND slots exactly right). Everything runs through the Kotlin runtime (kotlin_cli),
   i.e. the app's own nlu code.
2. Original v1 data (data/original_eval_v2.jsonl: the 100-sentence holdout and the 100-sentence challenge set of the
   uploaded package): the v1 baseline (char TF-IDF + logistic regression, as in the package's run_comparison.py,
   trained on the package's 400 training sentences) against v2. v1 is scored on its own labels; v2 on the v2 labels
   (OPEN_TRANSIT_SCREEN became intent + display=screen), with and without the display flag.
95% confidence intervals: percentile bootstrap over sentences.
"""
from __future__ import annotations
import hashlib
import json
import re
import sys
from collections import Counter, defaultdict
from pathlib import Path

import numpy as np

from common import APP_MODEL, DATA, DOMAIN, INTENTS, read_jsonl
import kotlin_cli
from eval_slots import norm as slot_norm

ROOT = Path(__file__).resolve().parents[1]
MODEL = APP_MODEL  # the model the app ships
META = json.loads((ROOT / "model" / "intent_v2.meta.json").read_text(encoding="utf-8"))
REF_DATE = "2026-12-13"
EXEC, ASK = META["thresholds"]["execute"], META["thresholds"]["ask"]


def boot(correct, n=5000, seed=0):
    c = np.asarray(correct, float)
    if len(c) == 0:
        return (float("nan"), float("nan"))
    rng = np.random.default_rng(seed)
    bs = c[rng.integers(0, len(c), (n, len(c)))].mean(axis=1)
    return float(np.percentile(bs, 2.5)), float(np.percentile(bs, 97.5))


def prf(tp, fp, fn):
    p = tp / (tp + fp) if tp + fp else 0.0
    r = tp / (tp + fn) if tp + fn else 0.0
    return p, r, (2 * p * r / (p + r) if p + r else 0.0)


def predict(texts):
    return kotlin_cli.run(["predict", str(MODEL)], texts)


def slots(rows, intents):
    lines = [json.dumps({"text": r["text"], "intent": i}, ensure_ascii=False) for r, i in zip(rows, intents)]
    return kotlin_cli.run(["slots", REF_DATE], lines)


def slots_exact(gold: dict, pred: dict) -> bool:
    g = {k: slot_norm(v) for k, v in gold.items()}
    pv = {k: slot_norm(v) for k, v in pred["slots"].items()}
    alts = {k: [slot_norm(x) for x in v] for k, v in pred["alts"].items()}
    for k in set(g) | set(pv):
        if k not in g or k not in pv or not (g[k] == pv[k] or g[k] in alts.get(k, [])):
            return False
    return True


def locked():
    src = DATA / "source" / "test_locked_v2.txt"
    want = (DATA / "test_locked_v2.sha256").read_text(encoding="utf-8").split()[0]
    got = hashlib.sha256(src.read_bytes()).hexdigest()
    if got != want:
        sys.exit(f"locked test changed! {got} != {want}")
    rows = read_jsonl(DATA / "test_locked_v2.jsonl")
    preds = predict([r["text"] for r in rows])
    for p in preds:  # the label order of the metadata is the runtime's
        assert META["labels"][int(np.argmax(p["probs"]))] == p["intent"], p
    gold = [r["intent"] for r in rows]
    pi = [p["intent"] for p in preds]
    conf = [p["conf"] for p in preds]
    correct = [a == b for a, b in zip(gold, pi)]

    per = {}
    for lab in INTENTS:
        tp = sum(g == lab and p == lab for g, p in zip(gold, pi))
        fp = sum(g != lab and p == lab for g, p in zip(gold, pi))
        fn = sum(g == lab and p != lab for g, p in zip(gold, pi))
        if tp + fp + fn:
            per[lab] = dict(zip(("p", "r", "f1"), prf(tp, fp, fn)), support=sum(g == lab for g in gold))
    macro = float(np.mean([v["f1"] for v in per.values()]))
    dom_ok = [DOMAIN[g] == DOMAIN[p] for g, p in zip(gold, pi)]
    confusions = Counter((g, p) for g, p in zip(gold, pi) if g != p).most_common(12)

    # thresholds as shipped: execute >= EXEC, suggest in [ASK, EXEC), nothing below ASK
    ex = [c >= EXEC for c in conf]
    band = [ASK <= c < EXEC for c in conf]
    in_scope = [g != "OUT_OF_SCOPE" for g in gold]
    exec_in = [ok for ok, e, s in zip(correct, ex, in_scope) if e and s]
    oos_exec_wrong = sum(1 for g, p, e in zip(gold, pi, ex) if g == "OUT_OF_SCOPE" and e and p != "OUT_OF_SCOPE")
    top2 = []
    for r, p in zip(rows, preds):
        order = np.argsort(p["probs"])[::-1][:2]
        top2.append(r["intent"] in [META["labels"][i] for i in order])

    # slots: given the gold intent (all in-scope sentences; empty gold = nothing should be extracted)
    ins = [r for r in rows if r["intent"] != "OUT_OF_SCOPE"]
    s_gold = slots(ins, [r["intent"] for r in ins])
    s_ok = [slots_exact(r["slots"], s) for r, s in zip(ins, s_gold)]
    s_err = [(r["text"], r["intent"], r["slots"], s["slots"]) for r, s, ok in zip(ins, s_gold, s_ok) if not ok]
    # end to end: the predicted intent, and the slots extracted for it
    pred_in = [p["intent"] for r, p in zip(rows, preds) if r["intent"] != "OUT_OF_SCOPE"]
    s_pred = slots(ins, pred_in)
    e2e = [r["intent"] == pi_ and slots_exact(r["slots"], s) for r, pi_, s in zip(ins, pred_in, s_pred)]
    # display flag (screen vs voice) on transit sentences
    disp = [(r["slots"].get("display") == "screen") == (s["slots"].get("display") == "screen")
            for r, s in zip(ins, s_gold) if r["intent"] in META["transit"]]

    oos_p, oos_r, oos_f = prf(sum(g == p == "OUT_OF_SCOPE" for g, p in zip(gold, pi)),
                              sum(g != "OUT_OF_SCOPE" and p == "OUT_OF_SCOPE" for g, p in zip(gold, pi)),
                              sum(g == "OUT_OF_SCOPE" and p != "OUT_OF_SCOPE" for g, p in zip(gold, pi)))
    errors = [(r["text"], r["intent"], p["intent"], round(p["conf"], 2)) for r, p in zip(rows, preds) if r["intent"] != p["intent"]]
    return {
        "n": len(rows), "sha256": got,
        "accuracy": float(np.mean(correct)), "accuracy_ci95": boot(correct), "macro_f1": macro,
        "domain_accuracy": float(np.mean(dom_ok)), "domain_accuracy_ci95": boot(dom_ok),
        "oos": {"p": oos_p, "r": oos_r, "f1": oos_f, "n": sum(g == "OUT_OF_SCOPE" for g in gold),
                "executed_as_something_else": oos_exec_wrong},
        "thresholds": {"execute": EXEC, "ask": ASK,
                       "in_scope_executed_share": sum(e and s for e, s in zip(ex, in_scope)) / sum(in_scope),
                       "in_scope_executed_accuracy": float(np.mean(exec_in)) if exec_in else None,
                       "suggest_band_share": float(np.mean(band)), "below_ask_share": float(np.mean([c < ASK for c in conf])),
                       "top2_accuracy": float(np.mean(top2))},
        "slots_given_gold_intent": {"n": len(ins), "exact": float(np.mean(s_ok)), "exact_ci95": boot(s_ok),
                                    "errors": s_err},
        "end_to_end": {"n": len(ins), "exact": float(np.mean(e2e)), "exact_ci95": boot(e2e)},
        "display_flag": {"n": len(disp), "accuracy": float(np.mean(disp)) if disp else None},
        "per_intent": per, "confusions": [[a, b, c] for (a, b), c in confusions], "errors": errors,
    }


V1_TRANSIT = {"GET_DEPARTURES", "FIND_ROUTE", "NEARBY_STOPS", "SEARCH_STOP", "LINE_INFO", "OPEN_TRANSIT_SCREEN"}


def v1_norm(s):
    s = s.lower().strip()
    s = re.sub(r'[״”“"׳’\'!?.,;:()\[\]{}]', " ", s)
    return re.sub(r"\s+", " ", s).strip()


def original():
    from sklearn.feature_extraction.text import TfidfVectorizer
    from sklearn.linear_model import LogisticRegression
    from sklearn.pipeline import Pipeline
    d = json.loads((DATA / "original" / "dataset_500.json").read_text(encoding="utf-8"))
    train = [x for x in d["examples"] if x["split"] == "train"]
    v1 = Pipeline([("v", TfidfVectorizer(analyzer="char", ngram_range=(2, 5), min_df=1, sublinear_tf=True, max_features=12000)),
                   ("c", LogisticRegression(max_iter=2000, C=3, class_weight="balanced"))])
    v1.fit([v1_norm(x["text"]) for x in train], [x["label"] for x in train])
    rows = read_jsonl(DATA / "original_eval_v2.jsonl")
    p1 = v1.predict([v1_norm(r["text"]) for r in rows])
    p2 = predict([r["text"] for r in rows])
    s2 = slots(rows, [p["intent"] for p in p2])
    out = {}
    for split in ("holdout", "challenge"):
        idx = [i for i, r in enumerate(rows) if r["split"] == split]
        v1_ok = [p1[i] == rows[i]["label_v1"] for i in idx]
        v1_dom = [(p1[i] in V1_TRANSIT) == (rows[i]["label_v1"] in V1_TRANSIT) for i in idx]
        v2_ok = [p2[i]["intent"] == rows[i]["intent"] for i in idx]
        v2_disp = [p2[i]["intent"] == rows[i]["intent"]
                   and (s2[i]["slots"].get("display") == "screen") == (rows[i]["display"] == "screen") for i in idx]
        v2_dom = [(DOMAIN[p2[i]["intent"]] == "transit") == (DOMAIN[rows[i]["intent"]] == "transit") for i in idx]
        out[split] = {
            "n": len(idx),
            "v1_accuracy_own_labels": float(np.mean(v1_ok)), "v1_ci95": boot(v1_ok),
            "v2_accuracy": float(np.mean(v2_ok)), "v2_ci95": boot(v2_ok),
            "v2_accuracy_with_display": float(np.mean(v2_disp)), "v2_with_display_ci95": boot(v2_disp),
            "v1_transit_vs_rest": float(np.mean(v1_dom)), "v2_transit_vs_rest": float(np.mean(v2_dom)),
            "v2_errors": [(rows[i]["text"], rows[i]["intent"], p2[i]["intent"]) for i in idx if p2[i]["intent"] != rows[i]["intent"]],
            "v1_errors": [(rows[i]["text"], rows[i]["label_v1"], str(p1[i])) for i in idx if p1[i] != rows[i]["label_v1"]],
        }
    return out


def main():
    res = {"locked": locked(), "original_v1_vs_v2": original(), "model_bytes": MODEL.stat().st_size}
    (ROOT / "results" / "locked_eval.json").write_text(json.dumps(res, ensure_ascii=False, indent=1), encoding="utf-8")
    L = res["locked"]
    print(f"locked n={L['n']} acc={L['accuracy']:.3f} {tuple(round(x, 3) for x in L['accuracy_ci95'])} macroF1={L['macro_f1']:.3f} "
          f"domain={L['domain_accuracy']:.3f}")
    print("OOS", {k: (round(v, 3) if isinstance(v, float) else v) for k, v in L["oos"].items()})
    print("thresholds", {k: (round(v, 3) if isinstance(v, float) else v) for k, v in L["thresholds"].items()})
    s = L["slots_given_gold_intent"]
    print(f"slots (gold intent) n={s['n']} exact={s['exact']:.3f} {tuple(round(x, 3) for x in s['exact_ci95'])}")
    e = L["end_to_end"]
    print(f"end-to-end n={e['n']} exact={e['exact']:.3f} {tuple(round(x, 3) for x in e['exact_ci95'])}")
    print("display", L["display_flag"])
    print("worst intents", sorted(((round(v['f1'], 2), k) for k, v in L["per_intent"].items()))[:6])
    print("confusions", L["confusions"][:8])
    for split, o in res["original_v1_vs_v2"].items():
        print(split, {k: (round(v, 3) if isinstance(v, float) else (tuple(round(x, 3) for x in v) if isinstance(v, tuple) else v))
                      for k, v in o.items() if not k.endswith("errors")})


if __name__ == "__main__":
    main()
