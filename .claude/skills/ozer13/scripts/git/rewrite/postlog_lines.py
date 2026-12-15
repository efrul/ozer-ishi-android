# שורות עם תבנית חשודה שלא היו באף קובץ לפני היומן - לבדיקה ידנית
import subprocess, sys, collections
repo, pats_file, cutoff = sys.argv[1], sys.argv[2], int(sys.argv[3])
pats = [p for p in open(pats_file, encoding="utf-8").read().split("\n") if p]
skip = lambda p: p.endswith("tokenizer.json") or p.endswith("vocab.txt") or p.endswith(".onnx")
g = lambda *a: subprocess.run(["git", "-C", repo, *a], capture_output=True, text=True).stdout
cat = subprocess.Popen(["git", "-C", repo, "cat-file", "--batch"], stdin=subprocess.PIPE, stdout=subprocess.PIPE)
def read(oid):
    cat.stdin.write((oid + "\n").encode()); cat.stdin.flush()
    h = cat.stdout.readline().split(); size = int(h[2]); data = cat.stdout.read(size); cat.stdout.read(1)
    if h[1] != b"blob" or size > 5_000_000 or b"\0" in data[:8000]: return None
    return data.decode("utf-8", "replace")
def blobs_of(commits):
    res = {}
    for c in commits:
        for l in g("ls-tree", "-r", c).split("\n"):
            p = l.split("\t")
            if len(p) == 2 and p[0].split()[1] == "blob": res.setdefault(p[0].split()[2], set()).add(p[1])
    return res
allc = [l.split() for l in g("log", "--all", "--format=%H %ct").split("\n") if l]
pre = blobs_of([c for c, t in allc if int(t) < cutoff])
pre_lines = set()
for b, ps in pre.items():
    if any(skip(p) for p in ps): continue
    s = read(b)
    if s: pre_lines.update(x.strip() for x in s.split("\n"))
post = blobs_of([c for c, t in allc if int(t) >= cutoff])
out = collections.defaultdict(set)
for b, ps in post.items():
    if b in pre or any(skip(p) for p in ps): continue
    s = read(b)
    if not s: continue
    for x in s.split("\n"):
        x = x.strip()
        if x in pre_lines: continue
        for pat in pats:
            if pat in x: out[(pat, x)].update(ps)
print(f"שורות חדשות (אחרי היומן) עם תבנית: {len(out)}")
for (pat, x), ps in sorted(out.items()):
    print(f"[{pat}] {sorted(ps)[0]}{' +' + str(len(ps)-1) if len(ps) > 1 else ''}\n      {x[:230]}")
