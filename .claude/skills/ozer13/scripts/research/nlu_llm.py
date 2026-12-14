"""שלב 2: מודל שפה קטן כמנתב כוונות (zero-shot, עם דוגמה עברית אחת לכל כישור מה-dev) - על מדגם מהמבחן.

שימוש (venv עם torch, transformers):
  python -I nlu_llm.py <תיקיית corpus> <תיקיית מודל> <שם בטבלה> <פלט.md> [גודל מדגם MASSIVE לכל קבוצה]
המודל מקבל רשימת כישורים (שם + תיאור באנגלית + דוגמה בעברית) ומחזיר שם אחד, או oos. פענוח חמדני (greedy).
הזמן נמדד על המעבד הזה (לא טלפון), עם שמירת החלק הקבוע של ההנחיה (prefix cache).
"""
import collections
import copy
import os
import random
import sys
import time

import torch

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from nlu_data import splits, summarize  # noqa: E402

DESC = {
    "time": "current time", "date": "today's date", "hebdate": "Hebrew calendar date", "parasha": "weekly Torah portion",
    "zmanim": "halachic times (sunrise, sunset, prayer deadlines)", "shabbat": "Shabbat candle lighting / end times",
    "holiday": "when a Jewish holiday is", "omer": "Omer count", "roshchodesh": "next Rosh Chodesh", "dafyomi": "Daf Yomi",
    "rambam": "daily Rambam", "tehillim": "daily Psalms", "daily": "daily summary / good morning", "agenda": "calendar events",
    "event_add": "add calendar event", "call": "phone call to a contact or number", "contact_number": "tell a contact's phone number",
    "sms": "send SMS", "whatsapp": "send WhatsApp message", "calls_log": "recent / missed calls", "messages_read": "read SMS messages",
    "notifs_read": "read notifications", "reply_msg": "reply to the last message", "alarm_set": "set alarm clock",
    "alarms_show": "show alarms", "timer": "countdown timer", "stopwatch": "stopwatch", "reminder_add": "add reminder",
    "reminders_list": "list reminders", "reminder_delete": "delete reminder", "note_add": "write a note", "notes_list": "list notes",
    "notes_search": "search notes", "note_delete": "delete note", "list_new": "start a new list", "shop_add": "add to shopping list",
    "shop_show": "show shopping list", "dictation": "dictation mode", "wiki": "encyclopedia / factual question / definition",
    "calc": "arithmetic", "units": "unit conversion", "gematria": "gematria value", "date_convert": "convert Hebrew/Gregorian date",
    "battery": "battery level", "flashlight_on": "flashlight on", "flashlight_off": "flashlight off", "silent": "ringer silent",
    "vibrate": "ringer vibrate", "ring_normal": "ringer normal", "dnd_on": "do not disturb on", "dnd_off": "do not disturb off",
    "volume_up": "volume up", "volume_down": "volume down", "volume_set": "set volume level", "brightness": "screen brightness",
    "wifi": "Wi-Fi", "bluetooth": "Bluetooth", "storage": "free storage", "music_play": "play / resume music",
    "music_pause": "pause music", "music_next": "next song", "music_prev": "previous song", "music_now": "what song is playing",
    "screenshot": "screenshot", "back": "go back", "home": "home screen", "lock_screen": "lock screen", "screen_read": "read the screen aloud",
    "camera": "take a photo", "selfie": "selfie", "record": "audio recording", "play_recording": "play last recording",
    "navigate": "navigate / directions to a place", "map_search": "find a place on the map / nearby", "where_am_i": "current location",
    "app_open": "open an app", "help": "what can you do", "repeat": "repeat last answer", "clear_chat": "clear conversation",
    "my_commands": "user's custom commands / macros", "nickname": "save or list contact nicknames", "emergency": "emergency mode",
}


def build_prompt(examples):
    lines = ["You route requests for an offline Hebrew voice assistant on an Android phone.",
             "Answer with exactly one intent name from the list and nothing else.",
             "If the request is something the list cannot do (weather, news, email, smart home, ordering, jokes, chit-chat, "
             "music by name, stocks, currency...), answer: oos", "", "Intents:"]
    for lab, d in DESC.items():
        ex = examples.get(lab)
        lines.append(f"{lab}: {d}" + (f" (e.g. {ex})" if ex else ""))
    return "\n".join(lines)


