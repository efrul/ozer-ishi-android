"""Writes the app's NLU test files from this project. Run it after `train_export.py export` and after changing the
dev slot sets:

  app/src/test/resources/il/ozer/assistant/nlu/parity_sample.jsonl   every 6th row of model/parity_reference.jsonl
  app/src/test/resources/il/ozer/assistant/nlu/slots_dev.jsonl       data/dev_natural_slots.jsonl + data/dev_slots_v2.jsonl

The model itself is written into the app by train_export.py. NluTest (app/src/test/java/il/ozer/assistant/nlu) checks
the Kotlin runtime against both files: probabilities within 1e-9 of the numpy reference of the quantised model, and
every gold slot extracted."""
from __future__ import annotations
import json

from common import APP_TEST_RES, DATA, ROOT, read_jsonl


def main() -> None:
    APP_TEST_RES.mkdir(parents=True, exist_ok=True)
    ref = read_jsonl(ROOT / "model" / "parity_reference.jsonl")[::6]
    with (APP_TEST_RES / "parity_sample.jsonl").open("w", encoding="utf-8") as f:
        for r in ref:
            f.write(json.dumps({"text": r["text"], "probs": r["probs"]}, ensure_ascii=False) + "\n")
    rows = [{"text": r["text"], "intent": r["intent"], "slots": r.get("slots", {})}
            for name in ("dev_natural_slots", "dev_slots_v2") for r in read_jsonl(DATA / f"{name}.jsonl")]
    with (APP_TEST_RES / "slots_dev.jsonl").open("w", encoding="utf-8") as f:
        for r in rows:
            f.write(json.dumps(r, ensure_ascii=False) + "\n")
    print(len(ref), "parity rows;", len(rows), "slot rows ->", APP_TEST_RES)


if __name__ == "__main__":
    main()
