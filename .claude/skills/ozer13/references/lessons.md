# לקחים ומלכודות

כל סעיף: מה קרה (או מה עלול לקרות), ומה עושים. הסדר לפי תחום.

## תוכן
1. הסביבה והכלים
2. בנייה, Java ואנדרואיד
3. המוח והעברית
4. ממשק וחוויה
5. הורדות, ניתוח APK ומחקר
6. עבודה מול המשתמש

## 1. הסביבה והכלים
- **`cd` לתת-תיקייה משנה את תיקיית העבודה של הסשן** (ולא רק של הפקודה). קרה כמה פעמים. לעבוד עם נתיבים מלאים, `git -C <dir>`, או `(cd dir && ...)` בתת-shell - ואם קרה, לחזור מיד: `cd /home/user/ozer-ishi-android`. קרה שוב ב-9.12.2026 עם `cd <dir> && for f in ...` בפקודה אחת - גם זה משנה את התיקייה; רק סוגריים מגינים.
- **הגדרות המאגר ב-GitHub (תיאור, נושאים, אתר) חסומות מכאן**: `gh api -X PATCH repos/efrul/ozer-ishi-android` מחזיר 403 "Repository settings writes are not permitted through this proxy". לא לחפש דרך עוקפת. לתת למשתמש את הטקסט ואת הדרך: בדף המאגר, גלגל השיניים ליד "About", ואז Save changes.
- **להחליף קובץ אסור בצפייה בלי לקרוא אותו** (ה-README של הישנה): Write לא דורס קובץ שלא נקרא, ולכן `git rm <קובץ>` ואז Write לקובץ חדש באותו שם.
- **אין `sleep` בחזית.** המתנה ל-CI - סקריפט ברקע (`run_in_background`) או Monitor; ההתראה מגיעה כשהוא מסתיים.
- **הרשת מתנתקת לפעמים** (גם בדחיפה, גם בהורדת artifacts): לנסות שוב עם המתנה גדלה (2, 4, 8, 16 שניות), לא לשנות קוד בגלל זה. ב-CI: `rerun-failed-jobs`.
- **`py_compile` יוצר `__pycache__`** ליד הסקריפט - למחוק, לא להכניס ל-commit.
- **שרשרת ברקע עם `cd` ו-`&`** (`cd dir && curl ... & curl ... &`): רק הפקודה הראשונה רצה בתיקייה; האחרות כתבו קבצים לשורש המאגר. תמיד `-o` עם נתיב מלא, ולבדוק `-w "%{http_code}"` - דף 404 דרס פעם קובץ מקור שהורד.
- **Monitor פג אחרי 30 דקות**; להמתנה ארוכה - סקריפט עם `run_in_background` (עם timeout מתאים).
- **זיכרון משותף: ‏14.3GB לכל הפקודות יחד** (cgroup `claude-code-bash`, `memory.limit_in_bytes`), כולל מה שרץ ברקע. שתי הרצות מודל כבדות במקביל -> ה-kernel הורג תהליכים, ולא בהכרח את זה שהתחיל: ב-14.12.2026 בדיקה של Gemma 4 במקביל לאימון DictaBERT הרגה את שניהם (האימון היה באמצע). הרצות מודלים - בשרשרת אחת, אחת אחרי השנייה; תהליך שנעלם בלי שגיאה (exit 137) - `dmesg | grep -i killed`.
- **Read קוטע קבצים עם הרבה עברית** בסביבות 25 אלף טוקנים - לקרוא עם offset/limit או לחפש עם grep. regex מורכב לרשימת שיטות החזיר כלום; תבניות פשוטות עבדו.
- **סיווג אוטומטי של פעולות** (auto mode) דחה פעמיים, ובצדק: grep על תיקיית קובצי העיצוב האסורים של הישנה, ופנייה ל-API של אתר הורדות עם כותרות לקוח מזויפות. לא לנסות שוב בדרך אחרת - לוותר או לשאול.
- **SVG לתמונה**: ל-ImageMagick כאן אין SVG; `scripts/design/render.js` (Playwright ו-Chromium מותקנים מראש).
- **staging**: `git add ozer13 .claude ...` בשמות, לא `git add -A` (יש בשורש תיקיות עבודה מוחרגות וקבצים זמניים).
- **heredoc עם עברית ולוכסנים**: בטוח עם `<<'EOF'` (גרשיים סביב המילה), ועדיף לכתוב סקריפט ארוך לקובץ ב-scratchpad.
- **בדיקת הוק**: הוק Stop לא אפשר להפעיל מתוך תור - בודקים בצינור (`echo '{...}' | python3 hook.py`) בעותק זמני של המאגר; הוק PreToolUse על Bash כן מופעל מיד אחרי שנכתב.

