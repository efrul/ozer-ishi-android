---
name: ozer-project
description: Orientation for "עוזר", the offline Hebrew voice assistant for Android (GitHub repo efrul/ozer-ishi-android, app in ozer13/, package il.ozer.assistant), for work done from Claude chats, channels and task threads rather than from inside the repo. Covers where the code, the daily usage logs (/mnt/project-files/ozer-logs/history-*.json) and the complex-request test set (/mnt/project-files/ozer-complex-tests/) live, how a spoken request flows through the app, how to sort a log into failure types, which proven methods from other offline assistants (Home Assistant, OVOS, Dicio, Snips, Rhino, sherpa-onnx) answer each failure type, the user's standing rules, and how to work beside other sessions in the same code. Use it whenever the user mentions העוזר, the assistant app, its log or history, "לא הבנתי", bus or Moovidos questions in the app, Kulmus (קולמוס) as the recognizer, or asks to research, fix, test or plan the assistant, even without naming the repo. Before changing code, also read the repo's own skill .claude/skills/ozer13/SKILL.md, which is the source of truth inside the repo.
---

# עוזר: איך עובדים על הפרויקט מבחוץ

"עוזר" הוא עוזר קולי בעברית, אופליין, לאנדרואיד. הקוד במאגר `efrul/ozer-ishi-android` (ציבורי), האפליקציה בתיקייה `ozer13/`, החבילה `il.ozer.assistant`. הוא מבוסס על "עוזר אישי" של יאיר דניאל, והקרדיט נשאר.

הסקיל הזה הוא המפה מבחוץ: לשיחות, לערוצים ולמשימות שעובדים מ-Claude ולא מתוך המאגר. בתוך המאגר יש סקיל מפורט יותר, `.claude/skills/ozer13/SKILL.md`, ושני קובצי `CLAUDE.md` (בשורש וב-`ozer13/`). כשנוגעים בקוד, הם קובעים. לא להעתיק מהם לכאן; להפנות אליהם.

## הכללים הקבועים של המשתמש
המלא בסקיל שבמאגר, "הכללים של המשתמש". הקצר:
1. מול המשתמש: **עברית בלבד**, ניסוח ניטרלי מגדרית (שם פועל, רבים), פשוט ובלי ז'רגון. לומר מה נבדק ומה לא.
2. **לא לפתוח את קובצי העיצוב של האפליקציה הישנה** (`app/src/main/res/**`, `Ui.java`, `MainActivity.java`, `SettingsActivity.java`, `ChipFlowLayout.java`, `Widget.java`, ה-README שלה ו-`docs/icon.png`), גם לא בהיסטוריה ולא ב-grep רחב.
3. **בנייה רק ב-CI** (`.github/workflows/ozer13.yml`). בלי Gradle, SDK או אמולטור מקומי.
4. **לא ל-main בלי אישור מפורש**: מיזוג ל-main מפרסם גרסה. עבודה רק בענף של הסשן.
5. לא לטעון על יכולת של אפליקציה אחרת בלי לבדוק בתיעוד או בקוד שלה.
6. "קולמוס" (Kulmus) הוא אפליקציית זיהוי הדיבור של המשתמש עצמו, ממאגר פרטי. לא לכתוב את כתובת המאגר שלה או את שם החבילה שלה בשום מקום.

## עבודה במקביל לסשנים אחרים
- כמה סשנים עובדים על אותו קוד באותו זמן (למשל משימת הכוונון של FunctionGemma וסשן Claude Code של תוכנית המחקר). לפני שינוי: לבדוק ענפים ו-PR פתוחים שנוגעים באותם קבצים, ולציין אותם בדיווח.
- משימה שהתבקשה רק לחקור: לשכפל לקריאה בלבד (`git clone --depth 50` לתיקייה זמנית), **לא לבצע commit ולא push**.
- תוצרים משותפים נשמרים ב-`/mnt/project-files/`: מחקר ב-`ozer-research/`, יומנים ב-`ozer-logs/`, בדיקות ב-`ozer-complex-tests/`, הערות עבודה של משימות ב-`.task-notes/<thread>/working-notes.md`. לקרוא הערות של משימות אחרות לפני שמתחילים, כדי לא לעשות פעמיים.

