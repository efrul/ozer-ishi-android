---
name: ozer13
description: Knowledge base and working method for "עוזר" (ozer13/, package il.ozer.assistant) - the offline Hebrew voice assistant for Android 13 in this repo. Covers the user's standing rules (design built from scratch, what may be learned from Gemini, Hebrew-only communication, CI-only builds), the loop of edit, local javac checks, push, CI, screenshots and APK delivery with bundled scripts, where things live in the code, the on-device intent model and its training project (ozer13/nlu), public transport through the Moovidos app, pitfalls that already cost time, navigation-app knowledge, the Gemini teardown, research on open-source assistants and integrations, and the prioritized backlog. Use it for ANY work that touches ozer13 or the new assistant app - features, Brain rules, the NLU model (training, data, locked test), Moovidos/transit, UI, voice/ASR, navigation, CI failures, screenshots, APK delivery, releases, planning or research - even when the user only says "העוזר", "האפליקציה החדשה", "עוזר 13", "תמשיך מאיפה שהפסקנו" or asks what to do next. It is the repo's main app (on main); it listens through the phone's chosen speech recognition provider when that is an installed app, such as the user's own Kulmus (קולמוס) (SystemRecognizer.provider; the asr/ experiment was removed); the old 4.4 app it is based on, Yair Daniel's il.ozerishi, is only in git history.
---

# עוזר (ozer13) - הידע והשיטה

"עוזר" הוא עוזר קולי בעברית, אופליין, לאנדרואיד 13 (עובד מ-8): Java 17 ו-Kotlin, Material 3, מימין לשמאל, מותאם גם למסכים קטנים. הבנה בכללים (`core/Brain`), ומאחוריהם מסווג כוונות קטן במכשיר (`nlu`, בלי מודל שפה; האימון ב-`ozer13/nlu`), תחבורה ציבורית דרך האפליקציה מובידוס, הכתבה מובנית (zipformer של ivrit.ai על ONNX Runtime), פקודות משתמש, MacroDroid, נגישות, התראות, אריח, וידג'ט וחלון מהיר מעל כל אפליקציה. מבוסס על "עוזר אישי" של יאיר דניאל (אנדרואיד 4.4), ומ-9.12.2026 נמצא ב-main במקומו.

הסקיל הזה משלים את `ozer13/CLAUDE.md`: שם - מבנה הקוד, סדר הכללים, העיצוב והמלכודות של הבנייה; כאן - הכללים של המשתמש, שיטת העבודה, הכלים, מה שנלמד בדרך ומה הלאה. לקרוא את שניהם לפני שמתחילים.

## הכללים של המשתמש
אלה לא העדפות סגנון - המשתמש ביקש אותם במפורש, וחלקם כבר תוקנו פעם.

