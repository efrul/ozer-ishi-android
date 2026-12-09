"""Which files of the new app came from "עוזר אישי" (the old app), and do they carry an origin line.

For every .java file under NEW_ROOT, finds the old file that shares the most normalized lines with it
and prints the share. Files at or above --copied (default 0.5) must start with the origin line
("// מקור: ..."); the ones that do not are marked MISSING and make the exit status 1.

The old code is only in git history (last version 2d7fa41). Extract the logic files - the design
files stay closed, also on disk (the user's rule):
  OLD=$SCRATCH/old && mkdir -p "$OLD" && git archive 2d7fa41 app/src/main/java/il/ozerishi \
    | tar -x -C "$OLD" --exclude='*/Ui.java' --exclude='*/MainActivity.java' \
      --exclude='*/SettingsActivity.java' --exclude='*/ChipFlowLayout.java' --exclude='*/Widget.java'
  python3 -I origin.py ozer13/app/src/main/java "$OLD/app/src/main/java/il/ozerishi"
The tests too (8 of them came from there):
  git archive 2d7fa41 app/src/test | tar -x -C "$OLD"
  python3 -I origin.py ozer13/app/src/test/java "$OLD/app/src/test"
"""
import argparse
import os
import re
import sys

DESIGN = {"Ui.java", "MainActivity.java", "SettingsActivity.java", "ChipFlowLayout.java", "Widget.java"}
MARK = "// מקור: "
TRIVIAL = {"}", "{", "};", "} else {", "return;", "break;", "});", ")"}


def norm(path):
    out = []
    with open(path, encoding="utf-8", errors="replace") as f:
        for line in f:
            line = re.sub(r"\s+", " ", line).strip()
            if len(line) > 3 and line not in TRIVIAL and not line.startswith(
                    ("import ", "package ", "//", "*", "/*", "@Override")):
                out.append(line)
    return out


def java_files(root):
    for d, _, files in os.walk(root):
        for f in sorted(files):
            if f.endswith(".java") and f not in DESIGN:
                yield os.path.join(d, f)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("new_root")
    ap.add_argument("old_dir")
    ap.add_argument("--show", type=float, default=0.25, help="print files at or above this share")
    ap.add_argument("--copied", type=float, default=0.5, help="share that requires an origin line")
    a = ap.parse_args()
    old = {p: set(norm(p)) for p in java_files(a.old_dir)}
    if not old:
        sys.exit("no old .java files under " + a.old_dir)
    missing = 0
    for p in sorted(java_files(a.new_root)):
        lines = norm(p)
        if not lines:
            continue
        best, hits = None, 0
        for op, s in old.items():
            k = sum(1 for l in lines if l in s)
            if k > hits:
                best, hits = op, k
        share = hits / len(lines)
        if share < a.show:
            continue
        with open(p, encoding="utf-8") as f:
            has = f.readline().startswith(MARK)
        flag = "ok" if has else ("MISSING" if share >= a.copied else "-")
        missing += flag == "MISSING"
        print("%-7s %.2f %4d lines  %s  <-  %s" % (flag, share, len(lines),
              os.path.relpath(p, a.new_root), os.path.relpath(best, a.old_dir)))
    print("files without an origin line at share >= %.2f: %d" % (a.copied, missing))
    sys.exit(1 if missing else 0)


if __name__ == "__main__":
    main()