## איך בקשה עוברת באפליקציה
1. **זיהוי דיבור**: `voice/SystemRecognizer.java` מבקש מספק הזיהוי שנבחר בטלפון (בדרך כלל קולמוס) עם `EXTRA_PREFER_OFFLINE` ו-he-IL, ולוקח **רק את התוצאה הראשונה** (`first()`). לא מבקש כמה השערות (`EXTRA_MAX_RESULTS`) ולא מוטה לשמות. ההכתבה המובנית (`Zipformer.java`, zipformer של ivrit.ai על ONNX Runtime) מפענחת בחמדנות (argmax), ולכן אין לה N-best ואין הטיה למילים.
2. **הבנה**: `core/Brain.handleInner` מריץ כללים בסדר קבוע (הסדר ב-`ozer13/CLAUDE.md`), אחר כך `fuzzyCommand`, אחר כך הצלה (`rescue`: מה שנלמד בשלוש הדקות האחרונות, תיקון לפי מרחק עריכה מול `core/Vocab`, דמיון), אחר כך `NluFallback`: מסווג n-gram של אותיות (`intent_v2.bin`, סף 0.56) שמחזיר ניסוח קנוני שעובר שוב בכללים. אם כלום לא תפס: ניחוש מהאנציקלופדיה, ואז "לא הבנתי" עם הצעות.
3. **תחבורה**: `core/TransitSkills.kt` שואל את אפליקציית מובידוס (`ari.moovidos.com.action.QUERY`). ה-API ב-`references/navigation.md` של הסקיל שבמאגר.
4. **פקודות משתמש**: `core/CommandSkills.java`. "כשאני אומר X תפעיל Y" נתפס רק כשהפועל ברשימה סגורה (`RUN_VERBS`: תפעיל, תפתח, תעשה, תבצע, תריץ ודומיהם) ואין פסיק אחרי "אומר". אחרת חוזר טקסט עזרה.
5. **דיבור חזרה**: `voice/Speaker.java` ו-`sys/Core.speak`. כשההקראה נגמרת (`onDone`) העוזר חוזר להקשיב (`listenAgain`).

## היומן היומי
- נמצא ב-`/mnt/project-files/ozer-logs/history-YYYY-MM-DD.json`: רשימה של רשומות. `k` = 0 משתמש, 1 עוזר. `x` טקסט, `t` זמן במילישניות, `i` כוונה, `h` השורה הראשית שמוצגת, `ti` כותרת, `sp` מה שנאמר בקול, `a` פעולות.
- **לבדוק את `h` ו-`sp`, לא רק את `x`.** תשובה לשאלה על התאריך העברי נראתה לועזית ב-`x`, אבל ב-`h` היה התאריך העברי.
- בקשה שחוזרת כמה פעמים ברצף היא סימן לכישלון, גם כשהתשובה נראית סבירה.
- סקריפט קצר שמוציא את תורות המשתמש עם התשובה:

```python
import json, sys
d = sorted(json.load(open(sys.argv[1])), key=lambda r: r["t"])
n = 0
for i, r in enumerate(d):
    if r.get("k") != 0:
        continue
    rep = next((x for x in d[i + 1:] if x.get("k") == 1), {})
    print(n, r["x"], "=>", (rep.get("h") or rep.get("x", ""))[:80].replace("\n", " / "))
    n += 1
```

- הסוגים ששימשו במיון של 15.12.2026 (146 בקשות, כ-43 הובנו, כ-100 לא כמו שהתכוונו):
  | סוג | דוגמה | כמה |
  |---|---|---|
  | ניסוח ומשבצות בתחבורה | מסלול באוטובוס מכתובת (רחוב ומספר בית) למוסד בשמו; שם המוסד מוביל לעיר אחרת | 30 |
  | שגיאת זיהוי דיבור | מילה דומה בצליל במקום "סוללה" בבקשת חיסכון בסוללה; "כאן" במקום "קו" לפני מספר קו | 29 (11 בתחבורה) |
  | באג | פקודה אישית לא נשמרת; "מחפש מיקום…" בלי תשובה; פעולה שהתבקשה "בעוד חצי שעה" מבוצעת מיד; "כן" להצעה לא נקלט | 17 |
  | יכולת חסרה | ברכת שלום, שם של תפילה, מחשבון, שם אפליקציה לבד | 21 |
  | העוזר שמע את עצמו | הטקסט שלו חזר כבקשה | 1 |

