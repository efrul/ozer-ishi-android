"""Memory and cold-start of DictaBERT-tiny int8 in ONNX Runtime (x86, 1 thread): RSS before/after loading, first call, 200 calls."""
import sys
sys.path.append("/usr/local/lib/python3.13/dist-packages")
import os, time, json
import numpy as np, onnxruntime as ort
from tokenizers import Tokenizer
def rss():
    return {l.split(":")[0]: int(l.split()[1]) // 1024 for l in open("/proc/self/status") if l.startswith(("VmRSS", "VmHWM"))}
d = sys.argv[1]; texts = [l.strip() for l in open(sys.argv[2], encoding="utf-8") if l.strip()][:200]
r0 = rss(); t0 = time.perf_counter()
tok = Tokenizer.from_file(os.path.join(d, "tokenizer.json")); tok.enable_truncation(max_length=48)
so = ort.SessionOptions(); so.intra_op_num_threads = 1
s = ort.InferenceSession(os.path.join(d, "model.int8.onnx"), so, providers=["CPUExecutionProvider"])
t1 = time.perf_counter(); r1 = rss()
def run(t):
    ids = np.array([tok.encode(t).ids], dtype=np.int64)
    return s.run(["probs"], {"input_ids": ids, "attention_mask": np.ones_like(ids)})[0]
run(texts[0]); t2 = time.perf_counter()
for t in texts: run(t)
t3 = time.perf_counter(); r2 = rss()
print(json.dumps({"rss_before_mb": r0, "rss_after_load_mb": r1, "rss_after_200_mb": r2, "load_s": round(t1 - t0, 2),
                  "first_call_ms": round((t2 - t1) * 1000, 1), "mean_ms_200": round((t3 - t2) / len(texts) * 1000, 2)}))
