# T = commits שהעץ שלהם מכיל שורה שתוחלף; S = T וכל הצאצאים; B = הורים של S מחוץ ל-S; refs שהיעד שלהם ב-S
import json, subprocess, sys
repo, repl, out = sys.argv[1], sys.argv[2], sys.argv[3]
olds = [l[len("literal:"):].split("==>", 1)[0] for l in open(repl, encoding="utf-8") if l.strip()]
g = lambda *a: subprocess.run(["git", "-C", repo, *a], capture_output=True, text=True).stdout
order = g("rev-list", "--all", "--topo-order", "--reverse", "--parents").split("\n")
parents = {}
seq = []
for l in order:
    if not l: continue
    p = l.split(); parents[p[0]] = p[1:]; seq.append(p[0])
cat = subprocess.Popen(["git", "-C", repo, "cat-file", "--batch"], stdin=subprocess.PIPE, stdout=subprocess.PIPE)
blob_cache = {}
def blob_bad(b):
    if b not in blob_cache:
        cat.stdin.write((b + "\n").encode()); cat.stdin.flush()
        h = cat.stdout.readline().split(); size = int(h[2]); data = cat.stdout.read(size); cat.stdout.read(1)
        bad = False
        if size <= 5_000_000 and b"\0" not in data[:8000]:
            s = data.decode("utf-8", "replace"); bad = any(o in s for o in olds)
        blob_cache[b] = bad
    return blob_cache[b]
T = set()
for c in seq:
    for l in g("ls-tree", "-r", c).split("\n"):
        p = l.split()
        if len(p) >= 3 and p[1] == "blob" and blob_bad(p[2]):
            T.add(c); break
S = set()
for c in seq:
    if c in T or any(p in S for p in parents[c]): S.add(c)
B = {p for c in S for p in parents[c] if p not in S}
refs = [l.split() for l in g("for-each-ref", "--format=%(objectname) %(*objectname) %(refname)").split("\n") if l]
in_s, out_s = [], []
for r in refs:
    target = r[1] if len(r) == 3 else r[0]
    name = r[-1]
    (in_s if target in S else out_s).append(name)
json.dump({"T": sorted(T), "S": sorted(S), "B": sorted(B), "refs_in": in_s, "refs_out": out_s}, open(out, "w"), indent=1)
date = lambda c: g("log", "-1", "--format=%ad %h %s", "--date=format:%d.%m %H:%M", c).strip()[:90]
print(f"commits עם שורה שתוחלף (T): {len(T)}; הראשון: {min((date(c) for c in T), key=lambda x: (x[3:5], x[0:2], x[6:11]))}")
print(f"S (T וכל הצאצאים): {len(S)} מתוך {len(seq)}")
print(f"B (הגבול - הורים שלא משתנים): {len(B)}")
for b in sorted(B, key=date): print("   ", date(b))
print("refs שישתנו:", " ".join(x.replace("refs/heads/", "").replace("refs/tags/", "tag:") for x in in_s))
print("refs שלא ישתנו:", " ".join(x.replace("refs/heads/", "").replace("refs/tags/", "tag:") for x in out_s))
