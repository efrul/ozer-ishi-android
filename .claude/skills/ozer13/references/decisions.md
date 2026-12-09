# החלטות תכנון והסיבות להן

לפני שמשנים אחת מאלה - לוודא שהסיבה כבר לא תקפה, ולשאול את המשתמש אם זה משהו שהוא יראה.

## מאגר, גרסאות ושחרור
- **פרויקט Gradle נפרד בתיקייה `ozer13/` באותו מאגר** - המשתמש לא ביקש מאגר חדש. ל-`build.yml` של הישנה נוסף `paths-ignore` ל-ozer13, ל-`ozer13.yml`, ל-`CLAUDE.md` ול-`.claude/**`.
- **Release עם התגית `ozer13-v1.N` ו-`--latest=false`** - המעדכן של האפליקציה הישנה קורא את releases/latest. ב-BuildConfig: `UPDATE_REPO` ו-`TAG_PREFIX`. בענף (לא main) כל בנייה נקראת v1.0 (אין עוד תגיות), אבל `versionCode` = מספר הריצה, כך שכל בנייה מותקנת מעל הקודמת.
- **חתימה ב-`app/debug.keystore` של המאגר** - כדי שעדכון מתוך האפליקציה יותקן מעל.
- **ספירת תגיות** ב-`git/matching-refs/tags/ozer13-v1.` ולא ב-`--paginate` (נעצר מוקדם כשיש הרבה תגיות).

## מחסנית ואריזה
- Java 17, AGP 8.13.2, Gradle 8.14.3, compileSdk 36, targetSdk 35, minSdk 26. (AndroidX core 1.16.0 ו-activity 1.10.1 דורשות compileSdk 35 לפחות; core דורש AGP 8.6.0 ומעלה.)
- `useLegacyPackaging true` - הורדה קטנה יותר (הספריות הנייטיביות דחוסות). מחיר: יישור 16KB תלוי ביישור מקטעי ה-ELF עצמם (ברשימת ההמשך).
- `noCompress 'onnx'` - המודל נטען ישירות מה-APK (memory-mapped).
- `resourceConfigurations ['iw']`; ABIs: arm64-v8a, armeabi-v7a, x86_64.
- **ONNX Runtime 1.22.0** (28.5MB, minSdk 24). 1.32.0 גדולה פי שניים ומוסיפה ספק `TelemetryInitializer` והרשאות INTERNET ו-ACCESS_NETWORK_STATE - בשדרוג לבדוק את המניפסט של ה-AAR.

## ממשק
- **Views של Material Components, לא Compose** - פוקוס D-pad במכשירי מקשים וביצועים בטלפונים חלשים.
- **מסך הגדרות משלנו**, בלי androidx.preference.
- **מראה**: edge-to-edge עם insets של המקלדת; צבעים מהטפט מעל פלטה משלנו (`brand_*` מצבע בסיס `#1E6F7A`, `scripts/design/palette.py`); גופן Rubik (מכסה עברית, ניקוד, גרש וגרשיים; רישיון OFL ב-`assets/licenses/`); אייקונים Material Symbols Rounded (`scripts/design/icon.py`).
- **מידות קומפקטיות כברירת מחדל**, ו-`w360dp`, `h560dp`, `w600dp` מגדילים.
- **במחרוזות עבריות ׳ ו-״** (גרש וגרשיים עבריים) במקום ' ו-".
- **אפשרויות "מסך קטן" של הישנה (`hide_keys`, `compact_bar`) לא הועברו** - הן חלק מהעיצוב שלה.
- **בלי שמות של מתחרים בקוד ובמשאבים** (הערה כמו "כמו ב-Gemini" נוסחה מחדש באופן ניטרלי).

## קול והבנה
- **ההכתבה ב-Java טהור על ONNX Runtime** (`voice/Fbank`, `Zipformer`, `Tokens`) - בלי קוד נייטיב משלנו, כך שאין NDK ב-CI. בדיקות JVM משתמשות ב-onnxruntime של desktop; ב-CI מפוענחת הקלטה אמיתית ("בוקר טוב" - דמיון 1.00 ב-57ms).
- **המוח ב-Java טהור מאחורי `Env`** (`AndroidEnv` באפליקציה, `FakeEnv` בבדיקות). סדר הכללים הועתק מ-`Assistant.handle` של הישנה - המשתמש רגיל להתנהגות הזו.
- **`Action` בלי תווית מתבצע מיד; עם תווית - צ'יפ.** אותו עיקרון כמו בישנה.
- **פרוטוקול MacroDroid** (`il.ozer.assistant.MACRO`/`REPLY`) - אותו תכנון כמו בישנה, בשמות החבילה החדשה.

## ניווט
- **כל אפליקציה מותקנת**, בחירה בשם בבקשה, קבועה בהגדרות או בקול ("מעכשיו תנווט עם...", "תנווט לפי הבקשה"), ושאר המותקנות כצ'יפים.
- **בחירה אוטומטית**: תחבורה ציבורית - Moovit; ממקום אחר / ברגל / אופניים - מפות Google; ברכב - Waze; OsmAnd או Organic Maps כשאין Google.
- **הודעות מגבלה כנות** - מה שהעוזר לא מעביר. פרטים: `navigation.md`.

## מ-Gemini
- **אומץ**: כרטיס צף עם שוליים (`quick_margin` 8/12dp, `quick_max_width` 460dp), צ'יפים לפי המסך מעליו, כפתור הקראה/עצירה, "אפשר להמשיך לשאול", `Reply.aloud`, Snackbar על עוצמה אפס (פעם ב-20 דקות), `WEB_SEARCH` לאוזניות, מספרי כוכבית.
- **לא הועתק**: נכסי מותג, קוד, וכל מה שדורש שרת ("שינוי התשובה", סיכום דף, שאלות על תמונה).

## הרגלי עבודה שהוכיחו את עצמם
- שלד מינימלי נדחף מוקדם כדי לאמת AGP, Gradle והתלויות לפני שכותבים קוד.
- לכל תכונה - בדיקות במוח לפני שמתעדים אותה.
- התיעוד (`ozer13/README.md`, `ozer13/CLAUDE.md`, בעברית) נכתב בזמן שה-CI רץ.
- כל קבוצת שינויים נגמרת ב-APK למשתמש, עם צילומי מסך כשהממשק השתנה.

## היסטוריית ה-CI של הסשן הראשון (14 ריצות)
שלוש נכשלו, כולן מסיבה שחוזרת:
- `RingActivity.java:79: error: cancel(Context,int) is not public in Notify` - קריאה בין חבילות לשיטה שאינה public (היום: `scripts/lint/visibility.py`).
- `BrainTest > alarmOnFarDayRingsOnce FAILED` - הבדיקה ציפתה ל-null, אבל `Reminders` שומר `""`. לבדוק את הייצוג השמור בפועל לפני שכותבים assert.
- Maven Central החזיר 429 (Too Many Requests) - `rerun-failed-jobs` ועבר. קרה שוב בריצה של הסקיל עצמו.
