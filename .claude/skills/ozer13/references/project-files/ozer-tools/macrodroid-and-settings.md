# הגדרות המכשיר והפעולות של MacroDroid

המשך ל-`missing-tools.md`, 16.12.2026, אחרי הבקשה לבדוק את כל הגדרות המכשיר ואת כל הפעולות של MacroDroid. קריאה והשוואה בלבד: שום קוד באפליקציה לא שונה, שום דבר לא הותקן, ושום דבר לא נבדק בטלפון.

## בקצרה

- **MacroDroid היא ספריית הפעולות הגדולה ביותר שהעוזר כבר מחובר אליה.** ברשימה הרשמית יש 160 פעולות, ועוד 6 פעולות בקרה (תנאי, לולאה). העוזר מפעיל כל מאקרו בשמו, מעביר לו את המילים שנאמרו ומקבל ממנו תשובה. לכן כל פעולה ברשימה זמינה כבר היום, בתנאי שנבנה לה מאקרו.
- **קובץ כלים מוכן לייבוא:** `macrodroid-tools.json` הופך 33 מהפעולות לכלים של העוזר (פרק 5). ב-MacroDroid צריך לבנות פעם אחת מאקרו אחד שמקבל את הקודים. שלד מוכן שלו, שלא נוסה, נמצא ב-`ozer-kelim.macro` (פרק 6).
- **מה שזה לא נותן:** העוזר לא מכיר את הפעולות עצמן. כל יכולת דורשת מאקרו שנבנה ביד ב-MacroDroid, ועוד פקודה אישית או כרטיס כלי בעוזר.
- **הגדרות המכשיר מתחלקות לשלוש קבוצות:**
  1. מה שהעוזר משנה בעצמו היום: עוצמת קול, שקט ורטט, נא לא להפריע, בהירות, פנס, נעילת המסך.
  2. מה שאפליקציה רגילה רשאית לשנות והעוזר עוד לא משנה: כיבוי מסך אוטומטי, סיבוב מסך, בהירות אוטומטית, גודל גופן, צלצול. זה קוד קטן, עם הרשאה שכבר קיימת בעוזר.
  3. מה שאנדרואיד חוסם לאפליקציה רגילה: Wi-Fi, Bluetooth, נתונים ניידים, מצב טיסה, נקודה חמה, מיקום, NFC, חיסכון בסוללה, ערכה כהה. כאן העוזר רק פותח את המסך המתאים.
- **לקבוצה השלישית יש שתי דרכים:** מאקרו ב-MacroDroid (לרוב עם אפליקציית עזר, הרשאה שניתנת ממחשב או root), או ששירות הנגישות של העוזר ילחץ בעצמו על האריח בהגדרות המהירות. הדרך השנייה לא דורשת אפליקציה נוספת, אבל היא קוד חדש ולא נבדקה.

### סדר מוצע, לפי מה שנבחר

נבחרו: ניגון לפי שם, שינוי אירועים ביומן, שעון עולמי, וכל הגדרות המכשיר. מייל, מזג אוויר וחדשות לא נבחרו, ולכן ירדו מהרשימה.

| # | כלי | בקשות ב-MASSIVE | מה זה דורש |
|---|---|---|---|
| 1 | ניגון לפי שם: שיר, אמן, ז'אנר, רשימת השמעה, תחנה, פודקאסט | 715 ועוד 917 (9.9%) | כרטיס כלי לניסיון (הדוגמה ב-`missing-tools.md`, פרק 5); לדיוק, קוד קטן |
| 2 | שינוי אירועים ביומן: מחיקה והזזה | 426 (2.6%) | קוד; ההרשאה לכתיבה ביומן כבר קיימת |
| 3 | שעון עולמי והמרת אזורי זמן | כ-270 (1.6%) | קוד קטן וטבלת שמות ערים בעברית |
| 4 | הגדרות שאפליקציה רגילה רשאית לשנות (קבוצה 2) | אין מספר | קוד קטן; ההרשאה "שינוי הגדרות מערכת" כבר קיימת |
| 5 | הגדרות חסומות (קבוצה 3) | אין מספר | לחיצה על אריח דרך שירות הנגישות, או מאקרו לכל הגדרה |

ל-4 ול-5 אין מספר כי MASSIVE נאסף לעוזר ביתי: מכל הגדרות הטלפון יש בו רק עוצמת קול.

## 1. הגדרות המכשיר, אחת אחת

"בקוד של העוזר" = מה שאפליקציה רגילה רשאית לעשות באנדרואיד 13, בלי root ובלי מחשב. שמות הפעולות של MacroDroid באנגלית, כמו ברשימה שלה.

### 1.1 העוזר משנה בעצמו היום

