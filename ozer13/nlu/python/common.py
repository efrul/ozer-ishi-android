"""Shared helpers: paths (this project and the app it ships in), the line-based DSL used for hand-written data,
JSONL I/O."""
from __future__ import annotations
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DATA = ROOT / "data"
SCHEMA = json.loads((ROOT / "schema" / "schema_v2.json").read_text(encoding="utf-8"))
INTENTS = [i for d in ("transit", "device", "other") for i in SCHEMA["domains"][d]]
TRANSIT = set(SCHEMA["domains"]["transit"])
DOMAIN = {i: d for d, lst in SCHEMA["domains"].items() for i in lst}

# The app this model ships in (ozer13). The model is an app resource, and the NLU runtime is the app's own code,
# compiled for the JVM by cli/ (see kotlin_cli.py).
APP = ROOT.parent / "app"
APP_MODEL = APP / "src" / "main" / "resources" / "il" / "ozer" / "assistant" / "nlu" / "intent_v2.bin"
APP_NLU_SRC = APP / "src" / "main" / "java" / "il" / "ozer" / "assistant" / "nlu"
APP_TEST_RES = APP / "src" / "test" / "resources" / "il" / "ozer" / "assistant" / "nlu"

BOOL_SLOTS = {"arrive_by", "realtime"}


def parse_value(key: str, v: str):
    v = v.strip()
    if key in BOOL_SLOTS:
        return v.lower() in ("1", "true", "yes")
    return v


def parse_dsl(path: Path, id_prefix: str) -> list[dict]:
    """INTENT | text | slot=value; slot=value   ('#' starts a comment line)."""
    rows = []
    for n, raw in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        parts = [p.strip() for p in line.split("|")]
        if len(parts) < 2:
            raise ValueError(f"{path.name}:{n}: expected 'INTENT | text | slots': {raw!r}")
        intent, text = parts[0], parts[1]
        if intent not in INTENTS:
            raise ValueError(f"{path.name}:{n}: unknown intent {intent!r}")
        slots = {}
        if len(parts) > 2 and parts[2]:
            for kv in parts[2].split(";"):
                kv = kv.strip()
                if not kv:
                    continue
                k, _, v = kv.partition("=")
                slots[k.strip()] = parse_value(k.strip(), v)
        rows.append({"id": f"{id_prefix}{n:04d}", "text": text, "intent": intent, "slots": slots})
    return rows


def write_jsonl(path: Path, rows: list[dict]) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", encoding="utf-8") as f:
        for r in rows:
            f.write(json.dumps(r, ensure_ascii=False) + "\n")


def read_jsonl(path: Path) -> list[dict]:
    return [json.loads(l) for l in path.read_text(encoding="utf-8").splitlines() if l.strip()]
