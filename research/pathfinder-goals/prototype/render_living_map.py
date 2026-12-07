#!/usr/bin/env python3
"""Renders Pathfinder engine output as one self-contained HTML page: the living map (design prototype, not the plugin).

Input is what the engine prints with `Main ... --subgoals` (a destination plus every quest in its tree planned as its own
destination), one file per account. The page draws two presentations of the same plans: the Big Tree (every node,
emphasis by relevance, progressive disclosure) and the Close-Goal view (what matters now). It invents nothing: every
status, relevance, option and route shown comes from the engine output.

Usage: render_living_map.py <out.html> <label>=<subgoals.json> [<label>=<subgoals.json> ...]
"""
import json
import sys


def main():
    out = sys.argv[1]
    accounts = []
    for arg in sys.argv[2:]:
        label, path = arg.split("=", 1)
        with open(path, encoding="utf-8") as f:
            accounts.append({"label": label, "data": json.load(f)})
    payload = json.dumps({"accounts": accounts}, ensure_ascii=False, separators=(",", ":")).replace("</", "<\\/")
    with open(out, "w", encoding="utf-8") as f:
        f.write(PAGE.replace("__DATA__", payload))


PAGE = r"""<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Pathfinder — living map</title>
<style>
:root{--terrain:#1d1e16;--terrain2:#15160f;--stone:#3d3528;--stone2:#221e17;--edge:#716044;--gold:#e8bb65;--bronze:#b98a45;
--ink:#f1e0bd;--muted:#b0a48b;--dim:#8c836f;--lit:#fff4d6;--blue:#6f9fe0;--unk:#9aa3c4;--panel:#1b1812;--line:#3a3224}
*{box-sizing:border-box}html,body{height:100%}
body{margin:0;background:radial-gradient(ellipse at 50% 0%,#2c2d22 0%,var(--terrain2) 70%);color:var(--ink);
font:13px/1.4 "Segoe UI",system-ui,-apple-system,sans-serif;display:grid;grid-template-rows:auto 1fr;grid-template-columns:1fr 360px;overflow:hidden}
header{grid-column:1/3;display:flex;align-items:center;gap:10px;padding:8px 12px;background:linear-gradient(#2a241a,#1d1913);border-bottom:1px solid var(--line);flex-wrap:wrap}
.brand{font-weight:800;letter-spacing:.08em;color:var(--gold);text-transform:uppercase;font-size:12px}
.dest{display:flex;align-items:center;gap:8px;padding:4px 10px 4px 4px;border:1px solid var(--bronze);border-radius:20px;background:#2f2619;cursor:pointer}
.dest .m{width:26px;height:26px}.dest b{font-size:13px}.dest small{color:var(--muted)}
.seg{display:flex;border:1px solid var(--line);border-radius:7px;overflow:hidden}
.seg button,.btn{background:#2b241a;color:var(--ink);border:0;padding:6px 10px;font:inherit;cursor:pointer}
.seg button.on{background:#4a3a20;color:var(--gold)}.btn{border:1px solid var(--line);border-radius:7px}
.btn:hover,.seg button:hover{background:#3a2f20}
select{background:#2b241a;color:var(--ink);border:1px solid var(--line);border-radius:7px;padding:5px;font:inherit;max-width:300px}
.sp{flex:1}.stat{color:var(--muted);font-size:12px}
main{position:relative;overflow:hidden}
#tree{position:absolute;inset:0;cursor:grab}#tree.drag{cursor:grabbing}
#world{position:absolute;left:0;top:0;transform-origin:0 0}
svg#wires{position:absolute;left:0;top:0;overflow:visible;pointer-events:none}
.node{position:absolute;width:132px;text-align:center;cursor:pointer;user-select:none}
.m{position:relative;width:48px;height:48px;margin:0 auto;border-radius:50%;display:flex;align-items:center;justify-content:center;
font-weight:800;font-size:14px;border:2px solid var(--edge);background:radial-gradient(circle at 35% 30%,#4a4031,#211c15);color:var(--ink)}
.kind-QUEST .m,.kind-MINIQUEST .m,.kind-GOAL .m{border-radius:12px}
.kind-ITEM .m,.kind-RECOMMENDATION .m{transform:rotate(45deg);border-radius:8px;width:40px;height:40px;margin-top:4px}
.kind-ITEM .m span,.kind-RECOMMENDATION .m span{transform:rotate(-45deg)}
.kind-SOURCE .m{width:36px;height:36px;margin-top:6px;font-size:12px}
.lbl{margin-top:5px;font-size:11.5px;line-height:1.25;max-height:2.6em;overflow:hidden;color:var(--ink);text-shadow:0 1px 2px #000}
.sub{font-size:10px;color:var(--muted);white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.badge{position:absolute;right:-6px;top:-6px;min-width:18px;height:18px;padding:0 4px;border-radius:9px;background:#2b241a;border:1px solid var(--bronze);
font-size:10px;line-height:16px;color:var(--gold)}
.corner{position:absolute;left:-5px;bottom:-5px;width:18px;height:18px;border-radius:50%;font-size:11px;line-height:16px;background:#1b1812;border:1px solid var(--edge)}
/* relevance: gold completed, illuminated relevant, gray unnecessary, violet-gray unknown, blue optional, amber benefit */
.rel-COMPLETE .m{background:radial-gradient(circle at 35% 30%,#ffe3a1,#b98a45 70%,#7a5a2a);border-color:#ffdc8a;color:#3a2a10}
.rel-RELEVANT .m{border-color:var(--lit);box-shadow:0 0 12px 2px rgba(255,236,190,.45)}
.rel-RELEVANT.actionable .m{box-shadow:0 0 18px 5px rgba(255,236,190,.75);animation:glow 2.4s ease-in-out infinite}
@keyframes glow{50%{box-shadow:0 0 8px 2px rgba(255,236,190,.35)}}
.rel-RELEVANT.blocked .m{background:radial-gradient(circle at 35% 30%,#3c3427,#18140f)}
.rel-UNKNOWN .m{border:2px dashed var(--unk);color:var(--unk)}
.rel-OPTIONAL .m{border:2px dashed var(--blue);color:#cfe0fb;background:radial-gradient(circle at 35% 30%,#2e3a55,#151b29)}
.rel-BENEFIT .m{border-color:var(--gold);color:var(--gold);background:radial-gradient(circle at 35% 30%,#3d3020,#1b1610)}
.rel-UNNECESSARY{opacity:.32;filter:grayscale(1)}.rel-UNNECESSARY:hover{opacity:.8}
.alternative .m{outline:2px dashed rgba(111,159,224,.75);outline-offset:3px}
.node.sel .m{outline:3px solid var(--gold);outline-offset:4px}
#legend{position:absolute;left:10px;bottom:10px;display:flex;flex-wrap:wrap;gap:10px;background:#0008;padding:6px 10px;border-radius:8px;color:var(--muted);font-size:11.5px;max-width:calc(100% - 20px)}
#legend i{display:inline-block;width:11px;height:11px;border-radius:50%;margin-right:4px;vertical-align:-1px;border:1px solid #0006}
#ctl{position:absolute;right:10px;top:10px;display:flex;flex-direction:column;gap:6px;z-index:2}
#ctl .btn{width:120px;text-align:left}
#close{position:absolute;inset:0;overflow:auto;padding:16px 18px 60px;display:none}
#close .destcard{display:flex;gap:16px;align-items:center;border:1px solid var(--bronze);border-radius:14px;padding:14px;background:#251f16;margin-bottom:14px}
#close .destcard .m{width:64px;height:64px;font-size:20px;margin:0}
#close .cols{display:grid;grid-template-columns:repeat(auto-fill,minmax(250px,1fr));gap:12px}
.col{background:#1e1a14cc;border:1px solid var(--line);border-radius:12px;padding:10px}
.col h3{margin:0 0 2px;font-size:12px;letter-spacing:.06em;text-transform:uppercase;color:var(--gold)}
.col p{margin:0 0 8px;color:var(--muted);font-size:11.5px}
.card{display:flex;gap:9px;align-items:center;padding:6px;border-radius:9px;cursor:pointer}
.card:hover{background:#2e2619}.card .m{width:30px;height:30px;font-size:10.5px;margin:0;flex:none}
.card .kind-ITEM{}.card b{display:block;font-weight:600;font-size:12.5px}.card small{color:var(--muted);display:block}.col{max-height:520px;overflow:auto}
.empty{color:var(--dim);font-style:italic}
aside{border-left:1px solid var(--line);background:var(--panel);overflow:auto;padding:14px 16px}
aside h2{margin:0 0 4px;font-size:17px}aside .chips{display:flex;gap:6px;flex-wrap:wrap;margin:6px 0 10px}
.chip{padding:2px 8px;border-radius:10px;font-size:11px;font-weight:700;background:#2b241a;border:1px solid var(--line)}
.chip.COMPLETE{background:#b98a45;color:#2a1d0a}.chip.RELEVANT{background:#fff4d6;color:#2a1d0a}.chip.UNNECESSARY{background:#4a4740;color:#ddd}
.chip.UNKNOWN{background:#5d6480;color:#fff}.chip.OPTIONAL{background:#2e4f86;color:#fff}.chip.BENEFIT{background:#e8bb65;color:#2a1d0a}
aside h3{margin:14px 0 5px;font-size:11px;text-transform:uppercase;letter-spacing:.06em;color:var(--muted)}
aside ul{margin:0;padding-left:16px}aside li{margin:2px 0}aside a{color:#a9c8f5}
.link{color:#e9d6ab;cursor:pointer;text-decoration:underline dotted}
.row{display:flex;justify-content:space-between;gap:10px;border-bottom:1px solid #2a241b;padding:3px 0}.row span:last-child{color:var(--muted);text-align:right}
.note{color:var(--muted);font-size:12px;margin-top:6px}
.primary{background:#4a3a20;border:1px solid var(--bronze);color:var(--gold);border-radius:8px;padding:7px 10px;cursor:pointer;font:inherit;margin:6px 6px 0 0}
table{border-collapse:collapse;width:100%;font-size:11.5px}td,th{padding:2px 4px;border-bottom:1px solid #2a241b;text-align:left}th{color:var(--muted);font-weight:600}
</style></head><body>
<header>
 <span class="brand">Pathfinder</span>
 <div class="dest" id="dest" title="Your destination — click to focus"></div>
 <div class="seg" id="views"><button data-v="tree" class="on">Big Tree</button><button data-v="close">Close Goal</button></div>
 <select id="acct" title="Account evidence"></select>
 <span class="sp"></span><span class="stat" id="stat"></span>
</header>
<main>
 <div id="tree"><div id="world"><svg id="wires"></svg></div>
  <div id="ctl"><button class="btn" id="fit">⤢ Fit map</button><button class="btn" id="zin">＋ Zoom in</button><button class="btn" id="zout">－ Zoom out</button>
  <button class="btn" id="jump">◎ Destination</button><button class="btn" id="back">↶ Back</button><button class="btn" id="exp">⊞ Expand all</button><button class="btn" id="col">⊟ Collapse</button></div>
  <div id="legend"><span><i style="background:#e8bb65"></i>completed</span><span><i style="background:#fff4d6;box-shadow:0 0 6px #fff4d6"></i>relevant (glows when you can act now)</span>
  <span><i style="background:#4a4740"></i>no longer needed (faded, kept)</span><span><i style="background:#5d6480"></i>? unverified</span><span><i style="background:#2e4f86"></i>optional prep / alternative route</span><span><i style="background:#e8bb65;border-radius:2px"></i>★ reward</span><span>+N = hidden branch, click ⊕ to open</span></div>
 </div>
 <div id="close"></div>
</main>
<aside id="dock"></aside>
<script>
const DATA=__DATA__;
const $=s=>document.querySelector(s);
const SK={ATTACK:'At',STRENGTH:'St',DEFENCE:'De',HITPOINTS:'Hp',RANGED:'Ra',PRAYER:'Pr',MAGIC:'Mg',COOKING:'Ck',WOODCUTTING:'Wc',FLETCHING:'Fl',FISHING:'Fi',FIREMAKING:'Fm',CRAFTING:'Cr',SMITHING:'Sm',MINING:'Mi',HERBLORE:'He',AGILITY:'Ag',THIEVING:'Th',SLAYER:'Sl',FARMING:'Fa',RUNECRAFT:'Rc',HUNTER:'Hu',CONSTRUCTION:'Co',SAILING:'Sa'};
const GL={QUEST:'Q',MINIQUEST:'q',QUEST_START:'▶',ITEM:'◆',RECOMMENDATION:'☆',SOURCE:'→',FIGHT:'⚔',ADVICE:'i',REWARD:'★',SPELLBOOK:'✦',QUEST_POINTS:'QP',CHECK:'?',CHOICE:'or',GROUP:'+',GEAR:'⚙',COMBAT:'CB',DIARY_TIER:'D',DIARY_TASK:'t',GOAL:'◎'};
const KIND={QUEST:'Quest',MINIQUEST:'Miniquest',QUEST_START:'Quest to start',SKILL:'Skill level',ITEM:'Item to bring',RECOMMENDATION:'Recommended item',SOURCE:'Way to get an item',FIGHT:'Required fight',ADVICE:'Combat advice',REWARD:'Reward / unlock',SPELLBOOK:'Spellbook',QUEST_POINTS:'Quest points',CHECK:'Check in game',CHOICE:'Either / or',GROUP:'Branch',GEAR:'Gear',COMBAT:'Combat level',DIARY_TIER:'Achievement diary',DIARY_TASK:'Diary task',GOAL:'Goal'};
const RELNAME={COMPLETE:'Completed',RELEVANT:'Relevant',UNNECESSARY:'No longer needed',UNKNOWN:'Unverified',OPTIONAL:'Optional',BENEFIT:'Reward to earn'};
const STNAME={DONE:'Done',READY:'Can do now',BLOCKED:'Needs requirements first',UNKNOWN:'Evidence missing',INFO:'Information'};
let acctIx=0,goalId,plan,by,parents,expanded=new Set(),selected=null,view='tree',hist=[];
let z=1,tx=0,ty=0,pos={};

function esc(s){return String(s==null?'':s).replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]))}
function glyph(n){if(n.kind==='SKILL')return SK[n.detail.skill]||'Sk';return GL[n.kind]||'•'}
function kids(n){const out=[],seen=new Set();const add=(id,t)=>{if(by[id]&&!seen.has(id)){seen.add(id);out.push([id,t])}};
 (n.requires||[]).forEach(id=>add(id,'req'));(n.prepares||[]).forEach(id=>add(id,'prep'));(n.optional||[]).forEach(id=>add(id,'opt'));
 (n.alternatives||[]).forEach(a=>a.forEach(id=>add(id,'alt')));return out}
let grantor={},userOpened=new Set(),allOpen=false;
function load(){const acc=DATA.accounts[acctIx].data;plan=acc.plans[goalId]||acc.plans[acc.root];goalId=plan.goal.replace(/^quest:/,'');
 by={};plan.nodes.forEach(n=>by[n.id]=n);grantor={};plan.nodes.forEach(n=>(n.unlocks||[]).forEach(r=>grantor[r]=n.id));parents={};plan.nodes.forEach(n=>kids(n).forEach(([c,t])=>{(parents[c]=parents[c]||[]).push([n.id,t])}));
 initExpand();if(selected&&!by[selected])selected=null;render();}
function goalNode(){return by[plan.goal]}
// Progressive disclosure, never removal: alternative-only routes and items with many routes start closed ("+N").
function defaultOpen(n){if(n.id===plan.goal)return true;if(n.kind==='GROUP'||n.alternative)return false;
 if((n.alternatives||[]).length>6)return false;return n.relevance==='RELEVANT'||n.relevance==='UNKNOWN'}
function initExpand(){expanded=new Set(plan.nodes.filter(defaultOpen).map(n=>n.id));userOpened=new Set();allOpen=false}
function visibleSet(){const g=goalNode(),vis=new Set([g.id]),q=[g.id];
 while(q.length){const id=q.shift();if(!expanded.has(id))continue;for(const[c]of kids(by[id]))if(!vis.has(c)){vis.add(c);q.push(c)}}
 // Rewards sit above what grants them: the destination's always, any other quest's once it is opened.
 (g.unlocks||[]).forEach(r=>vis.add(r));[...vis].forEach(id=>{if(id!==g.id&&(allOpen||userOpened.has(id)))(by[id].unlocks||[]).forEach(r=>vis.add(r))});return vis}
function hiddenCount(id,vis){const seen=new Set(),q=[id];let c=0;while(q.length){const x=q.shift();const ks=kids(by[x]).map(k=>k[0]).concat(x===id?(by[x].unlocks||[]):[]);for(const k of ks)if(!seen.has(k)){seen.add(k);if(!vis.has(k))c++;if(by[k].kind!=='REWARD')q.push(k)}}return c}

function layout(vis){const L={},stack=new Set();
 const lay=id=>{if(L[id]!=null)return L[id];if(stack.has(id))return 0;stack.add(id);let l=0;
  if(expanded.has(id))for(const[c]of kids(by[id]))if(vis.has(c)&&by[c].kind!=='REWARD')l=Math.max(l,lay(c)+1);stack.delete(id);return L[id]=l};
 vis.forEach(id=>{if(by[id].kind!=='REWARD')lay(id)});const g=goalNode();let top=0;Object.values(L).forEach(v=>top=Math.max(top,v));L[g.id]=top;
 vis.forEach(id=>{if(by[id].kind==='REWARD'){const o=grantor[id];L[id]=o&&L[o]!=null?L[o]+1:top+1}});
 const rows={};vis.forEach(id=>{(rows[L[id]]=rows[L[id]]||[]).push(id)});const maxL=Math.max(...Object.keys(rows).map(Number));
 Object.values(rows).forEach(r=>r.sort((a,b)=>(by[a].order-by[b].order)||(a<b?-1:1)));
 const idx={};const reindex=()=>Object.values(rows).forEach(r=>r.forEach((id,i)=>idx[id]=i));reindex();
 for(let s=0;s<4;s++){const order=s%2?Object.keys(rows).map(Number).sort((a,b)=>a-b):Object.keys(rows).map(Number).sort((a,b)=>b-a);
  for(const l of order){const r=rows[l];const bc={};r.forEach(id=>{let sum=0,c=0;
   (s%2?kids(by[id]).map(x=>x[0]):(parents[id]||[]).map(x=>x[0])).forEach(o=>{if(vis.has(o)&&idx[o]!=null){sum+=idx[o]/(rows[L[o]].length||1);c++}});
   bc[id]=c?sum/c:idx[id]/r.length});r.sort((a,b)=>bc[a]-bc[b]);r.forEach((id,i)=>idx[id]=i)}}
 // Long rows wrap into several lines (as the plugin's map does), so the map grows downward instead of sideways.
 const CW=150,RH=118,MAXW=12;pos={};let y=20,widest=1;
 Object.keys(rows).map(Number).sort((a,b)=>b-a).forEach(l=>{const r=rows[l];const lines=Math.ceil(r.length/MAXW);
  for(let k=0;k<lines;k++){const part=r.slice(k*MAXW,(k+1)*MAXW);widest=Math.max(widest,part.length);
   part.forEach((id,i)=>{pos[id]={x:i*CW,y:y,line:part.length}});y+=RH}y+=26});
 Object.values(pos).forEach(p=>{p.x+=(widest-p.line)*CW/2});
 return{w:widest*CW,h:y+20}}

function nodeClass(n){let c='node kind-'+n.kind+' rel-'+n.relevance;if(n.actionable)c+=' actionable';if(n.status==='BLOCKED')c+=' blocked';if(n.alternative)c+=' alternative';if(n.id===selected)c+=' sel';return c}
function corner(n){if(n.status==='BLOCKED'&&n.relevance!=='UNNECESSARY')return '<span class="corner" title="Needs requirements first">⊘</span>';
 if(n.relevance==='UNKNOWN')return '<span class="corner" title="Unverified">?</span>';if(n.relevance==='COMPLETE')return '<span class="corner" title="Completed">✓</span>';return ''}
function medal(n){return '<div class="m"><span>'+esc(glyph(n))+'</span>'+corner(n)+'</div>'}
function render(){renderHeader();if(view==='tree')renderTree();else renderClose();renderDock()}
function renderHeader(){const g=goalNode();$('#dest').className='dest node rel-'+g.relevance+' kind-'+g.kind;$('#dest').style.position='static';$('#dest').style.width='auto';
 $('#dest').innerHTML=medal(g)+'<div style="text-align:left"><small>Destination</small><br><b>'+esc(g.label)+'</b></div>';
 const p=plan.progress;$('#stat').textContent=p.done+' / '+p.total+' of the required journey complete · '+plan.views.closeGoal.actionable.length+' things you can do now';}
function renderTree(){$('#tree').style.display='block';$('#close').style.display='none';
 const vis=visibleSet(),size=layout(vis),W=$('#world');W.querySelectorAll('.node').forEach(e=>e.remove());
 W.style.width=size.w+'px';W.style.height=size.h+'px';let paths='';
 vis.forEach(id=>{const n=by[id];for(const[c,t]of kids(n)){if(!vis.has(c)||!expanded.has(id))continue;const a=pos[id],b=pos[c],cn=by[c];
   const x1=a.x+66,y1=a.y+50,x2=b.x+66,y2=b.y;const col=cn.relevance==='COMPLETE'?'#d9a957':cn.relevance==='RELEVANT'?'#f4e3bb':cn.relevance==='UNKNOWN'?'#8c93b3':cn.relevance==='OPTIONAL'||t==='alt'?'#6f9fe0':'#5b5446';
   const dash=t==='alt'||t==='opt'?' stroke-dasharray="6 5"':'';const op=cn.relevance==='UNNECESSARY'?.25:t==='alt'?.7:.85;const wdt=cn.relevance==='RELEVANT'&&t!=='alt'?2.4:1.6;
   paths+=`<path d="M${x1},${y1} C${x1},${(y1+y2)/2} ${x2},${(y1+y2)/2} ${x2},${y2}" stroke="${col}" stroke-width="${wdt}" fill="none" opacity="${op}"${dash}/>`}
  (n.unlocks||[]).forEach(r=>{if(vis.has(r)&&pos[r]&&pos[id]){const a=pos[r],b=pos[id];paths+=`<path d="M${b.x+66},${b.y} C${b.x+66},${b.y-40} ${a.x+66},${a.y+90} ${a.x+66},${a.y+50}" stroke="#e8bb65" stroke-width="1.4" fill="none" opacity=".6" stroke-dasharray="2 4"/>`}})});
 $('#wires').innerHTML=paths;
 vis.forEach(id=>{const n=by[id],d=document.createElement('div');d.className=nodeClass(n);d.style.left=pos[id].x+'px';d.style.top=pos[id].y+'px';d.dataset.id=id;
  const hidden=kids(n).length&&!expanded.has(id)?hiddenCount(id,vis):0;
  d.innerHTML=medal(n).replace('</div>',(hidden?'<span class="badge" title="Open this branch">⊕'+hidden+'</span>':'')+'</div>')+'<div class="lbl">'+esc(n.label)+'</div><div class="sub">'+esc(n.sub||'')+'</div>';
  d.onclick=e=>{e.stopPropagation();if(e.target.classList.contains('badge')){toggle(id);return}select(id)};d.ondblclick=e=>{e.stopPropagation();toggle(id)};W.appendChild(d)});
 apply()}
function toggle(id){if(expanded.has(id)&&(userOpened.has(id)||!(by[id].unlocks||[]).length||id===plan.goal)){expanded.delete(id);userOpened.delete(id)}else{expanded.add(id);userOpened.add(id)}renderTree();renderDock()}
function reveal(id){const prev={},q=[plan.goal],seen=new Set(q);while(q.length){const x=q.shift();if(x===id)break;for(const[c]of kids(by[x]))if(!seen.has(c)){seen.add(c);prev[c]=x;q.push(c)}}
 let x=prev[id];while(x){expanded.add(x);x=prev[x]}expanded.add(plan.goal)}
function select(id,push=true){if(push&&selected!==id)hist.push({goal:goalId,sel:selected,view});selected=id;if(view==='tree'){reveal(id);renderTree()}else renderClose();renderDock()}
function center(id){if(!pos[id])return;const r=$('#tree').getBoundingClientRect();tx=r.width/2-(pos[id].x+66)*z;ty=r.height/2-(pos[id].y+40)*z;apply()}
function apply(){$('#world').style.transform=`translate(${tx}px,${ty}px) scale(${z})`}
function fit(){const r=$('#tree').getBoundingClientRect(),W=$('#world');const w=parseFloat(W.style.width)||1,h=parseFloat(W.style.height)||1;
 z=Math.max(.2,Math.min(1.1,(r.width-160)/w,(r.height-90)/h));tx=(r.width-140-w*z)/2+10;ty=Math.max(10,(r.height-60-h*z)/2);apply()}

function list(ids,emptyText){if(!ids.length)return '<div class="empty">'+emptyText+'</div>';
 return ids.map(id=>{const n=by[id];return n?`<div class="card" data-id="${esc(id)}"><div class="${nodeClass(n)}" style="position:static;width:auto">${medal(n)}</div><div><b>${esc(n.label)}</b><small>${esc(n.sub||'')}</small></div></div>`:''}).join('')}
// Close Goal: the same plan, focused on what matters now. Every card opens the same dock and can jump to the Big Tree.
function leadsTo(id){const ps=(parents[id]||[]).filter(([p,t])=>t!=='opt').map(([p])=>by[p]).filter(Boolean);
 if(!ps.length)return '';const n=ps.find(x=>x.id===plan.goal)||ps[0];return 'for '+n.label+(ps.length>1?' +'+(ps.length-1)+' more':'')}
function bestRoute(n){const c=n.detail&&n.detail.comparison;if(!c||!c.routes)return '';const r=[...c.routes].sort((a,b)=>a.rank-b.rank)[0];
 const bits=[];if(r.stillNeeds===0&&r.needsEvidence===0)bits.push('nothing else needed');else bits.push('needs '+r.stillNeeds+(r.needsEvidence?' (+'+r.needsEvidence+' ?)':''));if(r.coins!=null)bits.push(r.coins.toLocaleString()+' coins');
 return 'Best-ranked route: '+r.label+' · '+bits.join(' · ')}
function skillWay(n){const o=(n.detail.options||[]).find(x=>x.coversGap)||(n.detail.options||[]).find(x=>x.id==='train');return o?o.label+(o.text?': '+o.text:''):''}
function card(id,extra){const n=by[id];if(!n)return '';let why=n.sub||'';const lt=leadsTo(id);
 let more=extra?extra(n):'';if(!more&&n.kind==='SKILL')more=skillWay(n);if(!more&&n.detail&&n.detail.comparison)more=bestRoute(n);
 return `<div class="card" data-id="${esc(id)}"><div class="${nodeClass(n)}" style="position:static;width:auto">${medal(n)}</div><div style="flex:1"><b>${esc(n.label)}</b><small>${esc(why)}${lt?' · '+esc(lt):''}</small>${more?`<div class="stat" style="font-size:11px;margin-top:2px">${esc(more)}</div>`:''}</div><span class="link" data-map="${esc(id)}" title="Show on the Big Tree">map ↗</span></div>`}
function cards(ids,empty,extra){return ids.length?ids.map(id=>card(id,extra)).join(''):'<div class="empty">'+empty+'</div>'}
function renderClose(){$('#tree').style.display='none';const c=$('#close');c.style.display='block';const v=plan.views.closeGoal,g=goalNode();
 const timing=(g.detail&&g.detail.requirementTiming)||{};const startIds=(g.requires||[]).filter(r=>timing[r]==='START'||!Object.keys(timing).length);
 const met=startIds.filter(r=>by[r]&&by[r].status==='DONE'),unk=startIds.filter(r=>by[r]&&by[r].status==='UNKNOWN'),miss=startIds.filter(r=>by[r]&&!['DONE','UNKNOWN','INFO'].includes(by[r].status));
 const ready=g.status==='DONE'?'Completed':miss.length?'Not ready to start yet':unk.length?'Possibly ready: some evidence is missing':'Ready to start';
 const items=(g.prepares||[]).map(i=>by[i]).filter(n=>n&&n.kind==='ITEM');
 const col=(t,p,body,cls)=>`<div class="col${cls?' '+cls:''}"><h3>${t}</h3><p>${p}</p>${body}</div>`;
 c.innerHTML=`<div class="destcard"><div class="${nodeClass(g)}" style="position:static;width:auto">${medal(g)}</div><div style="flex:1"><div class="stat">Destination</div><h2 style="margin:2px 0">${esc(g.label)}</h2>
 <div class="stat">${plan.progress.done} / ${plan.progress.total} of the required journey complete · ${v.actionable.length} things you can do now</div>
 <div style="margin-top:8px;display:flex;gap:8px;flex-wrap:wrap"><span class="chip ${miss.length?'UNNECESSARY':unk.length?'UNKNOWN':'COMPLETE'}">${esc(ready)}</span>
 <span class="chip">To start: ${met.length} met · ${miss.length} missing · ${unk.length} unverified</span><span class="chip">Items: ${items.filter(i=>i.status==='DONE').length} have · ${items.filter(i=>i.status==='READY').length} short · ${items.filter(i=>i.status==='UNKNOWN').length} unverified</span></div></div>
 <div><button class="primary" id="toTree">Open the full map</button></div></div><div class="cols">`+
 col('Do now','Relevant and possible with what the account shows today, nearest the destination first.',cards(v.actionable,'Nothing can be done yet with the evidence available.'))+
 col('Still needed to start',(Object.keys(timing).length?'The destination\'s start requirements that are not met yet.':'The destination\'s own outstanding requirements.'),cards(miss.concat(Object.keys(timing).length?[]:v.outstanding.filter(x=>!miss.includes(x))),'Every start requirement is met or unverified.'))+
 col('Also required (timing not stated)','Required for the quest; the sources do not say whether before starting.',cards(v.outstanding.filter(r=>!startIds.includes(r)),'Nothing else outstanding.'))+
 col('Items to bring','Needed at some point in the quest. When and how is never shown.',cards(v.itemsToBring,'Every item is accounted for.',n=>{const d=n.detail;if(n.kind!=='ITEM'||d.quantity==null)return '';return 'Need '+(d.planDemand||d.quantity)+' · proven now '+(d.ownedNow||0)+(d.lastSeen!=null&&n.status==='UNKNOWN'?' · last seen '+d.lastSeen:'')}))+
 col('Choices along the way','Needed steps with more than one way. Every way stays open; the ranking is advice.',cards(v.alternatives,'No open choices.'))+
 col('Needs evidence','Can\'t be verified from the account right now. Never treated as missing.',cards(v.needsEvidence,'Nothing unverified.'))+
 col('Serves several goals','Progress here counts toward more than one requirement.',cards(v.servesSeveral,'Nothing shared yet.'))+
 col('Optional preparation','Combat prep and recommendations. Never a gate.',cards(v.optionalPrep.filter(i=>by[i]&&by[i].kind!=='ADVICE').slice(0),'No optional preparation listed.'))+
 col('Rewards & unlocks','What finishing the destination opens up.',cards(v.benefits.filter(i=>by[i]&&by[i].detail.questId===goalId),'No rewards recorded for this destination yet.'))+'</div>'+
 `<div class="note" style="margin-top:14px">Close Goal and the Big Tree are two views of one plan. Pathfinder prepares the adventure; it never shows quest steps, dialogue, puzzle solutions or an in-quest route.</div>`;
 c.querySelectorAll('.card').forEach(e=>e.onclick=ev2=>{if(ev2.target.dataset.map){view='tree';document.querySelectorAll('#views button').forEach(b=>b.classList.toggle('on',b.dataset.v==='tree'));select(ev2.target.dataset.map);center(ev2.target.dataset.map);return}select(e.dataset.id)});
 $('#toTree').onclick=()=>setView('tree')}

function ev(e,out){if(!e)return out;if(Array.isArray(e)){e.forEach(x=>ev(x,out));return out}
 if(e.source==='osrs-wiki')out.push(`<a href="${esc(e.url)}" target="_blank" rel="noopener">OSRS Wiki</a> · retrieved ${esc(e.retrieved)}`);
 else if(e.source==='quest-helper')out.push(`<a href="https://github.com/Zoinkwiz/quest-helper/blob/${esc(e.commit)}/${esc(e.file)}#L${esc(e.line)}" target="_blank" rel="noopener">Quest Helper cross-check</a> · ${esc(e.file.split('/').pop())}:${esc(e.line)}`);
 else{ev(e.primary,out);ev(e.crossCheck,out);if(e.singleSource)out.push('Single source: not in the Wiki list')}return out}
function link(id){const n=by[id];return n?`<span class="link" data-go="${esc(id)}">${esc(n.label)}</span> <span class="chip ${n.relevance}">${RELNAME[n.relevance]}</span>`:esc(id)}
function renderDock(){const D=$('#dock');const n=by[selected]||goalNode();const d=n.detail||{};let h=`<div class="stat">${esc(KIND[n.kind]||n.kind)}</div><h2>${esc(n.label)}</h2>
 <div class="chips"><span class="chip ${n.relevance}">${RELNAME[n.relevance]}</span><span class="chip">${esc(STNAME[n.status]||n.status)}</span>${n.alternative?'<span class="chip OPTIONAL">alternative route</span>':''}${n.actionable?'<span class="chip RELEVANT">act now</span>':''}</div>
 <div>${esc(n.sub||'')}</div>`;
 const kidsL=kids(n);if(kidsL.length){h+=`<button class="primary" id="tg">${expanded.has(n.id)?'Collapse branch':'Open branch ('+kidsL.length+')'}</button>`}
 const q=d.questId&&(n.kind==='QUEST'||n.kind==='MINIQUEST')?d.questId:null;const acc=DATA.accounts[acctIx].data;
 if(q&&acc.plans[q]&&q!==goalId)h+=`<button class="primary" id="setgoal">Make this the destination</button>`;
 if(n.kind==='QUEST'||n.kind==='MINIQUEST'){h+='<h3>Quest</h3>'+[['Difficulty',d.difficulty],['Membership',d.membership],['Quest points',d.questPoints],['Your state',d.questState||'unknown'],['Start point',d.startPoint]].filter(r=>r[1]!=null).map(r=>`<div class="row"><span>${r[0]}</span><span>${esc(r[1])}</span></div>`).join('');
  if(d.obtainableDuringQuest)h+='<div class="note">Obtainable during the quest: '+d.obtainableDuringQuest.map(x=>esc(x.name)).join(', ')+'</div>'}
 const timing=d.requirementTiming||{};
 if((n.requires||[]).length)h+='<h3>Requirements</h3><ul>'+n.requires.map(id=>'<li>'+link(id)+(timing[id]?` <span class="stat">· ${timing[id]==='START'?'to start':timing[id]==='LATER'?'needed later':'timing not stated'}</span>`:'')+'</li>').join('')+'</ul>';
 if((n.prepares||[]).length)h+='<h3>Bring (needed later)</h3><ul>'+n.prepares.map(id=>'<li>'+link(id)+'</li>').join('')+'</ul>';
 if((n.alternatives||[]).length)h+='<h3>'+(n.kind==='ITEM'?'Ways to get it':'Any one of these')+'</h3><ul>'+n.alternatives.map((a,i)=>'<li>'+a.map(link).join(' + ')+(d.optionStatus?` <span class="stat">(${esc(STNAME[d.optionStatus[i]]||'')})</span>`:'')+'</li>').join('')+'</ul>';
 if(d.comparison&&d.comparison.routes){const rs=[...d.comparison.routes].sort((a,b)=>a.rank-b.rank);
  h+='<h3>Compare routes (advice only)</h3><table><tr><th>#</th><th>Route</th><th>Still needs</th><th>Coins</th><th>Also gives</th></tr>'+rs.map(r=>{const b=r.secondaryBenefits||{};const g=[];if(b.questPoints)g.push(b.questPoints+' QP');Object.entries(b.xp||{}).forEach(([k,v])=>g.push(v.toLocaleString()+' '+k+' XP'));if(b.unlocks)g.push(b.unlocks+' unlock'+(b.unlocks>1?'s':''));
   const tr=Object.keys(r.xpToTrain||{});return `<tr><td>${r.rank}</td><td>${esc(r.label)}</td><td>${r.stillNeeds}${r.needsEvidence?' (+'+r.needsEvidence+' ?)':''}${tr.length?'<br><span class="stat">train '+esc(tr.join(', ').toLowerCase())+'</span>':''}</td><td>${r.coins==null?'—':r.coins.toLocaleString()}</td><td>${esc(g.join(', ')||'—')}</td></tr>`}).join('')+'</table><div class="note">'+esc(d.comparison.timeNote)+' Ordered by '+esc(d.comparison.orderedBy)+'.</div>'}
 if((n.optional||[]).length)h+='<h3>Optional branches</h3><ul>'+n.optional.map(id=>'<li>'+link(id)+'</li>').join('')+'</ul>';
 if((n.unlocks||[]).length)h+='<h3>Rewards & unlocks</h3><ul>'+n.unlocks.map(id=>'<li>'+link(id)+'</li>').join('')+'</ul>';
 if(n.kind==='ITEM'||n.kind==='RECOMMENDATION'){h+='<h3>Your account</h3>'+[['Needed',d.quantity],['Proven owned now',d.ownedNow],['Last seen (any evidence)',d.lastSeen==null?'no bank evidence':d.lastSeen],['Bank',d.bankNote||'—'],['Used up by the quest',d.consumed===false?'no (kept)':d.consumed?'yes':'—']].map(r=>`<div class="row"><span>${r[0]}</span><span>${esc(r[1])}</span></div>`).join('');
  if(n.status==='UNKNOWN')h+='<div class="note">A saved or partial bank can show what was seen, but never proves you have it now or that it is missing.</div>'}
 if(n.kind==='SOURCE'&&d.price)h+=`<div class="row"><span>Cost</span><span>${esc(d.price)}</span></div>`;
 if(n.kind==='SKILL'){h+='<h3>Level</h3>'+[['Needed',d.level],['You have',d.haveLevel==null?'unknown':d.haveLevel],['XP still needed',d.xpNeeded==null?'—':Number(d.xpNeeded).toLocaleString()],['Boostable',d.boostable===false?'no':d.boostable?'yes':'not stated']].map(r=>`<div class="row"><span>${r[0]}</span><span>${esc(r[1])}</span></div>`).join('');
  (d.options||[]).forEach(o=>{h+=`<h3>${esc(o.label||o.id)}</h3><div class="note">${esc(o.text||'')}</div>`;
   if(o.methods&&o.methods.length)h+='<table><tr><th>Method</th><th>Lvl</th><th>XP</th><th>Actions</th></tr>'+o.methods.slice(0,10).map(m=>`<tr><td>${esc(m.name)}${m.availableNow===false?' <span class="stat">(later)</span>':''}</td><td>${esc(m.level)}</td><td>${(m.xpTenths/10).toLocaleString()}</td><td>${esc(m.actionsForWholeGap==null?'':m.actionsForWholeGap.toLocaleString())}</td></tr>`).join('')+'</table>'+(o.methods.length>10?`<div class="note">+${o.methods.length-10} more methods</div>`:'');
   if(o.chains&&o.chains.length)h+='<ul>'+o.chains.slice(0,8).map(c=>'<li>'+esc(c.name||c.id||JSON.stringify(c).slice(0,80))+'</li>').join('')+'</ul>'})}
 if(n.kind==='QUEST_POINTS'){h+=`<div class="note">${esc(d.text||'')}</div>`;if((d.options||[]).length)h+='<h3>Quests that would close the gap</h3><ul>'+d.options.map(o=>`<li>${esc(o.name)} · ${o.questPoints} QP · ${o.unmetRequirements} unmet</li>`).join('')+'</ul>'}
 if(n.kind==='FIGHT')h+='<h3>Fight</h3>'+[['Level (Wiki)',d.level],['Cross-check level',d.crossCheckLevel]].map(r=>`<div class="row"><span>${r[0]}</span><span>${esc(r[1]==null?'—':r[1])}</span></div>`).join('')+(d.levelConflict?'<div class="note">The sources disagree on this level; both are kept.</div>':'');
 if(n.kind==='ADVICE'){h+='<h3>Advice (never a gate)</h3>'+[['Attacks',d.attacks],['Weakness',d.weakness],['Suggested style',d.suggestedStyle],['Prayer',d.suggestedPrayer],['Note',d.text]].filter(r=>r[1]).map(r=>`<div class="row"><span>${r[0]}</span><span>${esc(r[1])}</span></div>`).join('')}
 if(n.kind==='REWARD'&&d.text&&d.text!==n.label)h+=`<div class="note">${esc(d.text)}</div>`;
 ['note','scope'].forEach(k=>{if(d[k]&&typeof d[k]==='string')h+=`<div class="note">${esc(d[k])}</div>`});
 const ps=(parents[n.id]||[]);if(ps.length)h+='<h3>Needed by</h3><ul>'+ps.map(([p,t])=>'<li>'+link(p)+(t==='alt'?' <span class="stat">(as one option)</span>':t==='opt'?' <span class="stat">(optional)</span>':t==='prep'?' <span class="stat">(bring)</span>':'')+'</li>').join('')+'</ul>';
 const src=ev(d.evidence,[]);if(d.source&&typeof d.source==='string')src.push(esc(d.source));if(src.length)h+='<h3>Sources</h3><ul>'+src.map(s=>'<li>'+s+'</li>').join('')+'</ul>';
 h+=`<div class="note" style="margin-top:18px;border-top:1px solid var(--line);padding-top:8px">Pathfinder prepares the adventure; the player experiences it. No walkthrough, steps, puzzle solutions or in-quest route are shown.</div>`;
 D.innerHTML=h;D.querySelectorAll('[data-go]').forEach(e=>e.onclick=()=>select(e.dataset.go));
 const tg=$('#tg');if(tg)tg.onclick=()=>{toggle(n.id)};const sg=$('#setgoal');if(sg)sg.onclick=()=>{hist.push({goal:goalId,sel:selected,view});goalId=q;selected=null;load();if(view==='tree')fit()}}

function setView(v){view=v;document.querySelectorAll('#views button').forEach(b=>b.classList.toggle('on',b.dataset.v===v));render();if(v==='tree')home()}
document.querySelectorAll('#views button').forEach(b=>b.onclick=()=>setView(b.dataset.v));
DATA.accounts.forEach((a,i)=>{const o=document.createElement('option');o.value=i;o.textContent=a.label;$('#acct').appendChild(o)});
$('#acct').onchange=e=>{acctIx=+e.target.value;load();if(view==='tree')home()};
$('#dest').onclick=()=>{select(plan.goal);if(view==='tree')center(plan.goal)};
$('#fit').onclick=fit;$('#zin').onclick=()=>{z*=1.2;apply()};$('#zout').onclick=()=>{z/=1.2;apply()};$('#jump').onclick=()=>{select(plan.goal);home()};
$('#exp').onclick=()=>{expanded=new Set(plan.nodes.map(n=>n.id));allOpen=true;renderTree();fit()};$('#col').onclick=()=>{initExpand();renderTree();fit()};
$('#back').onclick=()=>{const h=hist.pop();if(!h)return;const sw=h.goal!==goalId;goalId=h.goal;selected=h.sel;view=h.view;if(sw)load();else render();if(view==='tree')fit()};
const T=$('#tree');let dg=null;T.onmousedown=e=>{if(e.target.closest('.node')||e.target.closest('#ctl'))return;dg={x:e.clientX-tx,y:e.clientY-ty};T.classList.add('drag')};
window.addEventListener('mouseup',()=>{dg=null;T.classList.remove('drag')});window.addEventListener('mousemove',e=>{if(dg){tx=e.clientX-dg.x;ty=e.clientY-dg.y;apply()}});
T.addEventListener('wheel',e=>{e.preventDefault();const r=T.getBoundingClientRect(),mx=e.clientX-r.left,my=e.clientY-r.top,f=e.deltaY<0?1.12:1/1.12;tx=mx-(mx-tx)*f;ty=my-(my-ty)*f;z*=f;apply()},{passive:false});
// Open at a readable zoom on the destination; "Fit map" shows the whole journey.
function home(){z=.85;const r=$('#tree').getBoundingClientRect(),g=pos[plan.goal]||{x:0,y:0};tx=r.width/2-80-(g.x+66)*z;ty=24;apply()}
goalId=DATA.accounts[0].data.root;load();home();
</script></body></html>"""

if __name__ == "__main__":
    main()
