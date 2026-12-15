"""Rows of the log (or cx) whose reply differs between a reference run and a new run. Usage: logdiff2.py REF.jsonl NEW.jsonl [NEW2.jsonl ...]"""
import json, sys
sys.path.insert(0, '/home/user/ozer-llm/eval')
ld = lambda f: [json.loads(l) for l in open(f, encoding='utf-8')]
s = lambda r: (r['title'], r['ask'], tuple(r['actions'][:4]), r['hero'], r['text'][:70])
f = lambda r: f"{r['title']!r} ask={int(r['ask'])} {r['actions'][:3]} {r['hero'][:30]!r} {r['text'][:90]!r}"
ref = ld(sys.argv[1]); news = [(a, ld(a)) for a in sys.argv[2:]]
try:
    from log_labels import L
except Exception:
    L = None
for i, r in enumerate(ref):
    d = [(n, x[i]) for n, x in news if s(x[i]) != s(r)]
    if d:
        g = f" [{L[i][0]}] gold={L[i][1]}" if L and len(ref) == 146 else ""
        print(f"\n#{i}{g} {r['in']!r}\n  REF {f(r)}" + "".join(f"\n  {n.split('/')[-1]} {f(x)}" for n, x in d))