| הגדרה | איך | הפעולה המקבילה ב-MacroDroid |
|---|---|---|
| עוצמת קול | ישירות | Volume Change, Volume Up/Down |
| שקט, רטט, רגיל | ישירות | Silent - Vibrate Off, Vibrate Enable/Disable |
| נא לא להפריע | ישירות, עם "גישה לנא לא להפריע" | Priority Mode / Do Not Disturb |
| בהירות המסך | ישירות, עם "שינוי הגדרות מערכת" | פעולת בהירות (לא ברשימה שנקראה) |
| פנס | ישירות | Torch On/Off |
| נעילת המסך, צילום מסך, תפריט הכיבוי | דרך שירות הנגישות "עוזר - קיצורים" | Screen On/Off, Take Screenshot, Reboot/Power Off |

### 1.2 אפשר בקוד של העוזר, ועוד לא קיים

כל אלה, חוץ מהטפט, נשענים על ההרשאה "שינוי הגדרות מערכת", שהעוזר כבר מבקש בשביל הבהירות. דף התיעוד של אנדרואיד לא נפתח מכאן, ולכן השורות האלה הן מהידע שלי ולא אומתו במקור.

| הגדרה | הפעולה המקבילה ב-MacroDroid |
|---|---|
| בהירות אוטומטית: להדליק ולכבות | אין ברשימה שנקראה |
| כיבוי מסך אוטומטי אחרי כמה זמן | Set Screen Timeout |
| סיבוב מסך אוטומטי | Force Screen Rotation |
| גודל גופן | Font Scale |
| צלצול וצליל התראה: בחירת קובץ | Ringtone Configure, Set Notification Sound |
| צלילי מגע ורטט בנגיעה | System Setting |
| טפט (בהרשאה אחרת, רגילה, שעוד לא קיימת בעוזר) | Set Wallpaper |

### 1.3 אנדרואיד חוסם לאפליקציה רגילה

| הגדרה | מה העוזר עושה היום | למה חסום | ב-MacroDroid, ומה זה דורש |
|---|---|---|---|
| Wi-Fi | אומר אם דלוק ולאיזו רשת מחובר, ופותח את חלונית האינטרנט | אומת: מאנדרואיד 10 אפליקציה לא יכולה להדליק או לכבות | Wifi Configure, עם אפליקציית העזר (אומת) |
| Bluetooth | אומר אם דלוק ולמה מחובר, ופותח את המסך | אומת: לאפליקציה שנבנתה לאנדרואיד 13 הפעולה תמיד נכשלת | Bluetooth Configure, עם אפליקציית העזר (אומת) |
| נקודה חמה | פותח את המסך | מהידע שלי | HotSpot On/Off, עם אפליקציית העזר (אומת) |
| מצב טיסה | פותח את המסך | מהידע שלי | Airplane Mode On/Off: root, או ש-MacroDroid יהיה העוזר הדיגיטלי של הטלפון (אומת). זה מתנגש עם העוזר, שהוא העוזר הדיגיטלי |
| נתונים ניידים | פותח את החלונית או את המסך | מהידע שלי | Mobile Data On/Off; הדרישה לא אומתה |
| מיקום (GPS) | פותח את המסך | מהידע שלי | GPS Enable/Disable, Location Mode; הדרישה לא אומתה |
| NFC | פותח את החלונית | מהידע שלי | NFC Enable/Disable; הדרישה לא אומתה |
| חיסכון בסוללה | פותח את המסך | מהידע שלי | Battery Saver; הדרישה לא אומתה |
| ערכה כהה של המכשיר | אין (העוזר משנה רק את הערכה של עצמו) | מהידע שלי | Dark Theme; הדרישה לא אומתה |
| מקלדת, עוזר דיגיטלי | פותח את המסך | מהידע שלי | Keyboard - Set Default, Set Digital Assistant; הדרישה לא אומתה |
| היפוך צבעים, מסך מלא, תצוגה תמידית, התראות קופצות | אין | מהידע שלי | Invert Colours, Immersive Mode, Ambient Display, Heads-up Enable/Disable; הדרישה לא אומתה |
| תאריך ושעה, שפה, אחסון, התראות לפי אפליקציה, נגישות, אפליקציות ברירת מחדל, הקראה | פותח את המסך | רובן הגדרות עם כמה שלבים, שאין להן מתג אחד | Secure Settings או UI Interaction; לא נבדק |

"מהידע שלי" כאן = לפי הזכור לי, ההגדרות האלה שמורות בטבלאות המוגנות של אנדרואיד, ורק אפליקציית מערכת, או אפליקציה שקיבלה הרשאה מיוחדת ממחשב (ADB), יכולה לכתוב בהן.

