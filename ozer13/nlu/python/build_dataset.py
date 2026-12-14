"""Build the v2 training data.

Sources:   original 400 train sentences (relabelled to v2), hand-written sentences, template instantiations.
Augment:   feminine imperatives, ASR-like spelling noise, conversational fillers (each copy keeps its source group).
Leakage:   drops anything too similar (difflib ratio >= 0.85) to the locked test set or to the original
           holdout/challenge sets (so the comparison with the v1 model stays fair).
Outputs:   data/train_v2.jsonl, data/dev_slots_v2.jsonl (held-out templates, gold slots),
           data/train_slots_v2.jsonl, data/original_eval_v2.jsonl
"""
from __future__ import annotations
import difflib, json, math, random, re
from collections import Counter, defaultdict
from common import DATA, INTENTS, parse_dsl, read_jsonl, write_jsonl
import gazetteers as G
from templates_v2 import TEMPLATES

RNG = random.Random(20261213)

# ---------- original data, relabelled to v2 ----------
OTS_MAP = {  # OPEN_TRANSIT_SCREEN is no longer an intent: (v2 intent, display)
    "תפתח לי את התחנה במובידוס": "SEARCH_STOP", "פתח את מסך קו 71": "LINE_INFO", "תציג את התחנה באפליקציה": "SEARCH_STOP",
    "אני רוצה לפתוח את התחנה": "SEARCH_STOP", "תעבור למסך התחנה": "SEARCH_STOP", "פתח במובידוס את הקו הזה": "LINE_INFO",
    "תראה לי את התחנה על המפה באפליקציה": "SEARCH_STOP", "פתח את מסך התחבורה": "OPEN_APP",
    "תציג לי את פרטי התחנה באפליקציה": "SEARCH_STOP", "פתח את הקישור של התחנה במובידוס": "SEARCH_STOP",
    "אני רוצה לעבור למסך של קו 71": "LINE_INFO", "תפתח את התחנה הזאת": "SEARCH_STOP",
    "תעביר אותי לעמוד של התחנה": "SEARCH_STOP", "תראה את הקו בתוך מובידוס": "LINE_INFO",
    "תפתח את פרטי קו 18 באפליקציה": "LINE_INFO", "אני רוצה לראות את התחנה במובידוס": "SEARCH_STOP",
    "פתח לי את המסך של המסלול": "FIND_ROUTE", "תציג את מסך התחנה בטלפון": "SEARCH_STOP",
    "תעבור למובידוס ותראה את הקו": "LINE_INFO", "פתח את עמוד הקו": "LINE_INFO",
    # original holdout
    "קח אותי למסך של התחנה במובידוס": "SEARCH_STOP", "אני רוצה לעיין בפרטי הקו באפליקציה": "LINE_INFO",
    "תציג בתוך מובידוס את התחנה הזאת": "SEARCH_STOP", "תעביר למסך המסלול של קו 5": "LINE_INFO",
    "תעלה לי את עמוד התחבורה הציבורית": "OPEN_APP",
    # original challenge
    "תעביר אותי לפרטי התחנה במובידוס": "SEARCH_STOP", "תציג את קו 18 בתוך האפליקציה": "LINE_INFO",
    "תפתח את עמוד התחנה": "SEARCH_STOP", "קח אותי למסך התחבורה הציבורית": "OPEN_APP",
    "תראה את פרטי הקו באפליקציית מובידוס": "LINE_INFO",
}
LABEL_FIXES = {  # label noise found in the analysis
    "איך מגיעים לתחנת קריית משה": "FIND_ROUTE",  # was SEARCH_STOP; it asks for a route
    "איזה קווים מגיעים לרמות": "FIND_ROUTE",      # was LINE_INFO; which lines reach a place = route question
}


def relabel(text: str, label: str) -> tuple[str, str]:
    if label == "OPEN_TRANSIT_SCREEN":
        v2 = OTS_MAP[text]
        return v2, ("voice" if v2 == "OPEN_APP" else "screen")
    return LABEL_FIXES.get(text, label), "voice"


orig = json.loads((DATA / "original" / "dataset_500.json").read_text(encoding="utf-8"))
orig_ch = json.loads((DATA / "original" / "challenge_100.json").read_text(encoding="utf-8"))
orig_train, orig_eval = [], []
for x in orig["examples"]:
    v2, disp = relabel(x["text"], x["label"])
    if x["split"] == "train":
        orig_train.append({"text": x["text"], "intent": v2, "group": f"orig:{x['id']}", "source": "original"})
    else:
        orig_eval.append({"id": x["id"], "text": x["text"], "label_v1": x["label"], "intent": v2, "display": disp, "split": "holdout"})
