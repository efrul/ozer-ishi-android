"""DictaBERT-tiny (intent_v2, int8 ONNX) probabilities for a list of sentences -> override tsv for hook_nlu.py.
Same output as the research's predict_onnx.py, but with the `tokenizers` library (no transformers here),
one sentence per run (no padding), and timing.
Usage: python -I dicta_predict.py <export dir> <sentences.txt> <out.tsv> [existing override] [--check] [--time]"""
import sys
sys.path.append("/usr/local/lib/python3.13/dist-packages")  # onnxruntime is installed system-wide only
import json, os, time
import numpy as np
import onnxruntime as ort
from tokenizers import Tokenizer

def load(d):
    meta = json.load(open(os.path.join(d, "labels.json"), encoding="utf-8"))
    tok = Tokenizer.from_file(os.path.join(d, "tokenizer.json"))
    tok.no_padding()
    tok.enable_truncation(max_length=meta["max_len"])
    so = ort.SessionOptions()
    so.intra_op_num_threads = int(os.environ.get("THREADS", "1"))
    s = ort.InferenceSession(os.path.join(d, "model.int8.onnx"), so, providers=["CPUExecutionProvider"])
    return meta, tok, s

def probs(tok, s, text):
    e = tok.encode(text)
    ids = np.array([e.ids], dtype=np.int64)
    return s.run(["probs"], {"input_ids": ids, "attention_mask": np.ones_like(ids)})[0][0]

def main():
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    d = args[0]
    meta, tok, s = load(d)
    if "--check" in sys.argv:
        bad = 0
        for l in open(os.path.join(d, "tokenizer_tests.jsonl"), encoding="utf-8"):
            r = json.loads(l)
            if tok.encode(r["text"]).ids != r["input_ids"]:
                bad += 1; print("MISMATCH", r["text"])
        print("tokenizer tests mismatches:", bad); return
    src, out = args[1], args[2]
    prev = args[3] if len(args) > 3 else None
    have = {}
    if prev and os.path.exists(prev):
        for line in open(prev, encoding="utf-8"):
            p = line.rstrip("\n").split("\t")
            if len(p) > 1: have[p[0]] = line.rstrip("\n")
    texts, seen = [], set(have)
    for line in open(src, encoding="utf-8"):
        t = line.rstrip("\n")
        if t and t not in seen and "\t" not in t:
            seen.add(t); texts.append(t)
    P, dt = [], []
    for t in texts:
        t0 = time.perf_counter(); P.append(probs(tok, s, t)); dt.append(time.perf_counter() - t0)
    with open(out + ".tmp", "w", encoding="utf-8") as f:
        for line in have.values(): f.write(line + "\n")
        for t, p in zip(texts, P): f.write(t + "\t" + "\t".join(repr(float(x)) for x in p) + "\n")
    os.replace(out + ".tmp", out)
    if dt:
        a = np.array(dt) * 1000
        print(f"{len(texts)} new, {len(have)} kept; ms/sentence p50 {np.percentile(a,50):.2f} p90 {np.percentile(a,90):.2f} max {a.max():.1f}", file=sys.stderr)
    else:
        print(f"0 new, {len(have)} kept", file=sys.stderr)
    if "--time" in sys.argv:
        with open("/proc/self/status") as f:
            print([l.strip() for l in f if l.startswith(("VmHWM", "VmRSS"))], file=sys.stderr)

if __name__ == "__main__":
    main()