1. **העיצוב נבנה מאפס.** "אל תעתיק שום פרט עיצובי ואפילו אל תראה אותו כדי שלא ישפיע עליך." לא לפתוח את קובצי העיצוב של האפליקציה הישנה: `app/src/main/res/**`, `Ui.java`, `MainActivity.java`, `SettingsActivity.java`, `ChipFlowLayout.java`, `Widget.java` (ב-`app/src/main/java/il/ozerishi/`), ה-`README.md` שלה ו-`docs/icon.png`. גם לא glob/grep רחב על `app/src/main/java/il/ozerishi/` (התוצאות יציגו אותם) - רק על קובצי הלוגיקה בשמם (`Assistant*`, `Commands`, `Suggest`, `Wiki`, `Minyanim`...). מ-9.12.2026 הקוד הישן רק בהיסטוריה (`git show 4e177f9:<נתיב>`) ובמאגר המקורי - אותו איסור גם שם (גם לא `git grep` רחב, ו-`git archive` רק עם `--exclude` לקובצי העיצוב, כמו ב-`scripts/research/origin.py`).
2. **מ-Gemini מותר להעתיק פריסה, אינטראקציה והתנהגות** - לא נכסי מותג של Google (הלוגו והנצנוץ, מעברי הצבע, Google Sans, אנימציות ותמונות) ולא קוד.
3. **Material 3, עברית RTL, מסכים קטנים** (גם 320dp רוחב), ניצול יכולות של אנדרואיד 13.
4. **מול המשתמש - עברית בלבד**, בניסוח ניטרלי מגדרית (שם פועל, רבים), פשוט ובלי ז'רגון. לומר מה נבדק ומה לא.
5. **בנייה רק ב-CI.** לא Gradle, לא SDK/NDK, לא אמולטור מקומי. (כלי האימון של `ozer13/nlu` - Python ו-jar קטן של JVM שמריץ את קוד ה-nlu - רצים מקומית; הם לא בניית האפליקציה. `references/decisions.md`, "הבנה ותחבורה".)
6. **git**: רק לענף של הסשן; בלי PR אלא אם ביקשו; **לא ל-main בלי אישור מפורש** - מיזוג ל-main מפרסם Release (ראו `references/workflow.md` §6). חוץ מ**הערות סקיל בלבד - הן עוברות ל-main בלי לשאול** (אישור קבוע של המשתמש, 14.12.2026: "העביר לשם הערות סקיל בלי לשאול כל פעם"), רק כש-`git diff --name-only origin/main HEAD` כולו בתוך `.claude/skills/ozer13/`. כל דבר אחר ל-main (`ozer13/`, workflows, הוקים, הגדרות) - רק באישור.
7. **לא לטעון על יכולת של אפליקציה אחרת בלי לבדוק בתיעוד או בקוד שלה.** טענה שגויה על OsmAnd כבר תוקנה על ידי המשתמש ("זה לא נכון").
8. **הורדות רק ממקורות ציבוריים, בלי התחזות** (לא User-Agent או מכשיר מזויף, לא API לא רשמי של חנות). לא להכניס למאגר APK, משאבים או קוד של אחרים. **מודלים - כן** (15.12.2026, על המשקלים של dictabert-tiny במאגר הציבורי: "אין לי בעיה עם מודלים של אחרים", `references/user.md` 23): עם רישיון שמתיר, והקרדיט שהוא דורש - `MODEL-LICENSE.txt` לצד הקובץ, ובאפליקציה גם `licenses_text`. קובץ מעל 100MB (כמו Gemma, 292MB) GitHub לא מקבל - נכס ב-Release.
9. **הקרדיט ל"עוזר אישי" של יאיר דניאל נשאר.** "...אם תיעוד שהמקור הוא מה אפליקציה של יאיר דניאל". הוא מופיע ב-`README.md` שבשורש (פירוט מה הגיע משם), ב-`ozer13/README.md`, במסך "אודות" (`about_text`, `licenses_text`), בהערות ה-Release, ב-`CLAUDE.md`, ובשורת `// מקור:` בראש כל קובץ שהגיע משם (21 קובצי קוד ו-8 בדיקות). קוד חדש שמבוסס על הישנה - מקבל שורת מקור; `scripts/research/origin.py` בודק שלא חסרה.
10. **הכול גם ב-git, תמיד.** "אני רוצה שכל מה שיש לך יהיה גם בגיט, תמיד" (15.12.2026; וכבר ב-9.12.2026: "שהכל יהיה בגיט"). כל משימה שומרת את התוצרים שלה (קוד, סקריפטים, טבלאות, דוחות, קובצי בדיקה) ב-commit ודוחפת לענף שלה תוך כדי העבודה, לא רק בסוף: מה שנשאר רק במכונה של הסשן הולך לאיבוד איתה. מה שנשמר בתיקייה המשותפת של Claude (`/mnt/project-files/`) נכנס באותו push גם ל-`references/project-files/`, באותו נתיב. לא נכנסים למאגר: קובץ מעל 100MB (GitHub לא מקבל; מודל כזה הוא נכס ב-Release - כלל 8), יומני בקשות, קבצים שהמשתמש שלח וכל ציטוט מהם (תוכן אישי, והמאגר ציבורי - נבדק ב-15.12.2026; ציטוטים מהיומן שעלו עם ההעתק הראשון נמחקו מהענף באותו ערב, לבקשת המשתמש: "תמחק"), סיסמאות ואסימוני גישה, והערות העבודה של המשימות. על כל דבר שלא נכנס - שורה ב-`references/project-files/README.md`: איפה הוא נמצא ולמה.

