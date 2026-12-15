# ניווט ומפות: מה כל אפליקציה מקבלת

הקוד: `core/DeviceSkills.navigate` (פירוק הבקשה), `core/NavApps` (הידע ובחירת האפליקציה), `core/Places.coords` (קואורדינטות לערים מוכרות), `ui/Actions.navIntent` (הקישורים). `Env.navApps()` = המותקנות: כל מה שמקבל `geo:`, ועוד Waze, Moovit, Google ומובידוס.

## הלקח שעלה ביוקר
טענתי בטעות ש-"OsmAnd ודומותיה מקבלות רק יעד, והניווט יוצא מהמיקום הנוכחי". המשתמש תיקן: "זה לא נכון". OsmAnd ו-Organic Maps מקבלות גם מוצא ואופן נסיעה דרך קישורים משלהן. מכאן:
- **לא לטעון שום דבר על יכולת של אפליקציה בלי לבדוק בתיעוד או בקוד המקור שלה.**
- הודעות המגבלה (`NavApps.limits`) מנוסחות כמה ש**העוזר** לא מעביר ("ל-X אני מעביר רק את היעד"), לא כמה שהאפליקציה לא יודעת.
- המשתמש: "ה-OsmAnd וה-Organic Maps מספיק כרגע" - שאר האפליקציות נשארו עם `geo:` (ברשימת ההמשך).

## טבלה
| אפליקציה | חבילה | קישור | מוצא | אופן נסיעה | מקור |
|---|---|---|---|---|---|
| מפות Google | `com.google.android.apps.maps` | `https://www.google.com/maps/dir/?api=1&origin=&destination=&travelmode=` (עם מוצא/אופן); אחרת `google.navigation:q=&mode=d/w/b` | כן, טקסט | driving/walking/bicycling/transit | Maps URLs, Google |
| Waze | `com.waze` | `https://waze.com/ul?ll=lat,lon&navigate=yes` או `?q=...&navigate=yes` | לא | רק רכב | Waze deep links |
| Moovit | `com.tranzmate` | `moovit://directions?dest_lat=&dest_lon=&dest_name=&orig_lat=&orig_lon=&orig_name=` | כן, בקואורדינטות | תחבורה ציבורית/הליכה | moovit.com/developers/deeplinking |
| OsmAnd | `net.osmand`, `net.osmand.plus` | `osmand.api://navigate?dest_lat=&dest_lon=&dest_name=[&start_lat=&start_lon=&start_name=]&profile=car/pedestrian/bicycle/public_transport`; בלי קואורדינטות ליעד: `osmand.api://navigate_search?dest_search_query=&search_lat=&search_lon=&show_search_results=true` (search_lat/lon חובה) | כן, בקואורדינטות (עיר מוכרת) | כן (פרופיל; תחבורה ציבורית צריכה פרופיל מופעל) | `ExternalApiHelper.java` במאגר OsmAnd - פתוח לכל אפליקציה |
| Organic Maps | `app.organicmaps` | `om://route?sll=lat,lon&saddr=&dll=lat,lon&daddr=&type=vehicle/pedestrian/bicycle/transit` - חמשתם חובה ובסדר הזה | כן, בקואורדינטות; גם היעד חייב קואורדינטות | כן | `libs/map/mwm_url.cpp` במאגר Organic Maps |
| מובידוס | `ari.moovidos.com` | `moovidos://route?from=&to=` - מקום: `stop:2186`, `31.77,35.21` או טקסט (מקודד); בלי `from` - מהמיקום; גם `time`, `date`, `arrive_by=1` | כן | רק תחבורה ציבורית | `INTENT_API.md` של מובידוס, §2 |
| כל אפליקציה אחרת | - | `geo:lat,lon?q=lat,lon(שם)` או `geo:0,0?q=שם` | לא | לא (בוחרים בתוך האפליקציה) | Android common intents |

## בחירת האפליקציה (`NavApps.choose`)
שם שנאמר ("וייז לחיפה", "תנווט עם אוסמנד") -> הקבועה בהגדרות (`NavApps.PREF`) אם היא יכולה להעביר את הבקשה -> לפי סוג הבקשה: תחבורה ציבורית - מובידוס, Moovit ואז Google; עם מוצא/ברגל/אופניים - Google ואז Moovit; אחרת Waze ואז Google -> כל מותקנת שיכולה -> הקבועה / Google / הראשונה (ואז הודעת מגבלה).

## חבילה חדשה
להוסיף ל-`KNOWN` (שם לתצוגה, שם להקראה, שמות בדיבור), ל-`<queries>` במניפסט, קישור ב-`Actions.navIntent` רק אחרי שנבדק בתיעוד/בקוד שלה, ובדיקה ב-`BrainTest`.

