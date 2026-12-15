# אילו שורות בקובץ ההחלפות כבר היו במאגר לפני היומן (commit עם תאריך לפני הסף) - אותן לא מחליפים
import subprocess, sys
repo, repl, out, cutoff = sys.argv[1], sys.argv[2], sys.argv[3], int(sys.argv[4])
rows = [l.rstrip("\n") for l in open(repl, encoding="utf-8") if l.strip()]
olds = [r[len("literal:"):].split("==>", 1)[0] for r in rows]
commits = subprocess.run(["git", "-C", repo, "log", "--all", "--format=%H %ct"], capture_output=True, text=True).stdout.split("\n")
pre = [c.split()[0] for c in commits if c and int(c.split()[1]) < cutoff]
blobs = set()
for c in pre:
    for l in subprocess.run(["git", "-C", repo, "ls-tree", "-r", c], capture_output=True, text=True).stdout.split("\n"):
        parts = l.split()
        if len(parts) >= 3 and parts[1] == "blob": blobs.add(parts[2])
p = subprocess.Popen(["git", "-C", repo, "cat-file", "--batch"], stdin=subprocess.PIPE, stdout=subprocess.PIPE)
found = set()
for b in blobs:
    p.stdin.write((b + "\n").encode()); p.stdin.flush()
    h = p.stdout.readline().split(); size = int(h[2]); data = p.stdout.read(size); p.stdout.read(1)
    if size > 5_000_000 or b"\0" in data[:8000]: continue
    s = data.decode("utf-8", "replace")
    for i, o in enumerate(olds):
        if o in s: found.add(i)
p.stdin.close()
print(f"commits לפני היומן: {len(pre)}, blobs: {len(blobs)}")
print(f"שורות שכבר היו לפני היומן (לא יוחלפו): {len(found)}")
for i in sorted(found):
    print("   ", olds[i][:140])
with open(out, "w", encoding="utf-8") as f:
    for i, r in enumerate(rows):
        if i not in found: f.write(r + "\n")
print(f"נשארו {len(rows) - len(found)} החלפות ב-{out}")