for i, x in enumerate(orig_ch):
    v2, disp = relabel(x["text"], x["label"])
    orig_eval.append({"id": f"CH{i:03d}", "text": x["text"], "label_v1": x["label"], "intent": v2, "display": disp, "split": "challenge"})

# ---------- hand-written ----------
hand = []
for f in ("train_handwritten_transit.txt", "train_handwritten_device.txt", "train_handwritten_oos.txt"):
    for r in parse_dsl(DATA / "source" / f, f"hw:{f.split('_')[2].split('.')[0]}:"):
        hand.append({"text": r["text"], "intent": r["intent"], "group": r["id"], "source": "handwritten"})

# ---------- templates ----------
DIGIT_WORDS = ["אפס", "אחת", "שתיים", "שלוש", "ארבע", "חמש", "שש", "שבע", "שמונה", "תשע"]
COUNTS = [("שתי", "2"), ("שלוש", "3"), ("ארבע", "4"), ("חמש", "5"), ("3", "3"), ("5", "5")]
WHEN = [("מחר", "tomorrow"), ("היום", "today"), ("בשבת", "sat"), ("בסוף השבוע", "weekend"), ("הלילה", "tonight"),
        ("ביום ראשון", "sun"), ("עכשיו", "now"), ("ביום שישי", "fri")]
ON_V = ["תדליק", "תפעיל", "הדלק", "הפעל", "להדליק", "להפעיל", "תדליקי", "תפעילי"]
OFF_V = ["תכבה", "כבה", "תשבית", "תסגור", "לכבות", "תכבי"]
NET_ON_V = ON_V + ["תחבר"]
NET_OFF_V = OFF_V + ["תנתק"]
WIFI = ["וויפי", "הוויפי", "ווי פיי", "הווי פיי", "wifi", "ה-wifi", "Wi-Fi", "הרשת האלחוטית", "האינטרנט האלחוטי", "וויי פיי"]
BT = ["בלוטות'", "הבלוטות'", "בלוטוס", "הבלוטוס", "Bluetooth", "ה-Bluetooth", "BT", "ה-BT"]
FL = ["פנס", "הפנס", "הפלאש", "האור של הטלפון", "התאורה האחורית", "פלאשלייט", "הפנס של הטלפון"]
UP = ["תגביר", "תעלה", "להגביר", "תגבירי"]
DOWN = ["תנמיך", "תוריד", "להנמיך", "תנמיכי"]
VOLN = [("הווליום", None), ("עוצמת הקול", None), ("הקול", None), ("המוזיקה", "media"), ("המדיה", "media"),
        ("הצלצול", "ring"), ("הצלצולים", "ring"), ("ההתראות", "notification"), ("השעון המעורר", "alarm"), ("עוצמת השמע", None)]
NAMES = [c for c in G.CONTACTS if " " not in c and not c.startswith("ה") and c not in ("אמא", "אבא", "סבא", "סבתא", "אשתי", "בעלי", "אחי", "אחותי")]


def phone() -> tuple[str, str]:
    d = "05" + str(RNG.randint(0, 8)) + "".join(str(RNG.randint(0, 9)) for _ in range(7))
    return (d[:3] + "-" + d[3:] if RNG.random() < 0.4 else d), d


