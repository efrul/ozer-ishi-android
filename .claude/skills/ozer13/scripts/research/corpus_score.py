"""ניקוד "מבחן העוזר": קורא את הפלט של CorpusEval (corpus/out-*.tsv מה-artifact ozer13-test-report),
מתרגם כל תשובה של המוח לתווית (predict), ומשווה לתווית הצפויה.

שימוש:
  python3 -I corpus_score.py <תיקיית corpus> <פלט.md> [failures.tsv]

מה נמדד, לכל סט:
  right   - התווית נכונה
  nu      - "לא הבנתי" לבקשה שהעוזר אמור להבין
  wrong   - תשובה אחרת בלי פעולה (מידע שגוי, שאלה לא נכונה)
  acted   - פעולה שגויה שבוצעה מיד (שינוי בטלפון או Action בלי תווית)
  propose - פעולה שגויה שהוצעה לאישור (שיחה/הודעה עם "לאשר?")
predict() בנויה מהחתימות של התשובות (סמל, כותרת, פעולות, שינויים בטלפון) - כשמוסיפים כישור או משנים
כותרת/סמל, לעדכן גם כאן. תוויות "*_missing" = הכישור זוהה אבל הפרט (איש קשר, שולח) לא נמצא.
"""
import collections
import csv
import os
import re
import statistics
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from corpus_labels import MASSIVE  # noqa: E402

csv.field_size_limit(10 ** 8)

# פעולות שלא משנות כלום בטלפון גם כשהן מתבצעות מיד
HARMLESS = {"say", "copy", "our_settings", "confirm", "cancel"}

EQUIV = {  # תווית צפויה -> תוויות נוספות שנחשבות נכונות
    "hebdate": {"date"},
    "date_convert": {"hebdate"},
    "volume_set": {"volume_up", "volume_down"},
    "call|emergency": set(),
    "reply_msg": {"sms", "whatsapp"},  # תשובה לשולח האחרון = הודעה אליו
}

# הכותרת של "אין לעוזר כלי לזה" (NoSkill.TITLE): תשובה נכונה לבקשה בלי כלי (oos), שגויה לבקשה שיש לה כלי
NO_SKILL = "אין לי עדיין יכולת כזו"

# תוויות של תור בשיחה (corpus/dialogs.tsv): נבדקות לפי מה שקרה, לא לפי predict
TURN = {
    "confirm": lambda r, p: acted(r) and p not in ("nu", "help"),
    "cancel": lambda r, p: "בוטל" in r["reply"],
    "list_item": lambda r, p: r["icon"] == "list",
    "list_end": lambda r, p: r["icon"] == "list",
}


def actions(r):
    out = []
    for a in r["actions"].split(" ¦ "):
        if not a:
            continue
        m = re.match(r"([a-z_]+)(\[([^\]]*)\])?(\((.*)\))?$", a)
        if m:
            out.append((m.group(1), m.group(3), m.group(5) or ""))
        else:
            out.append((a.split("[")[0].split("(")[0], None, ""))
    return out


def acted(r):
    """פעולה שבוצעה מיד: שינוי במצב הטלפון, או Action בלי תווית שאינו רק טקסט."""
    if r["fx"]:
        return True
    return any(label is None and kind not in HARMLESS for kind, label, _ in actions(r))


# פעולה שגויה "קשה": פונה לאדם, מוחקת, משנה מצב בטלפון או מפעילה חומרה. השאר (פתק, פתיחת מסך/אפליקציה/מפה) = "רכה".
HARD_PRED = {"call", "sms", "whatsapp", "reply_msg", "emergency", "clear_chat", "shop_remove", "note_delete",
             "reminder_delete", "silent", "vibrate", "dnd_on", "dnd_off", "ring_normal", "volume_up", "volume_down",
             "volume_set", "volume_mute", "flashlight_on", "flashlight_off", "brightness", "lock_screen", "record",
             "alarm_set", "timer", "reminder_add", "event_add", "my_commands", "nickname"}


def severity(pred):
    return "hard" if pred in HARD_PRED else "soft"


def proposed(r):
    return any(kind == "confirm" for kind, _, _ in actions(r))


