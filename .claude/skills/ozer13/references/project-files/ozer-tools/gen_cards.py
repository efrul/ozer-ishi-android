#!/usr/bin/env python3
"""Builds macrodroid-tools.json (tool cards for the assistant) and the code table for the docs.
Every card sends one fixed code to a single MacroDroid macro named MACRO."""
import json, sys

MACRO = "כלים"
ON = ["הדלק", "תדליק", "הפעל", "תפעיל"]
OFF = ["כבה", "תכבה", "בטל", "תבטל"]

# key, Hebrew name, noun patterns (max 5), MacroDroid action, requirement, extra ON examples, extra OFF examples
TOGGLES = [
 ("wifi", "WiFi", "ה-WiFi", ["[את] הוויפי", "וויפי", "wifi", "wi-fi", "[את] הווייפיי"], "Wifi Configure", "אפליקציית העזר (אומת)", [], []),
 ("bluetooth", "בלוטות'", "הבלוטות'", ["[את] הבלוטות'", "בלוטות'", "[את] הבלוטוס", "בלוטוס", "bluetooth"], "Bluetooth Configure", "אפליקציית העזר (אומת)", [], []),
 ("data", "נתונים ניידים", "הנתונים הניידים", ["[את] הנתונים [הניידים]", "נתונים ניידים", "[את] הדאטה", "[את] הגלישה [הסלולרית]"], "Mobile Data On/Off", "לא אומת", [], []),
 ("airplane", "מצב טיסה", "מצב טיסה", ["[את] מצב טיסה", "[את] מצב הטיסה"], "Airplane Mode On/Off", "root, או MacroDroid כעוזר הדיגיטלי (אומת)",
  ["עבור למצב טיסה", "תעבור למצב טיסה", "שים מצב טיסה", "תשים מצב טיסה"], ["צא ממצב טיסה", "תצא ממצב טיסה"]),
 ("hotspot", "נקודה חמה", "הנקודה החמה", ["[את] הנקודה החמה", "נקודה חמה", "[את] ההוטספוט", "הוטספוט", "[את] שיתוף האינטרנט"], "HotSpot On/Off", "אפליקציית העזר (אומת)", [], []),
 ("location", "מיקום", "המיקום", ["[את] המיקום", "מיקום", "[את] שירותי המיקום", "[את] הג'י פי אס", "gps"], "GPS Enable/Disable", "לא אומת", [], []),
 ("nfc", "NFC", "ה-NFC", ["[את] ה-nfc", "nfc", "[את] האן אף סי", "אן אף סי"], "NFC Enable/Disable", "לא אומת", [], []),
 ("saver", "חיסכון בסוללה", "החיסכון בסוללה", ["[את] החיסכון בסוללה", "חיסכון בסוללה", "חסכון בסוללה", "[את] מצב חיסכון [בסוללה]", "חיסכון סוללה"], "Battery Saver", "לא אומת", [], []),
 ("dark", "ערכה כהה", "הערכה הכהה", ["[את] המצב הכהה", "מצב כהה", "[את] הערכה הכהה", "ערכה כהה", "[את] התצוגה הכהה"], "Dark Theme", "לא אומת", [], []),
 ("rotate", "סיבוב מסך", "סיבוב המסך", ["[את] סיבוב המסך", "סיבוב מסך", "[את] הסיבוב האוטומטי", "סיבוב אוטומטי"], "Force Screen Rotation", "לא אומת", [], []),
 ("sync", "סנכרון", "הסנכרון", ["[את] הסנכרון [האוטומטי]", "סנכרון [אוטומטי]"], "Autosync On/Off", "לא אומת", [], []),
 ("speaker", "רמקול", "הרמקול", ["[את] הרמקול", "רמקול"], "Speakerphone On/Off", "לא אומת",
  ["שים על רמקול", "תשים על רמקול", "העבר לרמקול", "תעביר לרמקול"], []),
 ("awake", "מסך דלוק", "", [], "Keep Device Awake", "לא אומת",
  ["השאר [את] המסך דלוק", "תשאיר [את] המסך דלוק", "אל תכבה [את] המסך", "שהמסך יישאר דלוק"],
  ["תן למסך להיכבות", "בטל מסך דלוק", "תבטל מסך דלוק", "הפסק להשאיר [את] המסך דלוק"]),
]

tools, table = [], []

def card(id_, name, desc, examples, code, reply, params=None, confirm=False):
    assert len(examples) <= 20, (id_, len(examples))
    c = {"id": id_, "name": name, "description": desc, "examples": examples}
    if params:
        c["params"] = params
    c["run"] = {"macro": MACRO, "text": code}
    if confirm:
        c["confirm"] = True
    c["reply"] = reply
    tools.append(c)

