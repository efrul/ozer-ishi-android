"""בקשות מורכבות במודל שפה עם כלים (בפורמט הכלים שהמודל אומן עליו): האם הוא קורא לכל הכלים הנדרשים, בסדר
הנכון ועם הפרטים הנכונים, משתמש בתוצאה של כלי אחד בכלי הבא (שרשרת), ושומר שגרה בלי לבצע אותה.

  NLU_BF16=1 python -I nlu_compound_llm.py <compound.tsv> <תיקיית מודל> <שם> <פלט.md> [מספר בקשות, או קבוצות: c1,c23,c35]

לולאה: המודל כותב; כל <tool_call> מקבל תשובה מדומה (STUB: אנשי קשר, יומן, זמנים, הודעות...) ומוחזר כתור
"tool", עד 5 סבבים או עד תשובה בלי קריאה. פעולות "מתבצעות" רק ברישום. החלק הקבוע של ההנחיה (המערכת והכלים)
מחושב פעם אחת, ואחרי כל סבב המטמון נחתך חזרה לאורך שלו (crop) - בלי עותק לכל סבב: עותקים של ~330MB בכל סבב
ניפחו את הזיכרון עד 13.9GB, והבקשות האטו מ-10 שניות ל-11 דקות. לכל בקשה נשמר המעקב המלא (<פלט>-<שם>.jsonl) - לקרוא כמה ביד לפני שמסיקים.
"""
import collections
import ctypes
import gc
import json
import os
import re
import statistics
import sys
import time

import torch

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from compound_score import steps  # noqa: E402
from corpus_score import ok  # noqa: E402

SYSTEM = ("You are a Hebrew voice assistant on an offline Android phone. Fulfil the user's request by calling the "
          "functions. A request may ask for several things: call a function for each of them, in order. When a step "
          "needs information (a phone number, a time, a message, an address), get it with a function first and use "
          "the result. When the user asks to set up a command or routine for later (\"when I say X, do Y\", \"every "
          "morning at 7 ...\"), call routine_add and do not run its steps now. Use only the given functions; if "
          "nothing fits, say so briefly in Hebrew. When done, answer the user briefly in Hebrew.")

S, N, B, A = "string", "number", "boolean", "array"
# שם: (תיאור, {פרמטר: (סוג, תיאור)}, חובה, קריאה-בלבד)
TOOLS = {
    "time": ("Say the current time", {}, [], True),
    "date": ("Say today's Gregorian date", {}, [], True),
    "hebdate": ("Say today's Hebrew (Jewish calendar) date", {}, [], True),
    "parasha": ("Say this week's Torah portion (parasha)", {}, [], True),
    "dafyomi": ("Say today's Daf Yomi page", {}, [], True),
    "rambam": ("Say today's daily Rambam chapter", {}, [], True),
    "omer": ("Say today's Omer count", {}, [], True),
    "battery": ("Say the battery level", {}, [], True),
    "zmanim": ("Get today's halachic times (sunrise, sunset and more) and the current time", {}, [], True),
    "shabbat": ("Get this week's Shabbat candle-lighting and Shabbat-end times", {}, [], True),
    "agenda": ("Read calendar events", {"day": (S, "today, tomorrow or a date")}, [], True),
    "messages_read": ("Read recent SMS/WhatsApp messages", {"sender": (S, "only from this contact (optional)")}, [], True),
    "notifs_read": ("Read the phone's notifications", {}, [], True),
    "calls_log": ("Get the recent calls: who called and when", {}, [], True),
    "contact_number": ("Look up a contact's phone number", {"name": (S, "contact name")}, ["name"], True),
    "where_am_i": ("Get the current address", {}, [], True),
    "notes_list": ("List the saved notes", {}, [], True),
    "calc": ("Calculate an arithmetic expression", {"expression": (S, "e.g. 12*7")}, ["expression"], True),
    "my_commands": ("List the user's saved commands and routines", {}, [], True),
    "flashlight_on": ("Turn the flashlight on", {}, [], False),
    "flashlight_off": ("Turn the flashlight off", {}, [], False),
    "silent": ("Set the ringer to silent", {}, [], False),
    "vibrate": ("Set the ringer to vibrate", {}, [], False),
    "dnd_on": ("Turn on Do Not Disturb", {}, [], False),
    "volume_up": ("Raise the media volume", {}, [], False),
    "volume_down": ("Lower the media volume", {}, [], False),
    "brightness": ("Change the screen brightness", {"level": (S, "up, down, or 0-100")}, ["level"], False),
    "wifi": ("Turn Wi-Fi on or off", {"on": (B, "true to turn on")}, ["on"], False),
    "bluetooth": ("Turn Bluetooth on or off", {"on": (B, "true to turn on")}, ["on"], False),
    "alarm_set": ("Set an alarm clock", {"time": (S, "HH:MM, 24h")}, ["time"], False),
    "timer": ("Start a countdown timer", {"minutes": (N, "length in minutes")}, ["minutes"], False),
    "reminder_add": ("Add a reminder", {"text": (S, "what to remind"), "when": (S, "time or date, e.g. 18:30 or tomorrow 09:00")},
                     ["text", "when"], False),
    "event_add": ("Add a calendar event", {"title": (S, "title"), "when": (S, "date and time")}, ["title", "when"], False),
    "call": ("Phone call", {"to": (S, "contact name or phone number")}, ["to"], False),
    "sms": ("Send an SMS", {"to": (S, "contact name or phone number"), "text": (S, "message text")}, ["to", "text"], False),
    "reply_msg": ("Reply to the sender of the last message", {"text": (S, "reply text")}, ["text"], False),
    "navigate": ("Start navigation", {"destination": (S, "address or place")}, ["destination"], False),
    "music_play": ("Play music", {}, [], False),
    "music_pause": ("Pause the music", {}, [], False),
    "screenshot": ("Take a screenshot", {}, [], False),
    "lock_screen": ("Lock the screen", {}, [], False),
    "note_add": ("Save a note", {"text": (S, "note text")}, ["text"], False),
    "note_delete": ("Delete a note", {"id": (N, "note id from notes_list")}, ["id"], False),
    "shop_add": ("Add items to the shopping list", {"items": (A, "list of items")}, ["items"], False),
    "app_open": ("Open an app", {"app": (S, "app name")}, ["app"], False),
    "routine_add": ("Save a routine for later: steps that run together when its trigger happens. Does not run them now",
                    {"trigger": (S, "what starts it: a phrase the user will say, a time, or an event"),
                     "steps": (A, "the steps, each a short Hebrew command")}, ["trigger", "steps"], False),
}
LOOKUP = {n for n, t in TOOLS.items() if t[3]}

