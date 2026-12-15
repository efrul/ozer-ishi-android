"""DictaBERT-tiny כמסווג הכוונות של העוזר: אותן 22 כוונות ואותם נתוני אימון כמו intent_v2.bin (המסווג
הלוגיסטי שבאפליקציה) - אימון, הערכה מול הבדיקה הנעולה, וייצוא ל-ONNX int8 שהאפליקציה יכולה להריץ.

הקלט למודל = הטקסט שהמוח מעביר היום למסווג: Txt.normalize של הבקשה (t ב-Brain). באימון נכנסים גם המשפט
המקורי וגם המנורמל כשהם שונים (כ-9% מהמשפטים), כך שהמודל עמיד לשניהם. השיטה כמו במחקר של 14.12
(.claude/skills/ozer13/scripts/research/nlu_finetune.py): המקודד, ממוצע הווקטורים של הטוקנים (לפי attention_mask)
ושכבה ליניארית; AdamW (weight decay 0.01), חימום 6% ודעיכה ליניארית, קצב למידה 1e-4 ופי 20 לשכבת הסיווג,
אצווה 32, עד 48 טוקנים, זרע 13. ההבדל: התוויות והנתונים של intent_v2, לא MASSIVE ותוויות המחקר.

שימוש (משורש המאגר; Python עם torch, transformers, onnx, onnxscript, onnxruntime):
  python ozer13/nlu/python/train_dictabert.py select <base> --norm <norm.tsv>
  python ozer13/nlu/python/train_dictabert.py export <base> <out> --epochs N --norm <norm.tsv> [--lr-probs <tsv>]
<base>     = תיקייה עם dicta-il/dictabert-tiny מ-Hugging Face (config.json, model.safetensors, vocab.txt, tokenizer*).
<norm.tsv> = לכל משפט ב-train_v2 ובבדיקה הנעולה: טקסט<TAB>Txt.normalize(טקסט) - ozer13/nlu/dictabert-tiny/tools/make_inputs.sh
             (NormLines.java מול הקוד של core), שנותן גם את --lr-probs. הפירוט והתוצאות: ozer13/nlu/dictabert-tiny/README.md.
select     = בחירת מספר הסבבים (4/8/12): 20% מהקבוצות של train_v2 בצד; הבדיקה הנעולה לא נפתחת.
export     = אימון על כל train_v2, הערכה על הבדיקה הנעולה (גם של קובץ ה-ONNX עצמו), וייצוא ל-<out>.
--lr-probs = ההסתברויות של intent_v2 לבדיקה הנעולה (LrPredict.java), להשוואה באותו חישוב.

הטוקנייזר: BertTokenizer של transformers 5 בונה את הפירוק מההגדרות (do_lower_case וכו') ומתעלם מה-normalizer
ומה-pre_tokenizer המיוחדים שב-tokenizer.json של DictaBERT (ראשי תיבות עם גרשיים ומילים עם גרש נשארים שם מילה אחת;
כאן הם מתפרקים: ג ' ורג '). זה מה שהמודל אומן עליו, ולכן tokenizer.json בייצוא נשמר מהטוקנייזר של האימון
(backend_tokenizer), לא מועתק מ-<base>, וה-export בודק שהוא נותן בדיוק אותם מזהים. נמצא ב-15.12.2026: 80 מתוך
6,383 משפטים (1.3%) מתפרקים אחרת בשני הטוקנייזרים.
"""
import argparse
import hashlib
import json
import math
import os
import random
import shutil
import time

import numpy as np
import torch
from torch import nn

HERE = os.path.dirname(os.path.abspath(__file__))
NLU = os.path.dirname(HERE)  # ozer13/nlu
DATA = os.path.join(NLU, "data")
META = os.path.join(NLU, "model", "intent_v2.meta.json")
MAXLEN = 48
SEED = 13
EPOCH_CHOICES = (4, 8, 12)
# מקרי קצה לטוקנייזר (tokenizer_tests.jsonl): ניקוד, גרש וגרשיים (גם העבריים), מקף עברי, סימני כיוון ו-ZWJ,
# אמוג'י, כתב זר, מטבע, צורת מצגת (שׁ), טאב, אותיות גדולות, מילה ארוכה מ-100 תווים, משפט ארוך מ-48 מזהים
PROBES = ["מה השעה?", "תזכיר לי מחר ב-8:30 לקנות חלב", "קו 74 לתחנה 2186", "שָׁלוֹם עוֹזֵר", "Open WhatsApp",
          "מה ה-WiFi", "🙂 תודה", "תאתר את תחנת המלך ג'ורג'", "תדליק את הבלוטות'", "תתקשר לצה\"ל", "שב״כ וצה׳ל",
          "בית־ספר", "\u200fתתקשר לאמא\u200f", "a\u200db", "привет מה", "مرحبا", "₪50 בשקלים", "\ufb2aבת", "x\ty",
          "ABC def", "א" * 101, " ".join(["מילה"] * 60)]


