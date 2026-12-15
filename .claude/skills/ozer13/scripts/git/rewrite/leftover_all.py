# האם נשארה בהיסטוריה (כל ה-blobs מכל ה-refs) מחרוזת "ישנה" מקובץ ההחלפות
import subprocess, sys, collections
repo, repl = sys.argv[1], sys.argv[2]
olds = [l[len("literal:"):].split("==>", 1)[0] for l in open(repl, encoding="utf-8") if l.strip()]
objs = subprocess.run(["git", "-C", repo, "rev-list", "--all", "--objects"], capture_output=True, text=True).stdout.split("\n")
paths = collections.defaultdict(set); ids = []
for o in objs:
    if not o: continue
    p = o.split(" ", 1); ids.append(p[0])
    if len(p) == 2: paths[p[0]].add(p[1])
cat = subprocess.Popen(["git", "-C", repo, "cat-file", "--batch"], stdin=subprocess.PIPE, stdout=subprocess.PIPE)
hits = collections.Counter(); nblobs = 0
for oid in ids:
    cat.stdin.write((oid + "\n").encode()); cat.stdin.flush()
    h = cat.stdout.readline().split(); size = int(h[2]); data = cat.stdout.read(size); cat.stdout.read(1)
    if h[1] != b"blob": continue
    nblobs += 1
    if size > 5_000_000 or b"\0" in data[:8000]: continue
    s = data.decode("utf-8", "replace")
    for i, o in enumerate(olds):
        if o in s:
            for p in paths[oid]: hits[(i, p)] += 1
print(f"blobs שנסרקו: {nblobs}; מחרוזות: {len(olds)}; מופעים שנשארו: {len(hits)}")
for (i, p), n in sorted(hits.items()): print(f"   #{i} {p}: {n}")
