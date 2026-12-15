"""Scores a model on: val (500 held-out generated/gold rows), dev (dev_slots_v2 + dev_natural_slots, 298 rows),
the 146-request log (eval/log_labels.py) and the 30 complex requests (eval/cx_labels.py).
Usage: evaluate.py MODEL_DIR [--sets val,dev,log,cx] [--threads 4]"""
import json, re, sys, time, argparse, collections
import torch, sentencepiece as spm
from transformers import Gemma3ForCausalLM
sys.path.insert(0, "/home/user/ozer-llm"); sys.path.insert(0, "/home/user/ozer-llm/eval")
import fmt, tools, convert
from log_labels import L as LOGL
from cx_labels import C as CXL, TODAY_OK

D = "/home/user/src/ozer-ishi-android/ozer13/nlu/data/"


def jl(p): return [json.loads(l) for l in open(p, encoding="utf-8") if l.strip()]


def nv(v): return re.sub(r"\s+", " ", str(v).replace("׳", "'").replace("״", '"')).strip()


def call_ok(pred, spec):
    if pred[0] != spec[0]: return False
    pa, sa = pred[1], spec[1]
    if set(pa) != set(sa): return False
    return all(sa[k] == "*" or nv(pa[k]) == nv(sa[k]) for k in sa)


def match(pred, alts):
    for alt in alts:
        specs = [tools.parse(x) for x in alt]
        if len(specs) == len(pred) and all(call_ok(p, s) for p, s in zip(pred, specs)): return True
    return False


def generate(m, sp, texts, bs=16, max_new=72):
    out = []
    order = sorted(range(len(texts)), key=lambda i: len(texts[i]))
    res = {}
    for i in range(0, len(order), bs):
        idx = order[i:i + bs]
        ps = [fmt.prompt_ids(sp, texts[j]) for j in idx]
        L = max(map(len, ps))
        ids = torch.zeros(len(ps), L, dtype=torch.long); att = torch.zeros(len(ps), L, dtype=torch.long)
        for k, p in enumerate(ps):
            ids[k, L - len(p):] = torch.tensor(p); att[k, L - len(p):] = 1
        with torch.no_grad():
            g = m.generate(input_ids=ids, attention_mask=att, max_new_tokens=max_new, do_sample=False,
                           eos_token_id=[fmt.EOT, 1], pad_token_id=0, output_scores=True, return_dict_in_generate=True)
        seq = g.sequences
        lp = torch.stack([torch.log_softmax(x.float(), -1) for x in g.scores], 1)  # B x T x V
        for k, j in enumerate(idx):
            toks = seq[k, L:].tolist()
            end = toks.index(fmt.EOT) + 1 if fmt.EOT in toks else len(toks)
            tl = [lp[k, t, toks[t]].item() for t in range(min(end, lp.shape[1]))]
            CONF[texts[j]] = dict(mean=sum(tl) / max(1, len(tl)), min=min(tl) if tl else 0.0, eot=fmt.EOT in toks)
            res[j] = sp.decode([t for t in toks[:end] if t > 2 and t != fmt.EOT])
    return [res[i] for i in range(len(texts))]


CONF = {}


LITE = None


def lite_generate(texts):
    import subprocess, tempfile
    fi = tempfile.mktemp(suffix=".json"); fo = tempfile.mktemp(suffix=".json")
    json.dump(texts, open(fi, "w", encoding="utf-8"), ensure_ascii=False)
    subprocess.run(["/home/user/venv-lt/bin/python", "/home/user/ozer-llm/lite_gen.py", LITE, fi, fo], check=True,
                   stderr=subprocess.DEVNULL)
    r = json.load(open(fo, encoding="utf-8"))
    print("lite timing", {k: (round(v, 3) if isinstance(v, float) else v) for k, v in r.items() if k != "outs"}, file=sys.stderr)
    return r["outs"]