## בתחילת סשן
1. `git status --short`, `git log --oneline -5` - באיזה ענף, האם יש עבודה שלא נשמרה.
2. האם הריצה האחרונה ב-CI עברה: `bash .claude/skills/ozer13/scripts/ci/watch.sh` ברקע (על HEAD), או שורת `gh api` מ-`references/workflow.md`.
3. `references/backlog.md` - מה הלאה, ו-`references/user.md` - מי המשתמש ואילו שאלות שלי עוד לא נענו. אם המשתמש לא אמר מה לעשות, להציע משם 2-3 צעדים.
4. מ-9.12.2026 ozer13 ב-main (במקום "עוזר אישי" - ראו "המקור" ב-`CLAUDE.md` שבשורש), וסשן חדש מ-main רואה את הכול. אם `ozer13/` חסר - הענף ישן: `git fetch origin main` ולהמשיך מ-main.
5. **ענפים של סשנים אחרים**: `git fetch -q origin && git for-each-ref refs/remotes/origin --sort=-committerdate --format='%(committerdate:relative) %(refname:short) %(subject)' | head` - כמה סשנים עובדים במקביל (למשל `claude/ozer-combined` - גרסת הניסיון, `claude/ozer-rule-fixes`). לפני מדידה, תיקון או המלצה - לבדוק אם זה כבר נעשה שם, ולמדוד גם על הענף העדכני ולא רק על main ("שים לב לעוד ענפים, אתה שם לב אליהם?", 15.12.2026).

## מחזור שינוי (פירוט ב-`references/workflow.md`)
1. **עריכה**, ולכל כלל חדש במוח - בדיקה ב-`BrainTest` (שהוא עובד ושלא "גונב" בקשות של כללים אחרים).
2. **בדיקות javac בלי קומפילציה**: `bash .claude/skills/ozer13/scripts/lint/check.sh`. javac ב-CI מדווח על שגיאות flow רק אחרי שאין שגיאות טיפוסים, כך שבלי זה כל תיקון עולה ריצה נוספת. שינוי ב-`core` - גם **בדיקות core ב-JVM**: `bash .claude/skills/ozer13/scripts/lint/coretest.sh` (javac + JUnit על Java טהור, כ-10 שניות; לא Gradle ולא SDK). שינוי בכלל -> `coretest.sh --write-vocab` (אוצר המילים של תיקון השגיאות).
3. **commit** (`git -c user.name="Claude" -c user.email="noreply@anthropic.com" commit`), הודעה `ozer13: <מה>`, עם `[shots]` כששינוי נראה במסך, ושורות הייחוס שה-system prompt נותן. באותו commit (או מיד אחריו) - **עדכון הסקיל** (ההוק דורש; ראו למטה).
4. **push** עם ניסיונות חוזרים; לא כשריצה עוד רצה על אותו ענף (ה-concurrency מבטל אותה).
5. **מעקב ברקע**: `scripts/ci/watch.sh`; כישלון -> `scripts/ci/log.sh <run> test|apk|shots` (429 מ-Maven Central או כשל רשת = `rerun-failed-jobs`, לא שינוי קוד); צילומים -> `scripts/ci/fetch.sh <run> ozer13-shots <תיקייה>` ולראות את ה-PNG עם Read (`crash.txt` ריק).
6. **מסירה**: `fetch.sh <run> ozer13-apk <תיקייה>` (המלאה; הקלה - `ozer13-apk-lite`, המודל - `ozer13-asr-model`) -> SendUserFile, וסיכום קצר בעברית.

