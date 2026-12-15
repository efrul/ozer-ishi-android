# Labels for the 30 complex requests (complex_requests_v1). HELD OUT: never train on these.
# chain / routine need abilities the call format doesn't have (passing one answer into the next, rules);
# they are reported, not scored.
C = {
"CX0001": ("multi", [['flashlight(state="on")', 'volume(dir="up")']]),
"CX0002": ("multi", [['alarm(time="6:30")', 'reminder(task="לקחת את התרופה", time="8:00")']]),
"CX0003": ("multi", [['battery()', 'time()']]),
"CX0004": ("multi", [['wifi(state="off")', 'bluetooth(state="on")', 'timer(duration="10m")']]),
"CX0005": ("multi", [['sms(contact="אמא", message="אני בדרך")', 'navigate(to="@HOME")']]),
"CX0006": ("multi", [['departures(line="74")', 'departures(line="18")']]),
"CX0007": ("multi", [['flashlight(state="on")', 'wifi(state="off")']]),
"CX0008": ("multi", [['shopping_add(item="חלב")', 'reminder(task="*", time="08:00", date="tomorrow")']]),
"CX0009": ("multi", [['parasha()', 'zmanim(which="candles")']]),
"CX0010": ("multi", [['open_app(app="וייז")', 'music(action="play")']]),
"CX0011": ("multi", [['none()', 'flashlight(state="on")'], ['flashlight(state="on")']]),
"CX0026": ("single", [['calc(expr="*")']]),
"CX0027": ("single", [['sms(contact="ורד", message="אני קונה לחם וחלב")']]),
"CX0028": ("single", [['shopping_add(item="עגבניות ומלפפונים")'], ['shopping_add(item="עגבניות")', 'shopping_add(item="מלפפונים")']]),
"CX0029": ("unclear", None),
"CX0030": ("single", [['sms(contact="אבא", message="האוטובוס יצא ואגיע בשמונה")']]),
}
# today's app (probe on 2026-12-15): right on CX0026-28 and CX0030; on the multi ones it does only the first part
# (CX0007 even turns the light off), CX0003 and CX0009 answer one of the two.
TODAY_OK = {"CX0026", "CX0027", "CX0028", "CX0030"}
