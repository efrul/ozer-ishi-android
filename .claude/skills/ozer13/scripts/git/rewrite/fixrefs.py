# מחליף הפניות ל-hash ישנים ב-hash החדשים (לפי מפת ה-commits), בקבצים שבתיקייה, בגבולות של מילה
import re, subprocess, sys, os
orig, new, mapf, root = sys.argv[1:5]
only = sys.argv[5:]  # נתיבים יחסיים (ריק = כל קובצי הטקסט בתיקייה)
m = dict(l.split() for l in open(mapf) if l.strip())
g = lambda repo, *a: subprocess.run(["git", "-C", repo, *a], capture_output=True, text=True)
hexre = re.compile(r"(?<![0-9a-zA-Z])[0-9a-f]{7,40}(?![0-9a-zA-Z])")
cache = {}
def newtok(tok):
    if tok in cache: return cache[tok]
    r = None
    full = g(orig, "rev-parse", "--verify", "-q", tok + "^{commit}").stdout.strip()
    if full and full in m and m[full] != full:
        nf = m[full]
        n = nf[:len(tok)]
        if g(new, "rev-parse", "--verify", "-q", n + "^{commit}").stdout.strip() == nf and not g(orig, "rev-parse", "--verify", "-q", n + "^{commit}").stdout.strip():
            r = n
        else:
            r = nf[:len(tok) + 2]
    cache[tok] = r
    return r
files = []
for d, _, fs in os.walk(root):
    for f in fs:
        p = os.path.join(d, f)
        rel = os.path.relpath(p, root)
        if only and not any(rel == o or rel.startswith(o.rstrip("/") + "/") for o in only): continue
        if "/data/" in p or "__pycache__" in p or not f.endswith((".md", ".py", ".sh", ".txt", ".json", ".yml")): continue
        files.append(p)
total = 0
for p in sorted(files):
    s = open(p, encoding="utf-8").read()
    rep = {}
    def sub(mo):
        t = mo.group(0); n = newtok(t)
        if n: rep[t] = n; return n
        return t
    s2 = hexre.sub(sub, s)
    if s2 != s:
        open(p, "w", encoding="utf-8").write(s2); total += len(rep)
        print(f"{os.path.relpath(p, root)}: " + ", ".join(f"{a}->{b}" for a, b in sorted(rep.items())))
print(f"סה\"כ הפניות שונות שהוחלפו: {total}")