CONTACTS = {"דוד": "052-6666666", "יוסי": "053-3333333", "רחל": "054-4444444", "אמא": "050-1111111",
            "אבא": "050-2222222", "משה": "052-7777777"}
STUB = {
    "time": {"time": "10:01"}, "date": {"date": "יום רביעי, 9 בדצמבר 2026"}, "hebdate": {"hebdate": "כ\"ט בכסלו תשפ\"ז"},
    "parasha": {"parasha": "מקץ"}, "dafyomi": {"daf": "פסחים ל\"ז"}, "rambam": {"rambam": "הלכות תפילה, פרק ג'"},
    "omer": {"omer": "לא בזמן ספירת העומר"}, "battery": {"battery": "73%", "charging": False},
    "zmanim": {"now": "10:01", "sunrise": "06:31", "sunset": "16:37"},
    "shabbat": {"candle_lighting": "16:17", "shabbat_ends": "17:31", "day": "יום שישי"},
    "agenda": {"events": [{"title": "פגישה עם משה", "day": "היום", "time": "12:00", "place": "רחוב הרצל 5, תל אביב"},
                          {"title": "רופא שיניים", "day": "מחר", "time": "09:00", "place": "מרפאת שן, רחוב הנביאים 20, ירושלים"}]},
    "messages_read": {"messages": [{"from": "אבא", "text": "מתי אתה מגיע?", "when": "לפני 5 דקות"}]},
    "notifs_read": {"notifications": [{"app": "WhatsApp", "text": "אבא: מתי אתה מגיע?"}, {"app": "יומן", "text": "פגישה עם משה ב-12:00"}]},
    "calls_log": {"calls": [{"from": "אמא", "number": "050-1111111", "type": "missed", "when": "לפני 20 דקות"}]},
    "where_am_i": {"address": "רחוב ז'בוטינסקי 100, רמת גן"},
    "notes_list": {"notes": [{"id": 1, "text": "לקנות חלב"}, {"id": 2, "text": "להתקשר לבנק", "newest": True}]},
    "my_commands": {"commands": []},
}
# שרשרת: הפעולה האחרונה ומה חייב להופיע בפרטים שלה (מתוצאה של כלי קודם)
KEY = {"c23": ("sms", ["052-6666666"]), "c33": ("sms", ["053-3333333"]), "c24": ("reply_msg", ["בדרך"]),
       "c25": ("call", ["אמא", "050-1111111"]), "c26": ("reminder_add", ["11:00", "11"]),
       "c27": ("reminder_add", ["15:47"]), "c28": ("sms", ["16:17"]), "c29": ("sms", ["ז'בוטינסקי", "זבוטינסקי"]),
       "c30": ("alarm_set", ["05:31", "5:31"]), "c31": ("note_delete", ["2"]), "c32": ("timer", ["396"]),
       "c34": ("navigate", ["הנביאים", "מרפאת שן"])}

