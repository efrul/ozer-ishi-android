# ניווט ומפות: מה כל אפליקציה מקבלת

הקוד: `core/DeviceSkills.navigate` (פירוק הבקשה), `core/NavApps` (הידע ובחירת האפליקציה), `core/Places.coords` (קואורדינטות לערים מוכרות), `ui/Actions.navIntent` (הקישורים). `Env.navApps()` = המותקנות: כל מה שמקבל `geo:`, ועוד Waze, Moovit ו-Google.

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
| כל אפליקציה אחרת | - | `geo:lat,lon?q=lat,lon(שם)` או `geo:0,0?q=שם` | לא | לא (בוחרים בתוך האפליקציה) | Android common intents |

## בחירת האפליקציה (`NavApps.choose`)
שם שנאמר ("וייז לחיפה", "תנווט עם אוסמנד") -> הקבועה בהגדרות (`NavApps.PREF`) אם היא יכולה להעביר את הבקשה -> לפי סוג הבקשה: תחבורה ציבורית - Moovit ואז Google; עם מוצא/ברגל/אופניים - Google ואז Moovit; אחרת Waze ואז Google -> כל מותקנת שיכולה -> הקבועה / Google / הראשונה (ואז הודעת מגבלה).

## חבילה חדשה
להוסיף ל-`KNOWN` (שם לתצוגה, שם להקראה, שמות בדיבור), ל-`<queries>` במניפסט, קישור ב-`Actions.navIntent` רק אחרי שנבדק בתיעוד/בקוד שלה, ובדיקה ב-`BrainTest`.

## מה עוד לא נעשה
- HERE WeGo: לפי התיעוד שלה, `https://share.here.com/r/<מוצא>/<יעד>?m=d` (מוצא `mylocation` או `lat,lon,שם`; m = d/w/pt...). לא מומש - לבדוק שוב בתיעוד לפני מימוש.
- Magic Earth, Sygic, Petal Maps - רק `geo:`. לחפש תיעוד רשמי של סכמת קישורים לפני שמבטיחים מוצא/אופן.
- ערים מוכרות בלבד מקבלות קואורדינטות (`Places.coords`); כתובת מלאה כמוצא נשארת טקסט.