def load_jsonl(p):
    return [json.loads(line) for line in open(p, encoding="utf-8") if line.strip()]


def load_norm(p):
    m = {}
    for line in open(p, encoding="utf-8"):
        line = line.rstrip("\n")
        if line:
            a, b = line.split("\t", 1) if "\t" in line else (line, line)
            m[a] = b
    return m


def locked():
    rows = load_jsonl(os.path.join(DATA, "test_locked_v2.jsonl"))
    # כמו freeze_test.py: ה-SHA-256 הוא של קובץ המקור (source/test_locked_v2.txt), שממנו נבנה ה-jsonl
    want = open(os.path.join(DATA, "test_locked_v2.sha256"), encoding="utf-8").read().split()[0]
    got = hashlib.sha256(open(os.path.join(DATA, "source", "test_locked_v2.txt"), "rb").read()).hexdigest()
    if got != want:
        raise SystemExit(f"הבדיקה הנעולה השתנתה: {got} != {want}")
    return rows, got


def load_extra(p):
    """--extra: טקסט<TAB>תווית[<TAB>הגרסה המנורמלת] - שורות אימון נוספות (נשארות מחוץ למאגר)."""
    out = []
    for line in open(p, encoding="utf-8"):
        f = line.rstrip("\n").split("\t")
        if len(f) < 2 or not f[0]:
            continue
        out.append((f[0], f[1]))
        if len(f) > 2 and f[2] and f[2] != f[0]:
            out.append((f[2], f[1]))
    return out


def with_norm(rows, norm):
    """(טקסט, כוונה) לאימון: המשפט, ועוד הגרסה המנורמלת כשהיא שונה."""
    out = []
    for r in rows:
        out.append((r["text"], r["intent"]))
        n = norm.get(r["text"], r["text"])
        if n and n != r["text"]:
            out.append((n, r["intent"]))
    return out


class Clf(nn.Module):
    def __init__(self, base, n, attn=None):
        super().__init__()
        from transformers import AutoModel
        kw = {"attn_implementation": attn} if attn else {}
        self.enc = AutoModel.from_pretrained(base, **kw)
        self.head = nn.Linear(self.enc.config.hidden_size, n)

    def forward(self, input_ids, attention_mask):
        h = self.enc(input_ids=input_ids, attention_mask=attention_mask).last_hidden_state
        m = attention_mask.unsqueeze(-1).to(h.dtype)
        pooled = (h * m).sum(1) / m.sum(1).clamp(min=1.0)
        return self.head(pooled)


class Probs(nn.Module):
    """מה שמיוצא ל-ONNX: הסתברות לכל כוונה (softmax), בסדר של labels.json."""

    def __init__(self, clf):
        super().__init__()
        self.clf = clf

    def forward(self, input_ids, attention_mask):
        return torch.softmax(self.clf(input_ids, attention_mask), -1)


def train(base, rows, labels, epochs, lr=1e-4, log=print):
    from transformers import AutoTokenizer
    torch.manual_seed(SEED)
    random.seed(SEED)
    np.random.seed(SEED)
    tok = AutoTokenizer.from_pretrained(base)
    li = {lab: i for i, lab in enumerate(labels)}
    data = [(t, li[y]) for t, y in rows]
    model = Clf(base, len(labels))
    # ראש הסיווג חדש: קצב למידה גבוה פי 20 (בלי זה ההסתברויות יוצאות שטוחות - נמצא במחקר)
    opt = torch.optim.AdamW([{"params": model.enc.parameters(), "lr": lr},
                             {"params": model.head.parameters(), "lr": lr * 20}], weight_decay=0.01)
    bs = 32
    steps = epochs * math.ceil(len(data) / bs)
    sched = torch.optim.lr_scheduler.LambdaLR(
        opt, lambda s: min(1.0, s / (0.06 * steps)) * max(0.0, (steps - s) / steps))
    model.train()
    t0 = time.time()
    for ep in range(epochs):
        random.shuffle(data)
        for i in range(0, len(data), bs):
            b = data[i:i + bs]
            enc = tok([t for t, _ in b], padding=True, truncation=True, max_length=MAXLEN, return_tensors="pt")
            loss = nn.functional.cross_entropy(model(enc["input_ids"], enc["attention_mask"]),
                                               torch.tensor([y for _, y in b]))
            loss.backward()
            torch.nn.utils.clip_grad_norm_(model.parameters(), 1.0)
            opt.step()
            sched.step()
            opt.zero_grad()
        log(f"  epoch {ep + 1}/{epochs} loss {loss.item():.3f} {time.time() - t0:.0f}s")
    model.eval()
    return model, tok, time.time() - t0


