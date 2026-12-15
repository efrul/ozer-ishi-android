# הפניות ל-hash ישנים (שהשתנו בשכתוב) בקבצי טקסט בקצה של ענפים במאגר החדש
import re, subprocess, sys, collections
new, mapf = sys.argv[1], sys.argv[2]
refs = sys.argv[3:]
m = dict(l.split() for l in open(mapf) if l.strip())
changed = {a: b for a, b in m.items() if a != b}
g = lambda *a: subprocess.run(["git", "-C", new, *a], capture_output=True, text=True).stdout
hexre = re.compile(r"(?<![0-9a-zA-Z])[0-9a-f]{7,40}(?![0-9a-zA-Z])")
by_prefix = collections.defaultdict(set)
for a in changed:
    for k in range(7, 13): by_prefix[a[:k]].add(a)
for ref in refs:
    files = g("ls-tree", "-r", "--name-only", ref).split("\n")
    hits = collections.defaultdict(set)
    for f in files:
        if not f or not f.endswith((".md", ".py", ".sh", ".java", ".kt", ".yml", ".txt", ".json", ".gradle")): continue
        if f.endswith(("tokenizer.json", "vocab.txt")) or "/data/" in f: continue
        s = g("show", f"{ref}:{f}")
        for tok in set(hexre.findall(s)):
            olds = by_prefix.get(tok) if len(tok) <= 12 else ({tok} if tok in changed else None)
            if olds and len(olds) == 1: hits[f].add(tok)
    n = sum(len(v) for v in hits.values())
    print(f"== {ref}: {n} הפניות ישנות ב-{len(hits)} קבצים")
    for f, toks in sorted(hits.items()): print(f"   {f}: {' '.join(sorted(toks))}")
