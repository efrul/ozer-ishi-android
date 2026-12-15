"""שלב 2: מודל שפה קטן כמנתב כוונות (zero-shot, עם דוגמה עברית אחת לכל כישור מה-dev) - על מדגם מהמבחן.

שימוש (venv עם torch, transformers):
  python -I nlu_llm.py <תיקיית corpus> <תיקיית מודל> <שם בטבלה> <פלט.md> [גודל מדגם MASSIVE לכל קבוצה] [כמה מה-test שלנו; 0 = כולו] [constrained|tools]
constrained: הפענוח מוגבל לשמות הכישורים (ו-oos) - המודל רק בוחר, לא כותב חופשי. DictaLM-3.0 בלי זה ענה במשפט עברי
ב-503 מתוך 554 בקשות ("אני...", "כמובן..."), כך שנמדד הפורמט ולא ההבנה. בטלפון: ORT GenAI תומך בפענוח מוגבל.
tools: כל כישור הוא כלי (function) בתבנית השיחה של המודל עצמו (tools=..., ‏<tool_call> של Qwen/DictaLM) - הפורמט שהמודל
אומן עליו. בלי קריאה לכלי (תשובה בטקסט) = לא הבנתי. עד 64 טוקנים; עוצרים ברגע ששם הכלי נכתב. DictaLM-3.0 כותב קודם
משפט בעברית ("אני אעזור לך להגדיר התראה...") ורק אחריו <tool_call> - לכן אין לעצור על טקסט.
tools-forced: כמו tools, אבל תחילת התשובה כבר כתובה ('<tool_call>' ואז '{"name": "'), ויש כלי oos ל"אין כישור כזה":
המודל רק משלים את השם - בלי המשפט שלפני, כך שזה מהיר כמו constrained. כך גם היה רץ בטלפון.
NLU_BF16=1 בסביבה: המודל ב-bf16 (חצי זיכרון, ובמעבד עם AMX - מהיר יותר).
המודל מקבל רשימת כישורים (שם + תיאור באנגלית + דוגמה בעברית) ומחזיר שם אחד, או oos. פענוח חמדני (greedy).
הזמן נמדד על המעבד הזה (לא טלפון), עם שמירת החלק הקבוע של ההנחיה (prefix cache).
"""
import collections
import copy
import os
import random
import re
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


TOOLS_SYSTEM = ("You are an offline Hebrew voice assistant on an Android phone. For each user request, call the one function "
                "that does it. If no function fits (weather, news, email, smart home, ordering, jokes, chit-chat, music by name, "
                "stocks, currency...), do not call a function: answer in one short Hebrew sentence.")


FORCED_SYSTEM = ("You are an offline Hebrew voice assistant on an Android phone. For each user request, call exactly one "
                 "function: the one that does it. If no function fits (weather, news, email, smart home, ordering, jokes, "
                 "chit-chat, music by name, stocks, currency...), call oos.")
FORCED_START = '<tool_call>\n{"name": "'


def build_tools(examples, with_oos=False):
    """כישור = כלי בלי פרמטרים: כאן נמדד רק הניתוב (איזה כלי), לא חילוץ הפרטים."""
    items = list(DESC.items()) + ([("oos", "the request is something no other function can do: say it is not supported")]
                                  if with_oos else [])
    return [{"type": "function", "function": {
        "name": lab, "description": d + (f" (e.g. {examples[lab]})" if lab in examples else ""),
        "parameters": {"type": "object", "properties": {}}}} for lab, d in items]


NAME_RE = re.compile(r'"name"\s*:\s*"([^"]*)"')


def tool_stop(tok, n0, forced):
    """לעצור כשהשם של הכלי נכתב (במאולץ: כשנסגרו המירכאות שאחרי השם)."""
    from transformers import StoppingCriteria

    class Stop(StoppingCriteria):
        def __call__(self, input_ids, scores, **kw):
            txt = tok.decode(input_ids[0, n0:], skip_special_tokens=False)
            return torch.tensor(['"' in txt if forced else bool(NAME_RE.search(txt))])
    return Stop()


