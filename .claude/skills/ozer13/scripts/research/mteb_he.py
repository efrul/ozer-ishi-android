# ציוני עברית (MassiveIntent/Scenario he, SIB200 heb_Hebr) ומטא-דאטה של מודלים מתוך שכפול חלקי של github.com/embeddings-benchmark/results.
# שימוש: python3 -I mteb_he.py <תיקיית השכפול>   (ראו references/research/hebrew-embedders.md)
import json, sys, pathlib, collections
root = pathlib.Path(sys.argv[1])
rows = collections.defaultdict(dict)
meta = {}
for f in root.glob("results/*/*/*.json"):
    model = f.parts[-3]
    try:
        d = json.loads(f.read_text())
    except Exception:
        continue
    if f.name == "model_meta.json":
        meta[model] = d
        continue
    task = f.stem
    for split, lst in (d.get("scores") or {}).items():
        if split not in ("test",):
            continue
        for s in lst:
            sub = s.get("hf_subset", "")
            langs = s.get("languages", [])
            if sub in ("he", "heb_Hebr") or any(l.startswith("heb") for l in langs):
                rows[model][task] = round(100 * s.get("main_score", 0), 1)
for model in sorted(rows, key=lambda m: -rows[m].get("MassiveIntentClassification", 0)):
    m = meta.get(model, {})
    print(f"{model:60s} intent={rows[model].get('MassiveIntentClassification','-'):>5} scen={rows[model].get('MassiveScenarioClassification','-'):>5} sib={rows[model].get('SIB200Classification','-'):>5} params={m.get('n_parameters')} mem={m.get('memory_usage_mb')} dim={m.get('embed_dim')} lic={m.get('license')} rel={m.get('release_date')}")
missing = [p.name for p in (root/"results").iterdir() if p.name not in rows]
print("no hebrew rows:", missing)