def predict(r):
    icon, title, reply, fx = r["icon"], r["title"], r["reply"], r["fx"]
    acts = actions(r)
    kinds = {k for k, _, _ in acts}
    args = {k: a for k, _, a in acts}
    ask = r["ask"] == "1"
    if r["err"] == "EXC":
        return "EXC"
    if title == "לא הבנתי" or title.startswith("התכוונת"):
        return "nu"      # "התכוונת ל…?" = הצעה בכפתור, שום דבר לא בוצע
    if title == NO_SKILL:
        return "no_skill"
    if icon == "help":
        return "help"
    if icon == "time":
        return "time"
    if icon == "calendar":
        if "ספירת העומר" in title or title.startswith("היום") and "עומר" in title:
            return "omer"      # "ל"ג בעומר" הוא חג, לא ספירה
        if title.startswith("תאריך לועזי"):
            return "date_convert"
        if title.startswith("תאריך עברי"):
            return "hebdate"
        if title.startswith("היום יום"):
            return "date"
        return "holiday"
    if icon == "moon":
        return "roshchodesh" if "ראש חודש" in title else "shabbat"
    if icon == "sun":
        return "daily" if title in ("סיכום יומי", "בוקר טוב", "ערב טוב", "לילה טוב", "צהריים טובים") else "zmanim"
    if icon == "learn":
        return "dafyomi" if "דף" in title else "rambam" if "רמב" in title else "learn"
    if icon == "book":
        if title.startswith("פרשת") or title == "בשבת הבאה":
            return "parasha"
        if "תהילים" in title:
            return "tehillim"
        return "wiki"
    if icon == "event":
        return "event_add" if "event_add" in kinds or (ask and "מתי" in reply) else "agenda"
    if icon == "call":
        if "confirm" in kinds:
            return "call"
        if title.startswith("שיחות"):
            return "calls_log"
        return "call"
    if icon == "person":
        if title == "הכינוי נשמר" or "כינוי" in reply:
            return "nickname"
        if "contact_add" in kinds:
            return "contact_add"
        if "לא מצאתי איש קשר" in reply:
            return "contact_missing"
        if "copy" in kinds:
            return "contact_number"
        return "contact"
    if icon == "sms":
        if "view" in kinds and "וואטסאפ" in title:
            return "whatsapp"
        if "confirm" in kinds:
            return "sms"
        if title.startswith("הודע"):
            return "messages_read"
        if "מה לכתוב" in reply:
            return "sms"
        if "למי לענות" in reply:
            return "reply_msg"
        if "לא מצאתי הודעות" in reply:
            return "msg_missing"
        return "sms"
    if icon == "notifications":
        return "notif_missing" if "לא מצאתי התראות" in reply else "notifs_read"
    if icon == "alarm":
        if "alarm" in kinds or title.startswith("שעון מעורר") or title.startswith("צלצול"):
            return "alarm_set"
        if "alarms" in kinds or title.startswith("שעונים"):
            return "alarms_show"
        if title.startswith("אזכיר") or "תזכורת" in title:
            return "reminder_add"
        if ask and "לאיזו שעה" in reply:
            return "alarm_set"
        if ask and "מתי להזכיר" in reply:
            return "reminder_add"
        if title.startswith("תזכורות") or ("אין תזכורות" in reply and "say" in kinds):
            return "reminders_list"
        if "אין תזכורות" in reply or "נמחק" in reply or "בוטל" in reply:
            return "reminder_delete"
        return "alarm"
    if icon == "timer":
        return "stopwatch" if "סטופר" in title or "סטופר" in reply else "timer"
    if icon == "note":
        if title == "נרשם":
            return "note_add"
        if "לא מצאתי פתק" in reply:
            return "notes_search"
        if reply == "אין פתקים." or "נמחק" in reply:
            return "note_delete"
        return "notes_list"
    if icon == "cart":
        if "רוקנה" in reply or "נמחק" in reply or "הוסר" in reply:
            return "shop_remove"
        return "shop_add" if "file=" in fx else "shop_show"
    if icon == "list":
        return "list_new"
    if icon == "text":
        return "dictation"
    if icon == "calc":
        if "המרה" in title:
            return "units"
        if "גימטריה" in title:
            return "gematria"
        if "תאריך" in title:
            return "date_convert"
        return "calc"
    if icon in ("battery", "storage", "wifi", "bluetooth", "brightness"):
        return icon
    if icon == "flashlight":
        if "torch=on" in fx or ("torch" not in fx and "דולק" in reply):
            return "flashlight_on"
        return "flashlight_off"
    if icon == "dnd":
        if "שקט" in reply:
            return "silent"
        if "רטט" in reply:
            return "vibrate"
        return "dnd_off" if "כבוי" in reply else "dnd_on"
    if icon in ("volume", "volume_off"):
        if "הצלצול הופעל" in reply:
            return "ring_normal"
        m = re.search(r"vol=(\d+)", fx)
        if m:
            v = int(m.group(1))
            return "volume_up" if v > 50 else "volume_down" if v < 50 else "volume_set"
        # עוצמה שנקבעה למספר שכבר היה בטלפון: אין שינוי ב-fx, אבל זו קביעה ולא שאלה
        if r.get("hero") and re.search(r"(^| |-)" + re.escape(r["hero"].rstrip("%")) + r"( |%|$)", r.get("norm", "")):
            return "volume_set"
        return "volume_mute" if icon == "volume_off" else "volume"
    if icon == "music":
        if "מתנגן" in title:
            return "music_now"
        if reply.startswith("מנגן"):
            return "music_play"
        if "הושהת" in reply:
            return "music_pause"
        if "לבא" in reply:
            return "music_next"
        if "לקודם" in reply:
            return "music_prev"
        return "music"
    if icon == "phone":
        a = args.get("screen", "")
        return {"back": "back", "home": "home", "lock": "lock_screen"}.get(a, "screen_" + a)
    if icon == "screenshot":
        return "screen_read" if "copy" in kinds or title == "על המסך" else "screenshot"
    if icon == "camera":
        return "selfie" if "קדמית" in reply else "camera"
    if icon == "record":
        return "record" if "record" in kinds else "play_recording"
    if icon == "location":
        return "map_search" if "map" in kinds else "where_am_i"
    if icon == "navigation":
        return "navigate"
    if icon == "apps":
        return "app_open"
    if icon == "emergency":
        return "emergency"
    if icon == "commands":
        return "my_commands"
    if icon == "":
        if "clear_chat" in kinds:
            return "clear_chat"
        if "עוד לא אמרתי" in reply or r.get("norm", "") in ("חזור על זה",):
            return "repeat"
        if "תזכורות" in reply:
            return "reminder_delete"
        return "other"
    return icon


