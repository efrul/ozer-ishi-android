import json,sys
sys.path.insert(0,'/home/user/ozer-llm/eval')
from log_labels import L
P='/home/user/work/probe4/'
ld=lambda f:[json.loads(l) for l in open(P+f,encoding='utf-8')]
old=ld('log_without.jsonl'); B=ld('c_base.jsonl'); N=ld('c_nonlu.jsonl'); G=ld('c_gemma.jsonl'); GN=ld('c_gemma_nonlu.jsonl')
llm=json.load(open(P+'log_llm_r2all.json',encoding='utf-8'))
s=lambda r:(r['title'],r['ask'],tuple(r['actions'][:4]),r['hero'],r['text'][:70])
f=lambda r:f"{r['title']!r} ask={int(r['ask'])} {r['actions'][:3]} {r['hero'][:30]!r} {r['text'][:90]!r} mv={r.get('moovidos',[])[:2]}"
mode=sys.argv[1]
for i in range(146):
    k,acc=L[i]
    if mode=='old' and s(old[i])!=s(B[i]):
        print(f"\n#{i} [{k}] {B[i]['in']!r}\n  gold={acc}\n  OLD {f(old[i])}\n  NEW {f(B[i])}")
    if mode=='n' and s(N[i])!=s(B[i]):
        print(f"\n#{i} [{k}] {B[i]['in']!r} gold={acc}\n  BASE {f(B[i])}\n  NONLU {f(N[i])}\n  GN {f(GN[i])}")
    if mode=='g' and (s(G[i])!=s(B[i]) or s(GN[i])!=s(N[i])):
        print(f"\n#{i} [{k}] {B[i]['in']!r} gold={acc}\n  model={llm.get(B[i]['in'],'')!r}\n  BASE {f(B[i])}\n  G {f(G[i])}" + ("" if s(GN[i])==s(G[i]) else f"\n  GN {f(GN[i])}"))