@torch.no_grad()
def predict(model, tok, texts):
    out = []
    for i in range(0, len(texts), 128):
        enc = tok(texts[i:i + 128], padding=True, truncation=True, max_length=MAXLEN, return_tensors="pt")
        out.append(torch.softmax(model(enc["input_ids"], enc["attention_mask"]), -1).numpy())
    return np.concatenate(out)


def metrics(P, gold, labels, execute):
    """כמו results/locked_eval.json של intent_v2: דיוק, F1 ממוצע, OOS, וביצוע מעל הסף."""
    li = {lab: i for i, lab in enumerate(labels)}
    y = np.array([li[g] for g in gold])
    pred, conf = P.argmax(1), P.max(1)
    f1s = []
    for k in range(len(labels)):
        tp, fp, fn = int(((pred == k) & (y == k)).sum()), int(((pred == k) & (y != k)).sum()), int(((pred != k) & (y == k)).sum())
        if tp + fp + fn:
            p = tp / (tp + fp) if tp + fp else 0.0
            r = tp / (tp + fn) if tp + fn else 0.0
            f1s.append(2 * p * r / (p + r) if p + r else 0.0)
    o = li["OUT_OF_SCOPE"]
    tp, fp, fn = int(((pred == o) & (y == o)).sum()), int(((pred == o) & (y != o)).sum()), int(((pred != o) & (y == o)).sum())
    ins = y != o
    run = ins & (conf >= execute) & (pred != o)
    return {
        "n": int(len(y)),
        "accuracy": round(float((pred == y).mean()), 4),
        "macro_f1": round(float(np.mean(f1s)), 4),
        "top2_accuracy": round(float(np.mean([y[i] in np.argsort(-P[i])[:2] for i in range(len(y))])), 4),
        "oos": {"n": int((y == o).sum()), "p": round(tp / (tp + fp), 4) if tp + fp else 0.0,
                "r": round(tp / (tp + fn), 4) if tp + fn else 0.0,
                "executed_as_something_else": int(((y == o) & (pred != o) & (conf >= execute)).sum())},
        "execute_threshold": execute,
        "in_scope_executed_share": round(float(run.sum() / max(1, ins.sum())), 4),
        "in_scope_executed_accuracy": round(float((pred[run] == y[run]).mean()), 4) if run.sum() else 0.0,
        "errors": [[int(i), labels[int(y[i])], labels[int(pred[i])], round(float(conf[i]), 3)]
                   for i in range(len(y)) if pred[i] != y[i]],
    }