def unpack_qat(model):
    """גרסת QAT לטלפון (Gemma 4 mobile): המשקלות ארוזים ב-2/4/8 סיביות, ו-transformers פורס את כולם מחדש
    בכל צעד - שניות למילה במעבד. כאן פורסים פעם אחת ל-bf16 (רק במודל השפה ובראש; לא בשמע ובתמונה)
    ומשאירים את עיגול ההפעלות (SRQ) כמו שהוא. מחזיר כמה שכבות נפרסו (0 = לא מודל כזה)."""
    try:
        from transformers.integrations.gemma_quant import QuantizedLinear, _unpack_int2, _unpack_int4, apply_srq
    except ImportError:
        return 0
    import ctypes
    import types
    import torch.nn.functional as F

    def deq(m, rows=2048):
        # כמו QuantizedLinear._dequantize_weights(bf16), אבל בחלקים: פריסה של כל הראש (‏400M ערכים) בבת אחת
        # מחזיקה כמה GB זמניים, ובפעם הראשונה זה הפיל את הבדיקה בזיכרון
        out = torch.empty(m.out_features, m.in_features, dtype=torch.bfloat16)
        for i in range(0, m.out_features, rows):
            w = m.weight[i:i + rows]
            iw = (_unpack_int2(w, m.in_features) if m.num_bits == 2 else
                  _unpack_int4(w, m.in_features) if m.num_bits == 4 else w)
            out[i:i + rows] = iw.to(torch.bfloat16) * m.weight_scale[i:i + rows].to(torch.bfloat16)
        return out

    def fwd(self, x):
        x = apply_srq(x, self.input_activation_scale)
        out = F.linear(x.to(torch.bfloat16), self.w16, None if self.bias is None else self.bias.to(torch.bfloat16))
        return apply_srq(out.to(x.dtype), self.output_activation_scale)

    n = 0
    for name, m in list(model.named_modules()):
        if isinstance(m, QuantizedLinear) and ("language_model" in name or name.endswith("lm_head")):
            m.register_buffer("w16", deq(m), persistent=False)
            m.n_params = m.in_features * m.out_features
            m.weight = torch.nn.Parameter(torch.empty(0, dtype=torch.uint8), requires_grad=False)  # לשחרר את הארוז
            m.forward = types.MethodType(fwd, m)
            n += 1
    if n:
        try:  # להחזיר למערכת את הזיכרון הזמני של הפריסה
            ctypes.CDLL("libc.so.6").malloc_trim(0)
        except OSError:
            pass
    return n


def label_trie(tok, labels, eos_ids):
    """לכל קידומת של שם כישור (בטוקנים) - אילו טוקנים מותרים אחריה; אחרי שם שלם - גם סיום."""
    trie = collections.defaultdict(set)
    for lab in labels:
        t = tok(lab, add_special_tokens=False)["input_ids"]
        for k in range(len(t)):
            trie[tuple(t[:k])].add(t[k])
        trie[tuple(t)].update(eos_ids)
    return trie


def count_params(model):
    """מספר הפרמטרים האמיתי: בשכבות ארוזות סופרים ערכים, לא בתים."""
    total, seen = 0, set()
    for m in model.modules():
        if hasattr(m, "n_params"):
            total += m.n_params
            continue
        if type(m).__name__ == "QuantizedLinear":
            total += m.in_features * m.out_features
            continue
        if type(m).__name__ == "QuantizedEmbedding":
            total += m.num_embeddings * m.embedding_dim
            continue
        for p in m.parameters(recurse=False):
            if id(p) not in seen:  # משקלות משותפים (הטבעה = ראש) - פעם אחת, כמו model.parameters()
                seen.add(id(p))
                total += p.numel()
    return total


