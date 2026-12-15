"""The function schema the model outputs, and each function's canonical Hebrew request for the app's rules.

Output format (one call per line):  name(arg="value", arg2="value")   |  none()
Conventions (as nlu/schema/schema_v2.json): time "H:MM" when am/pm unknown, "HH:MM" 24h when known;
date today|tomorrow|day_after|sun..sat; durations "20m", "1h30m", "45s"; places @HERE @HOME @WORK.
"""
import re

FUNCS = {
    # name: (Hebrew description, args)
    "time": ("מה השעה", []),
    "date": ("תאריך (hebrew=yes לתאריך עברי)", ["hebrew"]),
    "parasha": ("פרשת השבוע (next=yes לשבוע הבא)", ["next"]),
    "zmanim": ("זמני היום: which=sunrise|sunset|candles|havdala|all", ["which"]),
    "holiday": ("כמה ימים לחג", ["name"]),
    "daf_yomi": ("הדף היומי", []),
    "daily": ("סיכום יומי / בוקר טוב", []),
    "agenda": ("מה ביומן: day=today|tomorrow|week", ["day"]),
    "call": ("שיחת טלפון", ["contact", "phone"]),
    "number": ("מספר הטלפון של איש קשר", ["contact"]),
    "sms": ("שליחת הודעה", ["contact", "phone", "message"]),
    "whatsapp": ("הודעה בוואטסאפ", ["contact", "message"]),
    "recent_calls": ("מי התקשר", []),
    "messages": ("הודעות חדשות", []),
    "notifications": ("ההתראות", []),
    "reminder": ("תזכורת", ["task", "time", "in", "date"]),
    "reminders": ("רשימת התזכורות", []),
    "alarm": ("שעון מעורר", ["time", "in", "date"]),
    "timer": ("טיימר", ["duration"]),
    "stopwatch": ("סטופר", []),
    "note": ("רישום פתק", ["text"]),
    "notes": ("הפתקים", []),
    "shopping_add": ("הוספה לרשימת הקניות", ["item"]),
    "shopping_list": ("רשימת הקניות", []),
    "calc": ("חישוב", ["expr"]),
    "battery": ("מצב הסוללה", []),
    "battery_saver": ("חיסכון בסוללה", []),
    "flashlight": ("פנס: state=on|off", ["state"]),
    "sound_mode": ("מצב צלצול: mode=silent|vibrate|ring|dnd", ["mode"]),
    "volume": ("עוצמה: dir=up|down|mute|max|set", ["dir", "level"]),
    "brightness": ("בהירות: dir=up|down|set", ["dir", "level"]),
    "music": ("מוזיקה: action=play|pause|next|stop", ["action"]),
    "camera": ("מצלמה: selfie=yes", ["selfie"]),
    "record": ("הקלטה", []),
    "where_am_i": ("איפה אני", []),
    "navigate": ("ניווט ברכב/ברגל", ["to", "from", "mode", "app"]),
    "open_app": ("פתיחת אפליקציה", ["app"]),
    "wifi": ("וויפי", ["state"]),
    "bluetooth": ("בלוטות'", ["state"]),
    "read_screen": ("הקראת המסך", []),
    "my_commands": ("הפקודות שלי", []),
    "my_tools": ("הכלים שלי", []),
    "my_rules": ("הכללים שלי", []),
    "help": ("עזרה", []),
    "new_command": ("פקודה חדשה: כשאני אומר X תעשה Y", ["phrase", "action"]),
    "minyan": ("המניין הקרוב: prayer=שחרית|מנחה|ערבית", ["prayer", "place"]),
    "wiki": ("שאלת ידע", ["query"]),
    "weather": ("מזג אוויר", ["place", "when"]),
    "web_search": ("חיפוש באינטרנט", ["query"]),
    # transit (Moovidos), as schema_v2
    "departures": ("זמני יציאה בתחנה", ["line", "stop", "stop_code", "direction", "time", "date"]),
    "route": ("מסלול בתחבורה ציבורית", ["to", "from", "time", "date", "arrive_by"]),
    "nearby_stops": ("תחנות קרובות", ["place"]),
    "search_stop": ("חיפוש תחנה", ["stop", "stop_code"]),
    "line_info": ("מידע על קו", ["line", "direction", "via", "operator"]),
    "schedule": ("לוח זמנים של קו: which=first|last|all", ["line", "which", "stop", "stop_code", "direction", "date"]),
    "transit_dial": ("חיוג למוקד הקווים", ["line", "stop", "stop_code"]),
    "none": ("לא בקשה לעוזר / לא ברור", []),
}