def realise(kind: str, used: dict):
    """Return (surface text, canonical gold value) for a placeholder kind."""
    if kind in ("STOP", "STOP2"):
        v = RNG.choice([s for s in G.STOPS if s != used.get("STOP")]); return v, v
    if kind in ("PLACE", "PLACE2"):
        v = RNG.choice([s for s in G.PLACES if s != used.get("PLACE")]); return v, v
    if kind in ("CITY", "CITY2"):
        v = RNG.choice([s for s in G.CITIES if s != used.get("CITY")]); return v, v
    if kind == "DIR":
        v = RNG.choice(G.HEADSIGNS); return v, v
    if kind == "LINE":
        v = RNG.choice(G.LINES); return G.line_realisation(v, RNG), v
    if kind == "CODE":
        v = str(RNG.randint(1000, 99999) if RNG.random() < 0.3 else RNG.randint(1000, 9999)); return v, v
    if kind == "TIME":
        return RNG.choice(G.TIMES)
    if kind == "DATE":
        return RNG.choice(G.DATES)
    if kind == "DUR":
        s, v = RNG.choice(G.DURATIONS); return s, str(v)
    if kind == "CONTACT":
        v = RNG.choice(G.CONTACTS); return v, v
    if kind == "NAME":
        v = RNG.choice(NAMES); return v, v
    if kind == "PHONE":
        return phone()
    if kind == "PHONEW":
        _, d = phone(); return " ".join(DIGIT_WORDS[int(c)] for c in d), d
    if kind == "MSG":
        v = RNG.choice(G.MESSAGES); return v, v
    if kind == "TASK":
        v = RNG.choice(G.TASKS); return v, v
    if kind == "QUERY":
        v = RNG.choice(G.QUERIES); return v, v
    if kind == "APP":
        return RNG.choice(G.APPS)
    if kind == "N":
        return RNG.choice(COUNTS)
    if kind == "PCT":
        v = str(RNG.choice(range(20, 100, 10))); return v, v
    if kind == "WHEN":
        return RNG.choice(WHEN)
    if kind == "WIFI":
        return RNG.choice(WIFI), None
    if kind == "BT":
        return RNG.choice(BT), None
    if kind == "FL":
        return RNG.choice(FL), None
    if kind == "UP":
        return RNG.choice(UP), None
    if kind == "DOWN":
        return RNG.choice(DOWN), None
    if kind == "VOLN":
        return RNG.choice(VOLN)
    raise KeyError(kind)


PH = re.compile(r"\{(?:([lbmhs]):)?([A-Z0-9]+)\}")
PREP = {"l": "ל", "b": "ב", "m": "מ", "h": "ה", "s": "ש"}


def instantiate(intent: str, tpl: str, slotspec: str, toggles: dict):
    used, gold_vals = {}, {}
    def sub(m):
        pre, kind = m.group(1), m.group(2)
        if kind in ("ON", "OFF"):
            pool = toggles[kind]; return RNG.choice(pool)
        surf, gold = realise(kind, used)
        used[kind] = gold; gold_vals[kind] = gold
        return G.attach(PREP[pre], surf) if pre else surf
    text = PH.sub(sub, tpl)
    slots = {}
    for kv in filter(None, (s.strip() for s in slotspec.split(";"))):
        k, _, v = kv.partition("=")
        k, v = k.strip(), v.strip()
        if v in gold_vals:
            if gold_vals[v] is not None:
                slots[k] = gold_vals[v]
        elif v in ("true", "false"):
            slots[k] = v == "true"
        else:
            slots[k] = v
    return text, slots


by_intent = defaultdict(list)
for line in TEMPLATES.strip().splitlines():
    intent, tpl, *rest = [p.strip() for p in line.split("|")]
    assert intent in INTENTS, intent
    by_intent[intent].append((tpl, rest[0] if rest else ""))

tpl_train, tpl_dev = [], []
for intent, tpls in by_intent.items():
    n_train_tpl = sum(1 for k in range(len(tpls)) if k % 4 != 3)
    per_tpl = max(3, math.ceil(70 / max(1, n_train_tpl)))
    for k, (tpl, spec) in enumerate(tpls):
        is_dev = k % 4 == 3
        if intent == "OUT_OF_SCOPE":
            is_dev = False
        toggles = {"ON": NET_ON_V if intent in ("TOGGLE_WIFI", "TOGGLE_BLUETOOTH") else ON_V,
                   "OFF": NET_OFF_V if intent in ("TOGGLE_WIFI", "TOGGLE_BLUETOOTH") else OFF_V}
        seen, n_want, tries = set(), (4 if is_dev else per_tpl), 0
        while len(seen) < n_want and tries < 60:
            tries += 1
            text, slots = instantiate(intent, tpl, spec, toggles)
            if text in seen:
                continue
            seen.add(text)
            row = {"text": text, "intent": intent, "slots": slots, "group": f"tpl:{intent}:{k}", "source": "template"}
            (tpl_dev if is_dev else tpl_train).append(row)

# ---------- augmentation ----------
FILL_PRE = ["נו ", "תגיד ", "אפשר ", "יאללה ", "רגע, ", "שמע, ", "אממ ", "תעשה לי טובה, ", "בבקשה "]
FILL_POST = [" בבקשה", " עכשיו", " תודה", " מהר", " בבקשה תודה"]
SWAPS = [("א", "ע"), ("ע", "א"), ("ט", "ת"), ("ת", "ט"), ("כ", "ח"), ("ח", "כ"), ("ק", "כ"), ("כ", "ק")]


