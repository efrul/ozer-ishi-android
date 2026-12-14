"""Slot extraction quality of the Kotlin SlotExtractor against gold slots (gold intent given).

  python eval_slots.py data/dev_slots_v2.jsonl [--show N] [--slot stop]

A predicted value matches when the gold value equals the primary value or one of its alternatives (e.g. the stop
with and without the article ה after ל/ב/כ). Booleans are compared as "true".
"""
from __future__ import annotations
import argparse
import json
import re
import sys
from collections import Counter, defaultdict
from pathlib import Path

from common import read_jsonl
import kotlin_cli

REF_DATE = "2026-12-13"


def norm(v) -> str:
    if isinstance(v, bool):
        return "true" if v else "false"
    s = str(v).strip()
    s = re.sub(r"[?!.,:;]+$", "", s)
    s = re.sub(r"\s+", " ", s)
    return s


def extract(rows: list[dict]) -> list[dict]:
    return kotlin_cli.run(["slots", REF_DATE], [json.dumps({"text": r["text"], "intent": r["intent"]}, ensure_ascii=False) for r in rows])


def score(rows: list[dict], preds: list[dict]):
    tp, fp, fn = Counter(), Counter(), Counter()
    errors = []
    exact = 0
    for r, p in zip(rows, preds):
        gold = {k: norm(v) for k, v in r.get("slots", {}).items()}
        pv = {k: norm(v) for k, v in p["slots"].items()}
        alts = {k: [norm(x) for x in v] for k, v in p["alts"].items()}
        ok_all = True
        for k in set(gold) | set(pv):
            g, q = gold.get(k), pv.get(k)
            if g is not None and q is not None and (g == q or g in alts.get(k, [])):
                tp[k] += 1
                continue
            ok_all = False
            if q is not None:
                fp[k] += 1
            if g is not None:
                fn[k] += 1
            errors.append((k, r["text"], r["intent"], g, q, alts.get(k, [])))
        exact += ok_all
    return tp, fp, fn, exact, errors


def report(tp, fp, fn, exact, n, title=""):
    rows = []
    T = F_P = F_N = 0
    for k in sorted(set(tp) | set(fp) | set(fn)):
        p = tp[k] / (tp[k] + fp[k]) if tp[k] + fp[k] else 0.0
        r = tp[k] / (tp[k] + fn[k]) if tp[k] + fn[k] else 0.0
        f = 2 * p * r / (p + r) if p + r else 0.0
        rows.append((k, tp[k], fp[k], fn[k], p, r, f))
        T += tp[k]; F_P += fp[k]; F_N += fn[k]
    P = T / (T + F_P) if T + F_P else 0
    R = T / (T + F_N) if T + F_N else 0
    F1 = 2 * P * R / (P + R) if P + R else 0
    print(f"== {title} utterances={n} exact-match={exact/n:.3f}  micro P={P:.3f} R={R:.3f} F1={F1:.3f}")
    for k, a, b, c, p, r, f in rows:
        print(f"   {k:10s} tp={a:4d} fp={b:3d} fn={c:3d}  P={p:.3f} R={r:.3f} F1={f:.3f}")
    return {"utterances": n, "exact_match": exact / n, "micro": {"p": P, "r": R, "f1": F1},
            "per_slot": {k: {"tp": a, "fp": b, "fn": c, "p": p, "r": r, "f1": f} for k, a, b, c, p, r, f in rows}}


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("files", nargs="+")
    ap.add_argument("--show", type=int, default=40)
    ap.add_argument("--slot", default=None)
    a = ap.parse_args()
    for f in a.files:
        rows = read_jsonl(Path(f))
        preds = extract(rows)
        tp, fp, fn, exact, errors = score(rows, preds)
        report(tp, fp, fn, exact, len(rows), Path(f).name)
        shown = [e for e in errors if a.slot is None or e[0] == a.slot]
        for k, t, i, g, q, al in shown[: a.show]:
            print(f"   [{k}] {i}: {t}\n        gold={g!r} pred={q!r} alts={al}")
