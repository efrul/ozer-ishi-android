"""מדידה (לא באפליקציה): "שומר" למפצל - מקבלים חיתוך רק אם המוח מבין כל חלק לבד.

הבעיה (15.12.2026): compound_split חותך גם לפני מילה שמתחילה בת' ואינה פועל - מספר ("תשעים ותשע"),
מצרך ("חלב ותירס"), שם ("לאבא ותמר"), "ותודה", ופועל בתוך תוכן ההודעה ("שאני מאחר ותתחילו בלעדיי").
השומר: אם אחד החלקים קיבל "לא הבנתי" (או הסבר/עזרה) - לא חותכים, והבקשה כולה הולכת למוח.

שימוש:
  python3 -I compound_guard.py <תיקייה עם out-compound.tsv> <out.md> [out.tsv של Probe] [extra.tsv סף]
- out-compound.tsv: מ-CorpusEval (החלקים המפוצלים רצים ברצף, כמו בשיחה).
- out.tsv של Probe: שורות id / whole|partN / expect / text, כל שורה על מוח חדש (ראו perfect-measurements-compound.md).
- extra.tsv + סף: תחזיות dictabert-tiny (NLU_EXTRA של nlu_finetune.py) - חלק ש"לא הובן" נחשב מובן אם המודל מעל הסף.
"""
import collections
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from compound_score import KINDS, part_outcome, steps  # noqa: E402
from corpus_score import acted, load, ok, predict  # noqa: E402

NOT_UNDERSTOOD = ("nu", "help")


def understood(r, model, th):
    p = predict(r)
    if p in NOT_UNDERSTOOD and model is not None:
        m = model.get(r["text"])
        if m and m[1] >= th:
            return True
    return p not in NOT_UNDERSTOOD


def main():
    d, out_md = sys.argv[1], sys.argv[2]
    probe = sys.argv[3] if len(sys.argv) > 3 and sys.argv[3] != "-" else None
    model, th = None, None
    if len(sys.argv) > 5:
        model = {}
        for line in open(sys.argv[4], encoding="utf-8"):
            t, lab, pr = line.rstrip("\n").split("\t")[:3]
            model[t] = (lab, float(pr))
        th = float(sys.argv[5])
    rows = load(os.path.join(d, "out-compound.tsv"))
    groups = collections.OrderedDict()
    for r in rows:
        g = groups.setdefault(r["id"], {"full": None, "gold": [], "split": []})
        if r["part"].startswith("full"):
            g["full"], g["kind"] = r, r["part"][5:]
        else:
            g[r["part"]].append(r)

    md = ["# שומר למפצל: חותכים רק אם כל חלק מובן לבד", "",
          f"מודל אחרי הכללים: {'dictabert-tiny, סף ' + str(th) if model is not None else 'אין (כללים בלבד)'}.", "",
          "## הבקשות המורכבות (compound.tsv)", "",
          "| סוג | בקשות | פוצלו | השומר ביטל חיתוך | הושלמו בלי שומר | הושלמו עם שומר | ביקורת: נשארה שלמה ונכונה |",
          "|---|---|---|---|---|---|---|"]
    detail = []
    for k, h in KINDS:
        n = split_n = vetoed = done_raw = done_guard = single_ok = 0
        for gid, g in groups.items():
            if g["kind"] != k:
                continue
            n += 1
            sp = g["split"]
            is_split = len(sp) > 1
            split_n += is_split
            accept = is_split and all(understood(r, model, th) for r in sp)
            if is_split and not accept:
                vetoed += 1
                detail.append(f"| {gid} | {h} | {g['full']['text']} | " + " / ".join(
                    f"{r['text']} → {predict(r)}" for r in sp) + " |")
            # הושלמה = כל חלק קיבל את הכישור הנכון (כמו ב-compound_score), רק כשמספר החלקים נכון
            seq_done = bool(g["gold"]) and len(sp) == len(g["gold"]) and all(
                part_outcome(r, gp["expect"], model, th)[0] == "right" for r, gp in zip(sp, g["gold"]))
            done_raw += seq_done
            done_guard += seq_done and (accept or not is_split)  # בקשה שלא נחתכה - השומר לא נוגע בה
            if k == "single":
                whole_ok = ok(predict(g["full"]), g["full"]["expect"])
                single_ok += whole_ok if (not is_split or not accept) else 0
        md.append(f"| {h} | {n} | {split_n} | {vetoed} | {done_raw if k != 'single' else '-'} | "
                  f"{done_guard if k != 'single' else '-'} | {single_ok if k == 'single' else '-'} |")
    md += ["", "### חיתוכים שהשומר ביטל", "", "| קבוצה | סוג | בקשה | החלקים → מה המוח הבין |", "|---|---|---|---|"] + detail

    if probe:
        pr = load(probe)
        by = collections.OrderedDict()
        for r in pr:
            by.setdefault(r["id"], {"whole": None, "parts": []})
            if r["part"] == "whole":
                by[r["id"]]["whole"] = r
            else:
                by[r["id"]]["parts"].append(r)
        md += ["", "## מלכודות: משפטים שאסור לחתוך (Probe, כל שורה על מוח חדש)", "",
               "| id | בקשה | צפוי | הבקשה כולה | נכון? | המפצל | השומר | התוצאה |", "|---|---|---|---|---|---|---|---|"]
        c = collections.Counter()
        for tid, t in by.items():
            w = t["whole"]
            pw = predict(w)
            wok = ok(pw, w["expect"])
            if not t["parts"]:
                res = "נכון" if wok else "שגוי"
                md.append(f"| {tid} | {w['text']} | {w['expect']} | {pw}{' (בוצע)' if acted(w) else ''} | "
                          f"{'כן' if wok else 'לא'} | לא חותך | - | {res} |")
                c["nosplit"] += 1
                c["right"] += wok
                continue
            accept = all(understood(r, model, th) for r in t["parts"])
            parts = " / ".join(f"{r['text']} → {predict(r)}{' (בוצע)' if acted(r) else ''}" for r in t["parts"])
            c["split"] += 1
            c["vetoed"] += not accept
            final_ok = (not accept) and wok
            c["right"] += final_ok
            res = "נחתך (שגוי)" if accept else ("נשאר שלם: נכון" if wok else "נשאר שלם: המוח לא מבין גם את השלם")
            md.append(f"| {tid} | {w['text']} | {w['expect']} | {pw}{' (בוצע)' if acted(w) else ''} | {'כן' if wok else 'לא'} | "
                      f"{parts} | {'מבטל' if not accept else 'מקבל'} | {res} |")
        md += ["", f"- {c['split']} משפטים נחתכו; השומר ביטל {c['vetoed']}. בסך הכול נכון בסוף: {c['right']} מתוך {len(by)}."]
    with open(out_md, "w", encoding="utf-8") as f:
        f.write("\n".join(md) + "\n")
    print("\n".join(md))


if __name__ == "__main__":
    main()
