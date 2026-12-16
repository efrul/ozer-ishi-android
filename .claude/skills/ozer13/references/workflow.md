# תהליך העבודה: עריכה, CI, מעקב, צילומי מסך, שחרור

## תוכן
1. עקרונות
2. מחזור שינוי אחד
3. הריצה ב-CI
4. צילומי מסך באמולטור
5. כישלונות נפוצים ב-CI
6. git, ענפים ומיזוג ל-main
7. מסירה למשתמש

## 1. עקרונות
- **אין בנייה מקומית**: לא Gradle, לא SDK, לא NDK, לא אמולטור מקומי. כל קומפילציה, בדיקה וצילום רצים ב-GitHub Actions (`.github/workflows/ozer13.yml`).
- מקומית מותר: לקרוא קוד, לערוך, להריץ את בדיקות ה-javac בלי קומפילציה (`scripts/lint/check.sh`), להריץ את בדיקות `core` ב-JVM (`scripts/lint/coretest.sh`: מהדר Kotlin, javac ו-JUnit על הקוד הטהור בלי אנדרואיד - `core`, `zim`, `nlu` - לא בנייה של האפליקציה, בלי Gradle ובלי SDK; ה-CI נשאר הקובע), ולנתח קבצים שהורדו (APK, artifacts).
- כל קובצי `ozer13/` הם LF (אין צורך בהמרת CRLF כמו באפליקציה הישנה). פונטים - בינאריים.
- הכלים שעובדים כאן מול GitHub: רק `gh api` (REST), על המאגר `efrul/ozer-ishi-android`.

## 2. מחזור שינוי אחד
1. **עריכה.** כלל חדש במוח -> בדיקה ב-`BrainTest` (שהכלל עובד, ושהוא לא "גונב" בקשות של כללים אחרים). Java טהור ב-`core` בלבד - בלי import של אנדרואיד.
2. **בדיקה מקומית**: `bash .claude/skills/ozer13/scripts/lint/check.sh` (אפס פלט חשוד = אפשר לדחוף). זה תופס את שגיאות ה-flow ש-javac מסתיר עד שאין שגיאות טיפוסים. ידוע: `ReplyBinder.java:61 e(Entry).icon` - התראת שווא (השדה public), קיימת גם לפני השינויים.
   שינוי ב-`core` או ב-`nlu` -> גם `bash .claude/skills/ozer13/scripts/lint/coretest.sh` (כל הבדיקות של core ו-nlu, כולל `NluFallbackTest`, `TransitTest` ו-`ExamplesTest` עם שיעור הבנת שגיאות ההקלדה; `TAIL=200` כדי לראות אותו). אחרי שינוי בכלל: `coretest.sh --write-vocab`, אחרת `VocabTest` נכשל.
3. **commit** בזהות `git -c user.name="Claude" -c user.email="noreply@anthropic.com" commit`, הודעה באנגלית בצורה `ozer13: <מה השתנה>`, ובסוף שורות הייחוס שה-system prompt של הסשן נותן (Co-Authored-By ו-Claude-Session). בלי שם מודל בהודעה או בקוד.
   - שינוי שנראה במסך -> להוסיף `[shots]` להודעה (מפעיל את job הצילומים, כ-6 דקות נוספות).
4. **push**: `git push -u origin <הענף של הסשן>`; כשל רשת -> לנסות שוב עד 4 פעמים עם המתנה גדלה. לא לדחוף כשריצה קודמת עוד רצה על אותו ענף: ה-concurrency מבטל אותה, ותוצאותיה (וצילומיה) אובדות.
5. **מעקב ברקע**: `bash .claude/skills/ozer13/scripts/ci/watch.sh` עם `run_in_background` (או Monitor). מדפיס כל job שהסתיים ובסוף את ה-artifacts. אין `sleep` בחזית.
6. **כישלון** -> `bash .claude/skills/ozer13/scripts/ci/log.sh <run> test|apk|shots` (הלוג המלא נשמר לקובץ, מודפסות שורות השגיאה).
   - גם כשהריצה ירוקה: לוודא בלוג של test שבדיקות ההכתבה רצו ולא דולגו (הן מדולגות כשתיקיית המודל ריקה).
7. **צילומים** -> `bash .claude/skills/ozer13/scripts/ci/fetch.sh <run> ozer13-shots <תיקייה ב-scratchpad>`, ואז לראות את קובצי ה-PNG בכלי Read. `crash.txt` חייב להיות ריק.
8. **לעדכן את הסקיל** (ההוק דורש): מה שנלמד, ו-`references/backlog.md`.

