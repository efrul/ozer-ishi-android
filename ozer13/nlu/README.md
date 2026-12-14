# הבנת הבקשות של העוזר - פרויקט האימון

כאן נבנה המודל שמזהה מה המשתמש מבקש (22 כוונות) ומחלץ מהבקשה את הפרטים (קו, תחנה, יעד, שעה, איש קשר...). המודל עצמו קטן (245KB), רץ בטלפון בלי אינטרנט ובלי ONNX, ונמצא באפליקציה כמשאב: `app/src/main/resources/il/ozer/assistant/nlu/intent_v2.bin`.

הדוח המלא - הנתונים, בחירת המודל, התוצאות בבדיקה הנעולה, השגיאות והמגבלות: [`REPORT.md`](REPORT.md).

## מה המודל עושה באפליקציה
הכללים של המוח (`core/Brain`) נשארים הראשונים. המודל נכנס בשלושה מקומות:

1. **תחבורה ציבורית** (`core/TransitSkills.kt`, ב-`Brain.extra` לפני הכללים הרחבים של תאריכים וניווט): כשרוב ההסתברות על כוונות תחבורה ויש במשפט עוגן (מילת תחבורה, מספר קו, קוד תחנה, או המשך לשאלת תחבורה קודמת) - השאלה נשלחת למובידוס דרך ה-API שלה, והתשובה מנוסחת בעברית.
2. **גיבוי לכללים** (`core/NluFallback.kt`, אחרי שאף כלל לא תפס): כשהמודל בטוח (0.56 ומעלה) בכוונה של המכשיר - הבקשה נשלחת שוב למוח בניסוח שהכללים מכירים ("תעשה לי שעון שיעיר אותי עוד רבע שעה" -> "תעיר אותי בעוד 15 דקות"). הביצוע, האישורים והתשובה נשארים של הכללים.
3. **"לא הבנתי"**: עד שתי הצעות בניסוח המובן לכוונות הסבירות (מ-0.20).

הקוד שרץ בטלפון הוא חבילת `il.ozer.assistant.nlu` של האפליקציה (`app/src/main/java/il/ozer/assistant/nlu`): `TextNorm` (נרמול), `HebrewNumbers` (מספרים במילים), `IntentModel` (המסווג), `SlotExtractor` + `Utt` (המשבצות), `Nlu` (הממשק לשאר האפליקציה), `Moovidos` (השאילתות והתשובות של מובידוס).

## עותק אחד של הקוד
כלי שורת הפקודה שבתיקייה `cli/` מקמפל את הקבצים של האפליקציה עצמם. כך האימון מנרמל טקסט, מחשב תכונות ומחלץ משבצות בדיוק בקוד שבטלפון, ואין שני עותקים שיכולים להתפצל.

- שינוי ב-`SlotExtractor` או ב-`Utt`: להריץ את `eval_slots.py` על קובצי ה-dev (צריך להישאר 1.000), ואת `NluTest` ב-CI.
- **שינוי בנרמול או בתכונות** (`TextNorm`, `HebrewNumbers`, `IntentModel`): המודל אומן על התכונות הישנות, ולכן צריך לאמן מחדש (`train_export.py export`, ואז `sync_app.py`). בלי זה `NluTest` נכשל בבדיקת ההתאמה להסתברויות שחושבו באימון - וזה בכוונה.

## מבנה התיקייה
| נתיב | מה |
|---|---|
| `schema/schema_v2.json` | הכוונות, המשבצות של כל כוונה, מה חובה, ואיך כל כוונה הופכת לשאילתה של מובידוס |
| `data/source/*.txt` | משפטים שנכתבו ביד, בפורמט שורה: `INTENT \| טקסט \| slot=value; slot=value` (`#` = הערה) |
| `data/original/` | הנתונים של החבילה המקורית (v1): 500 משפטים ו-100 משפטי אתגר |
| `data/train_v2.jsonl` | נתוני האימון (2,889 משפטים; נבנים ב-`build_dataset.py`) |
| `data/dev_slots_v2.jsonl`, `data/dev_natural_slots.jsonl` | משפטי פיתוח עם משבצות נכונות (141 + 157) - לפיתוח כללי המשבצות |
| `data/test_locked_v2.*` | **הבדיקה הנעולה**: 292 משפטים שנכתבו לפני כל אימון, עם SHA-256 |
| `python/` | בניית הנתונים, האימון והייצוא, ההערכה, הסנכרון לאפליקציה |
| `cli/` | כלי שורת פקודה (JVM) שמריץ את קוד ה-nlu של האפליקציה - ה-Python קורא לו |
| `model/` | נתוני המודל (`intent_v2.meta.json`: תוויות, ספים, הגדרות, תוצאות CV) והסתברויות הייחוס לבדיקת ההתאמה |
| `results/` | בחירת המודל (`cv_selection.json`, `select.log`) והבדיקה הנעולה (`locked_eval.json`) |

