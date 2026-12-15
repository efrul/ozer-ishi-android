# בדיקת השכתוב: מה השתנה, מה לא, והאם נשארה שורה מנוקה
import json, subprocess, sys
orig, work, sgf, repl = sys.argv[1:5]
sg = json.load(open(sgf))
S = set(sg["S"])
def g(repo, *a): return subprocess.run(["git", "-C", repo, *a], capture_output=True, text=True).stdout
# 1. commit-map: בדיוק S השתנו
cmap = {}
for l in open(work + "/filter-repo/commit-map"):
    a, b = l.split()
    if a != "old": cmap[a] = b
changed = {a for a, b in cmap.items() if a != b}
print(f"1. commits שהשתנו: {len(changed)}; S: {len(S)}; שווים: {changed == S}; עברו בלי שינוי בטווח: {len(cmap) - len(changed)}")
# 2. commits מחוץ ל-S קיימים ב-work עם אותו hash
o_all = set(g(orig, "rev-list", "--all").split()); w_all = set(g(work, "rev-list", "--all").split())
outside = o_all - S
print(f"2. commits מחוץ ל-S: {len(outside)}; כולם קיימים בעותק החדש: {outside <= w_all}; commits בעותק החדש: {len(w_all)} (במקור {len(o_all)})")
# 3. ה-refs: מספר commits ועצים
refs_o = dict(reversed(l.split()) for l in g(orig, "for-each-ref", "--format=%(objectname) %(refname)").split("\n") if l)
refs_w = dict(reversed(l.split()) for l in g(work, "for-each-ref", "--format=%(objectname) %(refname)").split("\n") if l)
print(f"3. refs במקור: {len(refs_o)}, בעותק: {len(refs_w)}, אותם שמות: {set(refs_o) == set(refs_w)}")
for r in sorted(refs_o):
    o, w = refs_o[r], refs_w.get(r)
    if o == w: continue
    if cmap.get(o) != w: print(f"   !! {r}: היעד החדש לא לפי commit-map")
    no = len(g(orig, "rev-list", o).split()); nw = len(g(work, "rev-list", w).split())
    # העץ: השוואה דרך הרשימה של הקבצים וה-blobs
    to = dict((l.split("\t")[1], l.split()[2]) for l in g(orig, "ls-tree", "-r", o).split("\n") if l)
    tw = dict((l.split("\t")[1], l.split()[2]) for l in g(work, "ls-tree", "-r", w).split("\n") if l)
    files = sorted(p for p in set(to) | set(tw) if to.get(p) != tw.get(p))
    print(f"   {r.replace('refs/heads/', '').replace('refs/tags/', 'tag:')}: commits {no}->{nw}; קבצים שהשתנו בקצה: {len(files)} {files[:12]}")