CALL_RE = re.compile(r'^([a-z_]+)\((.*)\)$')
ARG_RE = re.compile(r'([a-z_]+)="((?:[^"\\]|\\.)*)"')


def fmt(name, args=None):
    args = {k: v for k, v in (args or {}).items() if v not in (None, "")}
    order = FUNCS[name][1]
    parts = [f'{k}="{str(args[k])}"' for k in order if k in args]
    return f"{name}({', '.join(parts)})"


def parse(line):
    """'name(a="x")' -> (name, {a: x}) or None when invalid."""
    m = CALL_RE.match(line.strip())
    if not m or m.group(1) not in FUNCS:
        return None
    args = dict(ARG_RE.findall(m.group(2)))
    if any(k not in FUNCS[m.group(1)][1] for k in args):
        return None
    return m.group(1), args


def parse_all(text):
    calls = []
    for line in text.strip().split("\n"):
        if not line.strip():
            continue
        c = parse(line)
        if c is None:
            return None
        calls.append(c)
    return calls or None


def _le(x):
    return f"ל-{x}" if x[:1].isdigit() else f"ל{x}"


def _mi(x):
    return f"מ-{x}" if x[:1].isdigit() else f"מ{x}"


def dur_he(d):
    """'1h30m' -> '90 דקות', '20m' -> '20 דקות', '45s' -> '45 שניות', '1h' -> 'שעה'."""
    m = re.fullmatch(r'(?:(\d+)h)?(?:(\d+)m)?(?:(\d+)s)?', d or "")
    if not m or not any(m.groups()):
        return None
    h, mi, s = (int(x or 0) for x in m.groups())
    sec = h * 3600 + mi * 60 + s
    if sec == 3600: return "שעה"
    if sec == 60: return "דקה"
    if sec % 60 == 0: return f"{sec // 60} דקות"
    return f"{sec} שניות"


DAYS = {"today": "", "tomorrow": "מחר ", "day_after": "מחרתיים ", "sun": "ביום ראשון ", "mon": "ביום שני ",
        "tue": "ביום שלישי ", "wed": "ביום רביעי ", "thu": "ביום חמישי ", "fri": "ביום שישי ", "sat": "בשבת "}


def at_he(t):
    """'7:30' (am/pm unknown) -> 'ב-7:30'; '07:30' -> 'ב-7:30 בבוקר'; '19:30' -> 'ב-19:30' (as NluFallback.at)."""
    m = re.fullmatch(r'(\d{1,2}):(\d{2})', t or "")
    if not m:
        return None
    h, mi = int(m.group(1)), int(m.group(2))
    hm = f"{h}:{mi:02d}"
    if len(m.group(1)) == 1:
        return f"ב-{hm}"
    if h <= 4: return f"ב-{hm} בלילה"
    if h <= 11: return f"ב-{hm} בבוקר"
    if h == 12: return f"ב-{hm} בצהריים"
    return f"ב-{hm}"


def when_he(a):
    if a.get("in"):
        d = dur_he(a["in"])
        return f"בעוד {d}" if d else None
    day = DAYS.get(a.get("date") or "today", "")
    if a.get("time"):
        t = at_he(a["time"])
        return (day + t) if t else None
    return day.strip() or None


PLACE = {"@HOME": "הביתה", "@WORK": "לעבודה"}


