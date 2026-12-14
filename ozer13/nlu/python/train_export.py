"""Intent classifier: model selection by GroupKFold on the training set only, abstention thresholds from out-of-fold
probabilities, final fit on all training data, int8 export for the Kotlin runtime, and a numpy reference of the
quantised model for the Kotlin parity test.

The locked test set is not read here.

  python train_export.py select     # stage 1 + 2 grid, writes results/cv_selection.json
  python train_export.py export     # trains the chosen config, writes the model into the app
                                    # (app/src/main/resources/il/ozer/assistant/nlu/intent_v2.bin),
                                    # model/intent_v2.meta.json and model/parity_reference.jsonl;
                                    # then run sync_app.py for the app's test files
"""
from __future__ import annotations
import argparse
import hashlib
import json
import struct
import sys
import time
import warnings
from datetime import datetime, timezone

import numpy as np
from scipy.sparse import hstack
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import accuracy_score, f1_score
from sklearn.model_selection import GroupKFold

from common import APP_MODEL, DATA, INTENTS, ROOT, TRANSIT, read_jsonl
import kotlin_cli

warnings.filterwarnings("ignore")
RESULTS = ROOT / "results"
MODEL_DIR = ROOT / "model"
CACHE = DATA / "cache_norm_train.json"

FEATS = {
    "cwb25": [("char_wb", (2, 5))],
    "cwb24": [("char_wb", (2, 4))],
    "cwb15": [("char_wb", (1, 5))],
    "cwb26": [("char_wb", (2, 6))],
    "c25": [("char", (2, 5))],
    "w12+cwb25": [("word", (1, 2)), ("char_wb", (2, 5))],
}
NORMS = ["nw1md1", "nw1md0", "nw0md1", "nw0md0"]


def load_train():
    rows = read_jsonl(DATA / "train_v2.jsonl")
    texts = [r["text"] for r in rows]
    kotlin_cli.ensure_jar()  # the cache is keyed on the jar: a changed normaliser must not reuse old features
    key = hashlib.sha256("\n".join(texts).encode()).hexdigest()
    jar_mtime = kotlin_cli.JAR.stat().st_mtime if kotlin_cli.JAR.exists() else 0
    if CACHE.exists():
        c = json.loads(CACHE.read_text(encoding="utf-8"))
        if c.get("key") == key and c.get("jar") == jar_mtime:
            return rows, c["norm"]
    norm = kotlin_cli.normalize(texts)
    CACHE.write_text(json.dumps({"key": key, "jar": jar_mtime, "norm": norm}, ensure_ascii=False), encoding="utf-8")
    return rows, norm


def vectorizers(spec, min_df):
    return [TfidfVectorizer(analyzer=a, ngram_range=ng, sublinear_tf=True, lowercase=False, min_df=min_df,
                            norm="l2", smooth_idf=True, dtype=np.float64) for a, ng in spec]


def fit_transform(vecs, texts):
    return hstack([v.fit_transform(texts) for v in vecs]).tocsr()


def transform(vecs, texts):
    return hstack([v.transform(texts) for v in vecs]).tocsr()


def clf(C, cw):
    return LogisticRegression(C=C, max_iter=5000, class_weight=cw)


def cv_eval(texts, y, groups, feat, C, min_df, cw, n_splits=5, seed=0):
    texts = np.array(texts, dtype=object)
    oof = np.zeros((len(y), len(INTENTS)))
    gkf = GroupKFold(n_splits=n_splits, shuffle=True, random_state=seed)
    nfeat = []
    for tr, te in gkf.split(texts, y, groups):
        vecs = vectorizers(FEATS[feat], min_df)
        Xtr = fit_transform(vecs, list(texts[tr]))
        nfeat.append(Xtr.shape[1])
        m = clf(C, cw).fit(Xtr, y[tr])
        P = m.predict_proba(transform(vecs, list(texts[te])))
        oof[np.ix_(te, m.classes_)] = P
    pred = oof.argmax(1)
    return {
        "acc": float(accuracy_score(y, pred)),
        "macro_f1": float(f1_score(y, pred, average="macro")),
        "oos_f1": float(f1_score(y == INTENTS.index("OUT_OF_SCOPE"), pred == INTENTS.index("OUT_OF_SCOPE"))),
        "domain_acc": float(np.mean([(INTENTS[a] in TRANSIT) == (INTENTS[b] in TRANSIT) for a, b in zip(y, pred)])),
        "n_features": int(np.mean(nfeat)),
    }, oof


