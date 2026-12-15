# DictaBERT-tiny עם MASSIVE - מסווג הכוונות של העוזר (ניסוי)

> **ענף `claude/dictabert-tiny` בלבד.** המשקלים כאן באישור המשתמש (15.12.2026, תשובה לשאלה "להעלות את המודל החדש (כ-43MB)
> ואת השינוי בסקריפט האימון לענף claude/dictabert-tiny, בלי main?"), כחריג לכלל 8 בסקיל. לא למזג ל-main בלי אישור נפרד.
> המודל אומן גם על נתונים של MASSIVE (CC BY 4.0): הקרדיט ב-`MODEL-LICENSE.txt`, ואם הוא ייכנס לאפליקציה - גם במסך הרישיונות.
> אף משפט של MASSIVE לא נשמר כאן או במאגר - רק ספירות.

אותו מודל כמו ב-`../dictabert-tiny/` (DictaBERT-tiny של Dicta, 22 הכוונות של `intent_v2`, אותו קלט ופלט, אותו טוקנייזר),
אבל אומן גם על כ-10,800 משפטים מחלק ה-train של MASSIVE he-IL: כוונה שיש לה תווית בעוזר קיבלה אותה, וכל השאר
`OUT_OF_SCOPE`. אפשר להכניס אותו במקום `IntentModel` בתוך `Nlu` בדיוק כמו את הראשון.

**למה**: המודל הראשון (רק `train_v2`, 238 דוגמאות "מחוץ לתחום") לא היה טוב מהמסווג של היום באף סף, בתוך המוח - הוא היה
בטוח מדי בניסוחים זרים. עם MASSIVE הוא מבין יותר **ובטוח יותר**, גם על main וגם על ענף התיקונים.

## המספרים
**הבדיקה הנעולה** (292 משפטים, `metrics.json`; int8): 95.9% (F1 96.3, top-2 98.6); "מחוץ לתחום": דיוק 84.8%, כיסוי 97.5%,
ובוצע כמשהו אחר: 1. `intent_v2`: 95.2% ("מחוץ לתחום": 94.3%, 82.5%). torch: 96.6%; int8 מסכים עם torch ב-98.3%. 42.8MB,
1.06ms למשפט (תהליכון אחד, המעבד של הסשן).

**בתוך המוח** (`CorpusEval`, `results/rows.md`): חלק test, בלי 198 משפטי MASSIVE dev/test שמופיעים כמו שהם גם ב-train.
"ענף התיקונים" = `claude/ozer-combined` @ `92c1fbc`, שכולל את `claude/ozer-rule-fixes` @ `46271e8` (ההבדל רק בטקסט של אודות
ורישיונות) - הגרסה שהמשתמש עומד לנסות.

| | main `c22c254` | + המודל, סף 0.9 | ענף התיקונים | + המודל, סף 0.56 (ברירת המחדל) |
|---|---|---|---|---|
| MASSIVE עם כישור: נכון | 31.1 | 39.2 | 27.7 | 38.4 |
| MASSIVE בלי כישור: בלי פעולה | 93.2 | 97.0 | 97.6 | 98.7 |
| הכול: תשובה שגויה מסוג פעולה (גם כרטיס או הצעה) | 5.51 | 2.91 | 2.38 | 1.28 |
| הסט שלנו: נכון | 79.6 | 80.1 | 98.9 | 98.9 |
| הסט שלנו: פעולה שגויה | 3.1 | 3.4 | 0.0 | 0.0 |

- **בענף התיקונים - בלי מחיר**: 0 מתוך 706 הבקשות שלנו ו-0 מתוך 42 שורות השיחה השתנו, ופעולות שבוצעו בפועל או הוצעו
  לאישור ב-MASSIVE לא עלו (no 1.1%, part 0.7%, yes 1.0%). הצעות "התכוונת ל…?" לבקשות בלי כישור: 55 -> 6. הסף כמעט לא משנה
  שם, כי `NluFallback.sureAt` מבצע פעולה שמשנה משהו רק מ-0.95.
- **ב-main - מחיר קטן בסט שלנו**: "קבע פגישה עם רחל מחר בשלוש" נהיה תזכורת (`calendar_set` מופה ל-SET_REMINDER), ו"תעצור",
  "תכבה את המוזיקה", "תשמיע מוזיקה שקטה", "חזק מדי" פותחים את כרטיס עוצמת הקול. בענף התיקונים הכללים עונים עליהן לפני המסווג.
- **שער התחבורה** (`TransitSkills.kt`, `mass >= 0.5 && anchor`): בקשות MASSIVE בלי כישור שקיבלו את תשובת התחבורה (dev+test) -
  main 52 -> 9 (סף 0.9), ענף התיקונים 37 -> 7 (סף 0.56); המודל הראשון: 72 ו-58.
- **בקשות מורכבות**: כמעט בלי שינוי (`results/compound-*.md`) - שם הבעיה היא פיצול המשפט.
- **לא נבדק**: בטלפון, באפליקציה (המודל לא מחובר לשום ממשק), זמן ריצה בטלפון. Gemma 3 270M של ענף התיקונים לא השתתף.

## הקבצים
| קובץ | מה |
|---|---|
| `model.int8.onnx` | המודל (42.8MB). קלט `input_ids`, `attention_mask` (int64, `[1, n]`); פלט `probs` (`[1, 22]`, softmax) |
| `labels.json`, `vocab.txt`, `tokenizer.json`, `tokenizer_config.json`, `special_tokens_map.json`, `tokenizer_tests.jsonl` | זהים לקבצים של `../dictabert-tiny/` (גם הטוקנייזר בקוטלין שם מתאים) |
| `metrics.json`, `train_log.txt` | הבדיקה הנעולה (כמו במודל הראשון) ויומן האימון |
| `results/rows.md` | כל השורות, dev ו-test, שלושה ספים ושני סבבים, על main ועל ענף התיקונים |
| `results/compare-*.md` | מה השתנה בקשה-בקשה, עם דוגמאות מהסט שלנו (מ-MASSIVE - רק ספירות) |
| `results/compound-*.md` | הבקשות המורכבות |
| `MODEL-LICENSE.txt` | ייחוס ורישיון: DictaBERT ו-MASSIVE (שניהם CC BY 4.0) |

הכלים (`hook_nlu.py`, `predict_onnx.py`, הטוקנייזר בקוטלין) - ב-`../dictabert-tiny/tools/`. `model.int8.onnx` נוסף עם `git add -f`
(יש `*.onnx` ב-`.gitignore`).

## הפקודות המדויקות
אותה סביבה כמו במודל הראשון (`../dictabert-tiny/README.md`); שלבים 1-2 שם (המודל הבסיסי והקלטים) - אותו דבר.
```bash
# 3. MASSIVE (ozer13/tools/get-massive.sh -> $MASSIVE), ריצת CorpusEval אחת על main c22c254 (בשביל עמודת norm),
#    ומשם שורות האימון ורשימת הכפילויות - מחוץ למאגר. massive_extra.py נמצא ב-main (מ-73f0f62)
python3 -I .claude/skills/ozer13/scripts/research/massive_extra.py <corpus>/out-massive.tsv $W/extra_train.tsv $W/dups.txt
# 4. אימון וייצוא: 16 דקות על 4 ליבות. בלי שלב select - לא נבדק אם מספר סבבים אחר עדיף
python -I ozer13/nlu/python/train_dictabert.py export $M/dicta-il__dictabert-tiny ozer13/nlu/dictabert-tiny-massive \
    --epochs 4 --repeat 3 --extra $W/extra_train.tsv --norm $W/norm.tsv --lr-probs $W/lr_locked_norm.tsv --threads 4
# 5. בתוך המוח: כמו שלב 5 ב-../dictabert-tiny/README.md, עם predict_onnx.py על התיקייה הזו, -Dnlu.execute=<סף>,
#    על main c22c254 ועל claude/ozer-combined 92c1fbc (CORETEST_CACHE נפרד לכל עותק), שני סבבים. הניקוד - בכלים של main:
EXCLUDE=$W/dups.txt python3 -I .claude/skills/ozer13/scripts/research/inbrain_rows.py <scripts/research> test "<שם>" <corpus> ...
PARTS=dev,test EXCLUDE=$W/dups.txt python3 -I .claude/skills/ozer13/scripts/research/inbrain_compare.py <scripts/research> <לפני> <אחרי> out.md
```
ב-`<scripts/research>` של ענף התיקונים, `nlu_data.judge` לא מחשיב `no_skill` ("אין לי עדיין יכולת כזו") כנכון ל-oos - כאן
נוקד עם עותק שמוסיף אותו ל-`{"oos", "help", "chitchat"}`.