## 3. הריצה ב-CI
- **משך**: כ-4 דקות בלי צילומים, כ-10 עם `[shots]`.
- **מתי רצה**: push ל-`main` או ל-`claude/**` שנוגע ב-`ozer13/**` או ב-`ozer13.yml`; או workflow_dispatch. שינוי רק ב-`.claude/` לא מפעיל ריצה.
- **test** (כ-2 דקות): Java 17, Gradle 8.14.3, `gradle :app:testDebugUnitTest`. מוריד את מודל ההכתבה (`tools/get-model.sh`, גרסה קבועה `ASR_REV`, בדיקת SHA256, מטמון `ozer13-asr-<rev>-v1`) והקלטות עבריות לבדיקה (`tools/get-test-audio.sh`, צריך ffmpeg; בלי ההקלטות הבדיקות האלה מדולגות), ו-MASSIVE he-IL ל"מבחן העוזר" (`tools/get-massive.sh`, SHA256 קבוע, `continue-on-error` - בלעדיו `CorpusEval.massive` מדלג). דוח: artifact `ozer13-test-report`; בתוכו `corpus/out-ozer.tsv`, `out-dialogs.tsv`, `out-massive.tsv`, `out-compound.tsv` (מה המוח החזיר לכל בקשה).
- **apk** (כ-1.5 דקות עם מטמון): גרסה `v1.N` - N = מספר התגיות `ozer13-v1.*` הקיימות; `versionCode` = מספר הריצה. `gradle :app:assembleDebug -PvCode -PvName` פעמיים (מ-14.12.2026): המלאה `ozer13-v1.N-full.apk` (artifact `ozer13-apk`, ~86MB, כולל את המודל - ממנו הצילומים), ואחרי `zip -j ozer13-asr-model.zip` והעברת `assets/asr` הצידה - הקלה `ozer13-v1.N-lite.apk` (artifact `ozer13-apk-lite`), והמודל עצמו (artifact `ozer13-asr-model`). התיקייה חוזרת למקומה ב-`trap`, כי ה-cache נשמר ממנה בסוף ה-job. Release רק ב-push ל-main, עם שלושת הקבצים.
- **shots** (כ-6 דקות): רק עם `[shots]` בהודעת ה-commit או ב-workflow_dispatch. אמולטור API 33, pixel_6, google_apis x86_64, שעון ישראל, שפת מערכת אנגלית בכוונה (בודק שהאפליקציה עוברת לעברית ול-RTL לבד). artifact `ozer13-shots` (PNG, `crash.txt`, `logcat.txt`, `app-log.txt`, ומ-15.12.2026 גם `ozer-log.txt` - הקובץ ש"ייצוא יומן" יצר באמולטור - ו-`trace.jsonl`). קריסה מכשילה את ה-job.
- **הרצה מחדש של jobs שנכשלו** (למשל כשל רשת בהורדה): `gh api -X POST repos/efrul/ozer-ishi-android/actions/runs/<id>/rerun-failed-jobs`.
  הסיבה הנפוצה: Maven Central מחזיר 429 (Too Many Requests) בזמן ש-Gradle מוריד תלויות - קרה ארבע פעמים (פעמיים ב-14.12.2026, על הענף ועל main). אחרי הבקשה הריצה מקבלת `run_attempt` חדש; לחכות שהסטטוס יחזור ל-completed.
  **ב-main זה סביר יותר**: ריצה ב-main משחזרת cache רק מ-main (ענף משחזר גם מ-main, לא להפך), ולכן הריצה הראשונה ב-main אחרי תלות חדשה (למשל הפלאגין של Kotlin) מורידה אותה מ-Maven Central. ה-Release לא מתפרסם עד שה-test וה-apk עוברים. ב-14.12.2026 שלוש הרצות ב-main נכשלו כך ברצף (גם אחרי המתנה של 5 דקות), ולכן מאז `ozer13/settings.gradle` מוריד קודם מהמראה של Google ל-Maven Central (`maven-central.storage-download.googleapis.com/maven2`, אותם קבצים), ו-`mavenCentral()` רק אחריה כגיבוי.
- **ריצות אחרונות**: `gh api "repos/efrul/ozer-ishi-android/actions/runs?branch=<ענף>&per_page=3" --jq '.workflow_runs[] | [.id,.name,.status,.conclusion,.head_sha[0:7]] | @tsv'`.