def select():
    rows, norm = load_train()
    y = np.array([INTENTS.index(r["intent"]) for r in rows])
    groups = np.array([r["group"] for r in rows])
    log = {"stage1": [], "stage2": []}
    t0 = time.time()
    # stage 1: normalisation x features at a fixed C
    for nk in NORMS:
        texts = [n[nk] for n in norm]
        for fk in FEATS:
            s, _ = cv_eval(texts, y, groups, fk, 10.0, 1, None)
            s.update(norm=nk, feat=fk, C=10.0, min_df=1, cw=None)
            log["stage1"].append(s)
            print(f"[{time.time()-t0:6.0f}s] {nk:7s} {fk:10s} acc={s['acc']:.4f} mF1={s['macro_f1']:.4f} "
                  f"oos={s['oos_f1']:.3f} dom={s['domain_acc']:.4f} F={s['n_features']}", flush=True)
    top = sorted(log["stage1"], key=lambda s: -s["macro_f1"])[:3]
    # stage 2: regularisation, pruning, class weights for the best three
    for t in top:
        texts = [n[t["norm"]] for n in norm]
        for C in (3.0, 10.0, 30.0, 100.0):
            for min_df in (1, 2):
                for cw in (None, "balanced"):
                    s, _ = cv_eval(texts, y, groups, t["feat"], C, min_df, cw)
                    s.update(norm=t["norm"], feat=t["feat"], C=C, min_df=min_df, cw=cw)
                    log["stage2"].append(s)
                    print(f"[{time.time()-t0:6.0f}s] {t['norm']:7s} {t['feat']:10s} C={C:<5} min_df={min_df} cw={cw!s:8s} "
                          f"acc={s['acc']:.4f} mF1={s['macro_f1']:.4f} oos={s['oos_f1']:.3f} F={s['n_features']}", flush=True)
    best = max(s["macro_f1"] for s in log["stage2"])
    # simplest model within 0.3 points of the best: fewer features first, then smaller C
    near = [s for s in log["stage2"] if s["macro_f1"] >= best - 0.003]
    chosen = sorted(near, key=lambda s: (s["n_features"], s["C"]))[0]
    log["chosen"] = chosen
    log["rule"] = "max macro-F1 in GroupKFold(5) on train; among configs within 0.003 of the best, fewest features, then smallest C"
    RESULTS.mkdir(exist_ok=True)
    (RESULTS / "cv_selection.json").write_text(json.dumps(log, ensure_ascii=False, indent=1), encoding="utf-8")
    print("chosen:", chosen)


def thresholds(oof, y):
    """Execute threshold: smallest p_max whose covered out-of-fold predictions are >= 97% correct.
    Ask threshold: below it a guess is right less than half the time."""
    pmax = oof.max(1)
    correct = oof.argmax(1) == y
    grid = np.round(np.arange(0.20, 0.96, 0.01), 2)
    curve = []
    for t in grid:
        cov = pmax >= t
        curve.append({"t": float(t), "coverage": float(cov.mean()), "precision": float(correct[cov].mean()) if cov.any() else 1.0})
    exec_t = next((c["t"] for c in curve if c["precision"] >= 0.97), 0.95)
    # accuracy of the band [t, t+0.1)
    ask_t = 0.20
    for t in grid:
        band = (pmax >= t) & (pmax < t + 0.1)
        if band.sum() >= 10 and correct[band].mean() >= 0.5:
            ask_t = float(t)
            break
    return {"execute": float(exec_t), "ask": float(min(ask_t, exec_t)), "curve": curve}


