"""שלב 2: הבנה בעזרת וקטורי משמעות (embeddings) - "טבלת דוגמאות" (k-NN) ומסווג ליניארי - מול הכללים, על אותו מבחן.

שימוש (venv עם sentence-transformers, scikit-learn):
  python -I nlu_embed.py <תיקיית corpus מה-CI> <תיקיית מודלים> <פלט.md> [מודל ...]
מודל = שם תיקייה בתוך תיקיית המודלים (שהורדה מ-Hugging Face, רק safetensors). התוצאות מצטרפות לסוף הקובץ.
סף ביטחון: מתחת לסף -> "לא הבנתי". הסף נבחר על ה-dev שלנו (הטוב ביותר בלי יותר מ-1% פעולות שגויות),
ובנוסף שורה של "כללים קודם, ואם לא הבינו - המודל" (מדורג).
"""
import os
import sys
import time

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from nlu_data import judge, splits, summarize  # noqa: E402

PREFIX = {  # מה מוסיפים לפני כל משפט, לפי מה שהמודל אומן עליו
    "intfloat__multilingual-e5-small": "query: ",
    "intfloat__multilingual-e5-base": "query: ",
    "Qwen__Qwen3-Embedding-0.6B": "Instruct: Classify the intent of this Hebrew voice-assistant request\nQuery: ",
    "google__embeddinggemma-2": "task: classification | query: ",  # מ-config_sentence_transformers.json של המודל
}


def encode(model, texts, prefix, bs=64):
    return model.encode([prefix + t for t in texts], batch_size=bs, normalize_embeddings=True,
                        convert_to_numpy=True, show_progress_bar=False)


def knn_predict(tr_emb, tr_lab, te_emb, k=5):
    sims = te_emb @ tr_emb.T
    idx = np.argsort(-sims, axis=1)[:, :k]
    preds, conf = [], []
    for i in range(len(te_emb)):
        votes = {}
        for j in idx[i]:
            votes[tr_lab[j]] = votes.get(tr_lab[j], 0.0) + float(sims[i, j])
        best = max(votes, key=votes.get)
        preds.append(best)
        conf.append(float(sims[i, idx[i][0]]))
    return preds, np.array(conf)


def knn_loo(tr_emb, tr_lab, idx_rows, k=5):
    """k-NN לשורות מתוך האימון עצמו, בלי השורה עצמה (leave-one-out) - לבחירת סף על ה-dev."""
    sims = tr_emb[idx_rows] @ tr_emb.T
    for a, i in enumerate(idx_rows):
        sims[a, i] = -9.0
    order = np.argsort(-sims, axis=1)[:, :k]
    preds, conf = [], []
    for a in range(len(idx_rows)):
        votes = {}
        for j in order[a]:
            votes[tr_lab[j]] = votes.get(tr_lab[j], 0.0) + float(sims[a, j])
        preds.append(max(votes, key=votes.get))
        conf.append(float(sims[a, order[a][0]]))
    return preds, np.array(conf)


def pick_threshold(preds, conf, dev_rows, max_action=1.0):
    """הסף הנמוך ביותר שבו שיעור הפעולות השגויות ב-dev לא עולה על max_action%."""
    best = (0.0, -1)
    for th in np.unique(np.round(conf, 3)):
        right = action = 0
        for p, c, r in zip(preds, conf, dev_rows):
            o = judge(p if c >= th else "nu", r)
            right += o == "right"
            action += o == "action"
        if 100.0 * action / len(dev_rows) <= max_action and right > best[1]:
            best = (float(th), right)
    return best[0]


