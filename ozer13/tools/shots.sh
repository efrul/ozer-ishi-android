#!/usr/bin/env bash
# צילומי מסך של האפליקציה באמולטור (job "shots" ב-ozer13.yml): מסך רגיל ומסך קטן, בהיר וכהה, וחלונות.
# שימוש: bash ozer13/tools/shots.sh <תיקיית ה-APK> <תיקיית הפלט>
# שפת האמולטור נשארת אנגלית בכוונה: כך בודקים שהאפליקציה עוברת לעברית ומימין לשמאל בעצמה.
set -u
APK_DIR="${1:-apk}"
OUT="${2:-shots}"
PKG=il.ozer.assistant
MAIN="$PKG/.ui.MainActivity"
QUICK="$PKG/.ui.QuickActivity"
mkdir -p "$OUT"

APK=$(ls "$APK_DIR"/*.apk | head -n 1)
echo "APK: $APK"

adb wait-for-device
# עד שהמערכת עלתה לגמרי
for _ in $(seq 1 60); do
  [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = "1" ] && break
  sleep 2
done
# מסכים שלא מיוצאים (הגדרות, צלצול) נפתחים רק כ-root (אפשרי בתמונת google_apis)
adb root >/dev/null 2>&1 && sleep 3 && adb wait-for-device

adb shell settings put system screen_off_timeout 1800000
adb shell svc power stayon true
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard 2>/dev/null || true
# חלונות מערכת שמסתירים את הצילומים: "האפליקציה לא מגיבה" של מסך הבית אחרי הפעלה קרה, והסבר "מסך מלא"
adb shell settings put global hide_error_dialogs 1
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell cmd uimode night no
# מסך הבית מסיים לעלות לפני שמתחילים
adb shell input keyevent KEYCODE_HOME
sleep 20
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null 2>&1 || true
echo "timezone: $(adb shell getprop persist.sys.timezone | tr -d '\r')"

# -g: כל ההרשאות מאושרות מראש (בלי חלונות הרשאה בצילומים)
adb install -r -g "$APK" || { echo "install failed"; exit 1; }
adb logcat -c

shot() {
  sleep "${2:-2}"
  adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null 2>&1 || true
  adb exec-out screencap -p > "$OUT/$1.png"
  echo "shot: $1"
}

ask() {
  # הטקסט בגרש בודד בצד המכשיר - בלי גרש בתוך הבקשה
  adb shell "am start -W -a il.ozer.assistant.ASK -n $MAIN --es text '$1'" >/dev/null
  sleep "${2:-2}"
}

quick_ask() {
  adb shell "am start -W -a il.ozer.assistant.QUICK_ASK -n $QUICK --es text '$1'" >/dev/null
}

screen_size() {
  # הגודל בפועל (Override אחרי wm size, אחרת Physical)
  adb shell wm size | tr -d '\r' | awk -F': ' '/Physical/{p=$2} /Override/{o=$2} END{print (o != "" ? o : p)}'
}

swipe_up() {
  local s w h
  s=$(screen_size)
  w=${s%x*}
  h=${s#*x}
  adb shell input swipe $((w / 2)) $((h * 3 / 4)) $((w / 2)) $((h / 4)) 400
}

tap_text() {
  # לחיצה על רכיב לפי הטקסט שלו (uiautomator), בלי קואורדינטות קבועות
  local b
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  b=$(adb shell cat /sdcard/ui.xml | tr '>' '\n' | grep -F "text=\"$1\"" | head -n 1 \
    | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p')
  if [ -z "$b" ]; then
    echo "tap_text: '$1' not found"
    return 1
  fi
  set -- $b
  adb shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2))
}

size_small() {
  # 320x427dp - טלפון קטן / טלפון מקשים
  adb shell wm size 640x854
  adb shell wm density 320
  sleep 2
}

size_normal() {
  adb shell wm size reset
  adb shell wm density reset
  sleep 2
}

size_normal
echo "screen: $(screen_size)"
adb shell am start -W -n "$MAIN" >/dev/null
# בהפעלה הראשונה המערכת מחילה את העברית ובונה את המסך מחדש
shot 01-welcome 6

size_small
shot 02-welcome-small 3

ask "מה השעה"
ask "מה התאריך העברי"
ask "תזכיר לי בעוד עשר דקות לכבות את הגז"
ask "כמה זה 15 אחוז מ-240"
ask "תתקשר למשה כהן"
shot 03-chat-small 2

size_normal
shot 04-chat 3
ask "עזרה" 3
shot 05-help 1
ask "מתי השקיעה היום" 2
ask "מה הפרשה השבוע" 2
shot 06-chat-more 1
ask "בוקר טוב" 3
shot 07-summary 1

adb shell cmd uimode night yes
shot 08-chat-dark 4

# החלון המהיר מעל מסך הבית
adb shell input keyevent KEYCODE_HOME
sleep 2
quick_ask "כמה סוללה נשארה"
shot 09-quick-dark 3
adb shell input keyevent KEYCODE_BACK
sleep 1

adb shell am start -W -n "$PKG/.ui.SettingsActivity" >/dev/null
shot 10-settings-dark 3
swipe_up
shot 11-settings-dark-2 2
swipe_up
shot 12-settings-dark-3 2
adb shell input keyevent KEYCODE_BACK

adb shell cmd uimode night no
sleep 2
adb shell am start -W -n "$PKG/.ui.SettingsActivity" >/dev/null
shot 13-settings 3
tap_text "הקראת תשובות" && shot 14-settings-dialog 2 && adb shell input keyevent KEYCODE_BACK
sleep 1
swipe_up
swipe_up
swipe_up
swipe_up
shot 15-settings-places 2
tap_text "כתובת הבית" && shot 16-settings-input 2 && adb shell input keyevent KEYCODE_BACK && sleep 1 && adb shell input keyevent KEYCODE_BACK
sleep 1
adb shell input keyevent KEYCODE_BACK

adb shell input keyevent KEYCODE_HOME
sleep 1
quick_ask "מה הדף היומי"
shot 17-quick 3
adb shell input keyevent KEYCODE_BACK
sleep 1

size_small
quick_ask "מה השעה"
shot 18-quick-small 3
adb shell input keyevent KEYCODE_BACK
sleep 1
adb shell am start -W -n "$PKG/.ui.SettingsActivity" >/dev/null
shot 19-settings-small 3
adb shell input keyevent KEYCODE_BACK
size_normal

adb shell "am start -W -n $PKG/.ui.RingActivity --ei mode 0 --ei id 1 --es text 'לכבות את הגז'" >/dev/null
shot 20-reminder 3
adb shell input keyevent KEYCODE_BACK
sleep 1

# הקשבה (באמולטור בלי שמע ייתכן שתופיע הודעת שגיאה במקום פס העוצמה)
adb shell am start -W -a il.ozer.assistant.LISTEN -n "$MAIN" >/dev/null
shot 21-listen 2
adb shell input keyevent KEYCODE_BACK

# החלון המהיר לפני בקשה: הקשבה, וההצעות לפי המסך מעל הכרטיס
adb shell input keyevent KEYCODE_HOME
sleep 1
adb shell am start -W -a il.ozer.assistant.QUICK_LISTEN -n "$QUICK" >/dev/null
shot 22-quick-listen 3
adb shell input keyevent KEYCODE_BACK

# "ייצוא יומן" (הגדרות ← מידע, בתחתית): הקובץ נוצר ונפתח מסך השיתוף. הקובץ עצמו ופירוט הבקשות נשמרים
# ב-artifact (ozer-log.txt, trace.jsonl) - כך רואים שהייצוא עובד באנדרואיד ומה הוא כולל
adb shell am start -W -n "$PKG/.ui.SettingsActivity" >/dev/null
sleep 2
for _ in $(seq 1 10); do swipe_up; done
shot 23-settings-info 2
if tap_text "ייצוא יומן"; then
  shot 24-log-share 6
  adb shell input keyevent KEYCODE_BACK
  sleep 1
fi
adb shell input keyevent KEYCODE_BACK
adb shell "run-as $PKG sh -c 'cat files/shared/ozer-log-*.txt'" > "$OUT/ozer-log.txt" 2>/dev/null || true
adb shell run-as "$PKG" cat files/trace.jsonl > "$OUT/trace.jsonl" 2>/dev/null || true
echo "ozer-log.txt: $(wc -c < "$OUT/ozer-log.txt") bytes, trace.jsonl: $(wc -l < "$OUT/trace.jsonl") lines"

# שורות ההבנה של 1.4 (מודל ההבנה, סדר ההבנה, כלי העוזר): נפתחות ומצולמות, והטקסטים שעל המסך נכתבים ליומן הריצה -
# כך רואים גם בלי להוריד את הצילומים שהשורות קיימות באנדרואיד ושהבחירה נפתחת
texts() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui.xml | tr '>' '\n' | sed -n 's/.* text="\([^"]\{1,\}\)".*/\1/p' | tr '\n' '|' | cut -c1-1500
  echo
}
adb shell am start -W -n "$PKG/.ui.SettingsActivity" --es section understand >/dev/null
shot 31-settings-understand 3
echo "settings texts: $(texts)"
n=32
for row in "מודל ההבנה" "סדר ההבנה" "כלי העוזר"; do
  found=no
  for _ in 1 2 3 4 5 6; do
    if tap_text "$row" >/dev/null; then found=yes; break; fi
    swipe_up
    sleep 1
  done
  echo "settings row '$row': $found"
  if [ "$found" = yes ]; then
    shot "$n-settings-understand-row" 2
    echo "dialog texts: $(texts)"
    adb shell input keyevent KEYCODE_BACK
    sleep 1
  fi
  n=$((n + 1))