## 2. שלוש דרכים להגדרות החסומות

**א. לפתוח את המסך או החלונית.** זה מה שקיים היום. נשארת לחיצה אחת של המשתמש.

**ב. שהעוזר ילחץ בעצמו על האריח בהגדרות המהירות.** העוזר כבר פותח את ההגדרות המהירות דרך שירות הנגישות, ולשירות הזה כבר יש גישה לקרוא את המסך (כך עובד "מה כתוב על המסך"). מה שחסר הוא למצוא את האריח לפי השם שלו וללחוץ עליו. זו אותה שיטה כמו הפעולה UI Interaction של MacroDroid.
- היתרון: מנגנון אחד לכל האריחים, בלי אפליקציה נוספת, בלי מחשב ובלי root.
- החיסרון: שביר. שם האריח תלוי ביצרן ובשפה, האריח צריך להיות בין האריחים שמוצגים, ובאנדרואיד 12 ומעלה אריח האינטרנט פותח חלונית ולא מתג. חלק מהאריחים דורשים מסך לא נעול.
- זו הערכה שלי לפי הקוד והתיעוד. היא לא נוסתה.

**ג. מאקרו ב-MacroDroid.** מה שאומת בדפי ה-wiki של MacroDroid:
- באנדרואיד 13 ומטה אפליקציית העזר (Universal Helper) נותנת: Wi-Fi, Bluetooth, נקודה חמה, כיבוי המצלמה, Shell Script ו-System Setting. היא אפליקציה נפרדת שמתקינים מהאתר של MacroDroid, לא מחנות Play.
- באנדרואיד 14 ומעלה יש גרסה מצומצמת (Connectivity Helper) ל-Wi-Fi, Bluetooth ונקודה חמה בלבד; את הגרסה המלאה אפשר להתקין שם רק ממחשב.
- במכשירי Xiaomi עם אנדרואיד 14 ומעלה אי אפשר להדליק ולכבות Wi-Fi אוטומטית. בדף כתוב שאין דרך ידועה לעקוף.
- מצב טיסה: root, או MacroDroid כעוזר הדיגיטלי.
- "ADB hack" = הרשאה שניתנת פעם אחת ממחשב (WRITE_SECURE_SETTINGS). אילו פעולות בדיוק דורשות אותה, לא אומת: הדפים של הפעולות הבודדות חסומים לקריאה אוטומטית.

מאקרו אחד יכול לשרת כמה הגדרות: הוא מקבל ב-`text` מה נאמר ומסתעף לפיו. כך נראה כרטיס כלי שמפעיל מאקרו כזה ומחכה לתשובה. הוא נכתב לפי הפורמט ולא נוסה בטלפון:

```json
{"tools": [{
  "id": "wifi_macro",
  "name": "WiFi דרך מאקרו",
  "description": "מדליק או מכבה את ה-WiFi דרך מאקרו ב-MacroDroid",
  "examples": ["הדלק [את] הוויפי", "תדליק [את] הוויפי"],
  "run": {"macro": "הגדרות", "text": "wifi on"},
  "reply": "wait"
}]}
```

כלי מקובץ נבדק לפני הבקשות המובנות, ולכן כרטיס כזה יחליף את התשובה של היום ("פתחתי את ההגדרות, נשאר ללחוץ").

## 3. כל הפעולות של MacroDroid

המקור: דף Actions ב-wiki הרשמי של MacroDroid, כפי שנקרא ב-16.12.2026 מעותק שמור שתאריכו לא ידוע. 160 פעולות, מקובצות כאן לפי נושא (הקיבוץ שלי). המספר בסוגריים הוא מספר הפעולות בקבוצה. "מה העוזר כבר עושה בעצמו" = בלי MacroDroid.

