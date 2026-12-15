"""Convert the locked test set to JSONL and record its SHA-256 (run once, before training)."""
import hashlib
from collections import Counter
from common import DATA, parse_dsl, write_jsonl

src = DATA / "source" / "test_locked_v2.txt"
rows = parse_dsl(src, "LT")
out = DATA / "test_locked_v2.jsonl"
write_jsonl(out, rows)
digest = hashlib.sha256(src.read_bytes()).hexdigest()
(DATA / "test_locked_v2.sha256").write_text(f"{digest}  source/test_locked_v2.txt\n", encoding="utf-8")
c = Counter(r["intent"] for r in rows)
print(len(rows), "rows;", len(c), "intents;", "slots annotated:", sum(len(r["slots"]) for r in rows))
print(dict(c))
print("sha256", digest)
