"""For each row of the log (or cx), the distinct replies across runs that differ from the reference run, with which runs gave each.
Usage: logvariants.py REF.jsonl RUN.jsonl [...]"""
import json, sys, collections
sys.path.insert(0, '/home/user/ozer-llm/eval')
from log_labels import L
ld = lambda f: [json.loads(l) for l in open(f, encoding='utf-8')]
s = lambda r: (r['title'], r['ask'], tuple(r['actions'][:4]), r['hero'], r['text'][:70])
f = lambda r: f"{r['title']!r} ask={int(r['ask'])} {r['actions'][:3]} {r['hero'][:30]!r} {r['text'][:90]!r}"
ref = ld(sys.argv[1]); runs = [(a.split('/')[-1].replace('.jsonl', ''), ld(a)) for a in sys.argv[2:]]
for i, r in enumerate(ref):
    v = collections.OrderedDict()
    for n, x in runs:
        if s(x[i]) != s(r): v.setdefault(s(x[i]), [x[i], []])[1].append(n)
    if v:
        g = f" [{L[i][0]}] gold={L[i][1]}" if len(ref) == 146 else ""
        print(f"\n#{i}{g} {r['in']!r}\n  REF {f(r)}" + "".join(f"\n  {','.join(ns)}: {f(x)}" for x, ns in v.values()))
