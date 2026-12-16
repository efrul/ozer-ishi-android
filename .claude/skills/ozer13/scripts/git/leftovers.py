#!/usr/bin/env python3
# אילו ענפים במאגר עדיין מחזיקים שורות שקומיט ניקוי הסיר - למשל טקסט שהועתק מהיומן והוחלף בערכים בדויים.
# ענף שנוצר מ-main שלפני הניקוי נושא איתו את הטקסט, גם אחרי שב-main הוא נוקה.
#
#   git fetch -q origin '+refs/heads/*:refs/remotes/origin/*'
#   python3 -I .claude/skills/ozer13/scripts/git/leftovers.py <commit-הניקוי> [ענף...]
#
# לכל ענף (ברירת מחדל: כל refs/remotes/origin) - כמה מהשורות שהקומיט הסיר עדיין נמצאות בקובץ שלהן בראש הענף.
# לא נספרות שורות קצרות (פחות מ-8 תווים) ושורות שהקומיט גם הוסיף (שורה שזזה). השורות עצמן לא מודפסות,
# כדי לא להעתיק אותן ליומן הסשן. 0 = נקי, או שהקבצים לא קיימים בענף.
# תיקון בענף שלנו: git cherry-pick -n <commit>, ולבדוק שה-patch-id זהה; ענף של סשן אחר - רק באישור המשתמש.
import subprocess
import sys


def git(*args):
    return subprocess.run(["git", *args], capture_output=True)


def removed_lines(commit):
    files = git("show", "--name-only", "--format=", commit).stdout.decode("utf-8", "replace").split("\n")
    rows = []
    for f in filter(None, files):
        diff = git("show", "--format=", commit, "--", f).stdout.decode("utf-8", "replace").splitlines()
        added = {l[1:].strip() for l in diff if l.startswith("+") and not l.startswith("+++")}
        for l in diff:
            if l.startswith("-") and not l.startswith("---"):
                s = l[1:].strip()
                if len(s) >= 8 and s not in added:
                    rows.append((f, s))
    return files, rows


def main():
    if len(sys.argv) < 2:
        sys.exit("שימוש: leftovers.py <commit> [ענף...]")
    commit = sys.argv[1]
    files, rows = removed_lines(commit)
    refs = sys.argv[2:] or [
        r for r in git("for-each-ref", "--format=%(refname:short)", "refs/remotes/origin").stdout.decode().split()
        if not r.endswith("/HEAD")
    ]
    print(f"{len(rows)} שורות שהוסרו ב-{commit} ({len([f for f in files if f])} קבצים)")
    result = []
    for ref in refs:
        cache, hits = {}, 0
        for f, s in rows:
            if f not in cache:
                p = git("cat-file", "-p", f"{ref}:{f}")
                cache[f] = p.stdout.decode("utf-8", "replace") if p.returncode == 0 else ""
            hits += s in cache[f]
        result.append((hits, ref))
    for hits, ref in sorted(result, reverse=True):
        print(f"{hits:4d}  {ref}")


main()
