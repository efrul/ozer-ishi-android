"""ניקוד הבקשות המורכבות: corpus/out-compound.tsv מ-CorpusEval.compound (ריצת CI, artifact ozer13-test-report).

  python3 -I compound_score.py <תיקיית corpus> <פלט.md> [תחזיות-מודל-extra.tsv] [סף...]

הבקשה כולה (במוח חדש): בזוג ובשרשרת - האם המוח עשה חלק (אחת הבקשות), "לא הבנתי" או משהו אחר; בשגרה -
האם נשמרה פקודה (icon "commands"; את התשובה לקרוא ביד: האם כל הצעדים נשמרו) או שמשהו בוצע מיד; בבקשה רגילה
(ביקורת) - האם הובנה. החלקים רצים ברצף על אותו מוח, כמו שיחה: הנכונים (gold) והמפוצלים (split,
compound_split.py). בקבוצה שמספר החלקים המפוצלים בה שווה למספר הנכונים - חלק i מנוקד מול התווית של חלק i.
תחזיות מודל (nlu_finetune.py עם NLU_EXTRA): "כללים ואז מודל" על החלקים - חלק שהכללים לא הבינו מקבל את
תווית המודל אם ההסתברות מעל הסף; כוונה של MASSIVE נחשבת נכונה אם אחד מהכישורים שהיא ממופה אליהם הוא הצפוי
(nlu_data.to_ozer - כמו במבחן הרגיל; באפליקציה צריך עוד לבחור ביניהם).
"""
import collections
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from corpus_score import EQUIV, acted, load, ok, predict, proposed  # noqa: E402
from nlu_data import ACTION, to_ozer  # noqa: E402

STOP = {"את", "לי", "של", "על", "עם", "מה", "לך", "אותו", "אותה", "זה", "אני", "יש"}
KINDS = (("pair", "זוג"), ("chain", "שרשרת"), ("routine", "שגרה"), ("single", "ביקורת: בקשה אחת"))


def steps(expect):
    """'routine@time:a+b' / 'a>b' / 'a+b' / 'a' -> רשימת התוויות של הצעדים."""
    body = expect.split(":", 1)[1] if expect.startswith("routine") else expect
    return [s for s in body.replace(">", "+").split("+") if s]


def leaked(r, g):
    """שאר המשפט נכנס לפרטים (טקסט ההודעה, יעד, פריט, תווית): זוג מילים מחלק אחר מופיע בתשובה או בפעולות."""
    blob = " ".join((r["title"], r["reply"], r["actions"]))
    p = predict(r)
    for gp in g["gold"]:
        if ok(p, gp["expect"]):
            continue
        w = gp["text"].split()
        if any(" ".join(w[i:i + 2]) in blob for i in range(len(w) - 1) if not STOP & {w[i], w[i + 1]}):
            return True
    return False


def pct(a, b):
    return f"{100.0 * a / b:.0f}%" if b else "-"


def part_outcome(r, expect, model, th):
    """נכון / לא הבנתי / פעולה שגויה (בוצעה מיד או הוצעה) / תשובה שגויה; עם מודל - רק כשהכללים לא הבינו."""
    p = predict(r)
    src = "rules"
    if p == "nu" and model is not None:
        m = model.get(r["text"])
        if m and m[1] >= th:
            p, src = m[0], "model"
    if p == "nu":
        return "nu", p
    if ok(p, expect):
        return "right", p
    if src == "model":  # כמו judge ב-nlu_data: כוונה של MASSIVE = קבוצת הכישורים שהיא ממופה אליהם
        exp = set(expect.split("|"))
        for e in list(exp):
            exp |= EQUIV.get(e, set())
        got = to_ozer(p)
        return ("right" if got & exp else "acted" if got & ACTION else "wrong"), p
    if acted(r):
        return "acted", p
    if proposed(r):
        return "propose", p
    return "wrong", p