| קבוצה | הפעולות | מה העוזר כבר עושה בעצמו | הערה |
|---|---|---|---|
| חיבורים ומיקום (14) | Airplane Mode On/Off, Autosync On/Off, Bluetooth Configure, Connectivity Check, HotSpot On/Off, Mobile Data On/Off, NFC Enable/Disable, USB Tethering, Wifi Configure, GPS Enable/Disable, Location Mode, Force Location Update, Set Location Update Rate, Sync Account | אומר אם ה-WiFi והבלוטות' דלוקים ולמה מחוברים; לכל השאר פותח את מסך ההגדרות | כאן ההבדל הגדול מול העוזר. Wi-Fi, Bluetooth ונקודה חמה דורשים את אפליקציית העזר של MacroDroid (אומת); מצב טיסה דורש root או ש-MacroDroid יהיה העוזר הדיגיטלי (אומת); השאר לא אומת |
| מסך ותצוגה (18) | Ambient Display, Car Mode, Dark Theme, Daydream/Screensaver On, Demo Mode, Dim Screen, Font Scale, Force Screen Rotation, Heads-up Enable/Disable, Immersive Mode, Invert Colours, Keep Device Awake, Notification LED Enable/Disable, Screen Block Touch, Screen On/Off, Set Screen Lock, Set Screen Timeout, Set Wallpaper | בהירות, נעילת המסך, פתיחת הגדרות התצוגה | פעולת בהירות קיימת ב-MacroDroid לפי תוצאות חיפוש, אבל לא הופיעה ברשימה שנקראה |
| קול, עוצמה ומדיה (14) | Control Media, Play/Stop Sound, Priority Mode / Do Not Disturb, Record Microphone, Ringtone Configure, Say Current Time, Set Notification Sound, Show Volume Popup, Silent - Vibrate Off, Speak Text, Speakerphone On/Off, Vibrate Enable/Disable, Volume Change, Volume Up/Down | עוצמה, שקט ורטט, נא לא להפריע, נגן / עצור / הבא, השעה, הקלטה, הקראה | רוב הקבוצה כבר קיים בעוזר; חסרים בו בחירת צלצול וצליל התראה ורמקול בשיחה |
| מכשיר ומערכת (12) | Battery Saver, Camera Enable/Disable, Get Light Level, Torch On/Off, Keyboard - Set Default, Reboot/Power Off, Secure Settings, Set Digital Assistant, Shell Script, System Setting, Take Picture, Take Screenshot | פנס, מצב הסוללה, צילום תמונה וסלפי, צילום מסך, תפריט הכיבוי | System Setting ו-Secure Settings הן הפעולות הכלליות: הן משנות ערך בטבלאות ההגדרות של אנדרואיד לפי שם. System Setting, Shell Script ו-Camera Disable דורשות את אפליקציית העזר (אומת); Secure Settings לא אומת |
| טלפון והודעות (13) | Answer Call, Call Reject, Clear Call Log, Contact Via App, Make Call, Notification Reply, Open Call Log, Send Email, Send SMS, Share Last Photo, Share Location, Share Text, WhatsApp Send | חיוג, SMS, הודעת וואטסאפ, מי התקשר, מענה להודעה מתוך התראה, הודעת חירום עם מיקום | חסרים בעוזר: מייל, מענה ודחייה של שיחה בקול |
| אפליקציות, קבצים ופעולות של אנדרואיד (20) | Alarm Clock, Android Shortcut, Android Wear, App Enable/Disable, Calendar - Add Event, Clear App Data, File Operation, Kill Application, Kill Background Processes, Launch and Press, Launch Application, Launch Home Screen, Launch Shortcut, Locale/Tasker Plugin, Open File, Open Last Photo, Open Website / HTTP GET, Send Intent, Voice Search, Write to File | פתיחת אפליקציה וקיצור דרך, שעון מעורר וטיימר, הוספת אירוע ליומן, מסך הבית; כרטיס כלי שולח Intent או פותח קישור | Send Intent ו-Locale/Tasker Plugin פותחות את MacroDroid לכל אפליקציה אחרת. בעוזר חסרים: סגירת אפליקציה, פתיחת התמונה האחרונה, פעולות על קבצים |
| רשת (4) | HTTP Request, HTTP Server, UDP Command, Translate Text | אין (העוזר עובד בלי רשת) | דרך מאקרו אפשר להביא תשובה מהרשת ולהחזיר אותה לעוזר, למשל מזג אוויר. זה שייך להחלטה הפתוחה "רשת או בלי" |
| התראות והודעות על המסך (9) | Animation Overlay, Clear Notifications, Configure App Notifications, Display Bubble Notification, Display Notification, Floating text, Notification Interaction, Popup Message, Restore Hidden Notifications | קריאת ההתראות, תזכורת כהתראה |  |
| קריאה ולחיצה על המסך (12) | Accessibility Service, Check pixel colour, Check Text In Screenshot, Check Text On Screen, Expand/Collapse Status Bar, Get Text From View Id, Press Back Button, Read Screen Contents, Read Screenshot Contents, Text from Image (OCR), Touch Screen, UI Interaction | חזור אחורה, פתיחת ההתראות וההגדרות המהירות, "מה כתוב על המסך" | UI Interaction ו-Touch Screen לוחצות על כפתורים של אפליקציות אחרות. לעוזר יש שירות נגישות עם אותה גישה למסך, אבל הוא עוד לא לוחץ |
| שאלה למשתמש (8) | Authenticate User, Clear MacroDroid Dialog, Confirm Next, Display Dialog, Keyboard Prompt, Option Dialog, Selection Dialog, Voice Input | העוזר שואל ומאשר בעצמו, בקול | לא נחוץ ככלי: השיחה מתנהלת בעוזר |
| נתונים וטקסט (10) | Array Manipulation, Clear Dictionary/Array Entry, Clear Variables, Clipboard Refresh, Delete Variable, Fill Clipboard, JavaScript Code, JSON Parse, Set Variable, Text Manipulation | "מה העתקתי" | אבני בניין בתוך מאקרו, לא כלים |
| MacroDroid עצמו (26) | Action Block, Cancel Macro Actions, Clear Log, Configure Quick Tile, Delete Macro, Disable MacroDroid, Empty Action, Enable/Disable Category, Enable/Disable Macro, Enable/Disable Trigger, Exit Action Block, Export Log, Export Macros, Floating Button Configure, Log Event, MacroDroid Drawer, MacroDroid Settings, Macro run, Open MacroDroid Log, Set Button Bar Image, Set MacroDroid Icon, Set MacroDroid Mode, Set MacroDroid Notification Text, Wait Before Next Action, Wait Until Trigger, Widget Button Modify | "הפעל מאקרו ..." מפעיל מאקרו בשמו | ניהול של MacroDroid, לא כלים |