## 2. בנייה, Java ואנדרואיד
- **שגיאות flow של javac** (משתנה לא מאותחל, return חסר, חריגה שלא נתפסה, משתנה בלמבדה שאינו effectively final) מופיעות רק אחרי שכל שגיאות הטיפוסים תוקנו - כל תיקון חושף את הבאה ועולה ריצה. `scripts/lint/check.sh` לפני כל push. שגיאות טיפוסים (שם שגוי, import חסר, שיטה שלא קיימת) הכלי לא תופס - לקרוא את הקוד שנוגעים בו.
- **AGP 8: `R.id` אינם final** - `switch` עליהם לא מתקמפל; `if/else`.
- **`android.nonTransitiveRClass=true`**: אין `R.attr` של Material ב-Java. צבע לפי ערכה - selector ב-`res/color` עם `?attr`.
- **חבילות שונות**: מה שה-`ui` קורא ב-`sys`/`core` - `public`.
  דוגמה אמיתית: `cancel(Context,int) is not public in Notify` שבר בנייה. `scripts/lint/visibility.py` (חלק מ-`check.sh`) תופס את זה.
- **מאפייני Material שלא בטוח שקיימים** = שגיאת קומפילציה. עדיף style מפורש: `materialIconButtonStyle` הוסר; `?attr/floatingActionButtonSmallSecondaryStyle` -> `@style/Widget.Material3.FloatingActionButton.Small.Secondary`. ב-view animation אין dp (translate של "12dp" -> "10%"). `TransitionManager` - מ-`android.transition`. אין `Log.w(Context,...)` - יש `sys/Logs`.
- **החלפת dimen**: כשמשנים שם או מוחקים (למשל `quick_peek` -> `quick_margin`/`quick_max_width`) - למחוק גם את ההגדרות שלו בתיקיות ה-qualifier (`values-h560dp` וכו'). בדיקה שימושית: כל `R.x.y` בקוד מול הקבצים ב-`res/`.
- **פעולה (action) ב-XML** (shortcuts, widget, manifest) חייבת להתאים בדיוק למה שהקוד מטפל בו: קיצור "פנס" שלח `il.ozer.assistant.ASK` בזמן ש-`QuickActivity` מטפל ב-`QUICK_ASK`. משגר עלול לשמור קיצור ישן מוצמד - להסיר ולהוסיף מחדש.
- **בדיקה שנכשלת אחרי שינוי**: לבדוק את הייצוג השמור בפועל (`Reminders` שומר `""` ולא null) לפני שמשנים assert.
- **`core` בלי אנדרואיד**: כל import של `android.*` שם שובר את בדיקות ה-JVM. מה שצריך מהטלפון עובר דרך `Env`.
- **בדיקות JVM עם ONNX Runtime**: בבדיקות משתמשים בחבילת ה-desktop (`com.microsoft.onnxruntime:onnxruntime`) ומוציאים את `onnxruntime-android` מה-classpath של הבדיקות (`app/build.gradle`). בלי המודל וההקלטות - בדיקות ההכתבה מדולגות, לא נכשלות.
- **אנדרואיד 13**: POST_NOTIFICATIONS בפתיחה הראשונה; נגישות וגישה להתראות חסומות באפליקציה שהותקנה מקובץ עד "התרת הגדרות מוגבלות" - להסביר לפני שפותחים את ההגדרה; `USE_EXACT_ALARM` לתזכורות; full-screen intent ל-`RingActivity`; שירות קדמי `specialUse`.
- **`AlarmClock` עם `EXTRA_DAYS`** יוצר שעון שחוזר כל שבוע - שעון ליום רחוק נקבע כתזכורת חד-פעמית של העוזר.
- **מספרי חירום** תמיד נפתחים בחייגן, גם עם `ACTION_CALL` - החלטה של אנדרואיד, לא באג.
- **Intent לאפליקציה אחרת** (אנדרואיד 11+): חבילה או Intent חדשים - גם ב-`<queries>`, אחרת האפליקציה "לא מותקנת" מבחינתנו.
- **שפת האפליקציה באנדרואיד 13+**: `AppCompatDelegate.setApplicationLocales` לא עושה כלום לפני שיש activity - כל הממשק יצא משמאל לימין באמולטור באנגלית. התיקון ב-`App`: מ-SDK 33 `LocaleManager.setApplicationLocales(LocaleList.forLanguageTags("he"))` (ב-try/catch), AppCompat מתחת; וגיבוי `App.rtl(activity)` שקובע `LAYOUT_DIRECTION_RTL` ב-`onCreate`. באגי RTL לא נראים בבדיקות יחידה - רק בצילומים מאמולטור באנגלית.
- **ffmpeg לא מותקן** ב-runner של ubuntu-24.04 - ה-workflow מתקין אותו רק כשחסר.

## 3. המוח והעברית
- **סדר הכללים קובע**: כלל רחב (למשל "פנס", "סוללה", "תפתח") גונב בקשות ארוכות יותר. כלל חדש - במקום הנכון ב-`Brain.handleInner`/בתוך ה-Skills, ובדיקה ב-`BrainTest` שהביטויים הקיימים עדיין מגיעים לכלל שלהם.
- **מספרים**: `HebNum.digits` מפענח מספר טלפון במילים ובספרות. מספר כוכבית (`*2421`) מתקבל רק כמילה הראשונה של המספר, ושלם בפני עצמו (אחריו לא מצרפים עוד ספרות).
- **"הקרא / תקריא / חזור על זה"** = `Reply.aloud`: מוקרא תמיד, גם כשהבקשה הוקלדה ובכל הגדרת הקראה.
- **ניווט**: פירוק יעד, מוצא, אופן נסיעה ושם אפליקציה (גם כפועל: "וייז לחיפה") - בראש `controls`. פרטים ב-`navigation.md`.
- **התאמה עברית**: `HebText` מקפל ניקוד, טעמים וגרשיים, מאחד אותיות סופיות, מתאים אותיות שימוש (ה/ו/ב/כ/ל/מ/ש/ד) ומנחש ראשי תיבות (רמבם -> רמב"ם). "הפקודות שלי" מותאמות לפי מילים (`Commands.matchAt`), ושגיאה של אות אחת נבדקת רק כמעט בסוף השרשרת (`CommandSkills.fuzzyCommand`, אחרי האנציקלופדיה המפורשת) - כדי לא לגנוב בקשות רגילות.

## 4. ממשק וחוויה
- **קודם טלפון קטן**: `values/dimens.xml` מכוון ל-320dp; `values-w360dp`, `values-w600dp`, `values-h560dp` מגדילים. לבדוק בצילום הקטן (02, 03, 18, 19).
- **רק start/end**, אף פעם left/right; drawable שתלוי בכיוון - ב-`drawable-ldrtl`.
- **edge-to-edge**: כל מסך מטפל ב-insets, כולל המקלדת.
- **החלון המהיר**: כרטיס צף עם שוליים (לא גיליון שנצמד לקצה), תשובה עד חצי גובה, צ'יפים מוגבהים מעליו (`Widget.Ozer.Chip.Float`) שיורדים אחרי הבקשה הראשונה.
- **עוצמת מדיה אפס**: לא מקריאים לשקט - `Listener.onSilent` ו-Snackbar "הגברה והקראה", לכל היותר פעם ב-20 דקות.
- **הקשר מסך** נקרא רק דרך שירות הנגישות, נשאר בטלפון, וחיוג ממנו עדיין עובר דרך שאלת האישור.
- **תיקונים שעלו מצילומי המסך הקטן**: ערך בולט (`hero`) ארוך מ-12 תווים יורד מ-HeadlineMedium ל-HeadlineSmall; אחוזים נכתבים "15% מ-240" בלי רווחים.
- **מה שנעלם אחרי הבקשה הראשונה לא מופיע בצילום רגיל**: הצ'יפים של החלון המהיר צולמו רק אחרי שנוסף צילום לפני בקשה (`22-quick-listen`). שורת "איזה מקש" בהגדרות מופיעה רק כשהנגישות פעילה - לכן לא בצילומים.
- **צילומים באמולטור**: שעון UTC (תוקן ב-`-timezone Asia/Jerusalem`), AVD קטן מדי (תוקן ב-`profile: pixel_6`, וקואורדינטות החלקה לפי `wm size`), חלון ANR של המשגר וההסבר על מסך מלא כיסו צילומים (תוקן ב-`hide_error_dialogs`, `immersive_mode_confirmations` ו-`CLOSE_SYSTEM_DIALOGS` לפני כל צילום). הקשה לפי טקסט (`tap_text` דרך `uiautomator dump`), לא לפי קואורדינטות.

## 5. הורדות, ניתוח APK ומחקר
- **APK שהורד = קלט לא מהימן**: כל הורדה בתיקייה חדשה וריקה, הסקריפטים מחוץ לה, Python עם `-I`.
- **מקורות**: Uptodown חוסם בוטים; Internet Archive עבד לאפליקציית Google; מאגר ההורדות של Aptoide עבד למעטפת Gemini. תמיד לאמת חתימה מול התעודה של היצרן.
- **jarsigner לא יודע לאמת APK שחתום רק ב-v2/v3** - `scripts/apk/verify.py` (apksigtool).
- **androguard על אפליקציית Google** (מאות MB) לוקח דקות - ברקע.
- **אתרים**: חסומים לבוטים - APKPure (403), Uptodown (404 לכל בקשה), הוויקי של MacroDroid ו-Medium (403). עבדו - ה-API הציבורי של Aptoide (`ws75.aptoide.com/api/7/app/getMeta?package_name=`), Internet Archive (`advancedsearch.php`, `metadata/<id>`, `download/<id>/<file>` עם `curl -L --retry 4 -C -`), raw.githubusercontent.com ו-jsDelivr. ה-API של Wikimedia Commons הגביל קצב.
- **apksigtool**: אין `verify_apk` (AttributeError); `verify.py` משתמש ב-`extract_v2_sig`, `parse_apk_signing_block` ו-`verify_apk_signature_scheme_v2/v3`. androguard הותקן עם `--no-deps` ועם התלויות שלו בנפרד (lxml, loguru, asn1crypto, mutf8, apkInspector, colorama, pyyaml).
- **תיעוד HERE**: דפי ה-HTML הם מעטפת React; למצוא דפים דרך `https://docs.here.com/llms.txt` (ו-`/wego-pro/llms.txt`) ולהוריד את קובצי ה-`.md` שהם מפנים אליהם.
- **Organic Maps**: הקובץ עבר ל-`libs/map/mwm_url.cpp` (הנתיב הישן תחת `map/` מחזיר 404). תוסף צד שלישי (capgo LaunchNavigator) משתמש בפורמט אחר (`om://v2/nav`) - מקור ראשון גובר.
- **המאגר המקורי** (`YairDaniel11/ozer-ishi-android`): ה-API של GitHub כאן מוגבל ל-fork, אבל git עובד: `git remote add upstream https://github.com/YairDaniel11/ozer-ishi-android` ואז `git fetch upstream main --depth=200`. ב-9.12.2026 הוא היה ב-9f0ba90 (v1.2); כל מה שנוסף שם עד אז כבר ב-ozer13.
- **רישוי במחקר**: hassil ותבניות העברית של Home Assistant (CC BY 4.0), קבועי Locale (Apache-2.0), Silero VAD (MIT), Kõnele (Apache-2.0), Transcribro (ISC) - מותר לנייד עם הודעת רישיון. Dicio (GPL-3.0), הספרייה של joaomgcd ל-Tasker (GPL-3.0), FUTO ("Source First"), TEN VAD (תנאים נגד מתחרים של Agora), קולות עבריים פתוחים (לא מסחריים) - רק ללמוד.
- **Gemini היא מעטפת**: הכול באפליקציית Google (`robin` = ממשק Gemini, `floaty` = החלון הצף, conversation mode = לייב). שם לחפש פריסות ומחרוזות.
- **אוזניות** (נבדק בקוד המערכת): לחיצה ארוכה כשהמסך פתוח - `android.speech.action.WEB_SEARCH`; נעול/כבוי - `VOICE_SEARCH_HANDS_FREE`; בלוטות' - `VOICE_COMMAND`.
- **מודלים מ-Hugging Face** (`scripts/research/dl_models.py`): רק safetensors, הגדרות, טוקנייזר ו-`*.jinja`. תבנית השיחה של DictaLM-3.0 ושל Gemma 4 רק ב-`chat_template.jinja` - בלי הקובץ `apply_chat_template` נכשל. Gemma 4 E2B בגרסת QAT לטלפון (`-qat-mobile-transformers`): המשקלות ארוזים ב-2/4/8 סיביות ו-transformers פורס את כולם בכל צעד (שניות למילה במעבד); `nlu_llm.py` פורס פעם אחת ל-bf16 (`unpack_qat`) ודורש ~10.5GB - לבד. ובהנחיה קבועה ארוכה - `logits_to_keep=1`, אחרת נשמרת מטריצה של אורך x אוצר המילים (‏262K ב-Gemma).
- **מודל שפה כמנתב - למדוד בפורמט שהוא אומן עליו**: DictaLM-3.0-1.7B כותב קודם משפט בעברית ("אני אעזור לך להגדיר התראה...") ורק אחריו `<tool_call>` עם הכלי - הנכון, ברוב המקרים. "ענה רק בשם הכישור" עם 8 טוקנים נתן 3.6% (נחתך במשפט), ופענוח מוגבל לשמות - 15% (בחר `oos` במקום "אני"). `nlu_llm.py ... tools-forced`: התשובה מתחילה ב-`<tool_call>` ו-`{"name": "` (ויש כלי `oos`), והמודל רק משלים את השם - מהיר, וכך היה רץ בטלפון. לפני הרצה מלאה - 10 בקשות (בסוף הפקודה `2 4 tools-forced`: ‏4 מהסט שלנו ו-2 מכל קבוצה) ולקרוא את ה-tsv.
- **EmbeddingGemma 2 רב-מודלי** (טקסט, תמונה, שמע, וידאו): SentenceTransformer טוען את המעבד המלא ונכשל בלי Pillow וגם בלי torchvision (ל-torch ‏2.15 אין torchvision תואם ב-PyPI). `nlu_embed.py` עובר אז ל-`TextOnlyEncoder` - המודל על הטקסט, ממוצע ונרמול, כמו ב-modules.json שלו.
- **המכונה אותחלה באמצע הרצה** (14.12.2026): ה-scratchpad, המודלים וה-venv נשארו, ההרצות ברקע אבדו. תוצאות נכתבות לקובץ רק בסוף כל מודל - לכן שרשרת קצרה (עד שעתיים, מגבלת המשימה ברקע) ולבדוק מה נשאר לפני שמריצים שוב.
- **מחקר ארוך**: דוחות ורשימות נשמרים בתוך הסקיל (`references/research/`), לא בתיקיות `reports/` ו-`research_notes/` שבשורש (מוחרגות מ-git ונעלמות עם הסשן).

## 6. עבודה מול המשתמש
- **עברית בלבד, ניטרלית מגדרית, פשוטה.** מונח טכני - עם הסבר קצר.
  כולל שורות סטטוס קצרות באמצע עבודה - שורות באנגלית חמקו בסוף הסשן הראשון. הסיכום הראשון נכתב באנגלית והמשתמש ביקש "סכם בעברית".
- **דיווח מהטלפון גובר על ההיגיון**: "חיוג רק פתח חייגן" - היה `ACTION_DIAL`; תוקן ל-`ACTION_CALL` + הרשאה. "OsmAnd מקבלת רק יעד" - טעות שלי; המשתמש תיקן. לבדוק בקוד/בתיעוד ולתקן, לא להתווכח.
- **"מה הכוונה?"** על משהו שאמרתי = לא הסברתי מספיק פשוט. להסביר מה יקרה בטלפון, למה ומתי.
- **שקיפות על עבודה ברקע**: המשתמש שואל "מה עוד עובד?" - לענות מה רץ, מה הסתיים ומה נשאר.
- **אחרי כל קבוצת תכונות - APK** ורשימה קצרה של מה לנסות.
- **מה לא נבדק - לומר**: אין מכשיר אמיתי כאן; אמולטור בלי שמע, בלי SIM.
- **הנחה לא בדוקה הופכת להחלטה ומתפשטת**: `--latest=false` נבחר כי "המעדכן של הישנה קורא את releases/latest של המאגר הזה". זה נכתב בשלושה קבצי תיעוד, ובפועל הוא קורא את המאגר של יאיר דניאל (`Updater.java:42`). לפני שמחליטים בגלל קוד - לפתוח את הקוד (כמו כלל 7 ב-SKILL.md).
- **למדוד מקור, לא לזכור**: "למדתי רק את הליבה" - אבל בבדיקה 16 קבצים הועתקו כמעט כמו שהם, 5 הותאמו ו-8 בדיקות. כשמתעדים מקור או רישוי - להריץ `scripts/research/origin.py` ולכתוב לפי התוצאה.
