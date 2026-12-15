"""Builds data/train.jsonl and data/val.jsonl: {"text", "calls": [...], "src"}.
Never reads the locked test as training data; drops anything >=0.85 similar to any test sentence."""
import json, random, re, collections, sys
sys.path.insert(0, "/home/user/ozer-llm")
import tools, convert, gen
V3 = "--v3" in sys.argv  # v2 + about twice the MASSIVE out-of-skill none() (the bench showed the model inventing calls there)
V2 = "--v2" in sys.argv or V3
OUTD = "/home/user/ozer-llm/data3" if V3 else "/home/user/ozer-llm/data2" if V2 else "/home/user/ozer-llm/data"
NONE_CAP, NONE_PER = (3600, 160) if V3 else (1900, 90)

R = random.Random(7)
D = "/home/user/src/ozer-ishi-android/ozer13/nlu/data/"
P = "/home/user/work/probe2/"

def jl(p): return [json.loads(l) for l in open(p, encoding="utf-8") if l.strip()]

# ---------- block list: every test sentence ----------
def norm(t):
    t = re.sub(r"[\"'״׳.,?!:;()\-–]", " ", t)
    return re.sub(r"\s+", " ", t).strip()

def tri(t):
    t = " " + norm(t) + " "
    return {t[i:i + 3] for i in range(len(t) - 2)}

block = []
for f in ["test_locked_v2.jsonl", "dev_slots_v2.jsonl", "dev_natural_slots.jsonl", "original_eval_v2.jsonl"]:
    block += [r["text"] for r in jl(D + f)]
block += [l.rstrip("\n") for l in open("/home/user/work/probe/log_in.txt", encoding="utf-8") if l.strip()]
block += [r["text"] for r in jl("/mnt/project-files/ozer-complex-tests/complex_requests_v1.jsonl")]
if V2:  # the other session's corpus is a test too
    CR = "/home/user/work/rwt/ozer13/app/src/test/resources/corpus/"
    for f in ("ozer.tsv", "compound.tsv"):
        for l in open(CR + f, encoding="utf-8"):
            p = l.rstrip("\n").split("\t")
            if len(p) < 4 or p[0].startswith("#"): continue
            if f == "ozer.tsv" and p[1] != "test": continue  # its dev part trains the other session's models too
            block.append(p[-1])
BT = [tri(t) for t in block]
idx = collections.defaultdict(set)
for i, s in enumerate(BT):
    for g in s: idx[g].add(i)

def too_close(t):
    s = tri(t)
    cand = collections.Counter()
    for g in s:
        for i in idx.get(g, ()): cand[i] += 1
    for i, inter in cand.items():
        if inter / (len(s) + len(BT[i]) - inter) >= 0.85: return True
    return False

# ---------- slot-probe outputs ----------
def probe(inf, outf):
    ins = [l.rstrip("\n").split("\t", 1) for l in open(inf, encoding="utf-8")]
    outs = jl(outf)
    assert len(ins) == len(outs)
    return {(i, t): o for (i, t), o in zip(ins, outs)}

PR = probe(P + "tr_in.txt", P + "tr_out.jsonl")
PR.update(probe(P + "all_in.txt", P + "all_out.jsonl"))

ex = []  # (text, calls, src)

def add(text, calls, src):
    if calls: ex.append((text.strip(), convert.clean(calls), src))

# (A) gold slots
gold = jl(D + "train_slots_v2.jsonl")
gold_texts = set()
for r in gold:
    meta = PR.get((r["intent"], r["text"]), {}).get("meta")
    add(r["text"], convert.to_calls(r["intent"], r["slots"], r["text"], meta), "gold")
    gold_texts.add(r["text"])

# (B) train_v2 sentences without gold slots: the app's extractor, filtered
TEXTY = {"stop", "to", "from", "place", "contact", "task", "message", "query", "direction", "via"}
NEED = {"MAKE_CALL": ("contact", "phone"), "SEND_SMS": ("contact", "phone"), "SET_TIMER": ("duration",),
        "SET_REMINDER": ("task",), "OPEN_APP": ("app",), "WEB_SEARCH": ("query",), "SEARCH_STOP": ("stop", "stop_code"),
        "LINE_INFO": ("line", "via"), "LINE_SCHEDULE": ("line",), "TRANSIT_DIAL": ("line", "stop", "stop_code"),
        "SET_ALARM": ("time", "in")}