בנוסף, 6 פעולות בקרה: If clause, If confirmed then, Repeat actions, Iterate Dictionary/Array, Break from loop, Continue loop.

## 4. MacroDroid כספריית כלים: מה זה אומר

- **מה כבר עובד:** "הפעל מאקרו ...", פקודה אישית שהפעולה שלה היא מאקרו, וכרטיס כלי עם `"run": {"macro": ...}`. המאקרו מקבל את שמו, את המילים שנאמרו וקוד לתשובה, ויכול להחזיר טקסט שהעוזר יקריא (תוך דקה).
- **מה חסר כדי שזו תהיה ספרייה של ממש:** היום צריך לבנות כל מאקרו ביד ולכתוב לו פקודה. אין בעוזר רשימה מוכנה של "מאקרו לכל הגדרה", ואין דרך שהעוזר ייצור מאקרו בעצמו. אם אפליקציה אחרת יכולה ליצור מאקרו ב-MacroDroid, לא נבדק.
- **כיוון אפשרי:** לפי המחקר הקודם במאגר (`report-tools.md`), בגרסה 6.3.6 של MacroDroid נוסף טריגר שהופך כל מאקרו לכלי עם שם, תיאור ופרמטרים. זה לא נבדק שוב כאן.
- **מה כדאי להשאיר ל-MacroDroid:** טריגרים שאין בעוזר (שעה, מקום, Bluetooth), פעולות רשת (HTTP Request), ולחיצות על מסכים של אפליקציות אחרות.
- **מה לא כדאי להעביר ל-MacroDroid:** מה שהעוזר כבר עושה בעצמו (קול, שיחות, הודעות, יומן, שעון), ומה שדורש ש-MacroDroid יהיה העוזר הדיגיטלי.
- MacroDroid היא אפליקציה סגורה ולא קוד פתוח, כך שאי אפשר לשלב את הקוד שלה בעוזר; אפשר רק להפעיל אותה. לפי הזכור לי, הגרסה החינמית מגבילה את מספר המאקרו; לא אומת.

## 5. קובץ כלים לייבוא: `macrodroid-tools.json`

הקובץ הופך 33 פעולות של MacroDroid לכלים של העוזר, בלי עדכון של האפליקציה. כל כלי שולח קוד קבוע אחד למאקרו אחד בשם "כלים".

**מה יש בו:** הדלקה וכיבוי של 13 הגדרות (Wi-Fi, Bluetooth, נתונים ניידים, מצב טיסה, נקודה חמה, מיקום, NFC, חיסכון בסוללה, ערכה כהה, סיבוב מסך, סנכרון, רמקול, מסך דלוק), כיבוי מסך אחרי מספר דקות, גופן גדול ורגיל, ניקוי התראות, מענה ודחייה של שיחה, וסגירת אפליקציות ברקע. נבחרו פעולות שהעוזר לא עושה בעצמו. פעולות פנימיות של MacroDroid (משתנים, יומן, תיבות שאלה) נשארו בחוץ.

**איך מייבאים:** פותחים את הקובץ עם העוזר ("פתח באמצעות" במנהל הקבצים, או שיתוף). העוזר מציג מה כל כלי יעשה ושואל אם להוסיף. ייבוא חוזר של קובץ באותו שם מחליף את הקודם.