for key, name, the, nouns, action, need, xon, xoff in TOGGLES:
    for state, verbs, extra, word, ask in (("on", ON, xon, "הדלקה", "להדליק"), ("off", OFF, xoff, "כיבוי", "לכבות")):
        ex = [v + " " + n for n in nouns for v in verbs] + extra
        ex = ex[:20]
        what = the if the else "המסך הדלוק"
        if key == "awake":
            reply = "ביקשתי ממאקרו דרואיד " + ("להשאיר את המסך דלוק" if state == "on" else "לתת למסך להיכבות")
        elif key == "airplane":
            reply = "ביקשתי ממאקרו דרואיד " + ("להפעיל" if state == "on" else "לבטל") + " את מצב הטיסה"
        else:
            reply = "ביקשתי ממאקרו דרואיד " + ask + " את " + the
        card("md_%s_%s" % (key, state), "%s: %s" % (name, word), "%s של %s דרך MacroDroid" % (word, name), ex, "%s %s" % (key, state), reply)
    table.append(("%s on / %s off" % (key, key), name, action, need))

card("md_timeout", "כיבוי מסך אוטומטי", "קובע אחרי כמה דקות המסך נכבה, דרך MacroDroid",
     ["כבה [את] המסך אחרי {זמן}", "תכבה [את] המסך אחרי {זמן}", "כיבוי מסך אחרי {זמן}", "כיבוי המסך אחרי {זמן}",
      "זמן כיבוי מסך {זמן}", "שהמסך ייכבה אחרי {זמן}"],
     "timeout {זמן}", "ביקשתי ממאקרו דרואיד לכבות את המסך אחרי {זמן} דקות", params={"זמן": {"type": "minutes", "required": True}})
table.append(("timeout <דקות>", "כיבוי מסך אוטומטי", "Set Screen Timeout", "לא אומת"))

card("md_font_big", "גופן גדול", "מגדיל את הגופן של המכשיר דרך MacroDroid",
     ["הגדל [את] הגופן", "תגדיל [את] הגופן", "הגדל [את] הכתב", "תגדיל [את] הכתב", "הגדל [את] האותיות", "תגדיל [את] האותיות", "גופן גדול", "כתב גדול"],
     "font big", "ביקשתי ממאקרו דרואיד להגדיל את הגופן")
card("md_font_normal", "גופן רגיל", "מחזיר את הגופן של המכשיר לגודל רגיל דרך MacroDroid",
     ["הקטן [את] הגופן", "תקטין [את] הגופן", "הקטן [את] הכתב", "תקטין [את] הכתב", "הקטן [את] האותיות", "תקטין [את] האותיות", "גופן רגיל", "כתב רגיל"],
     "font normal", "ביקשתי ממאקרו דרואיד להחזיר את הגופן לגודל רגיל")
table.append(("font big / font normal", "גודל גופן", "Font Scale", "לא אומת"))

card("md_notif_clear", "ניקוי התראות", "מנקה את ההתראות דרך MacroDroid",
     ["נקה [את] ההתראות", "תנקה [את] ההתראות", "נקה [את] כל ההתראות", "תנקה [את] כל ההתראות", "מחק [את] כל ההתראות", "תמחק [את] כל ההתראות"],
     "notifications clear", "ביקשתי ממאקרו דרואיד לנקות את ההתראות")
table.append(("notifications clear", "ניקוי התראות", "Clear Notifications", "לא אומת"))

card("md_call_answer", "מענה לשיחה", "עונה לשיחה נכנסת דרך MacroDroid (שימושי בכלל, למשל כשמישהו מתקשר)",
     ["ענה לשיחה", "תענה לשיחה", "ענה לטלפון", "תענה לטלפון", "קבל [את] השיחה", "תקבל [את] השיחה"],
     "call answer", "ביקשתי ממאקרו דרואיד לענות לשיחה")
table.append(("call answer", "מענה לשיחה", "Answer Call", "לא אומת"))
card("md_call_reject", "דחיית שיחה", "דוחה שיחה נכנסת דרך MacroDroid",
     ["דחה [את] השיחה", "תדחה [את] השיחה", "סרב לשיחה", "תסרב לשיחה", "אל תענה לשיחה"],
     "call reject", "ביקשתי ממאקרו דרואיד לדחות את השיחה")
table.append(("call reject", "דחיית שיחה", "Call Reject", "לא אומת"))

card("md_kill_bg", "סגירת אפליקציות ברקע", "סוגר את האפליקציות שפועלות ברקע דרך MacroDroid",
     ["סגור [את] האפליקציות ברקע", "תסגור [את] האפליקציות ברקע", "סגור [את] כל האפליקציות", "תסגור [את] כל האפליקציות", "נקה [את] הזיכרון", "תנקה [את] הזיכרון"],
     "apps kill", "ביקשתי ממאקרו דרואיד לסגור את האפליקציות ברקע")
table.append(("apps kill", "סגירת אפליקציות ברקע", "Kill Background Processes", "לא אומת"))

json.dump({"tools": tools}, open(sys.argv[1], "w", encoding="utf-8"), ensure_ascii=False, indent=1)
with open(sys.argv[2], "w", encoding="utf-8") as f:
    f.write("| מה מגיע ב-text | מה זה | הפעולה ב-MacroDroid | מה היא דורשת |\n|---|---|---|---|\n")
    for code, name, action, need in table:
        f.write("| %s | %s | %s | %s |\n" % (" / ".join("`%s`" % c.strip() for c in code.split("/")), name, action, need))
print("tools:", len(tools), "codes:", sum(2 if "/" in t[0] else 1 for t in table), file=sys.stderr)