## 4. צילומי מסך באמולטור (`ozer13/tools/shots.sh`)
- `shot <שם> <שניות המתנה>` שומר `<שם>.png` (`adb exec-out screencap -p`, אחרי `CLOSE_SYSTEM_DIALOGS`); `tap_text` מקיש לפי טקסט דרך `uiautomator dump`. השמות ממוספרים לפי הסדר (01-welcome ... 22-quick-listen, 23-settings-info, 24-log-share - "ייצוא יומן" ומסך השיתוף); צילום חדש - מספר חדש בסוף, עם HOME/BACK כדי לא להשאיר מסך פתוח לצילום הבא.
- מסך קטן: `size_small` (`wm size 640x854`, `wm density 320` = רוחב 320dp) ואחר כך `size_normal`. כהה: `cmd uimode night yes`.
- ההתקנה עם `-g` (כל ההרשאות מאושרות - אין חלונות הרשאה בצילומים). מסכים שלא מיוצאים (הגדרות, צלצול) נפתחים כ-root (אפשר בתמונת google_apis).
- חלונות מערכת שמסתירים צילומים (ANR של מסך הבית אחרי הפעלה קרה, הסבר "מסך מלא") מנוטרלים בתחילת הסקריפט.
- טקסט עברי ב-`adb shell am start --es text '...'` - בגרש בודד, בלי גרש בתוך הטקסט.
- באמולטור אין שמע: מסך ההקשבה עשוי להראות הודעת שגיאה במקום פס עוצמה; זה לא באג.
- לשלוח למשתמש כמה צילומים יחד: לחבר אותם לתמונה אחת (PIL), עם כיתוב לכל צילום.
- לבדוק כל צילום חדש, במיוחד הקטן והכהה; לצפייה - עותק בחצי גודל כשהרוחב 1000 ומעלה.

## 5. כישלונות נפוצים ב-CI
- **javac flow** (משתנה לא מאותחל, return חסר, חריגה שלא נתפסה, משתנה בלמבדה שאינו effectively final): מופיעות רק אחרי שאין שגיאות טיפוסים - תיקון אחד חושף את הבאה. `check.sh` לפני כל push.
- **`R.id` אינם final** (AGP 8): `switch` על מזהים לא מתקמפל - `if/else`.
- **`android.nonTransitiveRClass=true`**: אין `R.attr` של Material ב-Java - צבעים דרך selectors ב-`res/color` עם `?attr`.
- **חבילות שונות**: מה שה-`ui` קורא לו ב-`sys`/`core` חייב להיות `public`.
- **כשל רשת** בהורדת המודל/ההקלטות/Gradle: להריץ מחדש את ה-jobs שנכשלו, לא לשנות קוד.
- **בדיקת BrainTest שנכשלה אחרי כלל חדש**: בדרך כלל הכלל רחב מדי וגונב בקשה של כלל אחר - לצמצם אותו או להזיז אותו בסדר ב-`Brain.handleInner`, לא לשנות את הבדיקה הישנה.

