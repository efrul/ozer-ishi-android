# מפת commits ישן -> חדש אחרי שכתוב, לפי מחבר, תאריך מחבר, תאריך commit ונושא (ה-hash של כולם יכול להשתנות)
#   python3 -I mapowner.py <orig.git> <new.git> <map.txt>
# commit שהנושא שלו הכיל hash (filter-repo מחליף אותו) לא יימצא - מוסיפים אותו ידנית למפה
import subprocess, sys, collections
orig, new, out = sys.argv[1:4]
def commits(repo):
    fmt = "%H%x00%an%x00%ad%x00%cd%x00%s%x00%T%x01"
    raw = subprocess.run(["git", "-C", repo, "log", "--all", "--date=raw", f"--format={fmt}"], capture_output=True, text=True).stdout
    res = []
    for rec in raw.split("\x01"):
        rec = rec.strip("\n")
        if not rec: continue
        h, an, ad, cd, s, t = rec.split("\x00")
        res.append((h, (an, ad, cd, s), t))
    return res
o, n = commits(orig), commits(new)
idx = collections.defaultdict(list)
for h, k, t in n: idx[k].append((h, t))
m, amb, miss = {}, 0, []
for h, k, t in o:
    c = idx.get(k, [])
    if len(c) == 1: m[h] = c[0][0]
    elif len(c) > 1:
        same = [x for x in c if x[1] == t]
        if len(same) == 1: m[h] = same[0][0]
        else: amb += 1
    else: miss.append(h)
print(f"ישנים: {len(o)}, מופו: {len(m)}, אותו hash: {sum(a == b for a, b in m.items())}, לא חד-משמעיים: {amb}, לא נמצאו: {len(miss)}")
for h in miss: print("   לא נמצא:", h)
with open(out, "w") as f:
    for a, b in m.items(): f.write(f"{a} {b}\n")