done
adb shell input keyevent KEYCODE_BACK

# החלון המהיר בהקשבה, במסך קטן: שורה אחת לבקשה (הגלולה עצמה מראה את ההקשבה)
size_small
adb shell am start -W -a il.ozer.assistant.QUICK_LISTEN -n "$QUICK" >/dev/null
shot 25-quick-listen-small 3
adb shell input keyevent KEYCODE_BACK
size_normal

# כרטיסי תחבורה: באמולטור אין מובידוס, ולכן נכתבת לעוזר היסטוריה לדוגמה (tools/shots-demo, שמות תחנות מהבדיקות)
# עם השורות המסודרות - מסלול, יציאות, תחנות קרובות - והאפליקציה נפתחת מחדש וטוענת אותה
DEMO="$(dirname "$0")/shots-demo"
seed() {
  adb shell am force-stop "$PKG"
  adb push "$DEMO/$1.json" /data/local/tmp/ozer-history.json >/dev/null
  adb shell "F=/data/data/$PKG/files/history.json; cp /data/local/tmp/ozer-history.json \$F && chown \$(stat -c %u:%g /data/data/$PKG) \$F && chmod 600 \$F; restorecon \$F 2>/dev/null; true"
  adb shell am start -W -n "$MAIN" >/dev/null
}
seed route
shot 26-transit-route 4
size_small
seed route
shot 27-transit-route-small 4
size_normal
adb shell cmd uimode night yes
seed route
shot 28-transit-route-dark 4
adb shell cmd uimode night no
seed deps
shot 29-transit-departures 4
seed near
shot 30-transit-nearby 4
adb shell input keyevent KEYCODE_HOME

# קריסות ויומן האפליקציה
adb logcat -d -b crash > "$OUT/crash.txt" 2>/dev/null || true
adb logcat -d -s AndroidRuntime:E Ozer:I > "$OUT/logcat.txt" 2>/dev/null || true
adb shell run-as "$PKG" cat files/log.txt > "$OUT/app-log.txt" 2>/dev/null || true
if grep -q "FATAL EXCEPTION" "$OUT/crash.txt" "$OUT/logcat.txt" 2>/dev/null; then
  echo "האפליקציה קרסה:"
  grep -A 30 "FATAL EXCEPTION" "$OUT/crash.txt" "$OUT/logcat.txt" | head -n 80
  exit 1
fi
ls -la "$OUT"