## הרצה
הכלים כאן רצים מקומית: Python 3, ו-Gradle עם JDK 17 ומעלה לכלי שורת הפקודה (`kotlin_cli.py` בונה אותו לבד כשצריך). זו לא בניית האפליקציה - היא נבנית רק ב-CI. כל הפקודות - משורש המאגר.

הכנה (פעם אחת):
```bash
python3 -m venv ozer13/nlu/.venv
```
```bash
ozer13/nlu/.venv/bin/pip install -r ozer13/nlu/python/requirements.txt
```

בניית נתוני האימון (אחרי שינוי ב-`data/source/`, `templates_v2.py` או `gazetteers.py`):
```bash
ozer13/nlu/.venv/bin/python ozer13/nlu/python/build_dataset.py
```

בחירת המודל (כ-16 דקות; GroupKFold על נתוני האימון בלבד):
```bash
ozer13/nlu/.venv/bin/python ozer13/nlu/python/train_export.py select
```

אימון וייצוא: כותב את המודל ישר לאפליקציה, ואת נתוני המודל ל-`model/`:
```bash
ozer13/nlu/.venv/bin/python ozer13/nlu/python/train_export.py export
```

עדכון קובצי הבדיקה של האפליקציה (`NluTest`):
```bash
ozer13/nlu/.venv/bin/python ozer13/nlu/python/sync_app.py
```

בדיקת המשבצות על קובצי הפיתוח:
```bash
ozer13/nlu/.venv/bin/python ozer13/nlu/python/eval_slots.py ozer13/nlu/data/dev_slots_v2.jsonl ozer13/nlu/data/dev_natural_slots.jsonl
```

ניסיון ידני של משפט:
```bash
echo "מתי מגיע 18 לתחנה 2186" | java -jar ozer13/nlu/cli/build/libs/nlu-cli.jar predict ozer13/app/src/main/resources/il/ozer/assistant/nlu/intent_v2.bin
```

## הבדיקה הנעולה
`data/test_locked_v2.*` נכתבה לפני האימון, ו-`eval_locked.py` בודק את ה-SHA-256 שלה לפני כל דבר אחר. כדי שהמספרים שלה יישארו אמינים:

- לא לאמן עליה, לא להוסיף לאימון משפטים דומים לה (`build_dataset.py` מסנן דמיון של 0.85 ומעלה), ולא לשנות כללים לפי השגיאות שלה.
- להריץ את `eval_locked.py` פעם אחת לכל גרסת מודל, בסוף הפיתוח. הוא רץ על המודל הנוכחי פעם אחת, ב-14.12.2026 (`results/locked_eval.json`).
- שגיאות שנמצאו בה עוברות לרשימת ההמשך (`.claude/skills/ozer13/references/backlog.md`), והשיפור נמדד על קבוצת בדיקה חדשה שנכתבת לפני התיקון.

## הוספת דוגמאות או כוונה
- **משפטים**: ל-`data/source/train_handwritten_*.txt` (או תבנית ב-`templates_v2.py`, ושמות תחנות, מקומות ואנשי קשר ב-`gazetteers.py`), ואז `build_dataset.py` -> `train_export.py export` -> `sync_app.py`.
- **כוונה חדשה**: גם ב-`schema/schema_v2.json` (הסדר שם קובע את סדר התוויות במודל), משפטים לאימון ולבדיקה, משבצות ב-`SlotExtractor`, ובאפליקציה: `Nlu.TRANSIT` אם היא כוונת תחבורה, והטיפול בה ב-`TransitSkills` או ב-`NluFallback.canonical`.
