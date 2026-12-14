"""שלב 2: מסווג כוונות מאומן (fine-tuning של מקודד קטן) - מול הכללים, על אותו מבחן כמו nlu_embed.py.

שימוש (venv עם torch, transformers):
  python -I nlu_finetune.py <תיקיית corpus מה-CI> <תיקיית מודל> <שם בטבלה> <פלט.md> [epochs] [lr] [prefix]
האימון: MASSIVE train + ה-dev שלנו (כל בקשה שלנו פי 10, כי לתוויות שלנו יש ~4 דוגמאות). המבחן: test שלנו + MASSIVE test.
NLU_EXTRA=<קובץ> (בקשה בשורה): לחזות גם אותן, ל-<פלט>-<שם>-extra.tsv (בקשה, תווית, הסתברות, תווית שנייה, הסתברות) -
למשל החלקים של הבקשות המורכבות (compound_score.py).
"""
import math
import os
import random
import sys
import time

import numpy as np
import torch
from torch import nn

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from nlu_data import splits, summarize  # noqa: E402


class Clf(nn.Module):
    def __init__(self, path, n):
        super().__init__()
        from transformers import AutoModel
        self.enc = AutoModel.from_pretrained(path)
        self.head = nn.Linear(self.enc.config.hidden_size, n)

    def forward(self, ids, mask):
        h = self.enc(input_ids=ids, attention_mask=mask).last_hidden_state
        m = mask.unsqueeze(-1).float()
        pooled = (h * m).sum(1) / m.sum(1).clamp(min=1.0)
        return self.head(pooled)


def main():
    corpus, path, name, out_md = sys.argv[1:5]
    epochs = int(sys.argv[5]) if len(sys.argv) > 5 else 3
    lr = float(sys.argv[6]) if len(sys.argv) > 6 else 5e-5
    prefix = sys.argv[7] if len(sys.argv) > 7 else ""
    torch.set_num_threads(4)
    torch.manual_seed(13)
    random.seed(13)
    from transformers import AutoTokenizer
    tok = AutoTokenizer.from_pretrained(path)
    train, test = splits(corpus)
    labels = sorted({r["label"] for r in train})
    li = {l: i for i, l in enumerate(labels)}
    data = []
    for r in train:
        data += [(prefix + r["text"], li[r["label"]])] * (10 if r["src"] == "ozer" else 1)
    model = Clf(path, len(labels))
    # ראש הסיווג חדש: קצב למידה גבוה פי 20 (בלי זה ההסתברויות שטוחות - ב-e5-small המקסימום היה 0.42)
    opt = torch.optim.AdamW([{"params": model.enc.parameters(), "lr": lr},
                             {"params": model.head.parameters(), "lr": lr * 20}], weight_decay=0.01)
    bs = 32
    steps = epochs * math.ceil(len(data) / bs)
    sched = torch.optim.lr_scheduler.LambdaLR(opt, lambda s: min(1.0, s / (0.06 * steps)) * max(0.0, (steps - s) / steps))
    t0 = time.time()
    model.train()
    step = 0
    for ep in range(epochs):
        random.shuffle(data)
        for i in range(0, len(data), bs):
            batch = data[i:i + bs]
            enc = tok([t for t, _ in batch], padding=True, truncation=True, max_length=48, return_tensors="pt")
            logits = model(enc["input_ids"], enc["attention_mask"])
            loss = nn.functional.cross_entropy(logits, torch.tensor([y for _, y in batch]))
            loss.backward()
            torch.nn.utils.clip_grad_norm_(model.parameters(), 1.0)
            opt.step()
            sched.step()
            opt.zero_grad()
            step += 1
            if step % 200 == 0:
                print(f"epoch {ep} step {step}/{steps} loss {loss.item():.3f} {time.time() - t0:.0f}s", flush=True)
    train_s = time.time() - t0
    model.eval()
    preds, conf, pred2, conf2 = [], [], [], []
    with torch.no_grad():
        for i in range(0, len(test), 128):
            batch = test[i:i + 128]
            enc = tok([prefix + r["text"] for r in batch], padding=True, truncation=True, max_length=48, return_tensors="pt")
            p = torch.softmax(model(enc["input_ids"], enc["attention_mask"]), -1)
            c, k = p.topk(2, -1)  # גם התווית השנייה - ל"התכוונת ל...?" (nlu_policy.py)
            preds += [labels[j] for j in k[:, 0].tolist()]
            conf += c[:, 0].tolist()
            pred2 += [labels[j] for j in k[:, 1].tolist()]
            conf2 += c[:, 1].tolist()
        t1 = time.time()
        for r in test[:60]:
            enc = tok([prefix + r["text"]], return_tensors="pt")
            model(enc["input_ids"], enc["attention_mask"])
        one_ms = 1000 * (time.time() - t1) / 60
    conf = np.array(conf)
    params = sum(p.numel() for p in model.parameters()) / 1e6
    extra = f" {one_ms:.1f} | {params:.0f}M |"
    lines = [summarize(f"{name} מאומן", preds, test, extra)]
    for th in (0.3, 0.5, 0.8):
        lines.append(summarize(f"{name} מאומן, סף {th}", [p if c >= th else "nu" for p, c in zip(preds, conf)], test, extra))
        casc = [r["rules"] if r["rules"] != "nu" else (p if c >= th else "nu") for p, c, r in zip(preds, conf, test)]
        lines.append(summarize(f"כללים, ואז {name} מאומן (סף {th})", casc, test, extra))
    with open(out_md, "a", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    extra_in = os.environ.get("NLU_EXTRA")
    if extra_in:
        texts = [l.strip() for l in open(extra_in, encoding="utf-8") if l.strip()]
        with torch.no_grad(), open(out_md.replace(".md", f"-{name}-extra.tsv"), "w", encoding="utf-8") as f:
            for i in range(0, len(texts), 128):
                enc = tok([prefix + t for t in texts[i:i + 128]], padding=True, truncation=True, max_length=48, return_tensors="pt")
                c, k = torch.softmax(model(enc["input_ids"], enc["attention_mask"]), -1).topk(2, -1)
                for t, cc, kk in zip(texts[i:i + 128], c.tolist(), k.tolist()):
                    f.write(f"{t}\t{labels[kk[0]]}\t{cc[0]:.4f}\t{labels[kk[1]]}\t{cc[1]:.4f}\n")
    # לניתוח: התחזיות עצמן
    with open(out_md.replace(".md", f"-{name}.tsv"), "w", encoding="utf-8") as f:
        for p, c, p2, c2, r in zip(preds, conf, pred2, conf2, test):
            f.write(f"{r['src']}\t{r['id']}\t{r['expect']}\t{r['rules']}\t{p}\t{c:.4f}\t{p2}\t{c2:.4f}\t{r['text']}\n")
    print(f"{name}: train {train_s:.0f}s on {len(data)} rows, batch-1 {one_ms:.1f}ms, {params:.0f}M params", flush=True)


if __name__ == "__main__":
    main()