def parse_out(s):
    calls = tools.normalize(tools.parse_all(s))
    return calls if calls else None


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("model"); ap.add_argument("--sets", default="val,dev,log,cx"); ap.add_argument("--threads", type=int, default=4)
    ap.add_argument("--tag", default="")
    ap.add_argument("--lite", default="", help="score a .litertlm file instead of the PyTorch model")
    a = ap.parse_args()
    torch.set_num_threads(a.threads)
    sp = spm.SentencePieceProcessor(model_file="/home/user/ext/tok/tokenizer_gemma3.model")
    global generate, LITE
    if a.lite:
        LITE = a.lite; m = None
        generate = lambda m_, sp_, texts, **k: lite_generate(texts)
    else:
        m = Gemma3ForCausalLM.from_pretrained(a.model, torch_dtype=torch.float32, attn_implementation="eager"); m.eval()
    rep = {}; dump = []
    sets = a.sets.split(",")
    if "val" in sets:
        rows = jl("/home/user/ozer-llm/data/val.jsonl")
        t0 = time.time(); outs = generate(m, sp, [r["text"] for r in rows])
        ok = fn = bad = 0
        for r, o in zip(rows, outs):
            p = parse_out(o); gold = [tools.parse(x) for x in r["calls"]]
            if p is None: bad += 1
            ok += bool(p) and match(p, [r["calls"]])
            fn += bool(p) and [c[0] for c in p] == [c[0] for c in gold]
            dump.append({"set": "val", "text": r["text"], "gold": r["calls"], "out": o, "conf": CONF.get(r["text"])})
        rep["val"] = dict(n=len(rows), exact=ok / len(rows), funcs=fn / len(rows), unparsable=bad, sec=round(time.time() - t0))
    if "dev" in sets:
        rows = jl(D + "dev_slots_v2.jsonl") + jl(D + "dev_natural_slots.jsonl")
        base = jl("/home/user/work/probe3/dev_out.jsonl")[:len(rows)]
        outs = generate(m, sp, [r["text"] for r in rows])
        ok = fn = bok = bfn = n = 0
        for r, o, b in zip(rows, outs, base):
            g = convert.to_calls(r["intent"], r["slots"], r["text"])
            if not g: continue
            gl = convert.lines(g); n += 1
            p = parse_out(o)
            ok += bool(p) and match(p, [gl]); fn += bool(p) and [c[0] for c in p] == [c[0] for c in convert.clean(g)]
            bc = convert.to_calls(b["intent"], b["s"]["slots"], r["text"], b["s"].get("meta"))
            bl = convert.clean(bc) if bc else None
            bok += bool(bl) and match(bl, [gl]); bfn += bool(bl) and [c[0] for c in bl] == [c[0] for c in convert.clean(g)]
            dump.append({"set": "dev", "text": r["text"], "gold": gl, "out": o, "conf": CONF.get(r["text"]), "app": convert.lines(bc) if bc else None})
        rep["dev"] = dict(n=n, exact=ok / n, funcs=fn / n, app_classifier_exact=bok / n, app_classifier_funcs=bfn / n)
    if "log" in sets:
        texts = [l.rstrip("\n") for l in open("/home/user/work/probe/log_in.txt", encoding="utf-8")]
        outs = generate(m, sp, texts)
        per = collections.defaultdict(lambda: [0, 0])
        for i, (t, o) in enumerate(zip(texts, outs)):
            kind, acc = LOGL[i]
            p = parse_out(o)
            good = None
            if acc:
                good = bool(p) and match(p, acc)
                per[kind][0] += good; per[kind][1] += 1
            dump.append({"set": "log", "i": i, "kind": kind, "text": t, "out": o, "ok": good, "conf": CONF.get(t)})
        rep["log"] = {k: f"{v[0]}/{v[1]}" for k, v in sorted(per.items())}
    if "cx" in sets:
        rows = jl("/mnt/project-files/ozer-complex-tests/complex_requests_v1.jsonl")
        outs = generate(m, sp, [r["text"] for r in rows])
        per = collections.defaultdict(lambda: [0, 0])
        for r, o in zip(rows, outs):
            kind, acc = CXL.get(r["id"], (r["kind"], None))
            p = parse_out(o); good = None
            if acc:
                good = bool(p) and match(p, acc); per[kind][0] += good; per[kind][1] += 1
            dump.append({"set": "cx", "id": r["id"], "kind": kind, "text": r["text"], "out": o, "ok": good,
                         "today_ok": r["id"] in TODAY_OK, "conf": CONF.get(r["text"])})
        rep["cx"] = {k: f"{v[0]}/{v[1]}" for k, v in sorted(per.items())}
        rep["cx"]["today_app"] = f"{len(TODAY_OK)}/{sum(1 for k, (kk, acc) in CXL.items() if acc)}"
    tag = a.tag or a.model.rstrip("/").split("/")[-2]
    json.dump(rep, open(f"/home/user/ozer-llm/runs/eval_{tag}.json", "w"), ensure_ascii=False, indent=1)
    with open(f"/home/user/ozer-llm/runs/pred_{tag}.jsonl", "w", encoding="utf-8") as f:
        for d in dump: f.write(json.dumps(d, ensure_ascii=False) + "\n")
    print(json.dumps(rep, ensure_ascii=False, indent=1))


if __name__ == "__main__":
    main()
