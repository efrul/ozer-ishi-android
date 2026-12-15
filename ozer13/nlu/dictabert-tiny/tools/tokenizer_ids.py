"""קובץ מזהים צפויים לבדיקת DictaTokenizer.kt (TokenizerCheck.kt): משפטים מקבצים (שורה למשפט, או כמה מופרדים בטאב)
ועוד 20,000 מחרוזות אקראיות עם תווים קשים (ניקוד, סימני כיוון, רווחים מיוחדים, תווי בקרה, תווים לא מוגדרים, CJK, אמוג'י).
שימוש: python -I tokenizer_ids.py <תיקיית המודל> <פלט.jsonl> <קבצים...>
ב-15.12.2026: 56,492 מחרוזות (כל המשפטים שהגיעו למסווג ב-CorpusEval, norm.tsv, האקראיות) - 0 הבדלים. הפלט כולל משפטים
של MASSIVE - לא להכניס למאגר."""
import json, random, sys
from transformers import AutoTokenizer
d, out = sys.argv[1], sys.argv[2]
tok = AutoTokenizer.from_pretrained(d)
texts = []
for p in sys.argv[3:]:
    for line in open(p, encoding="utf-8"):
        texts += [t for t in line.rstrip("\n").split("\t") if t]
rnd = random.Random(13)
pool = (list("אבגדהוזחטיכךלמםנןסעפףצץקרשת") + list("abcXYZ0123456789") + list(" \t\n\r.,-:;!?\"'()[]{}@#$%^&*_+=/\\|~`<>") +
        ["־", "׳", "״", "‏", "‎", "‍", "‌", " ", " ", " ", "　", " ",
         "ְ", "ִ", "ּ", "ׁ", "ׂ", "שׁ", "שׂ", "וֹ", "יִ", "₪", "€", "—", "–", "“", "”", "‘", "’",
         "…", "•", "😀", "🙂", "\U0001F600", "中", "文", "日", "本", "한", "ё", "Ж", "ي", "ة", "é", "É", "İ", "ß", "Σ", "ς", "\x00",
         "�", "\x07", "\x0b", "\x0c", "\x85", "", "\U000E0001", "͸", "￿", "ﬀ", "½", "²", "™", "°", "×", "÷"])
for _ in range(20000):
    texts.append("".join(rnd.choice(pool) for _ in range(rnd.randint(1, 30))))
texts += ["א" * 100, "א" * 101, "ב" * 99 + "ְ", " ".join(["מילה"] * 60), "x" * 300]
seen = set()
with open(out, "w", encoding="utf-8") as f:
    for t in texts:
        if t in seen:
            continue
        seen.add(t)
        f.write(json.dumps({"text": t, "input_ids": tok(t, truncation=True, max_length=48)["input_ids"]}, ensure_ascii=False) + "\n")
print(len(seen), file=sys.stderr)
