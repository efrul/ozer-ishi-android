"""נתונים משותפים להשוואת שיטות ההבנה (שלב 2 במחקר): אימון ומבחן מתוך הפלט של CorpusEval, וניקוד אחיד.

אימון = MASSIVE train (התווית = שם הכוונה של MASSIVE) + החלק dev של הסט שלנו (התווית = תווית העוזר).
מבחן  = החלק test של הסט שלנו + MASSIVE test. כך אותן בקשות נמדדות גם בכללים (predict על הפלט של ה-CI).
תווית שחזתה שיטה מתורגמת לתוויות העוזר (כוונה של MASSIVE -> התוויות שלה ב-corpus_labels.MASSIVE).
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from corpus_labels import INFO, MASSIVE  # noqa: E402
from corpus_score import load, predict  # noqa: E402


def to_ozer(label):
    """תווית (של העוזר או כוונה של MASSIVE) -> קבוצת התוויות של העוזר שהיא אומרת."""
    if label in MASSIVE:
        return set(MASSIVE[label][0])
    return {label}


def expected(row):
    if row["src"] == "massive":
        return set(MASSIVE[row["expect"]][0]), MASSIVE[row["expect"]][1]
    exp = set(row["expect"].split("|"))
    return exp, "oos" if exp == {"oos"} else "ours"


# תוויות שמבצעות או מציעות פעולה בטלפון (תווית שגויה מהן = "פעולה שגויה"); כל השאר = מידע בלבד
ACTION = {"call", "sms", "whatsapp", "reply_msg", "emergency", "alarm_set", "timer", "stopwatch", "reminder_add",
          "reminder_delete", "note_add", "note_delete", "list_new", "shop_add", "shop_remove", "list_remove",
          "event_add", "contact_add", "dictation", "flashlight_on", "flashlight_off", "silent", "vibrate", "ring_normal",
          "dnd_on", "dnd_off", "volume_up", "volume_down", "volume_set", "volume_mute", "brightness", "wifi",
          "bluetooth", "app_open", "settings", "music_play", "music_pause", "music_next", "music_prev", "screenshot",
          "back", "home", "lock_screen", "camera", "selfie", "record", "play_recording", "navigate", "map_search",
          "clear_chat", "nickname", "my_commands"}

EQUIV = {"hebdate": {"date"}, "date_convert": {"hebdate"}, "volume_set": {"volume_up", "volume_down"},
         "reply_msg": {"sms", "whatsapp"}, "app_open": {"settings"}}


def judge(pred_label, row):
    """right / nu / wrong / action: האם התווית שנחזתה נכונה לבקשה, ואם לא - האם הייתה מבצעת פעולה."""
    if pred_label in ("nu", None):
        return "nu"
    exp, grp = expected(row)
    for e in list(exp):
        exp |= EQUIV.get(e, set())
    got = to_ozer(pred_label)
    if got & exp:
        return "right"
    if "oos" in exp and got <= {"oos", "help", "chitchat"}:
        return "right"
    return "action" if got & ACTION else "wrong"


def splits(corpus_dir):
    """(train, test): רשימות של dict עם text, label (לאימון), src, expect, part, group, rules (התווית של הכללים)."""
    train, test = [], []
    for r in load(os.path.join(corpus_dir, "out-ozer.tsv")):
        row = {"src": "ozer", "text": r["text"], "label": r["expect"].split("|")[0], "expect": r["expect"],
               "part": r["part"], "rules": predict(r), "id": r["id"]}
        (train if r["part"] == "dev" else test).append(row)
    for r in load(os.path.join(corpus_dir, "out-massive.tsv")):
        row = {"src": "massive", "text": r["text"], "label": r["expect"], "expect": r["expect"],
               "part": r["part"], "rules": predict(r), "id": r["id"]}
        if r["part"] == "train":
            train.append(row)
        elif r["part"] == "test":
            test.append(row)
    for row in test:
        row["group"] = expected(row)[1]
    return train, test


def summarize(name, preds, test, extra=""):
    """שורת טבלה: דיוק לפי קבוצה (שלנו בתחום, oos שלנו, MASSIVE yes/part/no) ושיעור פעולות שגויות."""
    import collections
    agg = collections.defaultdict(collections.Counter)
    for p, row in zip(preds, test):
        o = judge(p, row)
        agg[row["group"]][o] += 1
        agg["all"][o] += 1

    def pc(g, k):
        c = agg[g]
        n = sum(c.values())
        return 100.0 * c[k] / n if n else float("nan")

    safe_no = pc("no", "right") + pc("no", "nu") + pc("no", "wrong")
    return (f"| {name} | {pc('ours', 'right'):.1f} | {pc('ours', 'nu'):.1f} | {pc('ours', 'action'):.1f} | "
            f"{pc('oos', 'right') + pc('oos', 'nu'):.0f} | {pc('yes', 'right'):.1f} | {pc('yes', 'nu'):.1f} | {pc('part', 'right'):.1f} | "
            f"{safe_no:.1f} | {pc('all', 'action'):.2f} |{extra}")


HEADER = ("| שיטה | שלנו: נכון | שלנו: לא הבנתי | שלנו: פעולה שגויה | שלנו oos: בטוח | MASSIVE yes: נכון | yes: לא הבנתי | "
          "MASSIVE part: נכון | MASSIVE no: בלי פעולה | הכול: פעולה שגויה |")
SEP = "|---|---|---|---|---|---|---|---|---|---|"
