#!/usr/bin/env python3
"""שומר הסקיל: מחייב לעדכן את .claude/skills/ozer13 כשמשנים את האפליקציה ozer13.

הוק אחד לשני אירועים (ההגדרה ב-.claude/settings.json):
- Stop: לפני סיום תור - אם קוד ב-ozer13/ השתנה אחרי העדכון האחרון של הסקיל, או שעדכון של הסקיל
  לא נשמר (commit) או לא נדחף - חוסם פעם אחת ומסביר מה לעשות. בפעם השנייה (stop_hook_active) לא חוסם,
  כדי לא להיתקע בלולאה.
- PreToolUse על Bash: פקודה עם git push - חוסם דחיפה של commits שמשנים את ozer13/ אם אף אחד מהם
  לא מעדכן את הסקיל.

כל שגיאה (אין git, אין רשת, קלט לא צפוי) -> לא חוסם. ההוק לא משנה שום קובץ.
"""
import json
import os
import re
import subprocess
import sys

APP = "ozer13/"
SKILL = ".claude/skills/ozer13/"
MAX_FILES = 12


def git(repo, *args):
    """פלט פקודת git כרשימת שורות, או None אם נכשלה."""
    try:
        r = subprocess.run(["git", "-C", repo, *args], capture_output=True, text=True, timeout=15)
    except Exception:
        return None
    if r.returncode != 0:
        return None
    return [line for line in r.stdout.splitlines() if line.strip()]


def unpushed(repo, path):
    """commits ב-HEAD שנוגעים ב-path ועוד לא נמצאים באף ענף מרוחק (גם ענף חדש בלי upstream).
    None כשאין אף ענף מרוחק מקומי (שכפול בלי refs/remotes): אז כל ההיסטוריה הייתה נראית "לא נדחפה"."""
    if not git(repo, "for-each-ref", "--count=1", "refs/remotes"):
        return None
    return git(repo, "rev-list", "HEAD", "--not", "--remotes", "--", path)


def short_list(lines):
    names = []
    for line in lines:
        # שורת status: "XY path" או "XY old -> new"
        path = line[3:] if len(line) > 3 and line[2] == " " else line
        names.append(path.split(" -> ")[-1])
    more = len(names) - MAX_FILES
    text = ", ".join(names[:MAX_FILES])
    return text + (" ועוד %d" % more if more > 0 else "")


def on_stop(repo, data):
    if data.get("stop_hook_active"):
        return None
    if not os.path.isdir(os.path.join(repo, SKILL)):
        return None
    problems = []

    skill_dirty = git(repo, "status", "--porcelain", "--", SKILL) or []
    app_dirty = git(repo, "status", "--porcelain", "--", APP) or []
    last_skill = git(repo, "log", "-1", "--format=%H", "--", SKILL)
    app_after = []
    if last_skill:
        app_after = git(repo, "log", "--format=%h %s", last_skill[0] + "..HEAD", "--", APP) or []

    if (app_after or app_dirty) and not skill_dirty:
        what = []
        if app_after:
            what.append("%d commits ב-ozer13 אחרי העדכון האחרון של הסקיל (האחרון: %s)" % (len(app_after), app_after[0]))
        if app_dirty:
            what.append("שינויים שלא נשמרו: " + short_list(app_dirty))
        problems.append(
            "האפליקציה ozer13 השתנתה והסקיל לא עודכן (" + "; ".join(what) + "). "
            "עדכן את " + SKILL + "SKILL.md או את הקבצים ב-references/ במה שנלמד או השתנה: התנהגות חדשה, "
            "החלטות והסיבות להן, מלכודות ושגיאות שנפתרו, כלים ופקודות, ומה נשאר לעשות (references/backlog.md). "
            "רק מה שיעזור לסשן הבא - לא יומן של כל שינוי.")
    if skill_dirty:
        problems.append("יש עדכונים בסקיל שלא נשמרו (" + short_list(skill_dirty) + "): לשמור ב-commit ולדחוף.")
    if app_dirty and skill_dirty:
        problems.append("יש גם שינויים לא שמורים ב-ozer13: לשמור ב-commit ולדחוף יחד עם הסקיל.")
    if not skill_dirty:
        waiting = unpushed(repo, SKILL) or []
        if waiting:
            problems.append("עדכון הסקיל נשמר אבל לא נדחף (%d commits): לדחוף לענף." % len(waiting))
    if not problems:
        return None
    return {"decision": "block", "reason": "שומר הסקיל: " + " ".join(problems)}


PUSH = re.compile(r"(^|[;&|(\s])git(\s+-C\s+\S+|\s+-c\s+\S+)*\s+push(\s|$)")


def on_bash(repo, data):
    cmd = (data.get("tool_input") or {}).get("command") or ""
    if not PUSH.search(cmd):
        return None
    if not os.path.isdir(os.path.join(repo, SKILL)):
        return None
    app = unpushed(repo, APP)
    if not app:
        return None
    if unpushed(repo, SKILL):
        return None
    reason = (
        "שומר הסקיל: הדחיפה כוללת %d commits שמשנים את ozer13 ועוד לא נמצאים באף ענף מרוחק, "
        "ואף אחד מהם לא מעדכן את %s. "
        "עדכן את הסקיל (SKILL.md או references/) במה שנלמד או השתנה, שמור ב-commit, ואז דחוף שוב."
        % (len(app), SKILL))
    return {"hookSpecificOutput": {"hookEventName": "PreToolUse",
                                   "permissionDecision": "deny",
                                   "permissionDecisionReason": reason}}


def main():
    try:
        data = json.load(sys.stdin)
    except Exception:
        return 0
    repo = os.environ.get("CLAUDE_PROJECT_DIR") or data.get("cwd") or os.getcwd()
    top = git(repo, "rev-parse", "--show-toplevel")
    if not top:
        return 0
    repo = top[0]
    event = data.get("hook_event_name")
    out = None
    try:
        if event == "Stop":
            out = on_stop(repo, data)
        elif event == "PreToolUse" and data.get("tool_name") == "Bash":
            out = on_bash(repo, data)
    except Exception:
        out = None
    if out:
        print(json.dumps(out, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    sys.exit(main())
