"""Templates for slot-annotated generated data.  INTENT | template | slot=PLACEHOLDER or slot=literal

Placeholders: {X} plain, {l:X} {b:X} {m:X} {h:X} {s:X} = with the one-letter prefix ל/ב/מ/ה/ש attached.
X in: STOP STOP2 PLACE PLACE2 CITY CITY2 DIR LINE CODE TIME DATE DUR CONTACT NAME PHONE PHONEW MSG APP TASK
      QUERY N PCT WHEN WIFI BT FL ON OFF UP DOWN VOLN
"""
TEMPLATES = r"""
GET_DEPARTURES | מתי מגיע קו {LINE} {l:STOP} | line=LINE; stop=STOP
GET_DEPARTURES | מתי עובר {LINE} {b:STOP} | line=LINE; stop=STOP
GET_DEPARTURES | עוד כמה זמן מגיע {h:LINE} | line=LINE
GET_DEPARTURES | מתי יוצא {LINE} {m:STOP} | line=LINE; stop=STOP
GET_DEPARTURES | מתי האוטובוס הבא בתחנת {STOP} | stop=STOP
GET_DEPARTURES | מתי יש {LINE} לכיוון {DIR} | line=LINE; direction=DIR
GET_DEPARTURES | תבדוק זמני יציאה של קו {LINE} בתחנה {CODE} | line=LINE; stop_code=CODE
GET_DEPARTURES | מתי יוצא קו {LINE} {m:STOP} {DATE} {b:TIME} | line=LINE; stop=STOP; date=DATE; time=TIME
GET_DEPARTURES | עוד כמה דקות {LINE} {l:DIR} | line=LINE; direction=DIR
GET_DEPARTURES | מתי הקו הבא מגיע לפה | stop=@HERE
GET_DEPARTURES | תן לי את {N} היציאות הבאות {m:STOP} | stop=STOP; count=N
GET_DEPARTURES | מתי עובר פה {LINE} | line=LINE; stop=@HERE
GET_DEPARTURES | בתחנה של {STOP} מתי מגיע {LINE} | stop=STOP; line=LINE
GET_DEPARTURES | מתי {LINE} מגיע לתחנה שלי | line=LINE; stop=@HERE
GET_DEPARTURES | האם {LINE} כבר עבר {b:STOP} | line=LINE; stop=STOP; realtime=true
GET_DEPARTURES | זמני הגעה בתחנת {STOP} | stop=STOP
GET_DEPARTURES | מתי הקו הזה מגיע {l:STOP} | line=@CONTEXT; stop=STOP
GET_DEPARTURES | מתי יש קו {LINE} בתחנה {CODE} | line=LINE; stop_code=CODE
FIND_ROUTE | איך מגיעים {m:PLACE} {l:PLACE2} | from=PLACE; to=PLACE2
FIND_ROUTE | איך אני מגיע {l:PLACE} | to=PLACE
FIND_ROUTE | תכנן לי מסלול {m:CITY} {l:CITY2} | from=CITY; to=CITY2
FIND_ROUTE | איך נוסעים {l:CITY} | to=CITY
FIND_ROUTE | אני צריך להגיע {l:PLACE} עד {TIME} | to=PLACE; time=TIME; arrive_by=true
FIND_ROUTE | איך להגיע מפה {l:PLACE} | from=@HERE; to=PLACE
FIND_ROUTE | מסלול {l:PLACE} {DATE} | to=PLACE; date=DATE
FIND_ROUTE | איזה אוטובוס לוקחים {l:PLACE} | to=PLACE
FIND_ROUTE | איך אני חוזר הביתה {m:PLACE} | from=PLACE; to=@HOME
FIND_ROUTE | אני רוצה לצאת {b:TIME} {l:CITY} | to=CITY; time=TIME
FIND_ROUTE | תמצא לי נסיעה {m:STOP} {l:PLACE} | from=STOP; to=PLACE
FIND_ROUTE | איך מגיעים לעבודה מהבית | from=@HOME; to=@WORK
FIND_ROUTE | מה הדרך הכי מהירה {l:PLACE} | to=PLACE
FIND_ROUTE | איך מגיעים {l:PLACE} לפני {TIME} | to=PLACE; time=TIME; arrive_by=true
FIND_ROUTE | איך אני מגיע {l:PLACE} מכאן | to=PLACE; from=@HERE
FIND_ROUTE | באיזה קו נוסעים {l:CITY} | to=CITY
FIND_ROUTE | תכנני נסיעה {m:CITY} {l:CITY2} {DATE} | from=CITY; to=CITY2; date=DATE
NEARBY_STOPS | איפה התחנה הכי קרובה | place=@HERE
NEARBY_STOPS | תחנות ליד {PLACE} | place=PLACE
NEARBY_STOPS | אילו תחנות יש באזור של {PLACE} | place=PLACE
NEARBY_STOPS | איפה יש תחנה קרובה {l:PLACE} | place=PLACE
NEARBY_STOPS | תראה לי תחנות בסביבה | place=@HERE
NEARBY_STOPS | תחנות קרובות ליד הבית | place=@HOME
NEARBY_STOPS | מה התחנות סביב {PLACE} | place=PLACE
NEARBY_STOPS | יש תחנה ליד העבודה | place=@WORK
NEARBY_STOPS | איפה עולים לאוטובוס ליד {PLACE} | place=PLACE
NEARBY_STOPS | תחנות במרחק הליכה ממני | place=@HERE
NEARBY_STOPS | אני ליד {PLACE} איפה התחנה | place=PLACE
NEARBY_STOPS | איזה תחנות יש פה בסביבה | place=@HERE
SEARCH_STOP | איפה תחנת {STOP} | stop=STOP
SEARCH_STOP | תמצא את תחנת {STOP} | stop=STOP
SEARCH_STOP | חפש תחנה בשם {STOP} | stop=STOP
SEARCH_STOP | מה הכתובת של תחנת {STOP} | stop=STOP
SEARCH_STOP | תאתר את התחנה שנקראת {STOP} | stop=STOP
SEARCH_STOP | תחנה מספר {CODE} איפה היא | stop_code=CODE
SEARCH_STOP | איפה נמצאת התחנה של {STOP} | stop=STOP
SEARCH_STOP | תציג במובידוס את תחנת {STOP} | stop=STOP; display=screen
SEARCH_STOP | תפתח את תחנת {STOP} במובידוס | stop=STOP; display=screen
SEARCH_STOP | מה הקוד של תחנת {STOP} | stop=STOP
SEARCH_STOP | תמצא לי את תחנה {CODE} | stop_code=CODE
SEARCH_STOP | אני מחפש את התחנה {b:STOP} | stop=STOP
LINE_INFO | לאן נוסע קו {LINE} | line=LINE
LINE_INFO | מה הכיוונים של קו {LINE} | line=LINE
LINE_INFO | אילו תחנות יש בקו {LINE} | line=LINE
LINE_INFO | האם קו {LINE} עובר {b:PLACE} | line=LINE; via=PLACE
LINE_INFO | קו {LINE} מגיע {l:PLACE}? | line=LINE; via=PLACE
LINE_INFO | מה המסלול של {LINE} | line=LINE
LINE_INFO | מאיפה יוצא קו {LINE} | line=LINE
LINE_INFO | מה התחנה האחרונה של קו {LINE} | line=LINE
LINE_INFO | פרטים על {h:LINE} | line=LINE
LINE_INFO | תפתח במובידוס את קו {LINE} | line=LINE; display=screen
LINE_INFO | לאן הקו הזה נוסע | line=@CONTEXT
LINE_INFO | קו {LINE} עוצר {b:STOP}? | line=LINE; via=STOP
LINE_INFO | באילו שכונות עובר קו {LINE} | line=LINE
LINE_INFO | מה הכיוון השני של {LINE} | line=LINE
LINE_SCHEDULE | מתי האוטובוס האחרון של {LINE} | line=LINE; which=last
LINE_SCHEDULE | מתי יוצא הראשון של קו {LINE} {DATE} | line=LINE; which=first; date=DATE
LINE_SCHEDULE | מה לוח הזמנים של קו {LINE} | line=LINE; which=all
LINE_SCHEDULE | עד איזה שעה יש {LINE} {l:DIR} | line=LINE; direction=DIR; which=last
LINE_SCHEDULE | מתי הנסיעה האחרונה {m:STOP} | stop=STOP; which=last
LINE_SCHEDULE | מאיזה שעה מתחיל קו {LINE} {DATE} | line=LINE; which=first; date=DATE
LINE_SCHEDULE | כל כמה זמן יוצא קו {LINE} | line=LINE; which=all
LINE_SCHEDULE | מתי האחרון לכיוון {DIR} {DATE} | direction=DIR; which=last; date=DATE
LINE_SCHEDULE | תקריא את כל השעות של {LINE} {m:STOP} | line=LINE; stop=STOP; which=all
LINE_SCHEDULE | מתי הנסיעה הראשונה של {LINE} בבוקר | line=LINE; which=first
LINE_SCHEDULE | עד מתי עובד קו {LINE} | line=LINE; which=last
LINE_SCHEDULE | מה הזמנים של קו {LINE} {DATE} | line=LINE; which=all; date=DATE
TRANSIT_DIAL | תחייג לתחנה {CODE} | stop_code=CODE
TRANSIT_DIAL | תחייג למוקד של תחנת {STOP} | stop=STOP
TRANSIT_DIAL | תתקשר לשמוע מתי מגיע {LINE} {l:STOP} | line=LINE; stop=STOP
TRANSIT_DIAL | חייג לתחנה {CODE} עם קו {LINE} | stop_code=CODE; line=LINE
TRANSIT_DIAL | תחייג לבירור זמנים של קו {LINE} | line=LINE
TRANSIT_DIAL | תחייג לתחנה פה | stop=@HERE
TRANSIT_DIAL | תוציא שיחה למוקד הקווים בשביל תחנת {STOP} | stop=STOP
TRANSIT_DIAL | אני רוצה לשמוע בטלפון מתי מגיע {LINE} | line=LINE
TRANSIT_DIAL | חייג למוקד עם קוד תחנה {CODE} | stop_code=CODE
TRANSIT_DIAL | תחייג לתחנת {STOP} | stop=STOP
OPEN_APP | תפתח את {APP} | app=APP
OPEN_APP | פתח לי את {APP} | app=APP
OPEN_APP | תיכנס {l:APP} | app=APP
OPEN_APP | תעלה לי את {APP} | app=APP
OPEN_APP | תעביר אותי {l:APP} | app=APP
OPEN_APP | אני רוצה להיכנס {l:APP} | app=APP
OPEN_APP | תפעיל את {APP} | app=APP
OPEN_APP | תפתח בבקשה את {APP} | app=APP
MAKE_CALL | תתקשר {l:CONTACT} | contact=CONTACT
MAKE_CALL | חייג {l:CONTACT} | contact=CONTACT
MAKE_CALL | תוציא שיחה {l:CONTACT} | contact=CONTACT
MAKE_CALL | אני רוצה לדבר עם {CONTACT} | contact=CONTACT
MAKE_CALL | תחייג למספר {PHONE} | phone=PHONE
MAKE_CALL | תתקשר ל-{PHONE} | phone=PHONE
MAKE_CALL | תרים טלפון {l:CONTACT} | contact=CONTACT
MAKE_CALL | תעשה שיחה {l:CONTACT} בבקשה | contact=CONTACT
MAKE_CALL | צלצל {l:CONTACT} | contact=CONTACT
MAKE_CALL | תתקשר לאיש קשר בשם {NAME} | contact=NAME
MAKE_CALL | תחייג {PHONEW} | phone=PHONEW
SEND_SMS | תשלח {l:CONTACT} הודעה {s:MSG} | contact=CONTACT; message=MSG
SEND_SMS | תכתוב {l:CONTACT} {s:MSG} | contact=CONTACT; message=MSG
SEND_SMS | שלח הודעה {l:CONTACT}: {MSG} | contact=CONTACT; message=MSG
SEND_SMS | תסמס {l:CONTACT} {s:MSG} | contact=CONTACT; message=MSG
SEND_SMS | תודיע {l:CONTACT} {s:MSG} | contact=CONTACT; message=MSG
SEND_SMS | שלח SMS {l:CONTACT} | contact=CONTACT
SEND_SMS | תשלח הודעה למספר {PHONE} {s:MSG} | phone=PHONE; message=MSG
SEND_SMS | תכתוב הודעה {l:CONTACT} | contact=CONTACT
SEND_SMS | תשלח {l:CONTACT} את המילים {MSG} | contact=CONTACT; message=MSG
SEND_SMS | תעביר {l:CONTACT} מסר {s:MSG} | contact=CONTACT; message=MSG
SET_ALARM | תעיר אותי {b:TIME} | time=TIME
SET_ALARM | שעון מעורר {l:TIME} | time=TIME
SET_ALARM | תכוון השכמה {l:TIME} {DATE} | time=TIME; date=DATE
SET_ALARM | תעיר אותי {DATE} {b:TIME} | time=TIME; date=DATE
SET_ALARM | תעיר אותי בעוד {DUR} | in=DUR
SET_ALARM | תגדיר מעורר לשעה {TIME} | time=TIME
SET_ALARM | אני צריך לקום {DATE} {b:TIME} | time=TIME; date=DATE
SET_ALARM | שים שעון מעורר {l:TIME} | time=TIME
SET_ALARM | תעמיד לי שעון {l:TIME} | time=TIME
SET_ALARM | מעורר בעוד {DUR} | in=DUR
SET_REMINDER | תזכיר לי {TASK} | task=TASK
SET_REMINDER | תזכיר לי {DATE} {TASK} | task=TASK; date=DATE
SET_REMINDER | תזכיר לי {b:TIME} {TASK} | task=TASK; time=TIME
SET_REMINDER | שים תזכורת {TASK} | task=TASK
SET_REMINDER | תזכיר לי בעוד {DUR} {TASK} | task=TASK; in=DUR
SET_REMINDER | אל תשכח להזכיר לי {TASK} {DATE} | task=TASK; date=DATE
SET_REMINDER | תרשום לי תזכורת: {TASK} | task=TASK
SET_REMINDER | אני צריך תזכורת {TASK} {b:TIME} | task=TASK; time=TIME
SET_REMINDER | שלא אשכח {TASK} | task=TASK
SET_REMINDER | תוסיף תזכורת {DATE} {TASK} | task=TASK; date=DATE
SET_TIMER | טיימר {l:DUR} | duration=DUR
SET_TIMER | שים טיימר {l:DUR} | duration=DUR
SET_TIMER | תפעיל ספירה לאחור של {DUR} | duration=DUR
SET_TIMER | תמדוד לי {DUR} | duration=DUR
SET_TIMER | סטופר {l:DUR} | duration=DUR
SET_TIMER | תספור לי {DUR} | duration=DUR
SET_TIMER | תגדיר טיימר {l:DUR} | duration=DUR
SET_TIMER | אני צריך טיימר של {DUR} | duration=DUR
GET_TIME_DATE | מה השעה עכשיו | what=time
GET_TIME_DATE | מה התאריך {DATE} | what=date; date=DATE
GET_TIME_DATE | איזה יום בשבוע יהיה {DATE} | what=weekday; date=DATE
GET_TIME_DATE | מה התאריך העברי {DATE} | what=hebrew_date; date=DATE
GET_TIME_DATE | כמה השעה עכשיו | what=time
GET_TIME_DATE | איזה יום היום בשבוע | what=weekday
TOGGLE_WIFI | {ON} את {WIFI} | state=on
TOGGLE_WIFI | {OFF} את {WIFI} | state=off
TOGGLE_WIFI | {ON} {WIFI} בבקשה | state=on
TOGGLE_WIFI | {OFF} לי את {WIFI} | state=off
TOGGLE_WIFI | אפשר {ON} את {WIFI} | state=on
TOGGLE_BLUETOOTH | {ON} את {BT} | state=on
TOGGLE_BLUETOOTH | {OFF} את {BT} | state=off
TOGGLE_BLUETOOTH | {ON} {BT} בבקשה | state=on
TOGGLE_BLUETOOTH | {OFF} לי את {BT} | state=off
TOGGLE_BLUETOOTH | אפשר {OFF} את {BT} | state=off
FLASHLIGHT | {ON} את {FL} | state=on
FLASHLIGHT | {OFF} את {FL} | state=off
FLASHLIGHT | {ON} לי {FL} | state=on
FLASHLIGHT | {OFF} {FL} בבקשה | state=off
SET_VOLUME | {UP} את {VOLN} | vol_dir=up; stream=VOLN
SET_VOLUME | {DOWN} את {VOLN} | vol_dir=down; stream=VOLN
SET_VOLUME | {UP} את {VOLN} ל-{PCT} אחוז | vol_dir=set; level=PCT; stream=VOLN
SET_VOLUME | תשתיק את {VOLN} | vol_dir=mute; stream=VOLN
SET_VOLUME | {DOWN} קצת את {VOLN} | vol_dir=down; stream=VOLN
SET_VOLUME | {UP} עוד קצת | vol_dir=up
WEATHER_QUERY | מה מזג האוויר {b:CITY} | place=CITY
WEATHER_QUERY | מה התחזית {WHEN} {b:CITY} | when=WHEN; place=CITY
WEATHER_QUERY | יהיה גשם {WHEN} | when=WHEN
WEATHER_QUERY | כמה מעלות יש עכשיו {b:CITY} | place=CITY; when=now
WEATHER_QUERY | יהיה קר {WHEN} | when=WHEN
WEB_SEARCH | תחפש באינטרנט {QUERY} | query=QUERY
WEB_SEARCH | חפש בגוגל {QUERY} | query=QUERY
WEB_SEARCH | תבדוק ברשת {QUERY} | query=QUERY
WEB_SEARCH | תמצא לי מידע על {QUERY} | query=QUERY
WEB_SEARCH | תגגל {QUERY} | query=QUERY
OUT_OF_SCOPE | כמה עולה נסיעה {l:CITY} |
OUT_OF_SCOPE | תזמין לי מונית {l:PLACE} |
OUT_OF_SCOPE | איבדתי את התיק בקו {LINE} |
OUT_OF_SCOPE | הנהג של קו {LINE} לא עצר |
OUT_OF_SCOPE | תקנה לי כרטיס {l:CITY} |
OUT_OF_SCOPE | תגיש תלונה על קו {LINE} |
"""