def cmd_select(a, labels, execute):
    rows = load_jsonl(os.path.join(DATA, "train_v2.jsonl"))
    norm = load_norm(a.norm)
    groups = sorted({r["group"] for r in rows})
    rnd = random.Random(SEED)
    rnd.shuffle(groups)
    held = set(groups[: len(groups) // 5])
    tr = [r for r in rows if r["group"] not in held]
    ho = [r for r in rows if r["group"] in held]
    texts = [norm.get(r["text"], r["text"]) for r in ho]
    gold = [r["intent"] for r in ho]
    res = {}
    for ep in EPOCH_CHOICES:
        print(f"epochs {ep}: train {len(tr)} rows (+norm), holdout {len(ho)} rows in {len(held)} groups", flush=True)
        model, tok, secs = train(a.base, with_norm(tr, norm), labels, ep)
        m = metrics(predict(model, tok, texts), gold, labels, execute)
        m.pop("errors")
        res[ep] = {"train_seconds": round(secs), **m}
        print(json.dumps(res[ep], ensure_ascii=False), flush=True)
    best = max(EPOCH_CHOICES, key=lambda e: (res[e]["accuracy"], res[e]["macro_f1"], -e))
    print(json.dumps({"best_epochs": best, "results": res}, ensure_ascii=False, indent=1))


def tokenizer_tests(tok, texts):
    return [{"text": t, "input_ids": tok(t, truncation=True, max_length=MAXLEN)["input_ids"]} for t in texts]


def cmd_export(a, labels, execute):
    import onnxruntime as ort
    from onnxruntime.quantization import QuantType, quantize_dynamic
    os.makedirs(a.out, exist_ok=True)
    rows = load_jsonl(os.path.join(DATA, "train_v2.jsonl"))
    norm = load_norm(a.norm)
    test, sha = locked()
    gold = [r["intent"] for r in test]
    raw_texts = [r["text"] for r in test]
    norm_texts = [norm.get(t, t) for t in raw_texts]
    log_lines = []

    def log(s):
        print(s, flush=True)
        log_lines.append(s)

    data = with_norm(rows, norm) * a.repeat
    log(f"train: {len(rows)} sentences, {len(data)} rows with normalized variants (x{a.repeat}); epochs {a.epochs}")
    if a.extra:
        extra = load_extra(a.extra)
        bad = sorted({y for _, y in extra} - set(labels))
        if bad:
            raise SystemExit(f"תוויות לא מוכרות ב---extra: {bad}")
        log(f"extra: {len(extra)} rows from {os.path.basename(a.extra)}")
        data += extra
    model, tok, secs = train(a.base, data, labels, a.epochs, log=log)
    res = {"locked_sha256": sha, "train_rows": len(data), "repeat": a.repeat,
           "extra": os.path.basename(a.extra) if a.extra else None, "epochs": a.epochs, "train_seconds": round(secs),
           "torch_normalized": metrics(predict(model, tok, norm_texts), gold, labels, execute),
           "torch_raw": metrics(predict(model, tok, raw_texts), gold, labels, execute)}

    # ONNX: מקודד עם attention רגיל (eager) ואותם משקלים, הסתברויות ביציאה
    exp = Clf(a.base, len(labels), attn="eager")
    exp.load_state_dict(model.state_dict())
    wrapper = Probs(exp).eval()
    ex = tok(["מה השעה", "תזכיר לי מחר בשמונה לקנות חלב"], padding=True, return_tensors="pt")
    fp32 = os.path.join(a.out, "model.fp32.onnx")
    with torch.no_grad():
        torch.onnx.export(wrapper, (ex["input_ids"], ex["attention_mask"]), fp32,
                          input_names=["input_ids", "attention_mask"], output_names=["probs"],
                          dynamic_axes={"input_ids": {0: "batch", 1: "seq"}, "attention_mask": {0: "batch", 1: "seq"},
                                        "probs": {0: "batch"}},
                          opset_version=17, dynamo=False)
    int8 = os.path.join(a.out, "model.int8.onnx")
    quantize_dynamic(fp32, int8, weight_type=QuantType.QInt8, op_types_to_quantize=["MatMul", "Gather"])

    def run_onnx(path, texts):
        so = ort.SessionOptions()
        so.intra_op_num_threads = 1
        s = ort.InferenceSession(path, so, providers=["CPUExecutionProvider"])
        out = []
        for i in range(0, len(texts), 64):
            enc = tok(texts[i:i + 64], padding=True, truncation=True, max_length=MAXLEN, return_tensors="np")
            out.append(s.run(["probs"], {"input_ids": enc["input_ids"].astype(np.int64),
                                         "attention_mask": enc["attention_mask"].astype(np.int64)})[0])
        P = np.concatenate(out)
        t0 = time.time()
        for t in norm_texts[:100]:
            enc = tok([t], truncation=True, max_length=MAXLEN, return_tensors="np")
            s.run(["probs"], {"input_ids": enc["input_ids"].astype(np.int64),
                              "attention_mask": enc["attention_mask"].astype(np.int64)})
        return P, 1000 * (time.time() - t0) / 100

    Pt = predict(model, tok, norm_texts)
    for name, path in (("onnx_fp32", fp32), ("onnx_int8", int8)):
        P, ms = run_onnx(path, norm_texts)
        res[name + "_normalized"] = metrics(P, gold, labels, execute)
        res[name + "_normalized"]["batch1_ms_1thread"] = round(ms, 2)
        res[name + "_normalized"]["argmax_agrees_with_torch"] = round(float((P.argmax(1) == Pt.argmax(1)).mean()), 4)
        res[name + "_normalized"]["max_abs_prob_diff"] = round(float(np.abs(P - Pt).max()), 4)
        res[name + "_normalized"]["file_mb"] = round(os.path.getsize(path) / 1048576, 1)
    if a.lr_probs:
        P = np.array([[float(x) for x in line.rstrip("\n").split("\t")[1:]]
                      for line in open(a.lr_probs, encoding="utf-8") if line.strip()])
        res["intent_v2_lr_normalized"] = metrics(P, gold, labels, execute)
    os.remove(fp32)  # 170MB+; רק int8 נשמר

    for f in ("vocab.txt", "tokenizer_config.json", "special_tokens_map.json"):
        if os.path.exists(os.path.join(a.base, f)):
            shutil.copy(os.path.join(a.base, f), os.path.join(a.out, f))
    # הפירוק של האימון (BertNormalizer + BertPreTokenizer + WordPiece), לא ה-tokenizer.json של <base>
    tok.backend_tokenizer.save(os.path.join(a.out, "tokenizer.json"))
    from tokenizers import Tokenizer
    saved = Tokenizer.from_file(os.path.join(a.out, "tokenizer.json"))
    saved.enable_truncation(MAXLEN)
    probe = norm_texts + raw_texts + [t for t, _ in data] + PROBES
    bad = [t for t in probe if saved.encode(t).ids != tok(t, truncation=True, max_length=MAXLEN)["input_ids"]]
    if bad:
        raise SystemExit(f"tokenizer.json שנשמר לא זהה לאימון: {bad[:3]}")
    log(f"tokenizer.json = the training tokenizer on {len(probe)} texts")
    json.dump({"labels": labels, "input": "Txt.normalize(request) - the text Brain passes to the classifier",
               "max_len": MAXLEN, "inputs": ["input_ids", "attention_mask"], "output": "probs",
               "tokenizer": "as tokenizer.json here (the training tokenizer, NOT the original DictaBERT tokenizer.json): "
                            "BertNormalizer (drop U+0000, U+FFFD and Unicode categories Cc, Cf, Cs and Co - unassigned Cn is kept - except \\t\\n\\r; whitespace -> space; "
                            "spaces around CJK ideographs; NFD and drop category Mn = niqqud; lowercase), "
                            "BertPreTokenizer (split on whitespace, every punctuation char - ASCII punctuation or Unicode P* - "
                            "is its own token), WordPiece on vocab.txt (greedy longest match, '##' for continuations, "
                            "a word over 100 chars or with no split = [UNK]), then [CLS] ... [SEP]; at most 48 ids. "
                            "[UNK]=0 [CLS]=1 [SEP]=2 [PAD]=3; batch of 1: attention_mask all 1, int64. "
                            "tokenizer_tests.jsonl = expected ids",
               "base": "dicta-il/dictabert-tiny (CC-BY-4.0)", "intent_v2_execute": execute},
              open(os.path.join(a.out, "labels.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    with open(os.path.join(a.out, "tokenizer_tests.jsonl"), "w", encoding="utf-8") as f:
        for t in tokenizer_tests(tok, norm_texts[:20] + PROBES):
            f.write(json.dumps(t, ensure_ascii=False) + "\n")
    json.dump(res, open(os.path.join(a.out, "metrics.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    open(os.path.join(a.out, "train_log.txt"), "w", encoding="utf-8").write("\n".join(log_lines) + "\n")
    short = {k: {kk: v[kk] for kk in ("accuracy", "macro_f1", "oos", "in_scope_executed_share", "in_scope_executed_accuracy",
                                       "batch1_ms_1thread", "argmax_agrees_with_torch", "file_mb") if kk in v}
             for k, v in res.items() if isinstance(v, dict)}
    print(json.dumps(short, ensure_ascii=False, indent=1))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("mode", choices=["select", "export"])
    ap.add_argument("base")
    ap.add_argument("out", nargs="?")
    ap.add_argument("--norm", required=True)
    ap.add_argument("--epochs", type=int, default=8)
    ap.add_argument("--lr-probs")
    ap.add_argument("--extra", help="טקסט<TAB>תווית[<TAB>מנורמל]: שורות אימון נוספות (export)")
    ap.add_argument("--repeat", type=int, default=1, help="כמה פעמים כל שורה של train_v2 (export)")
    ap.add_argument("--threads", type=int, default=4)
    a = ap.parse_args()
    torch.set_num_threads(a.threads)
    meta = json.load(open(META, encoding="utf-8"))
    labels, execute = meta["labels"], meta["thresholds"]["execute"]
    if a.mode == "select":
        cmd_select(a, labels, execute)
    else:
        if not a.out:
            ap.error("export needs <out>")
        cmd_export(a, labels, execute)


if __name__ == "__main__":
    main()
