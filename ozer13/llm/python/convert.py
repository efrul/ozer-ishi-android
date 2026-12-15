"""App intent + slots (schema_v2) -> calls in our format. Shared by the data build and the dev evaluation."""
import re
import tools

APP_NAMES = {
    "whatsapp": "וואטסאפ", "moovidos": "מובידוס", "camera": "המצלמה", "gallery": "הגלריה", "settings": "ההגדרות",
    "calculator": "המחשבון", "clock": "השעון", "calendar": "היומן", "contacts": "אנשי הקשר", "phone": "החייגן",
    "messages": "ההודעות", "chrome": "כרום", "youtube": "יוטיוב", "gmail": "ג׳ימייל", "maps": "מפות", "waze": "וייז",
    "play_store": "חנות Play", "files": "הקבצים", "recorder": "הרשמקול", "notes": "הפתקים", "music": "המוזיקה",
    "radio": "הרדיו", "telegram": "טלגרם", "zoom": "זום", "spotify": "ספוטיפיי", "facebook": "פייסבוק",
    "instagram": "אינסטגרם", "moovit": "מוביט", "gett": "גט", "pango": "פנגו", "bit": "ביט",
}
KNOWN_PART = re.compile(r"בבוקר|בערב|בלילה|בצהריים|צהריים|אחר הצהריים|אחרי הצהריים|אחה\"צ|לפנות בוקר")


def compact(sec):
    sec = int(float(sec))
    h, r = divmod(sec, 3600)
    m, s = divmod(r, 60)
    out = (f"{h}h" if h else "") + (f"{m}m" if m else "") + (f"{s}s" if s else "")
    return out or "0s"


def fix_time(v, text, meta=None):
    """'H:MM' when am/pm wasn't said, 'HH:MM' when it was (or the hour is 13+)."""
    p = str(v).split(":")
    try:
        h, m = int(p[0]), int(p[1]) if len(p) > 1 else 0
    except ValueError:
        return None
    amb = None
    if meta is not None and "time_ambiguous" in meta:
        amb = str(meta["time_ambiguous"]).lower() == "true"
    if amb is None:
        amb = h < 13 and not KNOWN_PART.search(text) and h != 0
    if h >= 13 or h == 0:
        amb = False
    return f"{h}:{m:02d}" if amb else f"{h:02d}:{m:02d}"


def to_calls(intent, s, text, meta=None):
    """Returns [(name, args)] or None when the example can't be expressed."""
    g = lambda k: (None if s.get(k) in (None, "", [], False) else str(s.get(k)))
    tm = lambda: fix_time(s["time"], text, meta) if g("time") else None
    here = lambda v: None if v == "@HERE" else v
    I = intent
    if I == "OUT_OF_SCOPE": return [("none", {})]
    if I == "GET_DEPARTURES":
        a = dict(line=g("line"), stop=here(g("stop")), stop_code=g("stop_code"), direction=g("direction"), time=tm(), date=g("date"))
        return [("departures", a)]
    if I == "FIND_ROUTE":
        if not g("to") and not g("from"): return [("route", {})]
        return [("route", {"to": g("to"), "from": g("from"), "time": tm(), "date": g("date"),
                           "arrive_by": "yes" if s.get("arrive_by") in (True, "True", "true", "yes") else None})]
    if I == "NEARBY_STOPS": return [("nearby_stops", {"place": here(g("place"))})]
    if I == "SEARCH_STOP": return [("search_stop", {"stop": g("stop"), "stop_code": g("stop_code")})]
    if I == "LINE_INFO": return [("line_info", {"line": g("line"), "direction": g("direction"), "via": g("via")})]
    if I == "LINE_SCHEDULE":
        return [("schedule", {"line": g("line"), "which": g("which"), "stop": here(g("stop")), "stop_code": g("stop_code"),
                              "direction": g("direction"), "date": g("date")})]
    if I == "TRANSIT_DIAL": return [("transit_dial", {"line": g("line"), "stop": here(g("stop")), "stop_code": g("stop_code")})]
    if I == "OPEN_APP":
        a = g("app")
        if not a: return None
        n = APP_NAMES.get(a, a)
        if n not in text and n.startswith("ה") and n[1:] in text: n = n[1:]
        return [("open_app", {"app": n})]
    if I == "MAKE_CALL":
        c = g("contact")
        if c and c.startswith("@"): c = None
        if not c and not g("phone"): return None
        return [("call", {"contact": c, "phone": g("phone")})]
    if I == "SEND_SMS":
        c = g("contact")
        if c and c.startswith("@"): c = None
        if not c and not g("phone"): return None
        return [("sms", {"contact": c, "phone": g("phone"), "message": g("message")})]
    if I == "SET_ALARM":
        return [("alarm", {"time": tm(), "in": compact(s["in"]) if g("in") else None, "date": g("date")})]
    if I == "SET_REMINDER":
        return [("reminder", {"task": g("task"), "time": tm(), "in": compact(s["in"]) if g("in") else None, "date": g("date")})]
    if I == "SET_TIMER":
        return [("timer", {"duration": compact(s["duration"]) if g("duration") else None})]
    if I == "GET_TIME_DATE":
        w = g("what")
        if w == "time" or (w is None and not g("date")): return [("time", {})]
        if w == "hebrew_date": return [("date", {"hebrew": "yes"})]
        return [("date", {})]
    if I == "BATTERY_STATUS": return [("battery", {})]
    if I == "TOGGLE_WIFI": return [("wifi", {"state": g("state")})]
    if I == "TOGGLE_BLUETOOTH": return [("bluetooth", {"state": g("state")})]
    if I == "FLASHLIGHT": return [("flashlight", {"state": "off" if g("state") == "off" else "on"})]
    if I == "SET_VOLUME":
        d = g("vol_dir") or "up"
        if d == "vibrate": return [("sound_mode", {"mode": "vibrate"})]
        if d == "set" and not g("level"): return None
        return [("volume", {"dir": d, "level": g("level") if d == "set" else None})]
    if I == "WEATHER_QUERY": return [("weather", {"place": here(g("place")), "when": g("when") if g("when") != "now" else None})]
    if I == "WEB_SEARCH":
        return [("web_search", {"query": g("query")})] if g("query") else None
    return None


def clean(calls):
    return [(n, {k: v for k, v in a.items() if v is not None}) for n, a in calls]


def lines(calls):
    return [tools.fmt(n, a) for n, a in clean(calls)]
