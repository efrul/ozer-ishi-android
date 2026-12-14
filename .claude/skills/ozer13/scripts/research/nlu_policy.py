"""שלב 2: מה קורה לטעויות של מודל ב"כללים, ואז מודל" תחת מדיניות שונה - לבצע, או רק להציע באישור.

שימוש:  python -I nlu_policy.py <תחזיות.tsv> <שם> [ספים, למשל 0.3,0.5] >> policy.md
התחזיות - מהקבצים ש-nlu_embed.py (‎-lr.tsv), nlu_finetune.py ו-nlu_llm.py כותבים ליד הטבלה. עמודות:
  src, id, expect, rules, pred, conf, [pred2, conf2,] text   (ב-nlu_llm העמודה השישית היא התשובה הגולמית - בלי סף)

המדיניות, רק לבקשות שהכללים לא הבינו (ומעל הסף):
- "לבצע": התווית של המודל מתבצעת כאילו כלל זיהה אותה (זה מה שבטבלאות של nlu_*.py).
- "פעולה רק באישור": תווית שמבצעת פעולה (ACTION) מוצגת כהצעה ("לקבוע שעון מעורר?") ומתבצעת רק בלחיצה;
  מידע (שעה, תאריך, זמני היום...) נענה מיד. טעות = הצעה מיותרת, לא פעולה.
- "שתי הצעות": כמו הקודם, עם שתי ההצעות הסבירות ביותר (כשיש pred2).
סיכון של פעולה שגויה: גבוה = תקשורת/מחיקה/חירום (ממילא באישור במוח), בינוני = משנה מצב בטלפון, נמוך = פתיחת מסך.
"""
import collections
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from nlu_data import ACTION, EQUIV, expected, judge, to_ozer  # noqa: E402

HIGH = {"call", "sms", "whatsapp", "reply_msg", "emergency", "note_delete", "reminder_delete", "clear_chat",
        "shop_remove", "list_remove", "contact_add"}
LOW = {"app_open", "settings", "back", "home", "navigate", "map_search", "play_recording"}


def risk(label):
    got = to_ozer(label) & ACTION
    if got & HIGH:
        return "high"
    if got - LOW:
        return "mid"
    return "low" if got else None


def load(path):
    rows = []
    for line in open(path, encoding="utf-8"):
        f = line.rstrip("\n").split("\t")
        r = {"src": f[0], "id": f[1], "expect": f[2], "rules": f[3], "pred": f[4], "text": f[-1]}
        try:
            r["conf"] = float(f[5])
        except ValueError:  # nlu_llm: תשובה גולמית, בלי ביטחון
            r["conf"] = 1.0
        r["pred2"] = f[6] if len(f) >= 9 else None
        r["group"] = expected(r)[1]
        rows.append(r)
    return rows


def ok(label, r):
    return label not in (None, "nu") and judge(label, r) == "right"


def run(rows, th):
    """מונה לכל קבוצה: תוצאה של כל בקשה תחת שלוש המדיניות."""
    agg = collections.defaultdict(collections.Counter)
    for r in rows:
        g = r["group"]
        if g == "oos":
            g = "ours-oos"
        rule = r["rules"]
        if rule != "nu":  # הכללים ענו - המודל לא נשאל
            o = judge(rule, r)
            for pol in ("exec", "confirm", "two"):
                agg[g][(pol, {"right": "right", "nu": "nu", "wrong": "wrong-info", "action": "wrong-action"}[o])] += 1
            if o == "action":
                agg[g][("risk-rules", risk(rule))] += 1
            continue
        p = r["pred"] if r["conf"] >= th and r["pred"] not in ("nu", "oos", "") else "nu"
        if p == "nu" or to_ozer(p) <= {"oos", "help", "chitchat"}:
            o = judge(p, r) if p != "nu" else "nu"
            o = "right-oos" if o == "right" else ("nu" if o in ("nu", "wrong") else o)
            for pol in ("exec", "confirm", "two"):
                agg[g][(pol, o)] += 1
            continue
        o = judge(p, r)
        is_act = bool(to_ozer(p) & ACTION)
        # לבצע
        agg[g][("exec", {"right": "right", "wrong": "wrong-info", "action": "wrong-action"}[o])] += 1
        if o == "action":
            agg[g][("risk-model", risk(p))] += 1
        # פעולה רק באישור
        if not is_act:
            agg[g][("confirm", "right" if o == "right" else "wrong-info")] += 1
            agg[g][("two", "right" if o == "right" else "wrong-info")] += 1
        else:
            agg[g][("confirm", "right-tap" if o == "right" else "wrong-offer")] += 1
            if o == "right":
                agg[g][("two", "right-tap")] += 1
            elif r["pred2"] and ok(r["pred2"], r):
                agg[g][("two", "right-tap2")] += 1
            else:
                agg[g][("two", "wrong-offer")] += 1
    return agg


def pct(c, keys, n):
    return 100.0 * sum(c[k] for k in keys) / n if n else float("nan")


def main():
    path, name = sys.argv[1], sys.argv[2]
    ths = [float(x) for x in sys.argv[3].split(",")] if len(sys.argv) > 3 else [0.0]
    rows = load(path)
    has2 = any(r["pred2"] for r in rows)
    print(f"\n#### {name} ({len(rows)} בקשות{', עם תווית שנייה' if has2 else ''})\n")
    print("| סף | קבוצה | נכון מיד (אם מבצעים) | נכון בלחיצה | נכון בהצעה השנייה | לא הבנתי / סירוב | מידע שגוי | הצעה שגויה | "
          "פעולה שגויה: באישור | פעולה שגויה: אם מבצעים | מתוכן (מבצעים): סיכון גבוה / בינוני / נמוך |")
    print("|---|---|---|---|---|---|---|---|---|---|---|")
    for th in ths:
        agg = run(rows, th)
        for g in ("ours", "yes", "part", "no"):
            c = agg[g]
            n = sum(v for (pol, _), v in c.items() if pol == "exec")
            if not n:
                continue
            right_exec = pct(c, [("exec", "right")], n)
            right_now = pct(c, [("confirm", "right")], n)
            tap = pct(c, [("confirm", "right-tap")], n)
            tap2 = pct(c, [("two", "right-tap2")], n) if has2 else float("nan")
            nu = pct(c, [("confirm", "nu"), ("confirm", "right-oos")], n) if g != "no" else pct(c, [("confirm", "nu")], n)
            wi = pct(c, [("confirm", "wrong-info")], n)
            wo = pct(c, [("confirm", "wrong-offer")], n)
            wa = pct(c, [("exec", "wrong-action")], n)
            wa_conf = pct(c, [("confirm", "wrong-action")], n)  # רק של הכללים עצמם
            rk = [c[("risk-model", k)] + c[("risk-rules", k)] for k in ("high", "mid", "low")]
            label = {"ours": "שלנו (בתחום)", "yes": "MASSIVE yes", "part": "MASSIVE part", "no": "MASSIVE no"}[g]
            print(f"| {th:g} | {label} | {right_now:.1f} (לבצע: {right_exec:.1f}) | {tap:.1f} | "
                  f"{'-' if tap2 != tap2 else f'{tap2:.1f}'} | {nu:.1f} | {wi:.1f} | {wo:.1f} | {wa_conf:.2f} | {wa:.2f} | {rk[0]} / {rk[1]} / {rk[2]} |")


if __name__ == "__main__":
    main()
