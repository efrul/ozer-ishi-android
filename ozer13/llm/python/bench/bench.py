"""Scores "rules, then my model" on the other session's benchmark (its corpus test part + MASSIVE he-IL test),
with its own judge() and table, so the row can stand next to its dictabert-tiny and Gemma rows.
Rules' labels come from its CorpusEval output (run locally on its branch). Only rows the rules didn't
understand ("nu") reach the model, as in its cascade.
Usage: bench.py MODEL_DIR TAG [--corpus DIR] [--threads 4] [--lite FILE]"""
import sys, json, argparse, re
RES = "/home/user/work/rwt/.claude/skills/ozer13/scripts/research"
sys.path.insert(0, "/home/user/ozer-llm"); sys.path.insert(0, RES)
import nlu_data  # noqa: E402
import tools  # noqa: E402

OFFER = {"volume", "sound_mode", "brightness", "flashlight", "wifi", "bluetooth", "music", "alarm", "timer",
         "stopwatch", "reminder", "note", "shopping_add", "record", "new_command", "open_app", "navigate", "camera"}  # = LlmFallback.OFFER in the app
UNITS = re.compile(r"מייל|קילומטר|מטר|פרנהייט|צלזיוס|דולר|שקל|אירו|ליטר|כוסות|קילו|פאונד|גרם|אינץ|רגל|סנטימטר|ס\"מ|ק\"מ")


def label(calls):
    """My calls -> one label of the benchmark (the first call's)."""
    if not calls: return "nu"
    n, a = calls[0]
    st = a.get("state")
    simple = {"time": "time", "parasha": "parasha", "holiday": "holiday", "daf_yomi": "dafyomi", "daily": "daily",
              "agenda": "agenda", "call": "call", "number": "contact_number", "sms": "sms", "whatsapp": "whatsapp",
              "recent_calls": "calls_log", "messages": "messages_read", "notifications": "notifs_read",
              "reminder": "reminder_add", "reminders": "reminders_list", "alarm": "alarm_set", "timer": "timer",
              "stopwatch": "stopwatch", "note": "note_add", "notes": "notes_list", "shopping_add": "shop_add",
              "shopping_list": "shop_show", "battery": "battery", "battery_saver": "settings", "brightness": "brightness",
              "record": "record", "where_am_i": "where_am_i", "navigate": "navigate", "open_app": "app_open",
              "wifi": "wifi", "bluetooth": "bluetooth", "read_screen": "screen_read", "my_commands": "my_commands",
              "my_tools": "help", "my_rules": "help", "help": "help", "new_command": "my_commands", "wiki": "wiki",
              "weather": "search", "web_search": "search",
              "minyan": "minyan", "none": "nu"}
    if n == "date": return "hebdate" if a.get("hebrew") else "date"
    if n == "zmanim": return "shabbat" if a.get("which") in ("candles", "havdala", "shabbat") else "zmanim"
    if n == "calc": return "units" if UNITS.search(a.get("expr", "")) else "calc"
    if n == "flashlight": return "flashlight_off" if st == "off" else "flashlight_on"
    if n == "sound_mode": return {"silent": "silent", "vibrate": "vibrate", "ring": "ring_normal", "dnd": "dnd_on"}.get(a.get("mode"), "silent")
    if n == "volume":
        d = a.get("dir")
        return {"up": "volume_up", "down": "volume_down", "mute": "volume_mute"}.get(d, "volume_set")
    if n == "music": return {"play": "music_play", "pause": "music_pause", "next": "music_next", "stop": "music_pause"}.get(a.get("action"), "music_play")
    if n == "camera": return "selfie" if a.get("selfie") else "camera"
    if n in simple: return simple[n]
    # route / nearby_stops: in the app they are a Moovidos answer (information), not a navigation app or a map;
    # until 15.12 09:58 they were mapped to navigate / map_search (actions) - see table_r2.md for both
    return "transit"  # departures, search_stop, line_info, schedule, transit_dial: no such label there


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("model"); ap.add_argument("tag")
    ap.add_argument("--corpus", default="/home/user/work/rwt/ozer13/app/build/reports/tests/testDebugUnitTest/corpus")
    ap.add_argument("--threads", type=int, default=4); ap.add_argument("--lite", default="")
    ap.add_argument("--conf", default="", help="mean-logprob thresholds, comma separated")
    a = ap.parse_args()
    _, test = nlu_data.splits(a.corpus)
    need = [r["text"] for r in test if r["rules"] == "nu"]
    import evaluate, torch, sentencepiece as spm
    sp = spm.SentencePieceProcessor(model_file="/home/user/ext/tok/tokenizer_gemma3.model")
    if a.lite:
        evaluate.LITE = a.lite; outs = evaluate.lite_generate(need); conf = {}
    else:
        torch.set_num_threads(a.threads)
        from transformers import Gemma3ForCausalLM
        m = Gemma3ForCausalLM.from_pretrained(a.model, torch_dtype=torch.float32, attn_implementation="eager"); m.eval()
        outs = evaluate.generate(m, sp, need); conf = evaluate.CONF
    got = dict(zip(need, outs))
    lines = [nlu_data.HEADER, nlu_data.SEP]
    rules = [r["rules"] for r in test]
    lines.append(nlu_data.summarize("הכללים לבד", rules, test))
    ths = [None] + [float(x) for x in a.conf.split(",") if x]
    for th in ths:
      for offer in (False, True):
        preds = []
        for r in test:
            if r["rules"] != "nu": preds.append(r["rules"]); continue
            o = got[r["text"]]; c = conf.get(r["text"])
            calls = tools.normalize(tools.parse_all(o)) if o else None
            if th is not None and c and (c["mean"] < th or not c["eot"]): calls = None
            # the app's policy: a call that changes the device is only offered ("did you mean"), so it is no action
            if offer and calls and any(n in OFFER for n, _ in calls): calls = None
            preds.append(label(calls))
        name = f"הכללים ואז {a.tag}" + (", רק הצעה לשינוי במכשיר" if offer else "") + (f", סף {th}" if th is not None else "")
        lines.append(nlu_data.summarize(name, preds, test))
    with open(f"/home/user/ozer-llm/bench/out_{a.tag}.jsonl", "w", encoding="utf-8") as f:
        for r in test:
            if r["rules"] == "nu":
                o = got[r["text"]]
                f.write(json.dumps({"src": r["src"], "id": r["id"], "expect": r["expect"], "group": r["group"], "text": r["text"],
                                    "out": o, "label": label(tools.normalize(tools.parse_all(o)) if o else None),
                                    "judge": nlu_data.judge(label(tools.normalize(tools.parse_all(o)) if o else None), r),
                                    "conf": conf.get(r["text"])}, ensure_ascii=False) + "\n")
    print("\n".join(lines))
    open(f"/home/user/ozer-llm/bench/table_{a.tag}.md", "w", encoding="utf-8").write("\n".join(lines) + "\n")


if __name__ == "__main__":
    main()
