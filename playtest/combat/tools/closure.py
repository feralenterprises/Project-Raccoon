import os,re,sys,collections
root='/home/claude/burrow/Project-Burrow/src/main/java'
files={}
for d,_,fs in os.walk(root):
    for f in fs:
        if f.endswith('.java'):
            p=os.path.join(d,f); pkg=os.path.relpath(d,root).replace('/','.')
            files[pkg+'.'+f[:-5]]=p
bysimple=collections.defaultdict(list)
for fq in files: bysimple[fq.split('.')[-1]].append(fq)
def refs(fq):
    src=open(files[fq],encoding='utf-8').read()
    pkg=fq.rsplit('.',1)[0]
    out=set()
    for m in re.finditer(r'gg\.feral\.burrow\.[a-z.]+\.([A-Z]\w*)',src):
        for c in bysimple[m.group(1)]:
            if c in files: out.add(c)
    imports=set(re.findall(r'import gg\.feral\.burrow\.([\w.]+)\.([A-Z]\w*);',src))
    words=set(re.findall(r'\b([A-Z]\w+)\b',src))
    for w in words:
        for c in bysimple.get(w,[]):
            cp=c.rsplit('.',1)[0]
            if cp==pkg or ('gg.feral.burrow.'+'.'.join([]) and any(c=='gg.feral.burrow.'+i[0]+'.'+i[1] for i in imports)): out.add(c)
    out.discard(fq); return out
seeds=[s for s in sys.argv[1:]]
seen=set(); q=list(seeds)
while q:
    x=q.pop()
    if x in seen or x not in files: continue
    seen.add(x); q.extend(refs(x))
lines=sum(len(open(files[x],encoding='utf-8').read().splitlines()) for x in seen)
byp=collections.Counter(x.rsplit('.',1)[0] for x in seen)
print(len(seen),'classes',lines,'lines'); print(dict(byp))
mod=[x for x in seen if re.search(r'^\s*(public |private |static |final )*record |\bsealed\b|instanceof \w+(<[^>]*>)? \w+\s*[)&|]|"""|\.toList\(\)|switch\s*\([^)]*\)\s*\{[^}]*->',open(files[x],encoding='utf-8').read(),re.M)]
print('java17-feature files',len(mod))
rl=[x for x in seen if 'net.runelite' in open(files[x],encoding='utf-8').read()]
print('runelite-dependent',len(rl),sorted(rl)[:40])
import json
json.dump(sorted(seen), open('/tmp/closure.json','w'))