dropB = collections.Counter()
for r in jl(D + "train_v2.jsonl"):
    if r["text"] in gold_texts: continue
    o = PR.get((r["intent"], r["text"]))
    if o is None: dropB["noprobe"] += 1; continue
    s = o["slots"]
    if r["intent"] in NEED and not any(s.get(k) for k in NEED[r["intent"]]): dropB["missing"] += 1; continue
    bad = False
    for k, v in s.items():
        if k in TEXTY and isinstance(v, str) and not v.startswith("@"):
            if v not in r["text"]: bad = True
            # the rules' leading-מ bug: value only appears glued to a מ that belongs to the name
            if r["intent"] not in ("FIND_ROUTE",) and k in ("stop", "direction", "via") and ("מ" + v) in r["text"] \
                    and not re.search(r"(^|\s)(מ|מה|מן)?" + re.escape(v), r["text"].replace("מ" + v, "")):
                bad = True
    if bad: dropB["textcheck"] += 1; continue
    add(r["text"], convert.to_calls(r["intent"], s, r["text"], o.get("meta")), "train_v2")
print("B dropped", dict(dropB))

# (F) MASSIVE he-IL, train partition only
NONE_INTENTS = {"cooking_recipe", "cooking_query", "news_query", "social_post", "social_query", "takeaway_order",
                "takeaway_query", "transport_ticket", "transport_taxi", "transport_traffic", "email_sendemail",
                "email_query", "email_querycontact", "email_addcontact", "general_joke", "iot_cleaning", "iot_coffee",
                "iot_wemo_on", "iot_wemo_off", "recommendation_events", "recommendation_locations",
                "recommendation_movies", "music_likeness", "music_dislikeness", "music_query", "play_podcasts",
                "play_audiobook", "play_game", "qa_stock", "datetime_convert", "general_quirky"}
ANN = re.compile(r"\[(\w+) : ([^\]]+)\]")
mass = [r for r in jl("/home/user/ext/massive/1.1/data/he-IL.jsonl") if r["partition"] == "train"]
R.shuffle(mass)
mcount = collections.Counter()
CAP = {"play_music": 220, "weather_query": 300, "qa_definition": 200, "datetime_query": 200}
for r in mass:
    it, t = r["intent"], r["utt"]
    sl = dict((k, v.strip()) for k, v in ANN.findall(r["annot_utt"]))
    if it in NONE_INTENTS:
        if mcount["none"] >= NONE_CAP or mcount["none:" + it] >= NONE_PER: continue
        add(t, [("none", {})], "massive"); mcount["none"] += 1; mcount["none:" + it] += 1; continue
    if mcount[it] >= CAP.get(it, 10 ** 6): continue
    calls = None
    if it == "alarm_set":
        o = PR.get(("SET_ALARM", t))
        if o and (o["slots"].get("time") or o["slots"].get("in")):
            calls = convert.to_calls("SET_ALARM", o["slots"], t, o.get("meta"))
    elif it == "weather_query":
        o = PR.get(("WEATHER_QUERY", t))
        if o: calls = convert.to_calls("WEATHER_QUERY", o["slots"], t, o.get("meta"))
    elif it in ("audio_volume_up", "audio_volume_down", "audio_volume_mute"):
        calls = [("volume", {"dir": it.rsplit("_", 1)[1]})]
    elif it == "play_music":
        calls = [("music", {"action": "play"})]
    elif it == "datetime_query" and not ({"place_name", "time_zone", "timeofday"} & set(sl)):
        if "שעה" in t and "תאריך" not in t: calls = [("time", {})]
        elif "תאריך" in t or "יום" in t: calls = [("date", {})]
    elif it == "qa_definition" and "definition_word" in sl:
        calls = [("wiki", {"query": sl["definition_word"]})]
    if calls:
        add(t, calls, "massive"); mcount[it] += 1
print("massive", {k: v for k, v in mcount.items() if ":" not in k})

