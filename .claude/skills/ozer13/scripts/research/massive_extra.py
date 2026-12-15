"""דוגמאות אימון נוספות מ-MASSIVE he-IL (חלק train בלבד), בתוויות של intent_v2. הפלט נשאר מחוץ למאגר.

שימוש: python3 -I massive_extra.py <out-massive.tsv של CorpusEval> <פלט.tsv> [כפילויות.txt]
הפלט: טקסט<TAB>תווית<TAB>Txt.normalize(טקסט) (מעמודת norm של CorpusEval).
כפילויות.txt: משפטי dev ו-test שמופיעים כמו שהם גם בפלט (5% ב-he-IL) - ל-EXCLUDE של inbrain_rows.py ו-inbrain_compare.py.
"""
import collections
import sys

# כוונה ב-MASSIVE -> תווית של intent_v2. כל כוונה אחרת -> OUT_OF_SCOPE, חוץ מ-SKIP.
MAP = {
    "alarm_set": "SET_ALARM",
    "audio_volume_up": "SET_VOLUME",
    "audio_volume_down": "SET_VOLUME",
    "audio_volume_mute": "SET_VOLUME",
    "calendar_set": "SET_REMINDER",      # תזכורת או אירוע - התזכורת של העוזר (corpus_labels: reminder_add)
    "datetime_query": "GET_TIME_DATE",
    "weather_query": "WEATHER_QUERY",    # כמו ב-train_v2 (המחקר מחשיב מזג אוויר כ"אין כישור")
}
# דו-משמעיות מול train_v2 - לא נכנסות לאימון:
SKIP = {
    "transport_query",     # מסלולים, מרחקים וכיוונים: חלקן FIND_ROUTE, חלקן ניווט
    "iot_hue_lighton",     # "תדליק את האור" = FLASHLIGHT ב-train_v2, אבל גם "חשוך כאן", "ויהי אור"
    "iot_hue_lightoff",    # "תכבה את האור" = FLASHLIGHT ב-train_v2, אבל גם "זמן לישון"
    "audio_volume_other",  # "הצג הגדרות עוצמת קול" - לא שינוי עוצמה
}


def main():
    src, out = sys.argv[1], sys.argv[2]
    dups = sys.argv[3] if len(sys.argv) > 3 else None
    held = []    # משפטי dev ו-test
    written = set()  # טקסט וגרסה מנורמלת של כל שורה בפלט
    head = None
    n = collections.Counter()
    seen = set()
    with open(out, "w", encoding="utf-8") as f:
        for line in open(src, encoding="utf-8"):
            cols = line.rstrip("\n").split("\t")
            if head is None:
                head = {c: i for i, c in enumerate(cols)}
                continue
            if cols[head["part"]] != "train":
                if cols[head["part"]] in ("dev", "test"):
                    held.append(cols[head["text"]])
                continue
            intent = cols[head["expect"]]
            if intent in SKIP:
                n["(skip)"] += 1
                continue
            text, norm = cols[head["text"]], cols[head["norm"]]
            if (text, intent) in seen:
                continue
            seen.add((text, intent))
            lab = MAP.get(intent, "OUT_OF_SCOPE")
            n[lab] += 1
            f.write(f"{text}\t{lab}\t{norm}\n")
            written.update((text, norm))
    if dups:
        same = sorted({t for t in held if t in written})
        open(dups, "w", encoding="utf-8").write("".join(t + "\n" for t in same))
        print(f"dev/test גם ב-train: {len(same)} משפטים")
    print(sum(v for k, v in n.items() if k != "(skip)"), dict(n.most_common()))


if __name__ == "__main__":
    main()
