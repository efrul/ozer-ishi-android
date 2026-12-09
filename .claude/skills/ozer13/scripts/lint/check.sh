#!/usr/bin/env bash
# בדיקות javac בלי קומפילציה (tree-sitter), לפני push - כי ב-CI javac מדווח על שגיאות flow
# רק אחרי שאין שגיאות טיפוסים, ותיקון אחד חושף את הבאה:
#   capture.py - משתנה מקומי שנלכד בלמבדה/מחלקה אנונימית ואינו effectively final
#   returns.py - מתודה (או למבדה שמחזירה ערך) שהגוף שלה יכול להסתיים בלי return
#   shadow.py  - משתנה מקומי שמוגדר שוב כשמשתנה באותו שם עדיין בתוקף
#   visibility.py - גישה מחבילה אחרת (ui/sys/core) לשדה או שיטה שאינם public (regex, לפי טיפוס המשתנה).
#     התראת שווא ידועה: ReplyBinder e(Entry).icon - שתי מחלקות בשם Entry (sys.Entry ו-ZimFile.Entry).
# אלה קירובים: אזהרה חשודה - לבדוק בקוד; "לא נמצא" - לא הוכחה שהקוד מתקמפל.
# הפעלה: bash .claude/skills/ozer13/scripts/lint/check.sh [תיקיות או קבצים...]   (ברירת מחדל: ozer13/app/src)
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
root="$(git -C "$here" rev-parse --show-toplevel)"
if ! python3 -c "import tree_sitter, tree_sitter_java" 2>/dev/null; then
  pkgs=("tree-sitter==0.27.0" "tree-sitter-java==0.23.5")
  python3 -m pip install -q "${pkgs[@]}" 2>/dev/null || python3 -m pip install -q --break-system-packages "${pkgs[@]}"
fi
paths=("$@")
[ ${#paths[@]} -gt 0 ] || paths=("$root/ozer13/app/src")
python3 -I "$here/capture.py" "${paths[@]}"
python3 -I "$here/returns.py" "${paths[@]}"
find "${paths[@]}" -name '*.java' -print0 | xargs -0 python3 -I "$here/shadow.py" | grep -v 'no shadowing found' || echo "no shadowing found"
for p in "${paths[@]}"; do if [ -d "$p" ]; then python3 -I "$here/visibility.py" "$p"; fi; done