def main():
    corpus, models_dir, out_md = sys.argv[1], sys.argv[2], sys.argv[3]
    names = sys.argv[4:]
    from sentence_transformers import SentenceTransformer
    from sklearn.linear_model import LogisticRegression
    import torch
    torch.set_num_threads(4)

    train, test = splits(corpus)
    dev = [r for r in train if r["src"] == "ozer"]  # לבחירת סף: ה-dev שלנו + חלק מ-MASSIVE dev לא נכלל (נשאר לאימון)
    for r in dev:
        r["group"] = "oos" if r["expect"] == "oos" else "ours"
    dev_idx = [i for i, r in enumerate(train) if r["src"] == "ozer"]
    lines = []
    if not os.path.exists(out_md):
        from nlu_data import HEADER, SEP
        with open(out_md, "w", encoding="utf-8") as f:
            f.write(HEADER + " זמן לבקשה (ms, מעבד שולחני) | פרמטרים |\n" + SEP + "---|---|\n")
            f.write(summarize("כללים (המוח הקיים)", [r["rules"] for r in test], test, " 0.4 | - |") + "\n")
    for name in names:
        path = os.path.join(models_dir, name)
        t0 = time.time()
        model = SentenceTransformer(path, device="cpu")
        load_s = time.time() - t0
        prefix = PREFIX.get(name, "")
        t0 = time.time()
        tr = encode(model, [r["text"] for r in train], prefix)
        te = encode(model, [r["text"] for r in test], prefix)
        enc_s = time.time() - t0
        # זמן לבקשה אחת (batch 1) על המעבד הזה - לא טלפון
        sample = [r["text"] for r in test[:60]]
        t0 = time.time()
        for s in sample:
            model.encode([prefix + s], normalize_embeddings=True, show_progress_bar=False)
        one_ms = 1000 * (time.time() - t0) / len(sample)
        params = sum(p.numel() for p in model.parameters()) / 1e6
        tr_lab = [r["label"] for r in train]

        # k-NN
        for k in (1, 5):
            preds, conf = knn_predict(tr, tr_lab, te, k)
            dpreds, dconf = knn_loo(tr, tr_lab, dev_idx, k)
            th = pick_threshold(dpreds, dconf, dev)
            extra = f" {one_ms:.1f} | {params:.0f}M |"
            lines.append(summarize(f"{name} k-NN k={k}", preds, test, extra))
            lines.append(summarize(f"{name} k-NN k={k}, סף {th:.2f}", [p if c >= th else "nu" for p, c in zip(preds, conf)], test, extra))
            casc = [r["rules"] if r["rules"] != "nu" else (p if c >= th else "nu") for p, c, r in zip(preds, conf, test)]
            lines.append(summarize(f"כללים, ואז {name} k-NN k={k} (סף {th:.2f})", casc, test, extra))
        # מסווג ליניארי
        # משקל שווה לכל תווית: לתוויות שלנו יש ~4 דוגמאות, לכוונות של MASSIVE מאות
        clf = LogisticRegression(max_iter=3000, C=10.0, class_weight="balanced")
        clf.fit(tr, tr_lab)
        proba = clf.predict_proba(te)
        preds = [clf.classes_[i] for i in proba.argmax(1)]
        conf = proba.max(1)
        # התחזיות לכל שורה, עם התווית השנייה - לניתוח "פעולה רק באישור" ו"התכוונת ל...?" (nlu_policy.py)
        order = np.argsort(-proba, axis=1)
        with open(out_md.replace(".md", f"-{name}-lr.tsv"), "w", encoding="utf-8") as f:
            for i, r in enumerate(test):
                f.write(f"{r['src']}\t{r['id']}\t{r['expect']}\t{r['rules']}\t{preds[i]}\t{conf[i]:.4f}\t"
                        f"{clf.classes_[order[i, 1]]}\t{proba[i, order[i, 1]]:.4f}\t{r['text']}\n")
        extra = f" {one_ms:.1f} | {params:.0f}M |"
        lines.append(summarize(f"{name} מסווג ליניארי", preds, test, extra))
        for th in (0.5, 0.7):
            lines.append(summarize(f"{name} מסווג ליניארי, סף {th}", [p if c >= th else "nu" for p, c in zip(preds, conf)], test, extra))
            casc = [r["rules"] if r["rules"] != "nu" else (p if c >= th else "nu") for p, c, r in zip(preds, conf, test)]
            lines.append(summarize(f"כללים, ואז {name} מסווג (סף {th})", casc, test, extra))
        print(f"{name}: load {load_s:.0f}s, encode {len(train) + len(test)} in {enc_s:.0f}s, batch-1 {one_ms:.1f}ms, {params:.0f}M params", flush=True)
        with open(out_md, "a", encoding="utf-8") as f:
            f.write("\n".join(lines) + "\n")
        lines = []


if __name__ == "__main__":
    main()