def main():
    corpus, path, name, out_md = sys.argv[1:5]
    per_group = int(sys.argv[5]) if len(sys.argv) > 5 else 100
    ours_n = int(sys.argv[6]) if len(sys.argv) > 6 else 0  # 0 = כל ה-test שלנו
    mode_arg = sys.argv[7] if len(sys.argv) > 7 else ""
    constrained, forced = mode_arg == "constrained", mode_arg == "tools-forced"
    tools_mode = mode_arg == "tools" or forced
    torch.set_num_threads(4)
    from transformers import AutoModelForCausalLM, AutoTokenizer
    tok = AutoTokenizer.from_pretrained(path)
    from transformers import AutoConfig
    qc = getattr(AutoConfig.from_pretrained(path), "quantization_config", None) or {}
    qat = (qc.get("quant_method") if isinstance(qc, dict) else getattr(qc, "quant_method", None)) == "gemma"
    # מודל ארוז (QAT): הכול ב-bf16 - בחצי זיכרון, והמעבד הזה מכפיל bf16 בחומרה (AMX). שאר המודלים: fp32 כמו קודם
    bf16 = qat or os.environ.get("NLU_BF16") == "1"
    model = AutoModelForCausalLM.from_pretrained(path, dtype=torch.bfloat16 if bf16 else torch.float32)
    model.eval()
    unpacked = unpack_qat(model)
    if unpacked:
        print(f"unpacked {unpacked} quantized layers to bf16", flush=True)
    train, test = splits(corpus)
    examples = {}
    for r in train:
        if r["src"] == "ozer" and r["label"] not in examples:
            examples[r["label"]] = r["text"]
    rnd = random.Random(13)
    sample = [r for r in test if r["src"] == "ozer"]
    if ours_n and ours_n < len(sample):  # מדגם נפרד, כדי שמדגם MASSIVE יישאר זהה לשאר המודלים
        sample = random.Random(7).sample(sample, ours_n)
    by = collections.defaultdict(list)
    for r in test:
        if r["src"] == "massive":
            by[r["group"]].append(r)
    for g in ("yes", "part", "no"):
        sample += rnd.sample(by[g], min(per_group, len(by[g])))
    tpl_kw = {}
    if tools_mode:
        msgs = [{"role": "system", "content": FORCED_SYSTEM if forced else TOOLS_SYSTEM}, {"role": "user", "content": "@@@"}]
        tpl_kw["tools"] = build_tools(examples, with_oos=forced)
    else:
        msgs = [{"role": "system", "content": build_prompt(examples)}, {"role": "user", "content": "@@@"}]
    full = tok.apply_chat_template(msgs, tokenize=False, add_generation_prompt=True, enable_thinking=False, **tpl_kw)
    print(f"prompt prefix: {len(tok(full.split('@@@')[0], add_special_tokens=False)['input_ids'])} tokens", flush=True)
    pre, post = full.split("@@@")
    if forced:
        post += FORCED_START
    pre_ids = tok(pre, return_tensors="pt", add_special_tokens=False)["input_ids"]
    with torch.no_grad():
        # רק הלוגיטים של הטוקן האחרון: בלי זה נשמרת מטריצה של אורך ההנחיה x אוצר המילים
        # (ב-Gemma 4: ‏262K מילים -> כמה GB, וזה מה שהפיל אותו בזיכרון)
        cache = model(pre_ids, use_cache=True, logits_to_keep=1).past_key_values
    labels = set(DESC) | {"oos"}
    gen_kw = {}
    if constrained:
        eos = model.generation_config.eos_token_id
        eos_ids = set(eos if isinstance(eos, list) else [eos]) | {tok.eos_token_id}
        im_end = tok.convert_tokens_to_ids("<|im_end|>")  # סוף תור בתבנית של Qwen/DictaLM
        if isinstance(im_end, int) and im_end != tok.unk_token_id:
            eos_ids.add(im_end)
        eos_ids.discard(None)
        trie = label_trie(tok, sorted(labels), eos_ids)
        gen_kw["eos_token_id"] = sorted(eos_ids)
    preds, times, raw = [], [], []
    for i, r in enumerate(sample):
        ids = tok(pre + r["text"] + post, return_tensors="pt", add_special_tokens=False)["input_ids"]
        if constrained:
            n0 = ids.shape[1]
            gen_kw["prefix_allowed_tokens_fn"] = lambda b, x, n0=n0: sorted(trie.get(tuple(x[n0:].tolist()), eos_ids))
        if tools_mode:
            gen_kw["stopping_criteria"] = [tool_stop(tok, ids.shape[1], forced)]
        t0 = time.time()
        with torch.no_grad():
            out = model.generate(ids, past_key_values=copy.deepcopy(cache), max_new_tokens=12 if forced else 64 if tools_mode else 8,
                                 do_sample=False, pad_token_id=tok.eos_token_id, **gen_kw)
        times.append(time.time() - t0)
        if forced:
            a = tok.decode(out[0, ids.shape[1]:], skip_special_tokens=False).split('"')[0].strip()
            raw.append(a)
            preds.append(a if a in labels else "nu")
        elif tools_mode:
            txt = tok.decode(out[0, ids.shape[1]:], skip_special_tokens=False)
            m = NAME_RE.search(txt)
            a = m.group(1) if m else "text:" + "_".join(txt.split()[:2])
            raw.append(a)
            preds.append(a if m and a in DESC else "nu")  # oos לא כלי; טקסט = לא הבנתי
        else:
            ans = tok.decode(out[0, ids.shape[1]:], skip_special_tokens=True).strip().split()[0:1]
            a = ans[0].strip(".,:;\"'`") if ans else ""
            raw.append(a)
            preds.append(a if a in labels else "nu")
        if i % 50 == 0:
            print(f"{i}/{len(sample)} {sum(times) / len(times):.2f}s/req", flush=True)
    ms = 1000 * sorted(times)[len(times) // 2]
    params = count_params(model) / 1e6
    with open(out_md, "a", encoding="utf-8") as f:
        f.write(f"\n### {name} - מדגם: {len(sample)} בקשות ({'כל ה-test שלנו' if not ours_n else f'{ours_n} מה-test שלנו'} + {per_group} מכל קבוצה של MASSIVE test)\n\n")
        from nlu_data import HEADER, SEP
        f.write(HEADER + " זמן לבקשה (ms, מעבד שולחני, חציון) | פרמטרים |\n" + SEP + "---|---|\n")
        f.write(summarize("כללים - על אותו מדגם", [r["rules"] for r in sample], sample, " 0.4 | - |") + "\n")
        mode = ("zero-shot, מוגבל לשמות הכישורים" if constrained else
                "zero-shot, קריאה מאולצת לכלי (כולל oos), בפורמט של המודל" if forced else
                "zero-shot, קריאה לכלים בפורמט של המודל" if tools_mode else "zero-shot")
        if bf16:
            mode += ", bf16"
        f.write(summarize(f"{name} ({mode})", preds, sample, f" {ms:.0f} | {params:.0f}M |") + "\n")
        casc = [r["rules"] if r["rules"] != "nu" else p for p, r in zip(preds, sample)]
        f.write(summarize(f"כללים, ואז {name}", casc, sample, f" {ms:.0f} | {params:.0f}M |") + "\n")
        f.write(f"\nתשובות שאינן תווית: {sum(1 for a in raw if a not in labels)}; הנפוצות: {collections.Counter(a for a in raw if a not in labels).most_common(8)}\n")
    with open(out_md.replace(".md", f"-{name}.tsv"), "w", encoding="utf-8") as f:
        for p, a, r in zip(preds, raw, sample):
            f.write(f"{r['src']}\t{r['id']}\t{r['expect']}\t{r['rules']}\t{p}\t{a}\t{r['text']}\n")
    print(f"{name}: median {ms:.0f}ms/req, {params:.0f}M params", flush=True)


if __name__ == "__main__":
    main()