def feminine(text: str) -> str | None:
    toks = text.split(" ")
    hit = False
    for i, t in enumerate(toks):
        core = t.rstrip(",?.!")
        if core in G.FEMININE:
            toks[i] = t.replace(core, G.FEMININE[core]); hit = True
            break
    return " ".join(toks) if hit else None


def noisy(text: str, rng: random.Random) -> str:
    toks = text.split(" ")
    for _ in range(rng.choice([1, 1, 2])):
        op = rng.random()
        i = rng.randrange(len(toks))
        w = toks[i]
        if op < 0.35 and len(w) > 3:  # defective/plene spelling: drop or double a mater lectionis
            pos = [j for j in range(1, len(w) - 1) if w[j] in "וי"]
            if pos:
                j = rng.choice(pos)
                toks[i] = w[:j] + w[j + 1:] if rng.random() < 0.6 else w[:j] + w[j] + w[j:]
        elif op < 0.6 and len(w) > 2:  # letter confusion
            a, b = rng.choice(SWAPS)
            if a in w:
                j = rng.choice([k for k, c in enumerate(w) if c == a])
                toks[i] = w[:j] + b + w[j + 1:]
        elif op < 0.8 and len(toks) > 1 and i < len(toks) - 1:  # merged words
            toks[i] = toks[i] + toks[i + 1]; del toks[i + 1]
        elif len(w) >= 6:  # split word
            j = rng.randrange(2, len(w) - 2)
            toks[i] = w[:j] + " " + w[j:]
    return " ".join(toks)


base = orig_train + hand + [{k: v for k, v in r.items() if k != "slots"} for r in tpl_train]
aug = []
for r in base:
    if RNG.random() < 0.25:
        f = feminine(r["text"])
        if f:
            aug.append({**r, "text": f, "source": r["source"] + "+fem"})
    if RNG.random() < 0.15:
        aug.append({**r, "text": noisy(r["text"], RNG), "source": r["source"] + "+noise"})
    if RNG.random() < 0.10:
        t = (RNG.choice(FILL_PRE) + r["text"]) if RNG.random() < 0.6 else (r["text"] + RNG.choice(FILL_POST))
        aug.append({**r, "text": t, "source": r["source"] + "+filler"})
pool = base + aug

# ---------- dedup and leakage filter ----------
def key(s: str) -> str:
    s = re.sub(r"[^\w\s:]", " ", s.lower()); return re.sub(r"\s+", " ", s).strip()

locked = [key(r["text"]) for r in read_jsonl(DATA / "test_locked_v2.jsonl")]
orig_eval_keys = [key(r["text"]) for r in orig_eval]
orig_train_keys = {key(r["text"]) for r in orig_train}


def too_close(k: str, refs: list[str]) -> str | None:
    for ref in refs:
        if abs(len(ref) - len(k)) > 0.3 * max(len(ref), len(k)) + 2:
            continue
        sm = difflib.SequenceMatcher(None, k, ref)
        if sm.quick_ratio() >= 0.85 and sm.ratio() >= 0.85:
            return ref
    return None


seen, train, dropped = set(), [], Counter()
for r in pool:
    k = key(r["text"])
    if k in seen:
        dropped["duplicate"] += 1; continue
    if too_close(k, locked):
        dropped["near locked test"] += 1; continue
    if k not in orig_train_keys and too_close(k, orig_eval_keys):
        dropped["near original holdout/challenge"] += 1; continue
    seen.add(k)
    train.append(r)
for i, r in enumerate(train):
    r["id"] = f"TR{i:05d}"

dev = []
for r in tpl_dev:
    k = key(r["text"])
    if too_close(k, locked) or k in seen:
        dropped["dev near test/train"] += 1; continue
    dev.append(r)
for i, r in enumerate(dev):
    r["id"] = f"DV{i:04d}"

write_jsonl(DATA / "train_v2.jsonl", [{k: r[k] for k in ("id", "text", "intent", "group", "source")} for r in train])
write_jsonl(DATA / "dev_slots_v2.jsonl", dev)
write_jsonl(DATA / "train_slots_v2.jsonl", tpl_train)
write_jsonl(DATA / "original_eval_v2.jsonl", orig_eval)

c = Counter(r["intent"] for r in train)
print("train:", len(train), " dev(slots):", len(dev), " original eval:", len(orig_eval))
print("dropped:", dict(dropped))
print("by source:", dict(Counter(r["source"].split("+")[0] for r in train)), " augmented:", sum("+" in r["source"] for r in train))
print("per intent:", {i: c[i] for i in INTENTS})
