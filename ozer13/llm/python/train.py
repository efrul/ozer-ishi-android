"""Fine-tunes Gemma 3 270M-IT on data/train.jsonl on CPU. Embeddings (and the tied output head) stay frozen;
all transformer layers train. Loss only on the answer tokens, and the output head runs only on those positions."""
import json, math, random, sys, time, os, argparse
import torch, torch.nn.functional as F
import sentencepiece as spm
from transformers import Gemma3ForCausalLM
sys.path.insert(0, "/home/user/ozer-llm")
import fmt

ap = argparse.ArgumentParser()
ap.add_argument("--base", default="/home/user/ext/hfconv/out/gemma3-270m-it")
ap.add_argument("--out", default="/home/user/ozer-llm/runs/r1")
ap.add_argument("--epochs", type=float, default=2.0)
ap.add_argument("--lr", type=float, default=1e-4)
ap.add_argument("--tokens", type=int, default=1536, help="tokens per batch")
ap.add_argument("--limit", type=int, default=0)
ap.add_argument("--threads", type=int, default=4)
ap.add_argument("--save_every", type=int, default=400)
ap.add_argument("--bf16", action="store_true", help="bf16 autocast on CPU (AMX)")
ap.add_argument("--data", default="/home/user/ozer-llm/data")
ap.add_argument("--bench", type=int, default=0, help="time this many steps and stop")
a = ap.parse_args()
torch.set_num_threads(a.threads); torch.manual_seed(0); random.seed(0)
os.makedirs(a.out, exist_ok=True)
sp = spm.SentencePieceProcessor(model_file="/home/user/ext/tok/tokenizer_gemma3.model")


def load(p):
    rows = [json.loads(l) for l in open(p, encoding="utf-8")]
    out = []
    for r in rows:
        p_ids = fmt.prompt_ids(sp, r["text"]); t_ids = fmt.target_ids(sp, r["calls"])
        out.append((p_ids, t_ids))
    return out


tr = load(a.data + "/train.jsonl")
va = load(a.data + "/val.jsonl")[:300]
if a.limit: tr = tr[:a.limit]
print("train", len(tr), "mean len", sum(len(p) + len(t) for p, t in tr) / len(tr), flush=True)

m = Gemma3ForCausalLM.from_pretrained(a.base, torch_dtype=torch.float32, attn_implementation="eager")
emb = m.model.embed_tokens.weight
for n, p in m.named_parameters():
    p.requires_grad = "embed_tokens" not in n and "lm_head" not in n
params = [p for p in m.parameters() if p.requires_grad]
print("trainable", sum(p.numel() for p in params) / 1e6, "M", flush=True)
opt = torch.optim.AdamW(params, lr=a.lr, weight_decay=0.0, betas=(0.9, 0.98))


def batches(data, shuffle=True):
    idx = list(range(len(data)))
    if shuffle: random.shuffle(idx)
    # length buckets of 64 sorted chunks, then token-budget batches
    chunks = [sorted(idx[i:i + 256], key=lambda j: len(data[j][0]) + len(data[j][1])) for i in range(0, len(idx), 256)]
    out = []
    for c in chunks:
        cur, mx = [], 0
        for j in c:
            L = len(data[j][0]) + len(data[j][1])
            if cur and max(mx, L) * (len(cur) + 1) > a.tokens:
                out.append(cur); cur, mx = [], 0
            cur.append(j); mx = max(mx, L)
        if cur: out.append(cur)
    if shuffle: random.shuffle(out)
    return out


def step_loss(data, b):
    seqs = [data[j][0] + data[j][1] for j in b]
    L = max(len(s) for s in seqs)
    ids = torch.zeros(len(b), L, dtype=torch.long); att = torch.zeros(len(b), L, dtype=torch.long)
    lab = torch.full((len(b), L), -100, dtype=torch.long)
    for i, j in enumerate(b):
        p, t = data[j]; s = p + t
        ids[i, :len(s)] = torch.tensor(s); att[i, :len(s)] = 1
        lab[i, len(p) - 1:len(s) - 1] = torch.tensor(t)  # position k predicts token k+1
    with torch.autocast("cpu", dtype=torch.bfloat16, enabled=a.bf16):
        h = m.model(input_ids=ids, attention_mask=att).last_hidden_state
        hs = h[lab != -100]
        logits = F.linear(hs, emb)
    sel = lab != -100
    logits = logits.float()
    if m.config.final_logit_softcapping:
        c = m.config.final_logit_softcapping; logits = torch.tanh(logits / c) * c
    return F.cross_entropy(logits.float(), lab[sel]), int(sel.sum())


def evaluate():
    m.eval(); tot, n = 0.0, 0
    with torch.no_grad():
        for b in batches(va, shuffle=False):
            l, k = step_loss(va, b); tot += float(l) * k; n += k
    m.train(); return tot / n


steps_per_epoch = len(batches(tr))
total = int(steps_per_epoch * a.epochs)
warm = max(20, total // 30)
sched = lambda s: min(1.0, (s + 1) / warm) * (0.1 + 0.9 * 0.5 * (1 + math.cos(math.pi * min(1.0, s / total))))
if a.bench:
    m.train(); t0 = time.time()
    for k, b in enumerate(batches(tr)[:a.bench]):
        loss, _ = step_loss(tr, b); loss.backward(); opt.step(); opt.zero_grad(set_to_none=True)
        if k == 0: t0 = time.time()
    print("bench", a.bf16, round((time.time() - t0) / max(1, a.bench - 1), 2), "s/step", float(loss), flush=True); sys.exit()
print("steps", total, "per epoch", steps_per_epoch, "val loss", round(evaluate(), 4), flush=True)
m.train(); s = 0; t0 = time.time(); run = 0.0
while s < total:
    for b in batches(tr):
        if s >= total: break
        for g in opt.param_groups: g["lr"] = a.lr * sched(s)
        loss, _ = step_loss(tr, b)
        loss.backward()
        torch.nn.utils.clip_grad_norm_(params, 1.0)
        opt.step(); opt.zero_grad(set_to_none=True)
        run = 0.98 * run + 0.02 * float(loss) if s else float(loss)
        s += 1
        if s % 25 == 0:
            el = time.time() - t0
            print(f"step {s}/{total} loss {run:.4f} lr {a.lr * sched(s):.2e} {el / s:.2f}s/step eta {el / s * (total - s) / 60:.0f}m", flush=True)
        if s % a.save_every == 0 or s == total:
            vl = evaluate()
            print(f"== step {s} val loss {vl:.4f}", flush=True)
            m.save_pretrained(a.out + "/last", safe_serialization=True)
            json.dump({"step": s, "val_loss": vl}, open(a.out + "/last/progress.json", "w"))
print("done", flush=True)