## מה עוד לא נעשה
- HERE WeGo: לפי התיעוד שלה, `https://share.here.com/r/<מוצא>/<יעד>?m=d` (מוצא `mylocation` או `lat,lon,שם`; m = d/w/pt...). לא מומש - לבדוק שוב בתיעוד לפני מימוש.
- Magic Earth, Sygic, Petal Maps - רק `geo:`. לחפש תיעוד רשמי של סכמת קישורים לפני שמבטיחים מוצא/אופן.
- ערים מוכרות בלבד מקבלות קואורדינטות (`Places.coords`); כתובת מלאה כמוצא נשארת טקסט.

## מובידוס: שאילתות, לא רק ניווט
המקור: `INTENT_API.md` (גרסה 1) שהמשתמש העלה ב-13.12.2026 - לא נמצא במאגר הזה. מובידוס היא אפליקציית תחבורה ציבורית שעובדת בלי אינטרנט; הזמנים מהלוח המתוכנן ("אין במובידוס זמן-אמת" - כתוב שם). אצלנו: `nlu/Moovidos.kt` (השאילתות, הקישורים וקריאת התשובות), `sys/MoovidosBridge.java` (השליחה), `core/TransitSkills.kt` (התשובות בעברית), `FakeMoovidos` בבדיקות.

- **שליחה**: `Intent("ari.moovidos.com.action.QUERY")`, חבילה `ari.moovidos.com`, extra `query` (JSON), extra `reply` (PendingIntent; FLAG_MUTABLE מאנדרואיד 12). התשובה חוזרת ב-extra `result` (JSON) של ה-Intent שב-PendingIntent. ה-Activity של מובידוס שקופה.
- **אישור**: בשאילתה הראשונה מובידוס שואלת את המשתמש; ההחלטה נזכרת, ומבטלים אותה במובידוס: הגדרות ← כללי ← "אפליקציות מחוברות". סגירת החלון בלי בחירה = `denied` שלא נזכר.
- **מכסה**: 30 שאילתות בדקה, 600 ביום לכל אפליקציה. עד 30 פריטים ברשימות, עד 10 יציאות לכל כיוון, עד 8 מסלולים.
- **שגיאות** (`error`): `bad_request`, `denied`, `rate_limited`, `not_ready` (מובידוס לא הופעלה או אין בה נתונים), `not_found`, `from_not_found`, `to_not_found`, `internal`.
- **סוגים**: `info`; `search` (`q`, `tab`: all/lines/places, `limit`); `resolve` (טקסט -> מקום); `stop` (`code`, `departures`, `time`, `date`); `line` (`line` + `agency_id`, או `ref`); `line_stops` (`variant_id`); `schedule` (`variant_id`, `stop_code`, `date`); `nearby` (`lat`, `lon`, `limit`); `route` (`from`/`to`: `{"stop":"2186"}`, קואורדינטות או טקסט; `time`, `arrive_by`, `limit`); `dial` (`code`, `line`) -> `number` כמו `033090300,12186#71#` (בתחנות רכבת `number` ו-`uri` הם null).
- **זמנים**: `"HH:MM"` (24 שעות) ו-`in_minutes`; תאריך `YYYYMMDD`; יום השירות מתחיל ב-04:00.
- **מסכים** (`ACTION_VIEW`, בלי אישור): `moovidos://stop/<קוד>`, `line/<קו>?agency_id=`, `line?ref=`, `line_stops?variant_id=&stop=`, `route?from=&to=&time=&date=&arrive_by=1`, `search?q=`, `nearby?lat=&lon=&name=`.
- **מובידוס מקבלת גם קישורי ניווט** (`geo:`, `google.navigation:`, Waze) - ולכן היא יכולה להופיע בבורר של אנדרואיד גם בלי שבחרנו בה.
- **לא נבדק בטלפון**: חלון האישור מעל החלון המהיר, זמני התגובה, ומה קורה כשמובידוס לא הופעלה.
- **שמות תחנות ומקומות** (`TransitNames.kt`, ענף `claude/ozer-bugs-transit`, 15.12.2026): מה שהמשתמש אמר מושווה לשמות שמובידוס החזירה לפי "מפתח צליל" (בלי א/ה/ע/י, כ=ק=ח, ט=ת, ס=ש=צ=ז, ב=ו) ומרחק עריכה, כך ששם תחנה שההכתבה שיבשה בו אות או שתיים עדיין מתאים. סף: 0.85 טוב, 0.6 מינימום; שתי תחנות שונות קרובות - שאלה "לאיזו תחנה?". תחנה שלא נמצאה - "לא מצאתי תחנה בשם..." עם כפתור חיפוש. "קו N בתחנה X" / "קו N <קוד>" = יציאות; "מ-X ל-Y" ו"בין X ל-Y" = מסלול, גם כשהקידומת דבוקה ("לב" + שם המקום).
- **הנחה שלא נבדקה**: שחיפוש `search` של מובידוס מוצא שם רק כשכל מילה שנאמרה היא התחלה של מילה בשם (כך מתנהג `FakeMoovidos`, לפי היומן: שם שנקצצה ממנו האות הראשונה לא נמצא). לכן `findStop` מחפש גם בלי קידומות ובשתי המילים הארוכות. לבדוק בקוד או בתיעוד של מובידוס אם יתאפשר.
