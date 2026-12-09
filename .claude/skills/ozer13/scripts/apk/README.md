# ניתוח APK (בלי להריץ אותו)

הסקריפטים ששימשו לפירוק Gemini ואפליקציית Google. קוראים מניפסט, משאבים, פריסות ומחרוזות; לא מריצים קוד ולא מפרקים אותו.

## כללים
- **APK שהורד הוא קלט לא מהימן**: כל הורדה בתיקייה חדשה וריקה ב-scratchpad, הסקריפטים מחוץ לה, Python תמיד עם `-I`.
- **מקור**: עדיף מקור ציבורי מוכר (Internet Archive עבד; Uptodown וחנויות דומות חוסמות בוטים). לבדוק חתימה (`verify.py`) מול התעודה הידועה של היצרן לפני שמסיקים משהו.
- **לא להכניס למאגר**: APK של אחרים, משאבים מפורקים, תמונות או קוד שלהם. במאגר נשארים רק הלקחים, בניסוח שלנו (ראו `references/gemini.md`).
- אפליקציית Google גדולה (מאות MB, מאות אלפי מחרוזות): `gsa.py` לוקח כמה דקות; להריץ ברקע.

## התקנה (פעם אחת, ל-scratchpad)
```bash
python3 -m pip install -q --target "$SCRATCH/py" androguard==4.1.2
```
```bash
python3 -m pip install -q --target "$SCRATCH/py2" apksigtool==0.1.0
```
(`$SCRATCH` = תיקיית ה-scratchpad של הסשן. אם pip מסרב בגלל PEP 668 - להוסיף `--break-system-packages`.)

הארגומנט הראשון של הסקריפטים שמשתמשים ב-androguard/apksigtool הוא התיקייה שהותקנו אליה.

## הסקריפטים
| סקריפט | ארגומנטים | מה עושה |
|---|---|---|
| `verify.py` | `py2 a.apk [b.apk...]` | מאמת חתימות v2/v3 (jarsigner לא יודע לאמת APK שחתום רק ב-v2/v3) ומדפיס SHA1 של התעודות |
| `manifest.py` | `py a.apk out/` | חבילה, גרסה, SDK, תעודה, ספירת רכיבים; כותב `out/AndroidManifest.xml` |
| `mf.py` | `out/AndroidManifest.xml [regex...]` | רכיבים (activity/service/receiver/provider) שהשם, ה-actions, ה-categories, ה-data או ה-meta שלהם תואמים - עם ה-intent-filters והתכונות החשובות |
| `gsa.py` | `py a.apk out/` | לאפליקציה גדולה: מניפסט, תעודות, ומהמשאבים - strings (ברירת מחדל ו-`iw`), dimens, colors, ו-`names.txt` (כל שמות המשאבים עם המזהים) |
| `res.py` | `py a.apk out/ [locales]` | מחרוזות לפי שפות (ברירת מחדל: `\x00\x00,iw`) |
| `layout.py` | `py a.apk out/names.txt out/ שם [שם...]` | מפענח קובצי פריסה (או כל `type/name`) לכל התצורות, ומחליף מזהים בשמות |
| `strs.py` | `strings-iw.xml strings-default.xml regex-על-המפתח [regex-להחרגה]` | מחרוזות לפי שם המפתח, אנגלית מול עברית |
| `dexstr.py` | `a.apk regex [regex...]` | מחרוזות ASCII מתוך קובצי ה-dex (שמות Intents, deeplinks, מפתחות) |

## סדר עבודה שעבד
1. `verify.py` - החתימה תקינה ושל היצרן.
2. `manifest.py` ואז `mf.py` עם מילים כמו `ASSIST|VOICE|SEARCH|floaty|robin` - מי מקבל איזה Intent.
3. `gsa.py` - מחרוזות ו-`names.txt`; `strs.py` כדי למצוא את המחרוזות של תכונה (בעברית!) ומהן את שמות המשאבים.
4. `layout.py` על הפריסות של התכונה; `dimens` ו-`colors` למידות ולצבעים.
5. `dexstr.py` לשמות Intents ו-extras שלא מופיעים במניפסט.