## 6. git, ענפים ומיזוג ל-main
- הענף נקבע ב-system prompt של כל סשן (`claude/...`). לדחוף רק אליו. אין PR אלא אם המשתמש ביקש.
- **`cd` לתת-תיקייה משנה את תיקיית העבודה של הסשן** - להשתמש בנתיבים מלאים או `git -C`.
- **ozer13 ב-main מ-9.12.2026**, במקום "עוזר אישי" (הוסר מהעץ ונשאר בהיסטוריה: `4e177f9`). סשן חדש מ-main רואה את ozer13 ואת הסקיל.
- **push ל-main = פרסום**, ורק באישור מפורש של המשתמש: ozer13.yml מפרסם Release `ozer13-v1.N`, מסומן latest (המעדכן של הישנה קורא את המאגר של יאיר דניאל, לא את זה). הסדר: ריצה ירוקה על הענף -> `git merge-base --is-ancestor origin/main HEAD` (fast-forward) -> `git push origin HEAD:main` -> מעקב על הריצה ב-main (`scripts/ci/watch.sh <sha> main`) -> `gh api repos/efrul/ozer-ishi-android/releases/latest --jq '.tag_name, .assets[].name'` - שלושה קבצים, והמלאה (`-full.apk`) ראשונה: המעדכן של v1.0 לוקח את ה-APK הראשון ברשימה (מ-v1.1 - `Updater.pickApk`, לפי מה שמותקן).
- **גרסת ניסיון ב-Release** (15.12.2026, באישור המשתמש לגרסה המאוחדת עם מודל ההבנה ותיקוני הכללים מ-`claude/ozer-rule-fixes`): push לענף `claude/ozer-combined` עם `[trial]` בהודעה -> prerelease `ozer13-trial-combined-<run>` עם `ozer13-trial-combined-full.apk`, `-lite.apk` ו-`ozer13-asr-model.zip` (גרסה `1.<האחרונה>.1`, כדי שהבאה מ-main תוצע כעדכון). תגית שלא מתחילה ב-`ozer13-v` ו-prerelease: המעדכן מדלג, latest לא משתנה. את קובץ המודל מעלים ל-Release מהסשן. בלי אישור חדש - לא לעשות בענף אחר.
- **גרסת ניסיון עם המודל הזעיר** (15.12.2026, בקשת המשתמש): push לענף `claude/ozer-tiny-trial` עם `[trial]` בהודעה -> prerelease `ozer13-trial-tiny-<run>` (`ozer13-trial-tiny-full.apk`, `-lite.apk`, `ozer13-asr-model.zip`; גרסה `1.<האחרונה>.2`). נפרדת מהניסיון המאוחד, לא latest, והמעדכן מדלג. הפרטים ב-`tiny.md`. לא לבסס כלום על `ozer13-trial-combined-44` ועל `ozer13-v1.2` (נבנו לפני שהטקסט מהיומן הוחלף).
- **מ-1.4 נכסי הגרסה** (`references/v14.md`): APK מלא, APK קל, `ozer13-asr-model.zip`, `ozer13-dicta-model.zip` ו-`ozer13-tools.json`; אחרי פרסום לבדוק שכולם ב-`releases/latest`. CI נכשל אם אחד ה-APK מכיל `assets/nlu/`.
- **הערות סקיל בלבד - ל-main בלי לשאול** (אישור קבוע של המשתמש, 14.12.2026). אחרי ה-push לענף: `git fetch origin main`; אם main התקדם (`git merge-base --is-ancestor origin/main HEAD` נכשל) - קודם `git merge origin/main` לענף; לוודא ש-`git diff --name-only origin/main HEAD` כולו בתוך `.claude/skills/ozer13/` (אחרת - לא לדחוף, ולשאול); `git push origin HEAD:main`; ואז לבדוק שלא התחילה ריצה (`actions/runs?head_sha=`) ושה-latest לא השתנה. שינוי רק בסקיל לא מפעיל את ozer13.yml (הוא רץ רק על `ozer13/**` והקובץ שלו). **כשבענף יש גם שינויים ב-`ozer13/`** (ולכן אי אפשר לדחוף אותו ל-main): worktree מ-origin/main, ובו רק השינוי בסקיל כ-patch - `git diff <ה-commit הקודם שסונכרן> <ענף> -- .claude/skills/ozer13 | git -C <worktree> apply -3` - ולפני ה-commit לבדוק ש-`git -C <worktree> diff --cached` מכיל רק את השורות שלי. **לא** `git checkout <ענף> -- <קובץ>`: זה דורס הערות שסשנים אחרים הוסיפו ל-main בינתיים (קרה ב-15.12.2026 - שלוש שורות של סשן התיקונים ב-`backlog.md` נמחקו ושוחזרו מיד).
- ה-APK נחתם ב-`ozer13/app/debug.keystore` - המפתח הקבוע של המאגר (עד 9.12.2026 ב-`app/` של הישנה; הועבר כמו שהוא, אותו blob). לכן עדכון מתוך האפליקציה (`Updater`, מחפש את התגית החדשה ביותר שמתחילה ב-`ozer13-v`) מותקן מעל. **לא להחליף את הקובץ**: מפתח אחר = אצל כל המשתמשים העדכון נכשל, ואפשר רק להסיר ולהתקין מחדש (הנתונים נמחקים). בדיקה: `scripts/apk/verify.py` על APK חדש מול קודם - אותה תעודה.

## 7. מסירה למשתמש
- **APK**: `fetch.sh <run> ozer13-apk <תיקייה>` ואז SendUserFile. ה-zip (~86MB) מכיל `ozer13-v1.N-full.apk` (~100MB עם המודל); לשנות שם לתיאורי (למשל `ozer13-navigation.apk`) ולציין מה חדש בו. הקלה - `ozer13-apk-lite`, והמודל לייבוא - `ozer13-asr-model`. אחרי Release עדיף קישור לדף הגרסה במקום קובץ.
- **סיכום**: בעברית, בלי ז'רגון מיותר, בלשון ניטרלית. מה נעשה, מה נבדק (ריצת CI ירוקה, צילומים, בדיקות), מה לא נבדק (אין מכשיר אמיתי - רק אמולטור), ומה עוד אפשר.
- המשתמש בודק על טלפון אמיתי. דיווח שלו שמשהו לא עובד ("חיוג רק פתח חייגן") - לבדוק בקוד את הזרימה בפועל, לא להסביר למה זה אמור לעבוד.