**מה בונים פעם אחת ב-MacroDroid** (לפי ההוראות שבעוזר: הגדרות, "הפקודות שלי", "מאקרו דרואיד"):
1. מאקרו חדש עם הטריגר Intent Received והפעולה `il.ozer.assistant.MACRO`.
2. מהטריגר מגיעים `name` ו-`text`. המאקרו ממשיך רק כש-`name` הוא "כלים".
3. לכל קוד בטבלה, תנאי אחד: אם `text` שווה לקוד, להפעיל את הפעולה שלידו.
4. בקוד `timeout` מגיע אחריו מספר הדקות, למשל `timeout 5`.

אין חובה לבנות את כל הענפים. קוד שאין לו ענף לא עושה כלום, אבל העוזר עדיין יענה "ביקשתי ממאקרו דרואיד...", כי הוא לא יודע אם הפעולה הצליחה.

| מה מגיע ב-text | מה זה | הפעולה ב-MacroDroid | מה היא דורשת |
|---|---|---|---|
| `wifi on` / `wifi off` | WiFi | Wifi Configure | אפליקציית העזר (אומת) |
| `bluetooth on` / `bluetooth off` | בלוטות' | Bluetooth Configure | אפליקציית העזר (אומת) |
| `data on` / `data off` | נתונים ניידים | Mobile Data On/Off | לא אומת |
| `airplane on` / `airplane off` | מצב טיסה | Airplane Mode On/Off | root, או MacroDroid כעוזר הדיגיטלי (אומת) |
| `hotspot on` / `hotspot off` | נקודה חמה | HotSpot On/Off | אפליקציית העזר (אומת) |
| `location on` / `location off` | מיקום | GPS Enable/Disable | לא אומת |
| `nfc on` / `nfc off` | NFC | NFC Enable/Disable | לא אומת |
| `saver on` / `saver off` | חיסכון בסוללה | Battery Saver | לא אומת |
| `dark on` / `dark off` | ערכה כהה | Dark Theme | לא אומת |
| `rotate on` / `rotate off` | סיבוב מסך | Force Screen Rotation | לא אומת |
| `sync on` / `sync off` | סנכרון | Autosync On/Off | לא אומת |
| `speaker on` / `speaker off` | רמקול | Speakerphone On/Off | לא אומת |
| `awake on` / `awake off` | מסך דלוק | Keep Device Awake | לא אומת |
| `timeout <דקות>` | כיבוי מסך אוטומטי | Set Screen Timeout | לא אומת |
| `font big` / `font normal` | גודל גופן | Font Scale | לא אומת |
| `notifications clear` | ניקוי התראות | Clear Notifications | לא אומת |
| `call answer` | מענה לשיחה | Answer Call | לא אומת |
| `call reject` | דחיית שיחה | Call Reject | לא אומת |
| `apps kill` | סגירת אפליקציות ברקע | Kill Background Processes | לא אומת |

**מה נבדק:** הקובץ נטען בקוד של העוזר עצמו (`Tools.parse`), בלי שגיאות. כל 894 הניסוחים שבדוגמאות חוזרים לכלי הנכון (`Tools.match`), 30 משפטי בדיקה מתאימים לכלי הנכון, ו-23 בקשות מוכרות ("הדלק פנס", "מצב שקט", "כבה את המסך", "הגדרות WiFi") לא נתפסות על ידי הכלים. הבדיקה רצה על המחשב, עם `gen_cards.py`, `card-tests.tsv` ו-`CardCheck.java`.

**מה לא נבדק:** הייבוא בטלפון, השליחה ל-MacroDroid, והפעולות עצמן. הדרישות של כל פעולה ב-MacroDroid (העמודה האחרונה) אומתו רק בארבע השורות שמסומנות "אומת".

**מה משתנה אחרי הייבוא:** כלי מקובץ נבדק לפני הבקשות המובנות. לכן "הדלק את הוויפי" כבר לא יפתח את מסך ההגדרות אלא יישלח ל-MacroDroid. מי שרוצה רק חלק מהכלים יכול למחוק כרטיסים מהקובץ לפני הייבוא. "מחק את הכלי ..." בעוזר מוחק, אחרי אישור, את כל הקובץ שממנו הגיע הכלי.

**כדי שהכלים יגיעו מובנים עם האפליקציה**, בלי ייבוא של קובץ, צריך שינוי בקוד של העוזר. זו משימה נפרדת.

## 6. קובץ מאקרו לייבוא ל-MacroDroid: `ozer-kelim.macro`

הקובץ הוא שלד מוכן של המאקרו "כלים": 33 בלוקים של תנאי, אחד לכל קוד, וב-12 מהם כבר יש פעולה. הוא לא יובא ל-MacroDroid ולא נוסה.

