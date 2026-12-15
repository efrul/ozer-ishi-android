"""Locked test (292 rows, schema_v2 intents) per configuration, from saved runs only (no model runs here).
Gemma v2 and the shipped classifier: runs/locked_r2lite.json (the one run of 15.12). DictaBERT-tiny: DICTA_JSON, a list of
[label, prob] per row in the locked file's order, from its one run. The locked test has no rules layer: it checks the
understanding layer alone. "as in the app" = a classifier acts only when its intent is in scope and conf >= its threshold;
otherwise it is OUT_OF_SCOPE (nothing done) or, in a cascade, the next layer decides.
Usage: locked.py [DICTA_JSON]"""
import sys, json
sys.path.insert(0, "/home/user/ozer-llm/bench"); sys.path.insert(0, "/home/user/ozer-llm")
import bench, tools
R = json.load(open("/home/user/ozer-llm/runs/locked_r2lite.json", encoding="utf-8"))["rows"]
EXEC = 0.56  # Nlu.executeAt in the app
TRANSIT = {"GET_DEPARTURES", "FIND_ROUTE", "NEARBY_STOPS", "SEARCH_STOP", "LINE_INFO", "LINE_SCHEDULE", "TRANSIT_DIAL"}
D2I = {"call": "MAKE_CALL", "sms": "SEND_SMS", "whatsapp": "SEND_SMS", "reply_msg": "SEND_SMS", "alarm_set": "SET_ALARM",
       "reminder_add": "SET_REMINDER", "timer": "SET_TIMER", "time": "GET_TIME_DATE", "date": "GET_TIME_DATE",
       "hebdate": "GET_TIME_DATE", "zmanim": "GET_TIME_DATE", "shabbat": "GET_TIME_DATE", "datetime_query": "GET_TIME_DATE",
       "wifi": "TOGGLE_WIFI", "bluetooth": "TOGGLE_BLUETOOTH", "volume_up": "SET_VOLUME", "volume_down": "SET_VOLUME",
       "volume_set": "SET_VOLUME", "volume_mute": "SET_VOLUME", "silent": "SET_VOLUME", "vibrate": "SET_VOLUME",
       "ring_normal": "SET_VOLUME", "dnd_on": "SET_VOLUME", "dnd_off": "SET_VOLUME", "audio_volume_up": "SET_VOLUME",
       "audio_volume_down": "SET_VOLUME", "audio_volume_mute": "SET_VOLUME", "audio_volume_other": "SET_VOLUME",
       "flashlight_on": "FLASHLIGHT", "flashlight_off": "FLASHLIGHT", "battery": "BATTERY_STATUS",
       "weather_query": "WEATHER_QUERY", "wiki": "WEB_SEARCH", "qa_factoid": "WEB_SEARCH", "qa_definition": "WEB_SEARCH",
       "app_open": "OPEN_APP", "camera": "OPEN_APP", "selfie": "OPEN_APP", "alarm_query": "OUT_OF_SCOPE"}
def score(name, preds, rows=R):
    offered = "—"
    idx = [i for i, r in enumerate(R) if r in rows]
    ok = sum(preds[i] == R[i]["gold"] for i in idx)
    oos = [i for i in idx if R[i]["gold"] == "OUT_OF_SCOPE"]
    acted_wrong = sum(preds[i] != R[i]["gold"] and preds[i] != "OUT_OF_SCOPE" for i in idx)
    if "הצעה לא נספרת" in name or "שניהם כמו" in name:
        offered = str(sum(OFFERED_RIGHT[i] and preds[i] == "OUT_OF_SCOPE" for i in idx))
    return f"| {name} | {ok}/{len(idx)} ({100 * ok / len(idx):.1f}%) | {offered} | {acted_wrong} | {sum(preds[i] == 'OUT_OF_SCOPE' for i in oos)}/{len(oos)} |"
def gemma_app(r):  # in the app a device change is only offered ("did you mean"), so it is not counted as done
    calls = tools.normalize(tools.parse_all(r["model_out"])) if r["model_out"] else None
    return "OUT_OF_SCOPE" if calls and calls[0][0] in bench.OFFER else r["model"]
GA = [gemma_app(r) for r in R]
OFFERED_RIGHT = [g == "OUT_OF_SCOPE" and r["model"] == r["gold"] != "OUT_OF_SCOPE" for g, r in zip(GA, R)]
clf_app = [r["clf"] if r["clf"] != "OUT_OF_SCOPE" and r["clf_conf"] >= EXEC else "OUT_OF_SCOPE" for r in R]
P = {"המסווג של היום, הבחירה הראשונה שלו (כמו בבדיקה הנעולה של המאגר)": [r["clf"] for r in R],
     "המסווג של היום, כמו באפליקציה (פועל רק מעל 0.56)": clf_app,
     "Gemma v2 לבד": [r["model"] for r in R],
     "Gemma v2 לבד, כמו באפליקציה (הצעה לא נספרת)": GA,
     "המסווג (כמו באפליקציה) ואז Gemma v2": [c if c != "OUT_OF_SCOPE" else r["model"] for c, r in zip(clf_app, R)],
     "המסווג ואז Gemma v2, שניהם כמו באפליקציה": [c if c != "OUT_OF_SCOPE" else g for c, g in zip(clf_app, GA)]}
if len(sys.argv) > 1:
    D = json.load(open(sys.argv[1], encoding="utf-8")); assert len(D) == len(R)
    dl = [D2I.get(l, "OUT_OF_SCOPE") for l, p in D]
    P["DictaBERT-tiny לבד, הבחירה הראשונה"] = dl
    for t in (0.5, 0.8):
        dt = [d if p >= t else "OUT_OF_SCOPE" for d, (l, p) in zip(dl, D)]
        P[f"DictaBERT-tiny כמו באפליקציה (סף {t})"] = dt
        P[f"DictaBERT-tiny (סף {t}) ואז Gemma v2, שניהם כמו באפליקציה"] = [d if d != "OUT_OF_SCOPE" else g for d, g in zip(dt, GA)]
nt = [r for r in R if r["gold"] not in TRANSIT]
for title, rows in (("כל 292 הבקשות", R), (f"בלי התחבורה ({len(nt)} בקשות; ל-DictaBERT של המחקר אין תוויות תחבורה)", nt)):
    print(f"\n{title}\n\n| צירוף | נכון | ועוד הוצע נכון (הקשה אחת) | ביצע כוונה שגויה | מחוץ לתחום ולא עשה כלום |\n|---|---|---|---|---|")
    for k, v in P.items(): print(score(k, v, rows))
