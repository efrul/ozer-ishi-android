#!/system/bin/sh
# התקנה במכשיר עם רוט: מריצים כ-root (Termux: su -c "sh root-setup.sh", או adb shell, אחר כך su).
# אחרי התקנת ה-APK: מאשר הרשאות, מגדיר את האפליקציה כספק זיהוי הדיבור של המערכת,
# פוטר אותה מחיסכון בסוללה ומפעיל את השירות שמחזיק את המודל טעון.
PKG=il.ozer.asr
SVC="$PKG/$PKG.OzerRecognitionService"

pm grant $PKG android.permission.RECORD_AUDIO
pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null

# ספק זיהוי הדיבור של המערכת (אותה הגדרה שמשנים ב"הגדרות > קלט קולי")
settings put secure voice_recognition_service "$SVC"

# לא לזרוק את התהליך (והמודל) מהזיכרון
dumpsys deviceidle whitelist +$PKG
cmd appops set $PKG RUN_IN_BACKGROUND allow
cmd appops set $PKG RUN_ANY_IN_BACKGROUND allow

am start-foreground-service -n $PKG/.KeepAliveService

echo "voice_recognition_service = $(settings get secure voice_recognition_service)"
