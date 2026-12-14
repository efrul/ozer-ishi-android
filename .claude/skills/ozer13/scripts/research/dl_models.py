"""מוריד מודלים מועמדים מ-Hugging Face להשוואת שיטות ההבנה (nlu_*.py) - רק משקלות safetensors, הגדרות,
טוקנייזר ותבנית שיחה; בלי קוד (*.py), בלי פורמטים אחרים. כל מודל בתיקייה משלו: <root>/<org>__<name>.

שימוש (venv עם huggingface_hub):  python -I dl_models.py <תיקיית מודלים> <org/name> [<org/name> ...]
- קובצי מודל = קלט לא מהימן: התיקייה מחוץ למאגר, וכל Python שקורא אותם עם -I.
- `*.jinja` חייב להיות ברשימה: ב-DictaLM-3.0 וב-Gemma 4 תבנית השיחה רק ב-chat_template.jinja,
  ובלעדיה apply_chat_template נכשל (14.12.2026).
- מודל gated (Gemma 3, FunctionGemma, EmbeddingGemma 1, Llama 3.2) נכשל בלי חשבון - לא לעקוף.
  מודל שצריך trust_remote_code (gte-multilingual, snowflake-arctic-embed-v2) - לא להריץ.
"""
import os
import sys

from huggingface_hub import snapshot_download

root = sys.argv[1]
for m in sys.argv[2:]:
    d = os.path.join(root, m.replace("/", "__"))
    os.makedirs(d, exist_ok=True)
    snapshot_download(m, local_dir=d,
                      allow_patterns=["*.json", "*.safetensors", "*.txt", "*.model", "*.jinja", "tokenizer*",
                                      "sentencepiece*", "1_Pooling/*", "2_Normalize/*", "modules.json"],
                      ignore_patterns=["*.py", "onnx/*", "openvino/*", "*.bin", "*.pt", "*.h5", "*.msgpack", "*.ot"])
    size = sum(os.path.getsize(os.path.join(a, f)) for a, _, fs in os.walk(d) for f in fs)
    print(m, "->", d, f"{size / 1e6:.0f}MB", flush=True)
