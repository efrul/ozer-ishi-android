# שרשראות החלפה (א->ב ו-ב->ג) הופכות ל-א->ג, כדי שלא יישאר "ב" אחרי ההחלפה; ובדיקה שאף "חדשה" לא מכילה "ישנה"
import sys
src, out = sys.argv[1], sys.argv[2]
rows = [l.rstrip("\n") for l in open(src, encoding="utf-8") if l.strip()]
pairs = [r[len("literal:"):].split("==>", 1) for r in rows]
m = dict(pairs)
changed = 0
res = []
for o, n in pairs:
    seen = {o}
    while n in m and n not in seen:
        seen.add(n); n = m[n]; changed += 1
    res.append((o, n))
olds = [o for o, _ in res]
bad = [(i, j) for i, (_, n) in enumerate(res) for j, o in enumerate(olds) if o in n]
print(f"שרשראות שקוצרו: {changed}; 'חדשה' שמכילה 'ישנה': {len(bad)}")
for i, j in bad: print(f"   #{i} מכילה את #{j}: {olds[j][:100]}")
res.sort(key=lambda p: -len(p[0]))
with open(out, "w", encoding="utf-8") as f:
    for o, n in res: f.write(f"literal:{o}==>{n}\n")
print(f"נכתבו {len(res)} החלפות ל-{out}")