**למה שלד ולא מאקרו מלא:** MacroDroid לא מפרסם את מבנה הקובץ. נמצאו שני מקורות פתוחים: מאקרו מיוצא ממרץ 2026 שמפורסם ברשת, ותיאור בקוד פתוח מאוקטובר 2020 (ruby-macrodroid). הראשון נותן את המעטפת, המשתנים והתנאים. השני נותן רק חלק מהפעולות. דוגמה עדכנית של הטריגר Intent Received לא נמצאה. מה שאין לו מקור נשאר ריק, כי אובייקט שגוי אחד יכול להכשיל את כל הייבוא.

**מה יש בקובץ:**
- משתנה מקומי `ozer_code` מסוג טקסט.
- 33 בלוקים של If. כל אחד בודק ש-`ozer_code` שווה לקוד אחד, ועליו הערה שאומרת איזו פעולה שייכת לו.
- 12 פעולות שמולאו: Wi-Fi, Bluetooth, מצב טיסה, נקודה חמה ומסך דלוק (הדלקה וכיבוי), מענה לשיחה ודחיית שיחה.
- 21 בלוקים ריקים, שבהם מוסיפים את הפעולה ביד.
- אין טריגר.

**מה עושים אחרי הייבוא:**
1. מוסיפים למאקרו טריגר Intent Received עם הפעולה `il.ozer.assistant.MACRO`. ב-extra בשם `name` הערך "כלים", ואת ה-extra בשם `text` שומרים במשתנה `ozer_code`. שמירה של extra במשתנה מופיעה בתיאור מ-2020; במסך של MacroDroid עצמו היא לא נבדקה.
2. עוברים על הבלוקים לפי הטבלה: בודקים את 12 הפעולות שמולאו, ומוסיפים פעולה ל-21 הריקים.
3. בבלוק של `timeout` התנאי הוא ביטוי רגולרי, `^timeout \d+$`. מספר הדקות נמצא ב-`ozer_code` אחרי המילה. התנאי הזה הוסק ולא נראה בדוגמה.

**אם MacroDroid דוחה את הקובץ:** יש גרסה שנייה, `ozer-kelim-empty.macro`, עם אותם 33 בלוקים ובלי אף פעולה. כל מה שבה בנוי לפי הקובץ המיוצא מ-2026.

| הקוד (התנאי בענף) | הפעולה ב-MacroDroid | מה לבחור בה | בקובץ |
|---|---|---|---|
| `wifi on` | Wifi Configure | הדלקה | מולא, לבדוק |
| `wifi off` | Wifi Configure | כיבוי | מולא, לבדוק |
| `bluetooth on` | Bluetooth Configure | הדלקה | מולא, לבדוק |
| `bluetooth off` | Bluetooth Configure | כיבוי | מולא, לבדוק |
| `data on` | Mobile Data On/Off | הדלקה | ריק, להוסיף |
| `data off` | Mobile Data On/Off | כיבוי | ריק, להוסיף |
| `airplane on` | Airplane Mode On/Off | הדלקה | מולא, לבדוק |
| `airplane off` | Airplane Mode On/Off | כיבוי | מולא, לבדוק |
| `hotspot on` | HotSpot On/Off | הדלקה | מולא, לבדוק |
| `hotspot off` | HotSpot On/Off | כיבוי | מולא, לבדוק |
| `location on` | GPS Enable/Disable | הדלקה | ריק, להוסיף |
| `location off` | GPS Enable/Disable | כיבוי | ריק, להוסיף |
| `nfc on` | NFC Enable/Disable | הדלקה | ריק, להוסיף |
| `nfc off` | NFC Enable/Disable | כיבוי | ריק, להוסיף |
| `saver on` | Battery Saver | הדלקה | ריק, להוסיף |
| `saver off` | Battery Saver | כיבוי | ריק, להוסיף |
| `dark on` | Dark Theme | הדלקה | ריק, להוסיף |
| `dark off` | Dark Theme | כיבוי | ריק, להוסיף |
| `rotate on` | Force Screen Rotation | הדלקה | ריק, להוסיף |
| `rotate off` | Force Screen Rotation | כיבוי | ריק, להוסיף |
| `sync on` | Autosync On/Off | הדלקה | ריק, להוסיף |
| `sync off` | Autosync On/Off | כיבוי | ריק, להוסיף |
| `speaker on` | Speakerphone On/Off | הדלקה | ריק, להוסיף |
| `speaker off` | Speakerphone On/Off | כיבוי | ריק, להוסיף |
| `awake on` | Keep Device Awake | הדלקה | מולא, לבדוק |
| `awake off` | Keep Device Awake | כיבוי | מולא, לבדוק |
| `timeout <דקות>` | Set Screen Timeout | מספר הדקות שאחרי המילה timeout | ריק, להוסיף |
| `font big` | Font Scale | גדול | ריק, להוסיף |
| `font normal` | Font Scale | רגיל | ריק, להוסיף |
| `notifications clear` | Clear Notifications |   | ריק, להוסיף |
| `call answer` | Answer Call |   | מולא, לבדוק |
| `call reject` | Call Reject |   | מולא, לבדוק |
| `apps kill` | Kill Background Processes |   | ריק, להוסיף |