def main():
    corpus, path, name, out_md = sys.argv[1:5]
    per_group = int(sys.argv[5]) if len(sys.argv) > 5 else 100
    torch.set_num_threads(4)
    from transformers import AutoModelForCausalLM, AutoTokenizer
    tok = AutoTokenizer.from_pretrained(path)
    model = AutoModelForCausalLM.from_pretrained(path, dtype=torch.float32)
    model.eval()
    train, test = splits(corpus)
    examples = {}
    for r in train:
        if r["src"] == "ozer" and r["label"] not in examples:
            examples[r["label"]] = r["text"]
    rnd = random.Random(13)
    sample = [r for r in test if r["src"] == "ozer"]
    by = collections.defaultdict(list)
    for r in test:
        if r["src"] == "massive":
            by[r["group"]].append(r)
    for g in ("yes", "part", "no"):
        sample += rnd.sample(by[g], min(per_group, len(by[g])))
    system = build_prompt(examples)
    msgs = [{"role": "system", "content": system}, {"role": "user", "content": "@@@"}]
    full = tok.apply_chat_template(msgs, tokenize=False, add_generation_prompt=True, enable_thinking=False)
    pre, post = full.split("@@@")
    pre_ids = tok(pre, return_tensors="pt", add_special_tokens=False)["input_ids"]
    with torch.no_grad():
        cache = model(pre_ids, use_cache=True).past_key_values
    labels = set(DESC) | {"oos"}
    preds, times, raw = [], [], []
    for i, r in enumerate(sample):
        ids = tok(pre + r["text"] + post, return_tensors="pt", add_special_tokens=False)["input_ids"]
        t0 = time.time()
        with torch.no_grad():
            out = model.generate(ids, past_key_values=copy.deepcopy(cache), max_new_tokens=8, do_sample=False,
                                 pad_token_id=tok.eos_token_id)
        times.append(time.time() - t0)
        ans = tok.decode(out[0, ids.shape[1]:], skip_special_tokens=True).strip().split()[0:1]
        a = ans[0].strip(".,:;\"'`") if ans else ""
        raw.append(a)
        preds.append(a if a in labels else "nu")
        if i % 50 == 0:
            print(f"{i}/{len(sample)} {sum(times) / len(times):.2f}s/req", flush=True)
    ms = 1000 * sorted(times)[len(times) // 2]
    params = sum(p.numel() for p in model.parameters()) / 1e6
    with open(out_md, "a", encoding="utf-8") as f:
        f.write(f"\n### {name} - מדגם: {len(sample)} בקשות (כל ה-test שלנו + {per_group} מכל קבוצה של MASSIVE test)\n\n")
        from nlu_data import HEADER, SEP
        f.write(HEADER + " זמן לבקשה (ms, מעבד שולחני, חציון) | פרמטרים |\n" + SEP + "---|---|\n")
        f.write(summarize("כללים - על אותו מדגם", [r["rules"] for r in sample], sample, " 0.4 | - |") + "\n")
        f.write(summarize(f"{name} (zero-shot)", preds, sample, f" {ms:.0f} | {params:.0f}M |") + "\n")
        casc = [r["rules"] if r["rules"] != "nu" else p for p, r in zip(preds, sample)]
        f.write(summarize(f"כללים, ואז {name}", casc, sample, f" {ms:.0f} | {params:.0f}M |") + "\n")
        f.write(f"\nתשובות שאינן תווית: {sum(1 for a in raw if a not in labels)}; הנפוצות: {collections.Counter(a for a in raw if a not in labels).most_common(8)}\n")
    with open(out_md.replace(".md", f"-{name}.tsv"), "w", encoding="utf-8") as f:
        for p, a, r in zip(preds, raw, sample):
            f.write(f"{r['src']}\t{r['id']}\t{r['expect']}\t{r['rules']}\t{p}\t{a}\t{r['text']}\n")
    print(f"{name}: median {ms:.0f}ms/req, {params:.0f}M params", flush=True)


if __name__ == "__main__":
    main()