# (C) teacher-written patterns, (D) joined requests
for _ in range(7500):
    t, c = gen.sample(); add(t, c, "gen")
n = 0
while n < 700:
    m = gen.multi()
    if m: add(m[0], m[1], "multi"); n += 1
# joined requests from gold too: "<a> ו<b>"
golds = [e for e in ex if e[2] == "gold" and e[1][0][0] != "none"]
for _ in range(300):
    a, b = R.sample(golds, 2)
    if a[1][0][0] == b[1][0][0]: continue
    j = R.choice([" ו", " ואז ", ", ", " וגם "])
    add(a[0] + j + b[0], a[1] + b[1], "multi")

if V2:
    import gen2
    for _ in range(2600):
        t, c = gen2.sample2(); add(t, c, "gen2")
    n = 0
    while n < 350:
        m = gen2.multi3()
        if m: add(m[0], m[1], "multi"); n += 1

# ---------- dedupe and the test block ----------
seen, kept, blocked = set(), [], 0
for t, c, s in ex:
    k = norm(t)
    if k in seen: continue
    seen.add(k)
    if too_close(t): blocked += 1; continue
    kept.append((t, c, s))
print("examples", len(ex), "kept", len(kept), "blocked as close to a test", blocked)

# (E) dictation noise on words that are not part of an argument
SW = [("ס", "ש"), ("ש", "ס"), ("ת", "ט"), ("ט", "ת"), ("כ", "ח"), ("ח", "כ"), ("ק", "כ"), ("כ", "ק"), ("א", "ע"),
      ("ע", "א"), ("ה", "א"), ("א", "ה"), ("ב", "ו"), ("ו", "ב"), ("י", ""), ("ו", "")]
FILL = ["אה", "אממ", "כאילו", "נו", "יעני", "רגע"]

def noisy(t, calls):
    protect = [str(v) for _, a in calls for v in a.values() if len(str(v)) > 1]
    words = t.split(" ")
    ok = [i for i, w in enumerate(words) if len(w) > 2 and not any(w in p or p in w for p in protect)]
    if not ok: return None
    for _ in range(R.choice([1, 1, 2])):
        i = R.choice(ok); w = words[i]
        if len(w) < 2: continue
        op = R.random()
        if op < 0.5:
            a, b = R.choice(SW)
            pos = [j for j, ch in enumerate(w) if ch == a]
            if pos: j = R.choice(pos); w = w[:j] + b + w[j + 1:]
        elif op < 0.62:
            j = R.randrange(1, len(w)); w = w[:j - 1] + w[j:]          # a letter drops
        elif op < 0.72:
            j = R.randrange(len(w)); w = w[:j] + w[j] + w[j:]          # a letter doubles
        elif op < 0.84:
            if i + 1 < len(words) and (i + 1) in ok: words[i + 1] = w + words[i + 1]; w = ""   # two words merge
        else:
            w = R.choice(FILL) + " " + w if R.random() < 0.5 else w + ","
        words[i] = w
    out = " ".join(x for x in words if x)
    return out if out != t else None

aug = []
for t, c, s in kept:
    if c[0][0] != "none" and R.random() < 0.18:
        n2 = noisy(t, c)
        if n2 and norm(n2) not in seen and not too_close(n2):
            seen.add(norm(n2)); aug.append((n2, c, s + "+noise"))
kept += aug
print("noise copies", len(aug))

# ---------- split and write ----------
R.shuffle(kept)
val = kept[:500]; train = kept[500:]
for name, rows in (("train", train), ("val", val)):
    with open(f"{OUTD}/{name}.jsonl", "w", encoding="utf-8") as f:
        for t, c, s in rows:
            ls = convert.lines(c)
            for l in ls: assert tools.parse(l), l
            f.write(json.dumps({"text": t, "calls": ls, "src": s}, ensure_ascii=False) + "\n")
cnt = collections.Counter(c[0][0] if len(c) == 1 else "MULTI" for _, c, _ in train)
print("train", len(train), "val", len(val))
print(sorted(cnt.items(), key=lambda x: -x[1]))
print(collections.Counter(s for _, _, s in train))
