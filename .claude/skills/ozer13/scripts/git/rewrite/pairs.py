# זוגות "שורה שהוסרה -> שורה שנוספה" מכל commits הניקוי, לפי סדר בתוך כל hunk
import json, subprocess, sys, re
repo, out = sys.argv[1], sys.argv[2]
commits = sys.argv[3:]
pairs, unpaired = {}, []
for c in commits:
    d = subprocess.run(["git", "-C", repo, "show", "--format=", "-U0", c], capture_output=True).stdout.decode("utf-8")
    path, rem, add = None, [], []
    def flush():
        global rem, add
        if rem or add:
            if len(rem) == len(add):
                for a, b in zip(rem, add):
                    a2, b2 = a.strip(), b.strip()
                    if a2 == b2:
                        continue
                    if a2 in pairs and pairs[a2][0] != b2:
                        pairs[a2].append(b2)  # מיפוי נוסף לאותה שורה
                    else:
                        pairs.setdefault(a2, [b2])
            else:
                unpaired.append({"commit": c, "path": path, "removed": rem, "added": add})
        rem, add = [], []
    for l in d.split("\n"):
        if l.startswith("diff --git"):
            flush(); path = l.split(" b/", 1)[1]
        elif l.startswith("@@"):
            flush()
        elif l.startswith("-") and not l.startswith("---"):
            rem.append(l[1:])
        elif l.startswith("+") and not l.startswith("+++"):
            add.append(l[1:])
    flush()
json.dump({"pairs": pairs, "unpaired": unpaired}, open(out, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
multi = {k: v for k, v in pairs.items() if len(set(v)) > 1}
print(f"זוגות: {len(pairs)}, שורות עם יותר ממיפוי אחד: {len(multi)}, hunks לא מאוזנים: {len(unpaired)}")
for u in unpaired:
    print(f"  לא מאוזן: {u['commit']} {u['path']} (-{len(u['removed'])} +{len(u['added'])})")