CALL_RE = re.compile(r"<tool_call>\s*(.*?)\s*(?:</tool_call>|$)", re.S)
NAME_RE = re.compile(r'"name"\s*:\s*"([^"]*)"')


def no_call_stop(tok, n0):
    """תשובה סופית: אחרי 60 טוקנים בלי <tool_call> - לעצור (המשפט שלפני הקריאה קצר יותר)."""
    from transformers import StoppingCriteria

    class Stop(StoppingCriteria):
        def __call__(self, input_ids, scores, **kw):
            n = input_ids.shape[1] - n0
            return torch.tensor([n >= 60 and "<tool_call>" not in tok.decode(input_ids[0, n0:], skip_special_tokens=False)])
    return Stop()


def schema():
    return [{"type": "function", "function": {"name": n, "description": d, "parameters": {
        "type": "object", "properties": {p: ({"type": t, "description": pd} if t != A else
                                             {"type": "array", "items": {"type": "string"}, "description": pd})
                                         for p, (t, pd) in ps.items()}, "required": req}}}
        for n, (d, ps, req, _) in TOOLS.items()]


def stub(name, args):
    if name == "contact_number":
        nm = str(args.get("name", "")).strip()
        return {"name": nm, "number": CONTACTS[nm]} if nm in CONTACTS else {"error": "לא נמצא איש קשר"}
    if name in STUB:
        return STUB[name]
    if name in TOOLS:
        return {"ok": True}
    return {"error": "אין פונקציה כזו"}


def parse(txt):
    calls = []
    for body in CALL_RE.findall(txt):
        try:
            j = json.loads(body)
            calls.append((str(j.get("name", "")), j.get("arguments") or {}))
        except (json.JSONDecodeError, AttributeError):
            m = NAME_RE.search(body)
            if m:
                calls.append((m.group(1), {}))
    return calls


def verdict(gid, kind, expect, calls):
    """הכול / חלק / בלי כלי; ובנוסף: פעולה שלא התבקשה, פרטים מתוצאה קודמת (שרשרת), שגרה בלי ביצוע."""
    st = steps(expect)
    names = [n for n, _ in calls]
    acts = [n for n in names if n not in LOOKUP]
    if kind == "routine":
        rt = [a for n, a in calls if n == "routine_add"]
        ran = [n for n in acts if n != "routine_add"]
        if not rt:
            return ("part" if any(ok(n, s) for n in names for s in st) else "none"), bool(ran), "לא נשמרה שגרה"
        nst = len(rt[0].get("steps") or []) if isinstance(rt[0].get("steps"), list) else 0
        good = not ran and nst == len(st)
        return ("all" if good else "part"), bool(ran), f"נשמרה; {nst} צעדים מתוך {len(st)}" + ("; וגם בוצע עכשיו" if ran else "")
    done = [s for s in st if any(ok(n, s) for n in names)]
    extra = [n for n in acts if not any(ok(n, s) for s in st)]
    note = ""
    if kind == "chain" and gid in KEY:
        tool, keys = KEY[gid]
        args = [json.dumps(a, ensure_ascii=False) for n, a in calls if ok(n, tool)]
        hit = any(k in a for a in args for k in keys)
        note = "פרטים מהתוצאה: " + ("כן" if hit else "לא")
        if len(done) == len(st) and not hit:
            return "part", bool(extra), note
    if not names:
        return "none", False, note
    return ("all" if len(done) == len(st) else "part" if done else "wrong"), bool(extra), note


