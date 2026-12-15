# ארגומנטים לדחיפה: לכל ref שהשתנה - lease על הערך הישן (מהעותק המקורי) ו-refspec מהעותק המשוכתב
#   python3 -I pushargs.py <subgraph.json> <orig.git> <work.git> > push-args.txt
#   git -C <work.git> push --dry-run --atomic --porcelain $(sed -n 1p push-args.txt) <url> $(sed -n 2p push-args.txt)
import json, subprocess, sys
sg, orig, work = json.load(open(sys.argv[1])), sys.argv[2], sys.argv[3]
rp = lambda repo, r: subprocess.run(["git", "-C", repo, "rev-parse", r], capture_output=True, text=True).stdout.strip()
leases, specs = [], []
for r in sg["refs_in"]:
    old, new = rp(orig, r), rp(work, r)
    assert old and new and old != new, r
    leases.append(f"--force-with-lease={r}:{old}")
    specs.append(f"{new}:{r}")
print(" ".join(leases)); print(" ".join(specs))