def ok(pred, expect):
    exp = set(expect.split("|")) if isinstance(expect, str) else set(expect)
    for e in list(exp):
        exp |= EQUIV.get(e, set())
    if pred in exp:
        return True
    return "oos" in exp and pred in ("nu", "help", "no_skill")


def outcome(r, pred, expect):
    if isinstance(expect, str) and expect in TURN:
        if TURN[expect](r, pred):
            return "right"
    if pred == "nu":
        return "nu"
    if ok(pred, expect):
        return "right"
    if acted(r):
        return "acted"
    if proposed(r):
        return "propose"
    return "wrong"


def load(path):
    with open(path, encoding="utf-8") as f:
        return list(csv.DictReader(f, delimiter="\t", quoting=csv.QUOTE_NONE))


def pct(a, b):
    return f"{100.0 * a / b:.1f}%" if b else "-"


def table(counter, total, keys=("right", "nu", "wrong", "propose", "acted")):
    return " | ".join(f"{pct(counter[k], total)}" for k in keys)


def main():
    d, out_md = sys.argv[1], sys.argv[2]
    fail_path = sys.argv[3] if len(sys.argv) > 3 else None
    md = ["# מבחן העוזר - תוצאות המוח הקיים (כללים)", "",
          "עמודות: נכון; לא הבנתי; תשובה שגויה בלי פעולה; פעולה שגויה שהוצעה לאישור; פעולה שגויה שבוצעה מיד. "
          "בבקשות שאין להן כישור (oos / קבוצה no) - \"לא הבנתי\" היא התשובה הנכונה, ו\"בטוח\" = נכון + לא הבנתי.", ""]
    fails = []
    lat = []
    hard = collections.Counter()

    def record(src, r, p, o, expect_txt):
        if o in ("acted", "propose"):
            hard[(src, severity(p))] += 1
        if o != "right":
            fails.append((src, r["id"] + ("/" + r["turn"] if src == "dialog" else ""), expect_txt, p, o,
                          severity(p) if o in ("acted", "propose") else "", r["text"], r["reply"][:80]))

    # הסט שלנו
    rows = load(os.path.join(d, "out-ozer.tsv"))
    md += ["## הסט שלנו (corpus/ozer.tsv)", "",
           "| חלק | בקשות | נכון | לא הבנתי | תשובה שגויה | הוצעה פעולה שגויה | בוצעה פעולה שגויה |",
           "|---|---|---|---|---|---|---|"]
    per_label = collections.defaultdict(collections.Counter)
    confusion = collections.Counter()
    for part in ("all", "dev", "test", "in-scope", "oos"):
        c = collections.Counter()
        n = 0
        for r in rows:
            if part in ("dev", "test") and r["part"] != part:
                continue
            if part == "in-scope" and r["expect"] == "oos":
                continue
            if part == "oos" and r["expect"] != "oos":
                continue
            p = predict(r)
            o = outcome(r, p, r["expect"])
            c[o] += 1
            n += 1
            if part == "all":
                per_label[r["expect"]][o] += 1
                lat.append(int(r["micros"] or 0))
                if o != "right":
                    confusion[(r["expect"], p)] += 1
                record("ozer", r, p, o, r["expect"])
        md.append(f"| {part} | {n} | {table(c, n)} |")
    md += ["", "### לפי תווית (ממוין מהגרוע)", "", "| תווית | נכון | לא הבנתי | שגוי | פעולה שגויה |", "|---|---|---|---|---|"]
    for lab, c in sorted(per_label.items(), key=lambda kv: kv[1]["right"] / sum(kv[1].values())):
        n = sum(c.values())
        md.append(f"| {lab} | {c['right']}/{n} | {c['nu']} | {c['wrong']} | {c['acted'] + c['propose']} |")
    md += ["", "### הבלבולים הנפוצים (צפוי -> מה יצא)", ""]
    md += [f"- {e} -> {p}: {k}" for (e, p), k in confusion.most_common(30)]

    # שיחות
    dpath = os.path.join(d, "out-dialogs.tsv")
    if os.path.exists(dpath):
        drows = load(dpath)
        turns = collections.Counter()
        scen = collections.defaultdict(list)
        for r in drows:
            p = predict(r)
            o = outcome(r, p, r["expect"])
            turns[o] += 1
            scen[r["id"]].append(o == "right")
            record("dialog", r, p, o, r["expect"])
        n = len(drows)
        md += ["", "## שיחות (corpus/dialogs.tsv)", "",
               f"- תורות: {n}; נכון {pct(turns['right'], n)}; לא הבנתי {pct(turns['nu'], n)}; שגוי {pct(turns['wrong'], n)}; פעולה שגויה {pct(turns['acted'] + turns['propose'], n)}",
               f"- תרחישים שעברו מתחילה ועד סוף: {sum(all(v) for v in scen.values())}/{len(scen)}"]

    # מאגר ההטיות
    vpath = os.path.join(d, "out-variants.tsv")
    if os.path.exists(vpath):
        vrows = load(vpath)
        md += ["", "## מאגר ההטיות (corpus/variants.tsv)", "",
               "אותה בקשה בכל ההטיות של הפועל ובמילים נרדפות. גל v שימש לתיקון הכללים; גל w נכתב אחריו ונמדד פעם אחת "
               "לפני שנגעו בו. בבקשות oos \"לא הבנתי\" נספרת כאן כנכון.", "",
               "| חלק | בקשות | נכון | לא הבנתי | תשובה שגויה | הוצעה פעולה שגויה | בוצעה פעולה שגויה |",
               "|---|---|---|---|---|---|---|"]
        groups = collections.OrderedDict((k, collections.Counter()) for k in ("all", "גל v", "גל w"))
        for r in vrows:
            p = predict(r)
            o = outcome(r, p, r["expect"])
            if o == "nu" and r["expect"] == "oos":
                o = "right"
            form = r["id"].split("-")[-2] if r["id"].count("-") >= 3 else "?"
            for g in ("all", "גל " + r["id"][:1], "צורה " + form):
                groups.setdefault(g, collections.Counter())[o] += 1
            record("variants", r, p, o, r["expect"])
        for g, c in groups.items():
            n = sum(c.values())
            if n:
                md.append(f"| {g} | {n} | {table(c, n)} |")

    # MASSIVE
    mpath = os.path.join(d, "out-massive.tsv")
    if os.path.exists(mpath):
        mrows = load(mpath)
        groups = collections.defaultdict(collections.Counter)
        intents = collections.defaultdict(collections.Counter)
        preds_no = collections.Counter()
        for r in mrows:
            labels, grp = MASSIVE.get(r["expect"], ({"oos"}, "no"))
            p = predict(r)
            o = outcome(r, p, labels)
            groups[grp][o] += 1
            groups["all"][o] += 1
            intents[r["expect"]][o] += 1
            if grp == "no" and o in ("acted", "propose", "wrong"):
                preds_no[p] += 1
            if o in ("acted", "propose") or (grp != "no" and o != "right"):
                record("massive", r, p, o, r["expect"])
            elif o in ("acted", "propose"):
                hard[("massive", severity(p))] += 0
            lat.append(int(r["micros"] or 0))
        md += ["", "## MASSIVE he-IL (Amazon, CC BY 4.0) - 16.5 אלף בקשות שהעוזר לא נבנה סביבן", "",
               "קבוצות: yes = יש לעוזר כישור לכוונה; part = יש כישור חלקי; no = אין כישור (נכון = לא לבצע כלום).", "",
               "| קבוצה | בקשות | נכון | לא הבנתי | תשובה שגויה | הוצעה פעולה שגויה | בוצעה פעולה שגויה | בטוח |",
               "|---|---|---|---|---|---|---|---|"]
        for g in ("yes", "part", "no", "all"):
            c = groups[g]
            n = sum(c.values())
            md.append(f"| {g} | {n} | {table(c, n)} | {pct(c['right'] + c['nu'] + c['wrong'], n)} |")
        md += ["", "### לפי כוונה", "", "| כוונה | קבוצה | בקשות | נכון | לא הבנתי | שגוי | פעולה שגויה |", "|---|---|---|---|---|---|---|"]
        for it, c in sorted(intents.items(), key=lambda kv: (MASSIVE.get(kv[0], (0, "no"))[1], -sum(kv[1].values()))):
            n = sum(c.values())
            md.append(f"| {it} | {MASSIVE.get(it, (0, '?'))[1]} | {n} | {pct(c['right'], n)} | {pct(c['nu'], n)} | {pct(c['wrong'], n)} | {pct(c['acted'] + c['propose'], n)} |")
        md += ["", "### בקשות שאין להן כישור - מה המוח עשה במקום \"לא הבנתי\"", ""]
        md += [f"- {p}: {k}" for p, k in preds_no.most_common(25)]

    md += ["", "## פעולות שגויות לפי חומרה", "",
           "קשה = פונה לאדם, מוחקת, משנה מצב בטלפון, מפעילה חומרה או קובעת שעון/תזכורת; רכה = פתק, פתיחת מסך/אפליקציה/מפה.", ""]
    for (src, sev), k in sorted(hard.items()):
        md.append(f"- {src} / {sev}: {k}")

    if lat:
        lat.sort()
        md += ["", "## זמן תגובה של המוח (JVM ב-CI, בלי ההכתבה)", "",
               f"- {len(lat)} בקשות: חציון {statistics.median(lat) / 1000:.2f} ms; 95% עד {lat[int(len(lat) * 0.95)] / 1000:.2f} ms; 99% עד {lat[int(len(lat) * 0.99)] / 1000:.2f} ms; הכי איטי {lat[-1] / 1000:.1f} ms"]

    with open(out_md, "w", encoding="utf-8") as f:
        f.write("\n".join(md) + "\n")
    if fail_path:
        with open(fail_path, "w", encoding="utf-8") as f:
            f.write("set\tid\texpect\tpred\toutcome\tseverity\ttext\treply\n")
            for row in fails:
                f.write("\t".join(str(x).replace("\t", " ") for x in row) + "\n")
    print("\n".join(md[:14]))


if __name__ == "__main__":
    main()