def canonical(name, a):
    """The request in the rules' own phrasing, or None when something needed is missing."""
    g = a.get
    if name == "time": return "מה השעה"
    if name == "date": return "מה התאריך העברי" if g("hebrew") == "yes" else "מה התאריך"
    if name == "parasha": return "מה פרשת השבוע הבא" if g("next") == "yes" else "מה פרשת השבוע"
    if name == "zmanim":
        return {"sunrise": "מתי הזריחה", "sunset": "מתי השקיעה", "candles": "מתי הדלקת נרות",
                "havdala": "מתי יוצאת שבת"}.get(g("which"), "זמני היום")
    if name == "holiday": return f"כמה ימים {_le(g('name'))}" if g("name") else None
    if name == "daf_yomi": return "מה הדף היומי"
    if name == "daily": return "בוקר טוב"
    if name == "agenda": return {"tomorrow": "מה יש לי מחר", "week": "מה יש לי השבוע"}.get(g("day"), "מה יש לי היום")
    if name == "call":
        to = g("phone") or g("contact")
        return f"תתקשר {_le(to)}" if to else None
    if name == "number": return f"מה המספר של {g('contact')}" if g("contact") else None
    if name == "sms":
        to = g("phone") or g("contact")
        return f"שלח הודעה {_le(to)}" + (f" {g('message')}" if g("message") else "") if to else None
    if name == "whatsapp":
        return f"שלח בוואטסאפ {_le(g('contact'))}" + (f" {g('message')}" if g("message") else "") if g("contact") else None
    if name == "recent_calls": return "מי התקשר"
    if name == "messages": return "יש לי הודעות חדשות"
    if name == "notifications": return "מה ההתראות שלי"
    if name == "reminder":
        if not g("task"): return None
        w = when_he(a)
        return f"תזכיר לי {w} {g('task')}" if w else f"תזכיר לי {g('task')}"
    if name == "reminders": return "מה התזכורות"
    if name == "alarm":
        w = when_he(a)
        return f"תעיר אותי {w}" if w and (g("in") or g("time")) else None
    if name == "timer":
        d = dur_he(g("duration"))
        return f"טיימר {_le(d)}" if d else None
    if name == "stopwatch": return "הפעל סטופר"
    if name == "note": return f"רשום פתק {g('text')}" if g("text") else None
    if name == "notes": return "מה רשמתי"
    if name == "shopping_add": return f"תוסיף {g('item')} לרשימת הקניות" if g("item") else None
    if name == "shopping_list": return "הצג את רשימת הקניות"
    if name == "calc": return f"כמה זה {g('expr')}" if g("expr") else None
    if name == "battery": return "כמה סוללה"
    if name == "battery_saver": return "הגדרות חיסכון בסוללה"
    if name == "flashlight": return "כבה את הפנס" if g("state") == "off" else "הדלק פנס"
    if name == "sound_mode":
        return {"silent": "מצב שקט", "vibrate": "מצב רטט", "ring": "הפעל צלצול", "dnd": "נא לא להפריע"}.get(g("mode"))
    if name == "volume":
        d = g("dir")
        if d == "set": return f"עוצמה {g('level')} אחוז" if g("level") else None
        return {"down": "הנמך את הקול", "mute": "השתק", "max": "עוצמה מקסימלית"}.get(d, "הגבר את הקול")
    if name == "brightness":
        d = g("dir")
        if d == "set": return f"בהירות {g('level')} אחוז" if g("level") else None
        return "תוריד את הבהירות" if d == "down" else "תעלה את הבהירות"
    if name == "music":
        return {"pause": "השהה", "next": "השיר הבא", "stop": "עצור את המוזיקה"}.get(g("action"), "נגן מוזיקה")
    if name == "camera": return "צלם סלפי" if g("selfie") == "yes" else "צלם תמונה"
    if name == "record": return "תקליט"
    if name == "where_am_i": return "איפה אני"
    if name == "navigate":
        if not g("to"): return None
        to = PLACE.get(g("to")) or _le(g("to"))
        s = f"נווט {to}" if not g("from") or g("from") == "@HERE" else f"נווט {_mi(g('from'))} {to}"
        if g("mode") == "walk": s += " ברגל"
        if g("app"): s += f" עם {g('app')}"
        return s
    if name == "open_app": return f"פתח את {g('app')}" if g("app") else None
    if name == "wifi": return "הגדרות WiFi"
    if name == "bluetooth": return "הגדרות בלוטות׳"
    if name == "read_screen": return "הקרא את המסך"
    if name == "my_commands": return "הפקודות שלי"
    if name == "my_tools": return "הכלים שלי"
    if name == "my_rules": return "הכללים שלי"
    if name == "help": return "עזרה"
    if name == "new_command":
        return f"כשאני אומר {g('phrase')} תעשה {g('action')}" if g("phrase") and g("action") else "הוסף פקודה"
    if name == "minyan": return f"מניין {g('prayer') or ''}".strip() + (f" ב{g('place')}" if g("place") else "")
    if name == "wiki": return f"מה זה {g('query')}" if g("query") else None
    if name == "weather": return "מזג אוויר" + (f" ב{g('place')}" if g("place") else "")
    if name == "web_search": return f"חפש באינטרנט {g('query')}" if g("query") else None
    if name == "departures":
        where = g("stop_code") or g("stop")
        line = g("line")
        if line and where: return f"מתי מגיע קו {line} לתחנה {where}"
        if line and g("direction"): return f"מתי מגיע קו {line} לכיוון {g('direction')}"
        if where in (None, "@HERE"): return f"מתי מגיע קו {line} לתחנה הקרובה" if line else "מתי האוטובוס הבא בתחנה הקרובה"
        return f"מתי האוטובוס הבא בתחנה {where}"
    if name == "route":
        if not g("to"): return "איך מגיעים באוטובוס"
        to = PLACE.get(g("to")) or _le(g("to"))
        fr = g("from")
        return f"איך מגיעים באוטובוס {_mi(fr)} {to}" if fr and fr != "@HERE" else f"איך מגיעים באוטובוס {to}"
    if name == "nearby_stops":
        p = g("place")
        return "תחנות קרובות" if not p or p == "@HERE" else f"תחנות ליד {p}"
    if name == "search_stop":
        w = g("stop_code") or g("stop")
        return f"חפש תחנה {w}" if w else None
    if name == "line_info":
        if not g("line"): return None
        return f"לאן נוסע קו {g('line')}" + (f" של {g('operator')}" if g("operator") else "")
    if name == "schedule":
        if not g("line"): return None
        return f"מתי האוטובוס {'הראשון' if g('which') == 'first' else 'האחרון'} של קו {g('line')}"
    if name == "transit_dial":
        w = g("stop_code") or g("stop")
        return f"חייג למוקד של קו {g('line')} בתחנה {w}" if g("line") and w else None
    if name == "none": return None
    raise KeyError(name)


# Words the model sometimes writes for the special places; the app's rules want the marks.
PLACE_WORDS = {"@HOME": {"הבית", "בית", "הביתה", "ביתי", "הבית שלי", "בית שלי"},
               "@WORK": {"העבודה", "עבודה", "העבודה שלי", "המשרד", "משרד"},
               "@HERE": {"כאן", "פה", "המקום שלי", "המיקום שלי", "איפה שאני", "הנה"}}
PLACE_ARGS = {"to", "from", "place", "stop"}


def normalize(calls):
    """Turns place words into the marks (הבית -> @HOME) and drops a call that repeats the one before it."""
    if not calls: return calls
    out = []
    for name, a in calls:
        a = dict(a)
        for k in list(a):
            if k in PLACE_ARGS:
                v = a[k].strip()
                for mark, words in PLACE_WORDS.items():
                    if v in words: a[k] = mark
        if out and out[-1] == (name, a): continue
        out.append((name, a))
    return out