## הבדיקות של בקשות מורכבות
`/mnt/project-files/ozer-complex-tests/complex_requests_v1.jsonl`: 30 בקשות (11 כמה פעולות, 9 שרשרת, 5 שגרה, 5 מלכודות של פעולה אחת). 16 שמות כוונה בהן הם ממלאי מקום שעוד אין להם כלל. ההסבר ב-`README.md` שם. במאגר יש גם "מבחן העוזר" ו-MASSIVE (ראו `references/research/perfect-report.md`) ובדיקה נעולה של המסווג: לא לכוונן עליה.

## מה למדנו מעוזרים אחרים (הפירוט במסמך המחקר)
| כישלון | מה עובד אצל אחרים | איפה לראות |
|---|---|---|
| שם תחנה או מקום לא נתפס, תחילית נבלעת | לזהות קודם ישויות מרשימה סגורה, ואז תבנית עם מקום לישות; תחילית ב-, ל-, מ- כחלק מהתבנית; התאמה גמישה עם סף ומרווח מהמועמד השני; תשובה "לא מכיר את..." | hassil ותבניות העברית של Home Assistant; Snips; `gazetteer-matcher`; Dicio |
| שגיאות זיהוי דיבור | כמה השערות במקום אחת; טבלת תיקונים שנלמדת מהיומן; הטיה לשמות ב-beam search | Dicio ו-OVOS (N-best); OVOS corrections; sherpa-onnx hotwords; Chen ואחרים, EMNLP 2024 |
| פקודה אישית | תבנית "כשאני אומר X" עם כל בקשה אחריה, שנבדקת לפני הכללים | משפטי טריגר של Home Assistant; SEPIA |
| פעולה בעוד זמן | לשמור את טקסט הבקשה ולהריץ אותו בזמן; מפענח זמנים בעברית | `HassStartTimer` של Home Assistant; קורפוס העברית של Duckling |
| העוזר שומע את עצמו | להשתיק את ההקשבה בזמן ההקראה ולזרוק טקסט שזהה לתשובה האחרונה | `mute_during_output` ב-OVOS |

לא מתאימים לעברית: Picovoice Rhino, Vosk ו-Snips (אין עברית). Dicio ו-Kalliope ברישיון GPL: ללמוד מהרעיונות, לא להעתיק קוד. מודל שפה כנתב ראשי כבר נמדד במאגר ולא הצדיק את עצמו.

## לקחים
- **המודל שמאחורי הכללים לא יכול לתקן בקשה שכלל קיבל בטעות.** בקשה בנוסח "קו <מספר> בתחנה <קוד>" נתפסת ככלל של רשימת קווים. תיקון של פענוח תחבורה צריך להיות ב-`TransitSkills`, לא במודל.
- **שגיאות זיהוי דיבור לא נמדדו במאגר.** היומן הוא המקור היחיד כרגע, ולכן כל יומן חדש שווה מיון.
- כל בקשה שנכשלה ביומן יכולה להפוך לבדיקה: `EXTRA=/path/Probe.java coretest.sh` (בסקיל שבמאגר).
- לפני שמציעים כיוון, לחפש ב-`references/research/` במאגר: הרבה כבר נמדד (כללים מול מסווג מול מודל שפה, פיצול בקשות מורכבות, מודלי דיבור לעברית).

## תוצרים קיימים
- מסמך המחקר "עוזר: מה ללמוד מעוזרים קוליים אופליין" (15.12.2026): https://claude.ai/artifact/M5g5TuQrACAstMHKte1HBX
- תיקיית המחקר המשותפת: `/mnt/project-files/ozer-research/`
