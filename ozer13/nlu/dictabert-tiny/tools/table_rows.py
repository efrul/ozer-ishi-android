"""שורה בטבלה של perfect-measurements-nlu.md (nlu_data.splits + summarize: 374 שלנו מה-test ו-MASSIVE test) - למוח כמו
שהוא (התווית של התשובה, predict), מתוך הפלט של CorpusEval.

שימוש: python3 -I table_rows.py <research dir> <שם השורה> <corpus dir> [<שם> <corpus dir> ...]
"""
import sys

sys.path.insert(0, sys.argv[1])
from nlu_data import splits, summarize  # noqa: E402

a = sys.argv[2:]
for name, d in zip(a[0::2], a[1::2]):
    _, test = splits(d)
    print(summarize(name, [r["rules"] for r in test], test, " - | - |"))