## איפה מוסיפים מה
| מה | איפה |
|---|---|
| בקשה / כלל חדש | `core/*Skills.java`, המקום בסדר ב-`Brain.handleInner`, בדיקה ב-`BrainTest`, 2-4 ניסוחים ב-`core/Examples` (נבדקים שמגיעים לכלל, ומשמשים ל"התכוונת ל..."), ואז `coretest.sh --write-vocab` |
| פעולה במכשיר | `core/Action` (סוג חדש) + ביצוע ב-`ui/Actions.run`; Intent לאפליקציה אחרת -> גם `<queries>` במניפסט |
| יכולת טלפון שהמוח צריך | שיטה ב-`core/Env` + מימוש ב-`sys/AndroidEnv` + `FakeEnv` בבדיקות (ה-`core` בלי import של אנדרואיד) |
| מסך / רכיב | `ui/` + layout + dimens (קודם לטלפון קטן) + מחרוזות; צילום חדש ב-`ozer13/tools/shots.sh` |
| הגדרה | `sys/Prefs` + `ui/SettingsActivity` + `ozer13/README.md` |
| ניווט / אפליקציית מפות | `core/NavApps` + `ui/Actions.navIntent` - קודם `references/navigation.md` |
| שאלת תחבורה / תשובה של מובידוס | `core/TransitSkills.kt` + `nlu/Moovidos.kt`, בדיקה ב-`TransitTest` (`FakeMoovidos`); ה-API - `references/navigation.md` |
| ניסוח שהמסווג לא מבין / כוונה חדשה | נתונים ואימון ב-`ozer13/nlu` (`README.md` שם), ואז `sync_app.py`; ביצוע - `core/NluFallback.canonical` או `TransitSkills` |
| מודל ההבנה (מודל שפה קטן של Google שכותב קריאות לפעולות; מ-1.4 הקריאות והניסוחים בקובץ הכלים `core/ToolBook.kt` + `ozer-tools.json` - `references/v14.md`) | `core/LlmCalls.kt` (הפורמט - זהה ל-`tools.py` של האימון), `core/LlmFallback.kt` (אחרי המסווג; שינוי במכשיר רק מוצע), `sys/LlmModel.kt` (LiteRT-LM), `Env.llm`; בדיקות `LlmCallsTest`, `LlmFallbackTest` - קודם `references/llm.md` |
| מודל דיקטה = "המודל הזעיר" (DictaBERT-tiny מכוונן שמזהה כוונה במקום המסווג הקטן; מ-1.4 קובץ נפרד שמייבאים, `dicta/DictaFiles.kt`) | `nlu/Nlu.kt` (`Nlu.scorer`), חבילת `dicta` (`DictaTokenizer`, `DictaModel`), `sys/TinyModel.kt`; בדיקות `DictaTokenizerTest`, `DictaModelTest`, `TinyBrainTest` - קודם `references/tiny.md` |
| משבצת (קו, תחנה, שעה, איש קשר) | `nlu/SlotExtractor.kt`, `nlu/Utt.kt`; אחרי שינוי - `eval_slots.py` על קובצי ה-dev ו-`NluTest` |
| פרטים רבים בתשובה (מסלול, יציאות, תחנות, רשימה) | `Row` ב-`Reply.rows` (+ `foot` לסיכום) - לא פסקה עם "·"; `text` נשאר מלא להעתקה ולמאקרו. התצוגה: `ui/ReplyBinder.bindRows`, `row_timeline`/`row_list`; צילום - היסטוריה לדוגמה ב-`ozer13/tools/shots-demo` |
| פרוטוקול MacroDroid | `sys/Macro` + `macro_help` ב-strings + README |
| יומן האבחון ("ייצוא יומן"; בענף `claude/affectionate-meitner-x3jr8o` עד שימוזג) | מקור חדש לבקשה - `core.ask(text, voice, "<מקור>")`; פרט מהמוח - `env.log` (נצמד לבקשה); תוצאת הכתבה - `Diag.heard`; פרק בייצוא - `section(o, ...)` ב-`Diag.export` |
| כללי אוטומציה (טריגר חדש, פעולה מהאירוע) | `core/Rules` (פענוח, `matches`, `eventReply`), `core/RuleSkills`, ובאנדרואיד `sys/RuleRunner` (מקור האירוע) + `Core.automation`; `RulesTest`, README "כללים". טריגר חדש = קבוע + תבנית ב-`Rules.trigger` + `when()` + מקור אירוע |
| פורמט כרטיסי כלים / יכולת חדשה בלי קוד | `core/Tools` (פענוח, בדיקות הרשאה), `core/ToolSkills` (הפעלה), README "כלים", `ToolsTest`. יכולת שמתאימה לכרטיס - עדיף כרטיס לדוגמה מאשר כלל חדש |