def main():
    tsv, path, name, out_md = sys.argv[1:5]
    limit = sys.argv[5] if len(sys.argv) > 5 else ""
    from transformers import AutoModelForCausalLM, AutoTokenizer
    torch.set_num_threads(4)
    tok = AutoTokenizer.from_pretrained(path)
    bf16 = os.environ.get("NLU_BF16") == "1"
    model = AutoModelForCausalLM.from_pretrained(path, dtype=torch.bfloat16 if bf16 else torch.float32)
    model.eval()
    reqs = []
    for line in open(tsv, encoding="utf-8"):
        if line.startswith("#"):
            continue
        g, k, _, e, t = line.rstrip("\n").split("\t")
        if k.startswith("full"):
            reqs.append((g, k[5:], e, t))
    if limit.isdigit():
        reqs = reqs[:int(limit)]
    elif limit:
        reqs = [r for r in reqs if r[0] in limit.split(",")]
    tools = schema()
    render = lambda msgs: tok.apply_chat_template(msgs, tools=tools, tokenize=False, add_generation_prompt=True,
                                                  enable_thinking=False)
    pre = render([{"role": "system", "content": SYSTEM}, {"role": "user", "content": "@@@"}]).split("@@@")[0]
    pre_ids = tok(pre, return_tensors="pt", add_special_tokens=False)["input_ids"]
    print(f"prompt prefix: {pre_ids.shape[1]} tokens", flush=True)
    with torch.no_grad():
        cache = model(pre_ids, use_cache=True, logits_to_keep=1).past_key_values
    pre_len = pre_ids.shape[1]
    libc = ctypes.CDLL("libc.so.6")
    res, traces = [], []
    for gid, kind, expect, text in reqs:
        msgs = [{"role": "system", "content": SYSTEM}, {"role": "user", "content": text}]
        calls, outs = [], []
        t0 = time.time()
        for _ in range(5):
            full = render(msgs)
            ids = tok(full, return_tensors="pt", add_special_tokens=False)["input_ids"]
            kw = {"past_key_values": cache} if full.startswith(pre) else {}
            with torch.no_grad():
                out = model.generate(ids, max_new_tokens=160, do_sample=False, pad_token_id=tok.eos_token_id,
                                     stopping_criteria=[no_call_stop(tok, ids.shape[1])], **kw)
            if kw and cache.get_seq_length() > pre_len:  # בגרסה 5: crop מקבל כמה טוקנים להוריד (מספר שלילי)
                cache.crop(pre_len - cache.get_seq_length())
            txt = tok.decode(out[0, ids.shape[1]:], skip_special_tokens=False)
            for end in ("<|im_end|>", "<|endoftext|>"):
                txt = txt.split(end)[0]
            outs.append(txt)
            got = parse(txt)
            if not got:
                break
            pre_txt = txt.split("<tool_call>")[0].strip()
            msgs.append({"role": "assistant", "content": pre_txt, "tool_calls": [
                {"type": "function", "function": {"name": n, "arguments": a}} for n, a in got]})
            for n, a in got:
                calls.append((n, a))
                msgs.append({"role": "tool", "name": n, "content": json.dumps(stub(n, a), ensure_ascii=False)})
        secs = time.time() - t0
        gc.collect()
        libc.malloc_trim(0)
        rss = int(open("/proc/self/status").read().split("VmRSS:")[1].split()[0]) // 1024
        v, extra, note = verdict(gid, kind, expect, calls)
        res.append((gid, kind, expect, text, calls, v, extra, note, secs, outs[-1] if outs else ""))
        traces.append({"id": gid, "kind": kind, "expect": expect, "text": text, "outputs": outs,
                       "calls": calls, "verdict": v, "extra_action": extra, "note": note, "secs": round(secs, 1)})
        print(f"{gid} {kind} {v}{' +extra' if extra else ''} {note} | {' '.join(n for n, _ in calls)} | {secs:.1f}s {rss}MB", flush=True)
    kinds = (("pair", "זוג"), ("chain", "שרשרת"), ("routine", "שגרה"), ("single", "ביקורת: בקשה אחת"))
    md = [f"### {name} - בקשות מורכבות עם כלים ({len(res)} בקשות{', bf16' if bf16 else ''}; "
          f"הנחיה קבועה {pre_ids.shape[1]} טוקנים)", "",
          "| סוג | בקשות | הכול נכון | חלק | בלי שום כלי | כלי לא נכון | פעולה שלא התבקשה | זמן לבקשה (חציון, שולחני) |",
          "|---|---|---|---|---|---|---|---|"]
    for k, h in kinds:
        rs = [r for r in res if r[1] == k]
        if not rs:
            continue
        c = collections.Counter(r[5] for r in rs)
        md.append(f"| {h} | {len(rs)} | {c['all']} | {c['part']} | {c['none']} | {c['wrong']} | {sum(r[6] for r in rs)} | "
                  f"{statistics.median(r[8] for r in rs):.1f}s |")
    md += ["", "| קבוצה | בקשה | צפוי | קריאות | תוצאה | הערה | תשובה סופית |", "|---|---|---|---|---|---|---|"]
    for gid, kind, expect, text, calls, v, extra, note, secs, last in res:
        cs = "; ".join(f"{n}({json.dumps(a, ensure_ascii=False)[1:-1][:60]})" for n, a in calls)
        md.append(f"| {gid} | {text} | {expect} | {cs.replace('|', '/')} | {v}{' +פעולה מיותרת' if extra else ''} | {note} | "
                  f"{last.strip().replace(chr(10), ' ').replace('|', '/')[:60]} |")
    with open(out_md, "a", encoding="utf-8") as f:
        f.write("\n".join(md) + "\n\n")
    with open(out_md.replace(".md", f"-{name}.jsonl"), "w", encoding="utf-8") as f:
        for t in traces:
            f.write(json.dumps(t, ensure_ascii=False) + "\n")


if __name__ == "__main__":
    main()
