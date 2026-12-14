# CLAUDE.md - עוזר לאנדרואיד 13 (תיקיית ozer13)

האפליקציה של המאגר (מ-9.12.2026 היחידה בו): פרויקט Gradle משלה, חבילה `il.ozer.assistant`, minSdk 26, targetSdk 35, compileSdk 36, Java 17, AndroidX + Material Components. מבוססת על "עוזר אישי" של יאיר דניאל (`il.ozerishi`, אנדרואיד 4.4), שהיה בשורש המאגר עד אז ונשאר בהיסטוריה (`2d7fa41`) - ראו "המקור" ב-`CLAUDE.md` שבשורש. קבצים שהגיעו ממנו מתחילים בשורת `// מקור:`. ההוראות הכלליות שבשורש (עברית בלבד מול המשתמש, בנייה רק ב-CI) חלות גם כאן.

הקובץ הזה מתאר את הקוד. שיטת העבודה, הכלים (בדיקות javac בלי קומפילציה, מעקב CI, ניתוח APK), הלקחים, המחקר ורשימת ההמשך - בסקיל `ozer13` (`.claude/skills/ozer13/SKILL.md`). שינוי כאן מחייב עדכון שם (הוק).

## הוראות המשתמש לאפליקציה הזו
- העיצוב נבנה מאפס. לא להעתיק שום פרט עיצובי מהאפליקציה הישנה, ואפילו לא לפתוח את קבצי העיצוב שלה - גם בהיסטוריה (`git show 2d7fa41:...`) ובמאגר המקורי: `app/src/main/res/**`, `Ui.java`, `MainActivity.java`, `SettingsActivity.java`, `ChipFlowLayout.java`, `Widget.java`, `README.md` ו-`docs/icon.png` של הישנה. מהישנה לומדים רק לוגיקה (`Assistant*`, `Commands`, `Suggest`, `Wiki`, `Minyanim` וכו').
- Material 3, עברית מימין לשמאל, דגש על מסכים קטנים (גם 320dp רוחב), ניצול יכולות של אנדרואיד 13.
- מ-Gemini (אפליקציית Google) מותר ללמוד ולהעתיק פריסה, אינטראקציה והתנהגות - אבל לא נכסי מותג של Google (הלוגו והנצנוץ, מעברי הצבע, הגופן Google Sans, אנימציות ותמונות) ולא קוד.

## בנייה ובדיקה
- רק ב-CI: `.github/workflows/ozer13.yml`, רץ ב-push ל-main או ל-`claude/**` כשמשתנה משהו ב-`ozer13/**`. לא לבנות מקומית ולא להוריד SDK.
- `test`: בדיקות JVM (`app/src/test`), כולל ההכתבה מול המודל האמיתי והקלטות בעברית (`tools/get-model.sh`, `tools/get-test-audio.sh`; בלי המודל הבדיקות האלה מדולגות).
- `apk`: גרסה `v1.N` = מספר התגיות `ozer13-v1.*` שכבר קיימות; `versionCode` = מספר הריצה. Release רק מ-main, מסומן latest (המעדכן של האפליקציה הישנה קורא את releases/latest של המאגר של יאיר דניאל, לא של זה; המעדכן כאן מחפש את התגית החדשה ביותר שמתחילה ב-`ozer13-v`). נחתם ב-`app/debug.keystore` (עד 9.12.2026 היה ב-`../app/`; אותו קובץ), כך שעדכון מתוך האפליקציה מותקן מעל.
- `shots`: אמולטור API 33 שמריץ את `tools/shots.sh` - צילומי מסך (רגיל וקטן, בהיר וכהה) ויומני קריסה, ב-artifact `ozer13-shots`. רץ ב-workflow_dispatch או כשבהודעת ה-commit יש `[shots]`. קריסה מכשילה את ה-job.
- מעקב: `gh api "repos/efrul/ozer-ishi-android/actions/runs?branch=<ענף>&per_page=3"`, ולוג: `gh api repos/efrul/ozer-ishi-android/actions/jobs/<id>/logs`.
- javac מדווח על שגיאות flow (משתנה שלא אותחל, return חסר, חריגה שלא נתפסה, משתנה בלמבדה שאינו effectively final) רק אחרי שאין שגיאות טיפוסים - ולכן תיקון אחד יכול לחשוף את הבאה. לבדוק את אלה לפני push.
- בדיקות `core` אפשר להריץ גם מקומית, בלי Gradle ובלי SDK: `bash .claude/skills/ozer13/scripts/lint/coretest.sh` (javac + JUnit). אחרי שינוי בכלל - `--write-vocab`, אחרת `VocabTest` נכשל.

## מבנה
- `core` - Java טהור, בלי שום import של אנדרואיד, נבדק ב-JVM מול `FakeEnv`. `Env` = כל מה שהמוח צריך מהטלפון (אנשי קשר, שיחות, הודעות, יומן, מכשיר, קבצים, העדפות). `Brain.handleInner` קובע את סדר הכללים: מצב רשימה/הכתבה -> מתן שם לפקודה -> אישורים -> חירום -> הפקודות של המשתמש -> עזרה/המשך -> `extra` -> שעה/פרשה/תאריך/יומן -> חיוג -> תזכורות -> פתקים -> ... -> "לא הבנתי" עם הצעות (`Suggest`). הכישורים: `TimeSkills`, `PlanSkills` (שעון, תזכורות, פתקים, רשימות, הכתבה), `CommSkills` (שיחות, הודעות, התראות, חירום), `DeviceSkills`, `KnowSkills`, `CommandSkills`. כלל חדש רחב מדי "גונב" בקשות - להוסיף בדיקה ב-`BrainTest`.
- **הבנה כשהכללים לא הבינו** (`Brain.rescue`, אחרי `fuzzyCommand` ולפני ניחוש מהאנציקלופדיה): (1) `Learned` - ניסוח שהמשתמש כבר בחר לו הצעה ב"התכוונת ל..." (עד 3 דקות אחרי "לא הבנתי"); (2) `Fix` - תיקון מילים שאינן ב-`Vocab` (אוצר המילים שנגזר מהכללים; `VocabTest` מוודא שהוא מעודכן) במרחק משוקלל (אם קריאה, אות כפולה, צליל דומה, מקש סמוך, היפוך - זולים), בלי לגעת בשמות אנשי קשר/אפליקציות/פקודות, והרצה חוזרת של הכללים על כל גרסה (`rescueDepth` מונע רקורסיה); רק תיקון `sure` מבוצע, השאר מוצע; (3) `Sim.direct` - דמיון רצפי אותיות לדוגמאות של `Examples`, רק כשההתאמה חזקה וברורה. "לא הבנתי" מציע לפי `Brain.suggestions` (תיקון לא בטוח, `Sim`, `Suggest`). `Examples` = 2-4 ניסוחים לכל כישור; `ExamplesTest` בודק שכל דוגמה מגיעה לכישור שלה בלי התיקון (`noRescue`), ומודד הבנה של גרסאות עם שגיאות.
- התוצאה היא `Reply` (כותרת, ערך בולט `hero`, טקסט, טקסט להקראה, `Action`ים, בחירות; `aloud` = ביקשו לשמוע במפורש - "הקרא/תקריא...", "חזור על זה" - ואז מוקרא גם כשהוקלד, בכל הגדרה). `Action` בלי תווית מתבצע מיד בממשק (`ui/Actions.run`); עם תווית - צ'יפ בכרטיס.
- ניווט: `DeviceSkills.navigate` (בראש `controls`, לפני כללי הסוללה/הפנס הרחבים) מפרק יעד, מוצא, אופן נסיעה ושם אפליקציה (גם כפועל: "וייז לחיפה"). `NavApps` = הידע על אפליקציות ניווט (שמות בדיבור, מה כל אחת מקבלת, בחירה לפי הבקשה, `NavApps.PREF` = הקבועה); `Env.navApps()` = המותקנות (כל מה שמקבל `geo:`, ועוד Waze/Moovit/Google). `Action.NAVIGATE` = `יעד|מוצא|אופן|חבילה|lat,lon יעד|lat,lon מוצא` (קואורדינטות מ-`Places.coords` - Moovit צריך אותן); `Action.MAP` = `מה לחפש|חבילה`. הקישורים לכל אפליקציה - ב-`ui/Actions.navIntent`: OsmAnd - `osmand.api://navigate` (start_/dest_ lat, lon, name, profile=car/pedestrian/bicycle/public_transport) או `navigate_search` כשאין קואורדינטות ליעד (חובה search_lat/lon); פתוחים לכל אפליקציה לפי `ExternalApiHelper` שלה. Organic Maps - `om://route?sll=&saddr=&dll=&daddr=&type=vehicle|pedestrian|bicycle|transit`, חמשתם חובה ובסדר הזה (`libs/map/mwm_url.cpp`). חבילה חדשה - להוסיף גם ל-`<queries>`. הודעות המגבלה (`NavApps.limits`) מנוסחות כמה שהעוזר לא מעביר, לא כמה שהאפליקציה לא יודעת - ולא לטעון על אפליקציה בלי לבדוק בתיעוד או בקוד שלה.
- חיוג: `ACTION_CALL` מבקש CALL_PHONE בפעם הראשונה (`Actions.callIntent`); בלי הרשאה - הודעה וחייגן. מספרי חירום תמיד נפתחים בחייגן (החלטה של אנדרואיד).
- `voice` - `Fbank` + `Zipformer` + `Tokens` = הכתבה מובנית ב-Java על ONNX Runtime (המודל ב-`assets/asr`, לא נשמר במאגר); `SystemRecognizer` = זיהוי הדיבור של המערכת; `Speech` = הממשק המשותף; `Speaker` = הקראה.
- `sys` - `AndroidEnv` (המימוש של `Env`), `Core` (singleton: מריץ את המוח בתהליכון "brain", שומר היסטוריה ב-`files/history.json`, המאזין האחרון שנרשם מקבל את התשובות; כשעוצמת המדיה על אפס לא מקריא אלא קורא ל-`Listener.onSilent`, פעם ב-20 דקות לכל היותר, ו-`BaseActivity` מציג Snackbar "הגברה והקראה"), ושירותי המערכת: `KeyService` (נגישות: לחיצה ארוכה על מקש עוצמה - הגברה או הנמכה לפי `Prefs.KEY`, פעולות מסך), `NotifyListener`, `AssistTile`, `WidgetProvider`, `ReadyService`, `AlarmReceiver`/`BootReceiver`, `Guard` ("איפה הטלפון"), `Night`, `Macro` (MacroDroid), `Updater`, `Notify`, `Prefs`.
- `ui` - `MainActivity` (שיחה), `QuickActivity` (חלון קצר מעל כל אפליקציה: ASSIST, VOICE_COMMAND, אוזניות - `android.speech.action.WEB_SEARCH` כשהמסך פתוח ו-`VOICE_SEARCH_HANDS_FREE` כשנעול - אריח, וידג'ט, מקש; כרטיס צף עם כפתור הקראה/עצירה, ומעליו צ'יפים מ-`core/ScreenHints` לפי `KeyService.screenText()` - "הקראת המסך" וחיוג לעד 2 מספרי טלפון שעל המסך, כולל מספרי כוכבית), `SettingsActivity`, `RingActivity` (תזכורת ו"איפה הטלפון" במסך מלא), `BaseActivity` (שורת הכתיבה, מיקרופון, הרשאות, מצלמה), `ReplyBinder` ו-`ChatAdapter` (כרטיסים), `Actions`.
- פרוטוקול MacroDroid: `il.ozer.assistant.MACRO` (extras `name`, `text`, `reply_id`) ותשובה `il.ozer.assistant.REPLY` (`reply_id`, `text`). שינוי - לעדכן גם את `macro_help` ב-strings ואת README.

## עיצוב
- `Theme.Ozer` (על `Theme.Material3.DayNight.NoActionBar`); צבעים מהטפט לפי העדפה. `App.look` - מונה שגורם למסכים פתוחים להיבנות מחדש אחרי שינוי מראה.
- רק start/end, אף פעם לא left/right; drawable שתלוי בכיוון - ב-`drawable-ldrtl`.
- `values/dimens.xml` מכוון לטלפון קטן; `values-w360dp`, `values-w600dp`, `values-h560dp` מגדילים. במסך רחב התוכן מוגבל לרוחב מקסימלי.
- edge-to-edge בכל מסך: כל מסך מטפל ב-insets, כולל המקלדת.
- החלון המהיר: כרטיס צף (`quick_card_bg`, שוליים `quick_margin`, רוחב מקסימלי `quick_max_width`, התשובה עד חצי גובה); הצ'יפים מעליו - `Widget.Ozer.Chip.Float` (מוגבהים, כדי שייראו מעל כל אפליקציה), יורדים אחרי הבקשה הראשונה.

## מלכודות
- `android.nonTransitiveRClass=true`: אין `R.attr` של Material ב-Java. צבעים לפי ערכה - דרך selectors ב-`res/color` עם `?attr`.
- ב-AGP 8 מזהי `R.id` אינם final: `if/else` במקום `switch`.
- מה שה-`ui` קורא לו ב-`sys`/`core` חייב להיות `public` (חבילות שונות).
- אנדרואיד 13: POST_NOTIFICATIONS מתבקשת בפתיחה הראשונה; נגישות וגישה להתראות חסומות באפליקציה שהותקנה מקובץ עד "התרת הגדרות מוגבלות" (מסבירים לפני שפותחים את ההגדרה); `USE_EXACT_ALARM` לתזכורות; full-screen intent ל-`RingActivity`; `ReadyService` הוא שירות קדמי מסוג `specialUse`.
- `AlarmClock` עם `EXTRA_DAYS` יוצר שעון שחוזר כל שבוע - לכן שעון ליום רחוק נקבע כתזכורת חד-פעמית של העוזר.
- טקסט עברי ב-`adb shell am start --es text '...'` עובד בגרש בודד; בלי גרש בתוך הטקסט.