## לקחים שחשוב לזכור (המלא ב-`references/lessons.md`)
- **`cd` לתת-תיקייה משנה את תיקיית העבודה של הסשן.** נתיבים מלאים או `git -C`. קרה כמה פעמים.
- **כלל רחב מדי גונב בקשות**: כל כלל חדש - בדיקה ב-`BrainTest` מול ביטויים קיימים. ניווט, למשל, נבדק בראש `controls` לפני כללי סוללה/פנס רחבים.
- **דיווח של המשתמש גובר על ההיגיון שלי**: "חיוג רק פתח חייגן" היה נכון (`ACTION_DIAL`) - תוקן ל-`ACTION_CALL` עם בקשת הרשאה. לבדוק את הזרימה בקוד, לא להסביר למה זה אמור לעבוד.
- **הרשאות - להסביר בפשטות**: מה מתבקש, למה ומתי ("העוזר יבקש עכשיו הרשאה, מה הכוונה" נשאל כי זה לא הוסבר).
- **באמולטור אין שמע ואין מכשיר אמיתי**: מסך ההקשבה עשוי להראות שגיאה; שום דבר לא נבדק על טלפון חוץ ממה שהמשתמש בדק.
- **תקלה מהטלפון - לבקש "ייצוא יומן"** (הגדרות ← מידע; מהגרסה שבה נוסף - עדיין לא ב-main, ראו `backlog.md`): בפרק "פירוט הבקשות" לכל בקשה - "נשמע" (כל החלופות של זיהוי הדיבור), "המסווג" (מה המודל חשב, גם כשלא היה בו צורך), "יומן:" (הבנה/תיקון/תחבורה - מי שינה את הבקשה), "מקור התשובה" (`Reply.origin`: הכלל ומי קרא לו). הקובץ כולל תוכן אישי, והמאגר ציבורי - לא להעתיק ממנו דבר למאגר או לסקיל: לא בקשות כלשונן, ולא שמות של אנשים, רחובות, תחנות, מקומות ואפליקציות. בדיקה או הערה שנולדה מבקשה ביומן נכתבת בנוסח כללי ובשמות ומספרים בדויים (15.12.2026: המשתמש ביקש למחוק מהמאגר את מה שהועתק מהיומן, והוא הוחלף בערכים בדויים).
- **APK שהורד = קלט לא מהימן**: תיקייה חדשה, Python עם `-I`. jarsigner לא מאמת APK שחתום רק ב-v2/v3 - `scripts/apk/verify.py`.

