#!/usr/bin/env python3
# אילו פרטים (slots) מופיעים בבקשות של כוונה ב-MASSIVE בעברית, ובכמה בקשות.
#   python3 -I massive_slots.py <he-IL.jsonl> <כוונה> [כוונה...]
# למשל: play_music -> בכמה בקשות יש שם אמן, ז'אנר, שיר או רשימת השמעה.
import collections
import json
import re
import sys

by = collections.defaultdict(list)
for line in open(sys.argv[1], encoding="utf-8"):
    r = json.loads(line)
    by[r["intent"]].append(r)
for intent in sys.argv[2:]:
    rows = by[intent]
    count = collections.Counter()
    with_slot = 0
    for r in rows:
        slots = set(re.findall(r"\[(\w+) :", r["annot_utt"]))
        count.update(slots)
        with_slot += bool(slots)
    print(f"{intent} n={len(rows)} with-slot={with_slot}:", ", ".join(f"{a} {b}" for a, b in count.most_common(9)))
