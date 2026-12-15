"""קובץ השוואה לבדיקת LlmCalls.kt: לכל קריאה - הניסוח הקנוני שהגרסה בפייתון מפיקה (ותוצאת normalize לפלט מלא)."""
import json, random, sys
sys.path.insert(0, '/home/user/ozer-llm')
import tools

random.seed(7)
rows = [json.loads(l) for f in ('data2/train.jsonl', 'data2/val.jsonl') for l in open('/home/user/ozer-llm/' + f, encoding='utf-8')]
by = {}
for r in rows:
    for c in r['calls']:
        p = tools.parse(c)
        if not p: continue
        by.setdefault(p[0], set()).add(c)
calls = []
for name in sorted(by):
    xs = sorted(by[name]); random.shuffle(xs)
    # כל צירוף שונה של ארגומנטים לפחות פעם אחת
    seen = {}
    for c in xs:
        k = tuple(sorted(tools.parse(c)[1]))
        if seen.get(k, 0) < 3:
            seen[k] = seen.get(k, 0) + 1
            calls.append(c)
out = []
for c in calls:
    n, a = tools.parse(c)
    if n in tools.TRANSIT if hasattr(tools, 'TRANSIT') else False: continue
    try:
        canon = tools.canonical(n, a)
    except Exception as e:
        canon = None
    out.append({'call': c, 'canon': canon})
# פלטים מלאים: כמה שורות, מקום במילים, חזרה
multi = [
    'route(to="ספריית מוריה", from="הבית")',
    'flashlight(state="on")\nflashlight(state="on")\nwifi(state="off")',
    'none()',
    'alarm(time="7:00", date="tomorrow")\nreminder(task="לקנות חלב", time="18:00")',
    'departures(stop="כאן", line="1")',
    'garbage text',
    'sms(to="משה", text="אני מאחר ו מגיע בעוד רבע שעה")',
]
for m in multi:
    out.append({'out': m, 'calls': [tools.fmt(n, a) for n, a in (tools.normalize(tools.parse_all(m)) or [])]})
json.dump(out, open(sys.argv[1], 'w', encoding='utf-8'), ensure_ascii=False, indent=0)
print(len(out), 'rows;', sum(1 for o in out if o.get('canon') is None and 'call' in o), 'without canon')