## כלים מצורפים
| סקריפט | מה |
|---|---|
| `scripts/lint/check.sh [נתיבים]` | בדיקות javac בלי קומפילציה: לכידה בלמבדה, return חסר, משתנה כפול (tree-sitter), וגישה בין חבילות לשדה/שיטה שאינם public (`visibility.py`). מתקין tree-sitter אם חסר |
| `scripts/lint/coretest.sh [מחלקות] \| --write-vocab` | בדיקות `core` ו-`nlu` ב-JVM מקומי (מהדר Kotlin, javac ו-JUnit; הספריות מ-Maven Central למטמון, כ-20 שניות). `--write-vocab` כותב מחדש את `core/Vocab.java`. בדיקה זמנית: `EXTRA=/path/Probe.java`; טקסט עברי - מקובץ, לא ב-`-D`. גם "מבחן העוזר": `JOPTS="-Dmassive.dir=<תיקייה עם he-IL.tsv>" ... coretest.sh CorpusEval` (כ-6.5 דקות). לא שתי הרצות במקביל |
| `scripts/ci/watch.sh [sha] [ענף]` | ברקע בלבד: מחכה לריצה, מדווח על jobs, בסוף artifacts |
| `scripts/ci/log.sh <run> <job> [regex]` | לוג job לקובץ + שורות שגיאה |
| `scripts/ci/fetch.sh <run> <artifact> <תיקייה>` | הורדת artifact ופתיחה (ניסיונות חוזרים) |
| `scripts/apk/*.py` | ניתוח APK בלי להריץ (חתימה, מניפסט, Intents, מחרוזות, פריסות) - הוראות ב-`scripts/apk/README.md` |
| `scripts/design/icon.py <res/drawable> שם:סמל[:fill][:mirror]` | אייקון Material Symbols Rounded כ-vector drawable, באותו פורמט של הקיימים (לא דורס קובץ קיים) |
| `scripts/design/palette.py <seed> <res> <lib>` | צבעי `brand_*` מצבע בסיס (TonalSpot 2021); הבסיס הנוכחי `#1E6F7A` |
| `scripts/design/render.js <svg/html> <png>` | תצוגה מקדימה כ-PNG (Playwright) |
| `scripts/research/urlcheck.py <report> <notes>` | כל קישור בדוח מחקר מופיע ברשימות |
| `scripts/research/corpus_gen.py` | (**`CorpusEval`, `corpus/*.tsv`, `tools/get-massive.sh` - רק בענף `claude/affectionate-meitner-x3jr8o` עד שימוזג; מיזוג מפרסם גרסה, `backlog.md` "מאגר ושחרור"**) יוצר את "מבחן העוזר" - `ozer13/app/src/test/resources/corpus/ozer.tsv` (בקשה + התווית הצפויה, dev/test) ו-`dialogs.tsv` (תרחישי שיחה). `CorpusEval` מריץ אותם ב-CI (ועוד MASSIVE he-IL) ל-`corpus/out-*.tsv` ב-artifact `ozer13-test-report` |
| `scripts/research/corpus_score.py <corpus> <out.md> [fails.tsv]` | ניקוד "מבחן העוזר" מה-artifact: תשובה -> תווית (`predict`), נכון/לא הבנתי/שגוי/פעולה שגויה, לפי תווית, MASSIVE לפי כוונה, שיחות, זמן. המיפוי של MASSIVE ב-`corpus_labels.py` |
| `scripts/research/nlu_*.py` | השוואת שיטות הבנה על אותו מבחן (צריך venv עם torch/transformers/sentence-transformers, מודלים מ-HF רק safetensors): `nlu_embed.py` (וקטורים: k-NN ומסווג), `nlu_finetune.py` (אימון מקודד), `nlu_llm.py` (מודל שפה קטן כמנתב; פורס גם Gemma 4 QAT; מצבים: חופשי, `constrained`, `tools`, `tools-forced` - למדוד בפורמט שהמודל אומן עליו). כולן כותבות שורות טבלה, כולל "כללים ואז מודל". הורדת המודלים: `dl_models.py`. `compound_split.py` - פיצול בקשה מורכבת ("תדליק את הפנס ותשלח לאמא...") לחלקים בכללים (`split(t, verbs=True)` - רק לפני פועל מרשימה סגורה; בלי זה - לפני כל מילה בת', גם במספרים ובמצרכים); `compound_guard.py` - חיתוך רק כשכל חלק מובן לבד, ומלכודות שאסור לחתוך (על `out-compound.tsv` ועל פלט של Probe); `corpus_gen.py` משתמש ב-`compound_split.py` ל-`compound.tsv`; `compound_score.py` מנקד את `out-compound.tsv` (גם עם תחזיות המודל, `NLU_EXTRA` ב-`nlu_finetune.py`); `nlu_compound_llm.py` - מודל שפה עם 46 כלים בלולאה ותשובות מדומות (לקרוא את ה-jsonl ביד: הניקוד בודק כלים, לא תוכן). `nlu_policy.py` - מה קורה לטעויות של מודל כשהוא רק מציע פעולה באישור (מהתחזיות לכל בקשה ש-nlu_*.py שומרים ב-tsv). מודל כבד אחד בכל פעם - הזיכרון משותף (`references/lessons.md` §1) |
| `scripts/research/mteb_he.py <clone>` | ציוני עברית של מודלי embeddings מתוך שכפול חלקי של `embeddings-benchmark/results` (GitHub - עובד גם בלי Hugging Face) |
| `scripts/git/leftovers.py <commit> [ענפים]` | אילו ענפים עוד מחזיקים שורות שקומיט ניקוי הסיר (למשל טקסט מהיומן), בלי להדפיס אותן; ברירת מחדל - כל הענפים ב-origin |
| `scripts/git/rewrite/` | שכתוב היסטוריה: מחליף בכל ה-commits שורות שכבר נוקו בראש הענפים, בלי לגעת ב-commits שלפני הטקסט. הוראות ובדיקות ב-README שלו |
| `scripts/research/origin.py <new-root> <old-dir>` | אילו קבצים הגיעו מ"עוזר אישי" (חלק השורות הזהות) והאם יש להם שורת `// מקור:`; איך לחלץ את הקוד הישן בלי קובצי העיצוב - בראש הסקריפט |

## הידע שנאסף
| קובץ | מתי לקרוא |
|---|---|
| `references/workflow.md` | כל push, כישלון ב-CI, צילומים, מיזוג ל-main, מסירת APK |
| `references/lessons.md` | לפני שינוי בתחום שכבר נכווינו בו: בנייה, אנדרואיד 13, עברית, הורדות, תקשורת עם המשתמש |
| `references/backlog.md` | בתחילת סשן ובסופו (לעדכן!) |
| `references/user.md` | בתחילת סשן: ההודעות של המשתמש מילה במילה, איך לעבוד איתו, שאלות פתוחות |
| `references/decisions.md` | לפני שינוי מבני (Compose, גרסת ONNX Runtime, אריזה, מראה, ניווט, שחרור) - למה זה בנוי כך |
| `references/navigation.md` | כל דבר שקשור לניווט, מפות ואפליקציות ניווט, וה-API של מובידוס |
| `ozer13/nlu/README.md`, `ozer13/nlu/REPORT.md` | מודל ההבנה: איך מאמנים, הבדיקה הנעולה (לא לכוונן עליה), התוצאות, השגיאות והמגבלות |
| `references/gemini.md` | עיצוב החלון המהיר, הצעות לפי מסך, אוזניות, מצב שיחה, כרטיסי פעולה |
| `references/old-app-core.md` | כשנוגעים בהכתבה (פרמטרי fbank/מקודד/סוף דיבור), התאמת אנשי קשר, "לא הבנתי"; איך מגיעים לקוד הישן בהיסטוריה |
| `references/llm.md` | מודל ההבנה (Gemma 3 270M מכוונן): הקוד, האימון, המדידות, הייבוא בהגדרות, ומה לא לעשות |
| `references/v14.md` | **גרסה 1.4 (16.12.2026, בענף, מחכה לשיפורי הממשק):** שני המודלים כקבצים, "סדר ההבנה", קובץ כלי העוזר, מילון ההטיות `Lex`, מאגר ההטיות `variants.tsv` והמדידות, סקר המילונים הקיימים, מה נבדק ומה לא |
| `references/tiny.md` | המודל הזעיר בתוך האפליקציה (ענף הניסיון): החיבור, האריזה ב-APK, המדידה שהכריעה, מה לא נבדק, ואיך מפרסמים את גרסת הניסיון |
| `references/research/report.md` | תכנון: אינטגרציות (Tasker/MacroDroid/Automate, API, VIS), שכבת הבנה, קול, מודל במכשיר, רישוי, מפת דרכים |
| `references/research/perfect-report.md` | **הדוח של מחקר העומק "מה יהפוך את העוזר למושלם" (14.12.2026)**, בעברית: נמדד ב"מבחן העוזר" - הכללים מבינים 72% מהסט שלנו ו-24% מניסוחים זרים (MASSIVE); dictabert-tiny מאומן (45MB) אחרי הכללים - 83-88% ו-65-72%; מודל שפה לא נחוץ לניתוב ("ממציא" פעולות). מפת דרכים (עכשיו / בהמשך / אחר כך), מה לא לעשות ומה לא נמדד. **עדכון 15.12.2026**: נמדד שוב על 1.1 - ההצלה והמסווג מבינים יותר ומבצעים יותר טעויות (טבלה 17; הבאגים הדחופים ב-`backlog.md`). לקרוא לפני כל עבודה על ההבנה |
| `references/research/plan-perfect.md`, `perfect-*.md` | התוכנית (כרטיס הציון) והרשימות עם המספרים והמקורות: `perfect-measurements-baseline` (המוח הקיים וסוגי הכישלון), `perfect-measurements-nlu` (כל ההשוואות, ספים, מדיניות לחיצה, אותו מדגם, הערכות לטלפון), `perfect-measurements-compound` (בקשות מורכבות: הכללים, פיצול, המודל הקטן, מודלי שפה עם כלים; §5 - 1.1, מלכודות, והשוואה למחקר של סשן אחר), `perfect-models-runtimes`, `perfect-hebrew-speech`, `perfect-users-competitors`, `perfect-dialogue-safety`, `perfect-offline-capabilities` |
| `references/research/report-tools.md` | (14.12.2026) עמידות לניסוח ושגיאות, כלים נטענים בלי אימון (כרטיסי כלים), מאגרי פעולות, כללים מורכבים ("X חצי שעה אחרי Y"), רוט ופתקים, המלצות API למובידוס, סדר יישום. המקורות: `research/tools-understanding-automation.md` |
| `references/research/hebrew-embedders.md` | (14.12.2026) מודל קל להשוואת משפטים בעברית: ציוני עברית מ-MTEB (`scripts/research/mteb_he.py`), מועמדים, ומה נשאר למדוד (צריך Hugging Face) |
| `references/research/*.md` | הרשימות המפורטות של המחקר עם המקורות: `offline-voice-stack`, `skills-intents-architectures`, `on-device-llm-tool-calling`, `android-automation-interop`, `android-assistant-platform-apis` (גדולים - לחפש בהם עם grep) |
| `references/project-files/` | העתק של התיקייה המשותפת של המשימות ב-Claude (כלל 10): המדידה של המסווג, Gemma v2 ו-DictaBERT-tiny (`ozer-llm/measure/README.md`), 30 הבקשות המורכבות, טיוטת הסקיל לעבודה מבחוץ; וב-`README.md` שם - מה לא נכנס למאגר ואיפה הוא |

## לשמור את הסקיל מעודכן
ב-`.claude/settings.json` מוגדר הוק (`.claude/hooks/skill_guard.py`) שמחייב את זה:
- **Stop** (סוף תור): אם יש commits ב-`ozer13/` אחרי העדכון האחרון של הסקיל, שינויים לא שמורים ב-`ozer13/` בלי שינוי בסקיל, עדכון סקיל שלא נשמר, או עדכון שנשמר ולא נדחף - התור לא נגמר, וההוק מסביר מה חסר. חוסם פעם אחת לכל עצירה (`stop_hook_active`), כדי לא להיתקע.
- **לפני `git push`**: דחייה אם הדחיפה כוללת commits שמשנים את `ozer13/` ואף commit שלא נדחף לא מעדכן את `.claude/skills/ozer13/`.
- ההוק לא משנה קבצים, וכל שגיאה בו (אין git, קלט לא צפוי) = לא חוסם. בשכפול בלי ענפים מרוחקים מקומיים (`refs/remotes` ריק) הוא לא בודק דחיפה.

**מה לכתוב**: מה שיחסוך זמן לסשן הבא - החלטות והסיבות להן, מלכודות ושגיאות שנפתרו, פקודות וכלים חדשים, התנהגות שהשתנתה ושהמשתמש מכיר, ו-`references/backlog.md` (להוריד מה שנעשה, להוסיף מה שהתגלה). **לא יומן שינויים** - זה כבר ב-git log. לתיקון קטן מספיקה שורה אמיתית ב-backlog (למשל ב"נעשה לאחרונה"). כשהסקיל מתארך: SKILL.md קצר (עד ~200 שורות), הפירוט ב-references.
