"""Wrong answers that did something: done at once or proposed for confirmation (corpus_score.acted / proposed), per group,
on the research bench's test rows. Offers ("did you mean") do nothing until tapped and are not counted.
Usage: acted_rows.py RESEARCH_SCRIPTS_DIR NAME=corpus_dir [...]   (EXCLUDE=<file> as in bench_rows_wt.py)"""
import sys, os, collections
sys.path.insert(0, sys.argv[1])
import nlu_data
from corpus_score import load, acted, proposed
ex = set()
if os.environ.get("EXCLUDE"):
    ex = {l.strip() for l in open(os.environ["EXCLUDE"], encoding="utf-8") if l.strip()}
print("| מה רץ | שלנו | MASSIVE yes | MASSIVE part | MASSIVE no | הכול |\n|---|---|---|---|---|---|")
for a in sys.argv[2:]:
    name, d = a.split("=", 1)
    raw = {}
    for f, src in (("out-ozer.tsv", "ozer"), ("out-massive.tsv", "massive")):
        for r in load(os.path.join(d, f)):
            raw[(src, r["id"])] = r
    n, bad = collections.Counter(), collections.Counter()
    for row in nlu_data.splits(d)[1]:
        if row["src"] == "massive" and row["text"].strip() in ex: continue
        r = raw[(row["src"], row["id"])]
        g = row["group"]; n[g] += 1; n["all"] += 1
        lab = row["rules"]
        if r["title"].startswith("התכוונת") or lab == "nu": continue
        if lab == "no_skill" and "oos" in nlu_data.expected(row)[0]: continue
        if nlu_data.judge(lab, row) == "right": continue
        if acted(r) or proposed(r):
            bad[g] += 1; bad["all"] += 1
    pc = lambda g: 100.0 * bad[g] / n[g] if n[g] else float("nan")
    print(f"| {name} | {pc('ours'):.1f} | {pc('yes'):.1f} | {pc('part'):.1f} | {pc('no'):.1f} | {pc('all'):.2f} |")
