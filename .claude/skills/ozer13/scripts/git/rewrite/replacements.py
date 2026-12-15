# קובץ --replace-text ל-git filter-repo: כל שורה שנוקתה -> השורה הבדויה (לפי סדר ב-hunk), בלי הזחה
import json, sys
d = json.load(open(sys.argv[1], encoding="utf-8"))
pairs = {k: v[0] for k, v in d["pairs"].items()}  # שורה עם כמה מיפויים: הראשון (בדוי בשני המקרים)
for u in d["unpaired"]:
    if u["path"].endswith("backlog.md") and len(u["removed"]) == 2 and len(u["added"]) == 3:
        for a, b in zip(u["removed"], u["added"][:2]):   # השלישית היא בולט חדש
            if a.strip() != b.strip():
                pairs.setdefault(a.strip(), b.strip())
    # llm/README.md: השורה שהוסרה היא רק פסקה שנשברה מחדש, בלי טקסט מהיומן - לא מחליפים
bad = [k for k in pairs if "==>" in k or "\n" in k or len(k) < 8]
assert not bad, bad
# שורה ארוכה קודם, כדי ששורה שמכילה שורה אחרת תוחלף שלמה
items = sorted(pairs.items(), key=lambda kv: -len(kv[0]))
with open(sys.argv[2], "w", encoding="utf-8") as f:
    for a, b in items:
        f.write(f"literal:{a}==>{b}\n")
print(f"{len(items)} החלפות ב-{sys.argv[2]}")
# האם שורה שנוקתה מוכלת בשורה אחרת שנוקתה (סדר ההחלפה חשוב)?
inner = [(a, c) for a in pairs for c in pairs if a != c and a in c]
print("שורות שמוכלות בשורות אחרות:", len(inner))
