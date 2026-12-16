"""Runs DictaBERT-tiny (the research's Clf: encoder + mean pooling + linear head) on text files; writes
text<TAB>label<TAB>prob<TAB>label2<TAB>prob2 per line. The locked set goes through --locked (once): its output keeps no texts,
only [label, prob] per row in file order. Also prints batch-1 ms per request and peak memory (VmHWM).
Usage: python -I dicta_run.py MODEL_DIR HEAD_FILE LABELS_FILE OUT_DIR IN1.txt [IN2.txt ...] [--locked LOCKED_JSONL]"""
import sys, os, json, time
import torch
from torch import nn
from transformers import AutoModel, AutoTokenizer
def vmhwm():
    for l in open("/proc/self/status"):
        if l.startswith("VmHWM"): return l.split()[1] + " kB"
class Clf(nn.Module):
    def __init__(self, path, n):
        super().__init__()
        self.enc = AutoModel.from_pretrained(path)
        self.head = nn.Linear(self.enc.config.hidden_size, n)
    def forward(self, ids, mask):
        h = self.enc(input_ids=ids, attention_mask=mask).last_hidden_state
        m = mask.unsqueeze(-1).float()
        return self.head((h * m).sum(1) / m.sum(1).clamp(min=1.0))
def main():
    a = sys.argv[1:]
    locked = None
    if "--locked" in a:
        k = a.index("--locked"); locked = a[k + 1]; a = a[:k] + a[k + 2:]
    model_dir, head_file, labels_file, out_dir, ins = a[0], a[1], a[2], a[3], a[4:]
    torch.set_num_threads(4)
    t0 = time.time()
    labels = json.load(open(labels_file, encoding="utf-8"))
    tok = AutoTokenizer.from_pretrained(model_dir)
    m = Clf(model_dir, len(labels))
    sd = torch.load(head_file, map_location="cpu", weights_only=True)
    m.load_state_dict(sd) if any(k.startswith("enc.") for k in sd) else m.head.load_state_dict(sd)
    m.eval()
    load_s = time.time() - t0
    def pred(texts):
        out = []
        with torch.no_grad():
            for i in range(0, len(texts), 128):
                enc = tok(texts[i:i + 128], padding=True, truncation=True, max_length=48, return_tensors="pt")
                c, k = torch.softmax(m(enc["input_ids"], enc["attention_mask"]), -1).topk(2, -1)
                out += [(labels[kk[0]], cc[0], labels[kk[1]], cc[1]) for cc, kk in zip(c.tolist(), k.tolist())]
        return out
    os.makedirs(out_dir, exist_ok=True)
    for f in ins:
        texts = [l.rstrip("\n") for l in open(f, encoding="utf-8") if l.strip()]
        with open(os.path.join(out_dir, os.path.basename(f).rsplit(".", 1)[0] + ".dicta.tsv"), "w", encoding="utf-8") as w:
            for t, (l1, p1, l2, p2) in zip(texts, pred(texts)):
                w.write(f"{t}\t{l1}\t{p1:.4f}\t{l2}\t{p2:.4f}\n")
    if locked:
        if os.path.exists(os.path.join(out_dir, "locked_dicta.json")): sys.exit("locked already ran once")
        rows = [json.loads(l) for l in open(locked, encoding="utf-8") if l.strip()]
        json.dump([[l1, round(p1, 4)] for l1, p1, _, _ in pred([r["text"] for r in rows])],
                  open(os.path.join(out_dir, "locked_dicta.json"), "w", encoding="utf-8"))
    sample = [l.rstrip("\n") for l in open(ins[0], encoding="utf-8") if l.strip()][:200]
    with torch.no_grad():
        for t in sample[:10]:
            enc = tok([t], return_tensors="pt"); m(enc["input_ids"], enc["attention_mask"])
        ts = []
        for t in sample:
            t1 = time.time(); enc = tok([t], return_tensors="pt"); m(enc["input_ids"], enc["attention_mask"]); ts.append(time.time() - t1)
    ts.sort()
    print(json.dumps({"load_s": round(load_s, 2), "ms_p50": round(1000 * ts[len(ts) // 2], 2), "ms_p90": round(1000 * ts[int(len(ts) * .9)], 2),
                      "params_M": round(sum(p.numel() for p in m.parameters()) / 1e6, 1), "VmHWM": vmhwm()}))
if __name__ == "__main__":
    main()
