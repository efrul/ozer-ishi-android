"""Runs a .litertlm model (CPU) on texts. Usage: lite_gen.py MODEL IN.json OUT.json  (venv-lt)"""
import json, sys, time, resource
sys.path.insert(0, "/home/user/ozer-llm")
import litert_lm
from fmt import SYS
litert_lm.set_min_log_severity(litert_lm.LogSeverity.ERROR) if hasattr(litert_lm, "LogSeverity") else None
model, inp, outp = sys.argv[1:4]
texts = json.load(open(inp, encoding="utf-8"))
t_load = time.time()
eng = litert_lm.Engine(model, max_num_tokens=256)
load_s = time.time() - t_load
t_load = time.time()
outs, t0, first, per = [], time.time(), None, []
for i, t in enumerate(texts):
    s = time.time()
    with eng.create_conversation(sampler_config=litert_lm.SamplerConfig(top_k=1), max_output_tokens=72) as c:
        r = c.send_message({"role": "user", "content": SYS + "\n" + t})
    per.append(time.time() - s)
    if first is None: first = per[-1]
    txt = r["content"][0]["text"] if isinstance(r, dict) else str(r)
    outs.append(txt.strip())
ps = sorted(per)
json.dump({"outs": outs, "sec_per": (time.time() - t0) / max(1, len(texts)), "first": first, "load_s": load_s,
           "p50": ps[len(ps) // 2] if ps else None, "p90": ps[int(len(ps) * 0.9)] if ps else None, "max": ps[-1] if ps else None,
           "max_rss_mb": resource.getrusage(resource.RUSAGE_SELF).ru_maxrss / 1024,
           "vm": {l.split(":")[0]: l.split(":")[1].strip() for l in open("/proc/self/status") if l.startswith(("VmHWM", "VmRSS", "RssAnon", "RssFile"))}},
          open(outp, "w", encoding="utf-8"), ensure_ascii=False)