def main():
    d, out_md = sys.argv[1], sys.argv[2]
    model = None
    ths = [None]
    if len(sys.argv) > 3:
        model = {}
        for line in open(sys.argv[3], encoding="utf-8"):
            t, lab, pr = line.rstrip("\n").split("\t")[:3]
            model[t] = (lab, float(pr))
        ths = [None] + ([float(x) for x in sys.argv[4:]] or [0.8, 0.5])
    rows = load(os.path.join(d, "out-compound.tsv"))
    groups = collections.OrderedDict()
    for r in rows:
        g = groups.setdefault(r["id"], {"full": None, "gold": [], "split": []})
        if r["part"].startswith("full"):
            g["full"], g["kind"] = r, r["part"][5:]
        else:
            g[r["part"]].append(r)
    md = ["# בקשות מורכבות - תוצאות", "",
          f"{len(groups)} בקשות: " + ", ".join(f"{sum(g['kind'] == k for g in groups.values())} {h}" for k, h in KINDS) + ".", ""]

    # 1. הבקשה כולה
    md += ["## הבקשה כולה, במוח של היום", "",
           "| סוג | בקשות | הכול / נשמרה פקודה | חלק (אחת הבקשות) | מזה: שאר המשפט נכנס לפרטים | לא הבנתי | אחר | מזה: הסבר איך מגדירים פקודה | בוצע מיד משהו שגוי או חלקי |",
           "|---|---|---|---|---|---|---|---|---|"]
    detail = []
    for k, h in KINDS:
        c = collections.Counter()
        n = 0
        for gid, g in groups.items():
            if g["kind"] != k:
                continue
            n += 1
            r = g["full"]
            p, st = predict(r), steps(r["expect"])
            if k == "single":
                o = "all" if ok(p, r["expect"]) else "nu" if p == "nu" else "other"
            elif k == "routine" and p == "my_commands":
                o = "all" if "מעכשיו" in r["reply"] else "other"
                c["help"] += o == "other"
            elif p in st or any(ok(p, s) for s in st):
                o = "part"
            elif p == "nu":
                o = "nu"
            else:
                o = "other"
            c[o] += 1
            if o == "part" and leaked(r, g):
                c["leak"] += 1
                o = "part+leak"
            if acted(r) and o != "all":
                c["acted"] += 1
            detail.append(f"| {gid} | {h} | {r['text']} | {r['expect']} | {p} | {o}{' (בוצע)' if acted(r) else ''} | {r['reply'][:70]} |")
        md.append(f"| {h} | {n} | {c['all']} | {c['part']} | {c['leak']} | {c['nu']} | {c['other']} | {c['help']} | {c['acted']} |")
    md += ["", "### פירוט", "", "| קבוצה | סוג | בקשה | צפוי | המוח | תוצאה | תשובה |", "|---|---|---|---|---|---|---|"] + detail

    # 2. המפצל
    md += ["", "## המפצל (compound_split.py)", ""]
    with_gold = [g for g in groups.values() if g["gold"]]
    same_n = [g for g in with_gold if len(g["split"]) == len(g["gold"])]
    same_txt = [g for g in same_n if [r["text"] for r in g["split"]] == [r["text"] for r in g["gold"]]]
    singles = [g for g in groups.values() if g["kind"] == "single"]
    no_gold = [g for g in groups.values() if not g["gold"] and g["kind"] != "single"]
    md += [f"- בקשות עם חלקים עצמאיים: {len(with_gold)}; מספר החלקים נכון ב-{len(same_n)}, ובדיוק אותו טקסט ב-{len(same_txt)}.",
           f"- בקשות ביקורת (בקשה אחת): לא פוצלו {sum(len(g['split']) == 1 for g in singles)} מתוך {len(singles)}.",
           f"- שרשראות בלי חלקים עצמאיים (צעד אחד צריך תוצאה של צעד קודם): {len(no_gold)}; פוצלו ל-"
           + ", ".join(str(len(g["split"])) for g in no_gold) + " חלקים."]
    bad = [g for g in with_gold if len(g["split"]) != len(g["gold"])] + [g for g in singles if len(g["split"]) != 1]
    for g in bad:
        md.append(f"  - {g['full']['id']}: \"{g['full']['text']}\" -> " + " | ".join(r["text"] for r in g["split"]))

    # 3. החלקים ברצף
    md += ["", "## החלקים ברצף, כמו שיחה", "",
           "בכל שורה: חלקים נכונים; קבוצות שכל החלקים שלהן נכונים; \"לא הבנתי\"; פעולה שגויה (בוצעה או הוצעה). "
           "בחלקים המפוצלים - רק קבוצות שמספר החלקים בהן נכון; השאר נספרות כקבוצה שלא הושלמה.", "",
           "\"הושלמה\" = הכישור הנכון לכל חלק; הפרטים לא נבדקו, ובשרשרת החלק השני צריך מידע מהראשון (\"תמחק אותו\", "
           "\"תשים טיימר לזה\") - שהכללים לא מעבירים, כך שבשרשרת זה חסם עליון.", "",
           "| מה רץ | חלקים | נכון | כל הבקשה הושלמה | זוג / שרשרת / שגרה | לא הבנתי | פעולה שגויה |", "|---|---|---|---|---|---|---|"]
    fails = []
    for th in ths:
        for src in ("gold", "split"):
            c = collections.Counter()
            parts = done = 0
            byk = collections.Counter()
            for g in with_gold:
                prs = g[src]
                if src == "split" and len(prs) != len(g["gold"]):
                    continue
                allok = True
                for r, gold in zip(prs, g["gold"]):
                    o, p = part_outcome(r, gold["expect"], model if th is not None else None, th)
                    parts += 1
                    c[o] += 1
                    if o != "right":
                        allok = False
                        if th is None or th == ths[-1]:
                            fails.append((src, th, g["full"]["id"], r["text"], gold["expect"], p, o))
                done += allok
                byk[g["kind"]] += allok
            name = ("החלקים הנכונים" if src == "gold" else "החלקים המפוצלים") + \
                (", כללים" if th is None else f", כללים ואז dictabert-tiny (סף {th})")
            nk = collections.Counter(g["kind"] for g in with_gold)
            kk = " / ".join(f"{byk[k]}/{nk[k]}" for k in ("pair", "chain", "routine"))
            md.append(f"| {name} | {parts} | {pct(c['right'], parts)} | {done} מתוך {len(with_gold)} | {kk} | {pct(c['nu'], parts)} | "
                      f"{pct(c['acted'] + c['propose'], parts)} |")
    if model is not None:
        md += ["", "### dictabert-tiny על הבקשה כולה (בוחר תווית אחת)", "", "| סוג | בקשות | אחד הצעדים | אחר | הסתברות חציונית |", "|---|---|---|---|---|"]
        for k, h in KINDS[:3]:
            gs = [g for g in groups.values() if g["kind"] == k]
            ms = [model.get(g["full"]["text"]) for g in gs]
            one = sum(1 for g, m in zip(gs, ms) if m and any(ok(m[0], s) for s in steps(g["full"]["expect"])))
            probs = sorted(m[1] for m in ms if m)
            med = probs[len(probs) // 2] if probs else 0
            md.append(f"| {h} | {len(gs)} | {one} | {len(gs) - one} | {med:.2f} |")
    md += ["", "### חלקים שלא הובנו או הובנו לא נכון", "", "| חלקים | סף | קבוצה | חלק | צפוי | תשובה | תוצאה |", "|---|---|---|---|---|---|---|"]
    md += [f"| {s} | {'-' if th is None else th} | {gid} | {t} | {e} | {p} | {o} |" for s, th, gid, t, e, p, o in fails]
    with open(out_md, "w", encoding="utf-8") as f:
        f.write("\n".join(md) + "\n")
    print("\n".join(md[:40]))


if __name__ == "__main__":
    main()
