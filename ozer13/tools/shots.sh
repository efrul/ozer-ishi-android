#!/usr/bin/env bash
# צילומי מסך של האפליקציה באמולטור (job "shots" ב-ozer13.yml): מסך רגיל ומסך קטן, בהיר וכהה.
# שימוש: bash ozer13/tools/shots.sh <תיקיית ה-APK> <תיקיית הפלט>
set -u
APK_DIR="${1:-apk}"
OUT="${2:-shots}"
PKG=il.ozer.assistant
MAIN="$PKG/.ui.MainActivity"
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
adb shell cmd uimode night no

# -g: כל ההרשאות מאושרות מראש (בלי חלונות הרשאה בצילומים)
adb install -r -g "$APK" || { echo "install failed"; exit 1; }
adb logcat -c

shot() {
  sleep "${2:-2}"
  adb exec-out screencap -p > "$OUT/$1.png"
  echo "shot: $1"
}

ask() {
  # הטקסט בגרש בודד בצד המכשיר - בלי גרש בתוך הבקשה
  adb shell "am start -W -a il.ozer.assistant.ASK -n $MAIN --es text '$1'" >/dev/null
  sleep "${2:-2}"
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
adb shell am start -W -n "$MAIN" >/dev/null
shot 01-welcome 5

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

adb shell cmd uimode night yes
shot 07-chat-dark 4

# החלון המהיר מעל מסך הבית
adb shell input keyevent KEYCODE_HOME
sleep 2
adb shell "am start -W -a il.ozer.assistant.QUICK_ASK -n $PKG/.ui.QuickActivity --es text 'כמה סוללה נשארה'" >/dev/null
shot 08-quick-dark 3
adb shell input keyevent KEYCODE_BACK
sleep 1

adb shell am start -W -n "$PKG/.ui.SettingsActivity" >/dev/null
shot 09-settings-dark 3
adb shell input swipe 300 1600 300 500 300
shot 10-settings-dark-2 2
adb shell input keyevent KEYCODE_BACK

adb shell cmd uimode night no
sleep 2
adb shell am start -W -n "$PKG/.ui.SettingsActivity" >/dev/null
shot 11-settings 3
adb shell input keyevent KEYCODE_BACK

adb shell input keyevent KEYCODE_HOME
sleep 1
adb shell "am start -W -a il.ozer.assistant.QUICK_ASK -n $PKG/.ui.QuickActivity --es text 'מה הדף היומי'" >/dev/null
shot 12-quick 3
adb shell input keyevent KEYCODE_BACK
sleep 1

size_small
adb shell "am start -W -a il.ozer.assistant.QUICK_ASK -n $PKG/.ui.QuickActivity --es text 'מה השעה'" >/dev/null
shot 13-quick-small 3
adb shell input keyevent KEYCODE_BACK
sleep 1
adb shell am start -W -n "$PKG/.ui.SettingsActivity" >/dev/null
shot 14-settings-small 3
adb shell input keyevent KEYCODE_BACK
size_normal

adb shell "am start -W -n $PKG/.ui.RingActivity --ei mode 0 --ei id 1 --es text 'לכבות את הגז'" >/dev/null
shot 15-reminder 3
adb shell input keyevent KEYCODE_BACK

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