**על מה כל חלק נשען:**

| החלק בקובץ | המקור |
|---|---|
| המעטפת, שדות המאקרו, המשתנה, If, End If והתנאי "שווה ל" | מאקרו מיוצא ממרץ 2026, שדה אחרי שדה. הוא נקרא כטבלה של שדות וערכים דרך כלי הקריאה, ולא כקובץ גולמי |
| ההערה על כל בלוק (`m_comment`) | התיאור מ-2020, וקובץ מאקרו שנוצר בפרויקט פתוח ב-2026 |
| 12 הפעולות שמולאו | שמות המחלקות והשדות מ-ruby-macrodroid (2020). גם הערכים 0 להדלקה ו-1 לכיבוי הם משם |
| התנאי הרגולרי של `timeout` | הוסק |

שמות המחלקות נראים יציבים: `SetWifiAction` עם `m_state` מופיע כבר בפוסט מ-2014 בפורום של MacroDroid, ו-`IfConditionAction` ו-`MacroDroidVariableConstraint` זהים ב-2020 וב-2026. זו סיבה להעריך שהפעולות מ-2020 ייטענו, לא הוכחה.

הקבצים נוצרים עם `gen_macro.py`, מתוך הקודים שב-`macrodroid-tools.json`.

## 7. מה לא אומת

- **הדרישות של רוב הפעולות ב-MacroDroid.** נקראו ארבעה דפים: רשימת הפעולות, אפליקציית העזר, מצב טיסה, והתנאי "ADB Hacked". הדפים של שאר הפעולות (נתונים ניידים, GPS, חיסכון בסוללה, ערכה כהה, Secure Settings, UI Interaction ועוד) חסומים לקריאה אוטומטית, ולא נעשה ניסיון לעקוף את החסימה.
- **שלמות הרשימה.** היא נקראה מעותק שמור שתאריכו לא ידוע. ייתכן שחסרות בה פעולות חדשות (למשל פעולת הבהירות), ושחלק מהפעולות שבה כבר לא עובדות בגרסאות חדשות של אנדרואיד.
- **פרק 1.2.** דף התיעוד של `Settings.System` לא נפתח מכאן. שתי העובדות על Wi-Fi ו-Bluetooth כן אומתו במקור.
- **לחיצה על אריח דרך שירות הנגישות.** הערכה לפי הקוד; לא נכתבה ולא נוסתה.
- **איזה מכשיר ואיזו גרסה.** ההנחה היא אנדרואיד 13, כמו שכתוב במאגר. היצרן לא ידוע לי, וזה משנה (ראו Xiaomi).
- **קובצי המאקרו.** לא יובאו ל-MacroDroid. הטריגר חסר בהם בכוונה, ו-12 הפעולות שמולאו נשענות על תיאור מ-2020.
- **שום מאקרו, כרטיס או פעולה לא נוסו בטלפון.**

## מקורות

- MacroDroid wiki: דף Actions, דף Helper App, דף Airplane Mode On/Off, דף Constraint: ADB Hacked (`macrodroidforum.com/wiki`).
- Android Developers: "Privacy changes in Android 10" (אפליקציה לא יכולה להדליק או לכבות Wi-Fi); "Behavior changes: Apps targeting Android 13" (הדלקה וכיבוי של Bluetooth תמיד נכשלים); הבדלי API 29 של `WifiManager`.
- הקוד של העוזר: `core/DeviceSkills.java`, `ui/Actions.java`, `sys/Macro.java`, `sys/KeyService.java`, `core/Tools.java`, `res/xml/accessibility.xml`, ו-`ozer13/README.md`.
- מבנה קובץ המאקרו: מאקרו מיוצא שמפורסם ב-`download.neko7ina.com/MacroDroid` (נערך לאחרונה במרץ 2026); ruby-macrodroid גרסאות 0.9.8 ו-0.9.20 מ-rubygems.org (רישיון MIT, אוקטובר 2020); issue מספר 121 במאגר `NguyenVuNhan/Coin-crew` ב-GitHub; הפוסט "Anatomy of the .mdr file" בפורום של MacroDroid ב-Tapatalk (2014).
- מחקר קודם במאגר: `references/research/android-automation-interop.md`, `report-tools.md`.