def export():
    sel = json.loads((RESULTS / "cv_selection.json").read_text(encoding="utf-8"))["chosen"]
    rows, norm = load_train()
    y = np.array([INTENTS.index(r["intent"]) for r in rows])
    groups = np.array([r["group"] for r in rows])
    texts = [n[sel["norm"]] for n in norm]
    cvs, oof = cv_eval(texts, y, groups, sel["feat"], sel["C"], sel["min_df"], sel["cw"])
    th = thresholds(oof, y)
    vecs = vectorizers(FEATS[sel["feat"]], sel["min_df"])
    X = fit_transform(vecs, texts)
    m = clf(sel["C"], sel["cw"]).fit(X, y)
    assert list(m.classes_) == list(range(len(INTENTS))), "every intent must occur in training"
    W = m.coef_
    b = m.intercept_
    scale = np.abs(W).max(1) / 127.0
    wq = np.clip(np.round(W / scale[:, None]), -127, 127).astype(np.int8)
    idf16 = np.concatenate([v.idf_ for v in vecs]).astype(np.float16)
    blocks = []
    for (a, ng), v in zip(FEATS[sel["feat"]], vecs):
        terms = sorted(v.vocabulary_, key=v.vocabulary_.get)
        blocks.append((a, ng, terms))
    nw, md = sel["norm"][2] == "1", sel["norm"][5] == "1"
    header = {
        "labels": INTENTS,
        "normalize": {"num_words": nw, "mask_digits": md},
        "n_features": int(X.shape[1]),
        "blocks": [{"analyzer": a, "ngram_range": list(ng), "size": len(t), "sublinear_tf": True} for a, ng, t in blocks],
        "transit": sorted(TRANSIT),
        "thresholds": {"execute": th["execute"], "ask": th["ask"]},
        "config": {k: sel[k] for k in ("norm", "feat", "C", "min_df", "cw")},
        "cv": {k: cvs[k] for k in ("acc", "macro_f1", "oos_f1", "domain_acc")},
        "trained_on": {"rows": len(rows), "sha256": hashlib.sha256((DATA / "train_v2.jsonl").read_bytes()).hexdigest()},
        "created": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
    }
    MODEL_DIR.mkdir(exist_ok=True)
    path = APP_MODEL
    hb = json.dumps(header, ensure_ascii=False).encode("utf-8")
    with path.open("wb") as f:
        f.write(b"HNLU")
        f.write(struct.pack("<II", 1, len(hb)))
        f.write(hb)
        for _, _, terms in blocks:
            for t in terms:
                tb = t.encode("utf-8")
                f.write(struct.pack("<H", len(tb)))
                f.write(tb)
        f.write(idf16.astype("<f2").tobytes())
        f.write(scale.astype("<f4").tobytes())
        f.write(b.astype("<f4").tobytes())
        f.write(wq.tobytes())
    (MODEL_DIR / "intent_v2.meta.json").write_text(json.dumps({**header, "thresholds_curve": th["curve"]},
                                                              ensure_ascii=False, indent=1), encoding="utf-8")
    # float vs quantised agreement on the training texts, and a numpy reference of the quantised model
    ref_rows = read_jsonl(DATA / "dev_slots_v2.jsonl") + read_jsonl(DATA / "original_eval_v2.jsonl")
    ref_texts = [r["text"] for r in ref_rows]
    ref_norm = [n[sel["norm"]] for n in kotlin_cli.normalize(ref_texts)]
    Pq = quantized_proba(vecs, idf16, wq, scale, b, ref_norm)
    Pf = m.predict_proba(transform(vecs, ref_norm))
    agree = float(np.mean(Pq.argmax(1) == Pf.argmax(1)))
    with (MODEL_DIR / "parity_reference.jsonl").open("w", encoding="utf-8") as f:
        for t, p in zip(ref_texts, Pq):
            f.write(json.dumps({"text": t, "probs": [float(x) for x in p]}, ensure_ascii=False) + "\n")
    size = path.stat().st_size
    print(json.dumps({"model": str(path), "bytes": size, "features": int(X.shape[1]), "cv": header["cv"],
                      "thresholds": header["thresholds"], "float_vs_int8_argmax_agreement": agree,
                      "max_abs_prob_diff": float(np.abs(Pq - Pf).max())}, ensure_ascii=False, indent=1))


def quantized_proba(vecs, idf16, wq, scale, bias, texts):
    """Reference inference of the exported model: fp16 idf, int8 weights, float64 arithmetic (as in Kotlin)."""
    Xs = []
    off = 0
    for v in vecs:
        n = len(v.vocabulary_)
        cv = TfidfVectorizer(analyzer=v.analyzer, ngram_range=v.ngram_range, sublinear_tf=True, lowercase=False,
                             norm="l2", vocabulary=v.vocabulary_, dtype=np.float64)
        cv.fit(texts)
        cv.idf_ = idf16[off:off + n].astype(np.float64)
        Xs.append(cv.transform(texts))
        off += n
    X = hstack(Xs).tocsr()
    logits = X @ (wq.astype(np.float64).T * scale.astype(np.float32).astype(np.float64)) + bias.astype(np.float32).astype(np.float64)
    logits -= logits.max(1, keepdims=True)
    P = np.exp(logits)
    return P / P.sum(1, keepdims=True)


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("cmd", choices=["select", "export"])
    a = ap.parse_args()
    {"select": select, "export": export}[a.cmd]()
