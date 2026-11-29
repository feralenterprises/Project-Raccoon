import json,os,re,collections
os.chdir('/home/claude/burrow/Project-Burrow')
cl=set(json.load(open('/tmp/closure.json')))
root='src/main/java'; allmain={}
for d,_,fs in os.walk(root):
    for f in fs:
        if f.endswith('.java'): allmain[os.path.relpath(d,root).replace('/','.')+'.'+f[:-5]]=os.path.join(d,f)
troot='src/test/java'; alltest={}
for d,_,fs in os.walk(troot):
    for f in fs:
        if f.endswith('.java'): alltest[os.path.relpath(d,troot).replace('/','.')+'.'+f[:-5]]=os.path.join(d,f)
bysimple=collections.defaultdict(set)
for fq in list(allmain)+list(alltest): bysimple[fq.split('.')[-1]].add(fq)
def deps(fq,path):
    s=open(path,encoding='utf-8').read()
    s_nostr=re.sub(r'"(?:\\.|[^"\\])*"','""',s)
    s_nostr=re.sub(r'//[^\n]*|/\*.*?\*/','',s_nostr,flags=re.S)
    pkg=fq.rsplit('.',1)[0]
    imports={(i[0],i[1]) for i in re.findall(r'import (?:static )?(gg\.feral\.burrow\.[\w.]+)\.([A-Z]\w*)',s)}
    wild={i for i in re.findall(r'import (gg\.feral\.burrow\.[\w.]+)\.\*;',s)}
    out=set()
    for w in set(re.findall(r'\b([A-Z]\w+)\b',s_nostr)):
        for c in bysimple.get(w,()):
            cp=c.rsplit('.',1)[0]
            if cp==pkg or (cp,w) in imports or cp in wild: out.add(c)
    for fqref in re.findall(r'\b(gg\.feral\.burrow(?:\.[a-z]\w*)+\.[A-Z]\w*)',s_nostr):
        out.add(fqref if fqref in allmain or fqref in alltest else 'MISSING:'+fqref)
    rl=set(re.findall(r'import (net\.runelite\.[\w.]+);',s)) | set(re.findall(r'\b(net\.runelite\.[\w.]*[A-Z]\w*)',s_nostr))
    rlbad=[x for x in rl if not re.match(r'net\.runelite\.(api\.(gameval\.)?ItemID|api\.gameval\.VarbitID|api\.Prayer|client\.game\.ItemVariationMapping|client\.game\.ItemMapping)$',x)]
    return out, ('mockito' in s) or bool(rlbad)
info={t:deps(t,p) for t,p in alltest.items()}
ok=set(alltest); changed=True
while changed:
    changed=False
    for t in list(ok):
        d,bad=info[t]
        if bad or any((c not in cl) and (c not in ok) for c in d if c!=t): ok.discard(t); changed=True
tests=sorted(ok)
print('portable test files',len(tests),'lines',sum(len(open(alltest[t]).read().splitlines()) for t in tests),'@Test',sum(open(alltest[t]).read().count('@Test') for t in tests))
json.dump([alltest[t] for t in tests],open('/tmp/okt.json','w'))
json.dump(tests,open('/tmp/okt_fq.json','w'))
