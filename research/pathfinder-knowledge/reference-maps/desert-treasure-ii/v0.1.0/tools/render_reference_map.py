#!/usr/bin/env python3
"""Renders a pathfinder.reference-map/1 file as a self-contained HTML map, optionally overlaid with an account fixture.

Status language (TPT UI handoff): green = completed / have, gold = available / requirement met, gray = locked / short
(only on positive evidence), "?" = unknown, blue = optional or alternative. No account, an unread quest list or a
bank that is not CURRENT leaves the affected nodes Unknown: missing evidence is never treated as zero.

Usage: render_reference_map.py <reference.json> <account.json or -> <out.html>
"""
import html
import json
import sys


def esc(s):
    return html.escape(str(s), quote=True)


def evidence_list(ev):
    out = []
    if not ev:
        return out
    if isinstance(ev, list):
        for e in ev:
            out += evidence_list(e)
        return out
    if "source" in ev:
        if ev["source"] == "osrs-wiki":
            out.append({"label": "OSRS Wiki (primary) · retrieved " + ev["retrieved"], "url": ev["url"]})
        else:
            out.append({"label": "Quest Helper (cross-check) · %s:%d" % (ev["file"].split("/")[-1], ev["line"]),
                        "url": "https://github.com/Zoinkwiz/quest-helper/blob/%s/%s#L%d" % (ev["commit"], ev["file"], ev["line"])})
        return out
    out += evidence_list(ev.get("primary"))
    out += evidence_list(ev.get("crossCheck"))
    if ev.get("singleSource"):
        out.append({"label": "Single source: not in the Wiki's list", "url": None})
    return out


def qname(q):
    small = {"of", "the", "a", "and", "in"}
    words = q.lower().split("_")
    return " ".join(w if i and w in small else w.capitalize() for i, w in enumerate(words)).replace("Enakhras", "Enakhra's")


def build(ref, acct):
    nodes, edges = [], []

    def add(nid, branch, label, status, sub="", detail=None, parent=None):
        nodes.append({"id": nid, "branch": branch, "label": label, "status": status, "sub": sub, "detail": detail or {}})
        if parent:
            edges.append([parent, nid])

    skills = (acct or {}).get("skills")
    quests = (acct or {}).get("quests") or {}
    quests_complete = bool((acct or {}).get("questsComplete"))
    bank_state = (acct or {}).get("bankState", "UNAVAILABLE" if acct is None or "bank" not in acct else "CURRENT")
    bank = (acct or {}).get("bank") or {}
    carried = (acct or {}).get("carried") or {}

    # Prerequisites
    pre = ref["prerequisites"]
    add("pre", "pre", "Prerequisites", None, "To start · quests")
    for s in pre["toStart"]["skills"]:
        have = skills.get(s["skill"], {}).get("level") if skills else None
        st = "unknown" if have is None else ("done" if have >= s["level"] else "locked")
        name = s["skill"].title()
        add("skill:" + s["skill"], "pre", "%s %d" % (name, s["level"]), st,
            ("you: %d" % have if have is not None else "level not read") + " · to start · not boostable",
            {"Requirement": "%s level %d, needed to start. Not boostable." % (name, s["level"]),
             "Your account": "Level %d" % have if have is not None else "No skill data: shown as unknown, not missing.",
             "sources": evidence_list(s["evidence"])}, "pre")
    sb = pre["toStart"]["spellbook"]
    add("spellbook", "pre", "Ancient Magicks", "unknown", "spellbook · to start",
        {"Requirement": sb["text"] + ", needed to start.", "Your account": "Active spellbook is not part of this fixture: unknown.",
         "sources": evidence_list(sb["evidence"])}, "pre")
    for q in pre["quests"]["direct"]:
        state = quests.get(q)
        st = "done" if state == "FINISHED" else ("locked" if state in ("NOT_STARTED", "IN_PROGRESS") else "unknown")
        if state is None and not quests_complete:
            why = "Quest list not fully read: unknown."
        elif state is None:
            why = "Not in the read quest list: unknown."
        else:
            why = "Client reports " + state.replace("_", " ").lower() + "."
        add("quest:" + q, "pre", qname(q), st, "quest · timing not stated",
            {"Requirement": "Quest required. The Wiki does not say whether it is needed to start or only later.",
             "Your account": why, "sources": evidence_list(pre["quests"]["evidence"])}, "pre")
    add("quest:tree", "pre", "+34 earlier quests", "unknown", "full tree: 41 quests",
        {"Requirement": pre["quests"]["crossCheckResult"], "sources": evidence_list(pre["quests"]["evidence"])}, "pre")
    for a in pre["alternatives"]:
        add("alt:" + a["id"], "pre", "Slayer 10 or Plague City", "alt", "either/or inside Desert Treasure I",
            {"Requirement": a["text"], "sources": evidence_list(a["evidence"])}, "quest:DESERT_TREASURE")

    # Items to bring
    items = ref["itemsToBring"]
    add("items", "items", "Items to bring", None, "needed later")
    for it in items["items"]:
        ids_ = it["itemIds"]
        c = sum(carried.get(str(i), 0) for i in ids_)
        b = sum(bank.get(str(i), 0) for i in ids_)
        if c >= it["quantity"]:
            st, why = "done", "Carrying %d." % c
        elif bank_state == "CURRENT":
            have = c + b
            st = "done" if have >= it["quantity"] else "locked"
            why = "Current bank + carried: %d of %d." % (have, it["quantity"]) + ("" if have >= it["quantity"] else " Short %d." % (it["quantity"] - have))
        else:
            seen = c + b
            st = "unknown"
            why = ("Bank is %s: unknown, not missing." % bank_state.lower()) + (" Last seen %d (not proof of now)." % seen if seen else "")
        detail = {"Requirement": "%d × %s. Needed later in the quest." % (it["quantity"], it["name"]), "Your account": why,
                  "Where to get": [w["how"] + (" — " + w["price"] if w.get("price") else "") for w in it["whereToGet"]],
                  "sources": evidence_list(it["evidence"]) + [s for w in it["whereToGet"] for s in evidence_list(w["evidence"])]}
        add("item:" + it["constants"][0], "items", "%d × %s" % (it["quantity"], it["name"]), st, "needed later", detail, "items")
    for g in items["general"]:
        add("gen:" + g["name"][:8], "items", g["name"], "unknown", "not tracked",
            {"Requirement": g["name"] + ". " + g["why"] + ".", "sources": evidence_list(g["evidence"])}, "items")
    add("obtainable", "items", "Tinderbox · pestle and mortar · pickaxe", "done", "obtainable during the quest",
        {"Requirement": "Needed, but obtainable during the quest, so never a blocker.", "sources": evidence_list(items["obtainableEvidence"])}, "items")

    # Recommendations
    rec = ref["recommendations"]
    add("rec", "rec", "Recommended", None, "optional")
    for r in rec["wiki"]:
        add("rec:" + r["name"][:12], "rec", r["name"], "alt", "optional",
            {"Recommendation": r["name"] + (" (" + r["crossCheckNote"] + ")" if r.get("crossCheckNote") else ""),
             "sources": evidence_list(r["evidence"]) + evidence_list(r.get("crossCheck"))}, "rec")
    for r in rec["crossCheckOnly"]["items"]:
        add("rec2:" + r["name"][:12], "rec", r["name"], "alt", "optional · single source",
            {"Recommendation": r["name"] + ". " + rec["crossCheckOnly"]["note"], "sources": evidence_list(r["evidence"])}, "rec")

    # Combat prep (optional branch)
    cp = ref["combatPrep"]
    add("combat", "combat", "Combat prep", None, "optional branch")
    add("gates", "combat", "Hard gates: 13 fights", "unknown", "required · alphabetical",
        {"Requirement": "Fights the quest requires (listed alphabetically, not in quest order):",
         "Fights": ["%s%s" % (g["enemy"], " — level %d" % g["level"] if g["level"] else "") + (" (cross-check says %d)" % g["crossCheckLevel"] if g["levelConflict"] else "") for g in cp["hardGates"]],
         "Your account": "Combat readiness cannot be proven from stats; shown as unknown.",
         "sources": evidence_list(cp["hardGateEvidence"])}, "combat")
    for a in cp["bossAdvice"]:
        add("adv:" + a["boss"], "combat", a["boss"], "alt", "advice · " + a["suggestedStyle"],
            {"Advice (never a gate)": "Attacks: %s. Weakness: %s. Suggested style: %s%s." % (
                a["attacks"], a["weakness"], a["suggestedStyle"], ("; " + a["suggestedPrayer"]) if a.get("suggestedPrayer") else ""),
             "Note": cp["bossAdviceNote"], "sources": evidence_list(a["evidence"])}, "combat")
    add("adv:prayers", "combat", "Protection prayers (4 fights)", "alt", "advice · single source",
        {"Advice (never a gate)": ["%s: %s" % (p["boss"], p["suggestedPrayer"]) for p in cp["prayerAdviceCrossCheckOnly"]],
         "sources": evidence_list([p["evidence"] for p in cp["prayerAdviceCrossCheckOnly"]])}, "combat")
    for g in cp["general"]:
        add("adv:freeze", "combat", g["text"], "alt", "advice · single source", {"Advice (never a gate)": g["text"], "sources": evidence_list(g["evidence"])}, "combat")

    # Rewards
    rw = ref["rewards"]
    add("rewards", "rewards", "Rewards & unlocks", None, "after completion")
    add("rw:qp", "rewards", "%d quest points" % rw["questPoints"]["value"], "reward", "", {"Reward": "%d quest points" % rw["questPoints"]["value"], "sources": evidence_list(rw["questPoints"]["evidence"])}, "rewards")
    add("rw:xp", "rewards", "3 × 100k XP lamps", "reward", "combat skills at 60+", {"Reward": rw["experience"]["text"], "sources": evidence_list(rw["experience"]["evidence"])}, "rewards")
    add("rw:ring", "rewards", "Ring of shadows", "reward", "", {"Reward": "Ring of shadows", "sources": evidence_list(rw["unlocks"][0]["evidence"])}, "rewards")
    for i, u in enumerate(rw["unlocks"]):
        add("rw:u%d" % i, "rewards", u["text"], "reward", "unlock", {"Unlock": u["text"], "sources": evidence_list(u["evidence"])}, "rewards")

    # Goal status: gray only on a positive gap in a start or required gate; any unknown keeps it "?".
    req = [n for n in nodes if n["branch"] in ("pre", "items") and n["status"] in ("done", "locked", "unknown") and n["id"] != "quest:tree"]
    if any(n["status"] == "locked" for n in req):
        gs = "locked"
    elif any(n["status"] == "unknown" for n in req):
        gs = "unknown"
    else:
        gs = "avail"
    return nodes, edges, gs


PAGE = r"""<!DOCTYPE html><html lang="en"><head><meta charset="utf-8"><title>__TITLE__</title>
<style>
:root{--bg:#14110d;--panel:#1e1a14;--ink:#efe6d2;--mute:#a89c84;--line:#4a4031;--done:#3fae5a;--avail:#e0b23a;--lock:#77716a;--unk:#8b84c9;--alt:#4f8fd6;--rew:#c98a3a}
*{box-sizing:border-box}body{margin:0;background:var(--bg);color:var(--ink);font:13px/1.35 system-ui,-apple-system,"Segoe UI",sans-serif;height:100vh;display:flex;overflow:hidden}
#stage{flex:1;position:relative;overflow:hidden;cursor:grab}#stage.drag{cursor:grabbing}
#world{position:absolute;left:0;top:0;transform-origin:0 0}
#bar{position:absolute;left:12px;top:12px;display:flex;gap:6px;z-index:3;align-items:center}
#bar button{background:var(--panel);color:var(--ink);border:1px solid var(--line);border-radius:6px;padding:5px 10px;cursor:pointer;font:inherit}
#bar .t{color:var(--mute);margin-left:8px}
#legend{position:absolute;left:12px;bottom:12px;z-index:3;display:flex;gap:12px;color:var(--mute);background:#0009;padding:6px 10px;border-radius:6px}
#legend i{display:inline-block;width:10px;height:10px;border-radius:50%;margin-right:4px;vertical-align:-1px}
.col-h{position:absolute;font-weight:700;letter-spacing:.04em;text-transform:uppercase;font-size:11px;color:var(--mute);text-align:center}
.n{position:absolute;width:210px;min-height:44px;padding:6px 10px 6px 40px;background:var(--panel);border:1.5px solid var(--line);border-radius:10px;cursor:pointer}
.n:hover{border-color:#8a7a5c}.n.sel{outline:2px solid var(--avail);outline-offset:2px}
.n .m{position:absolute;left:8px;top:50%;margin-top:-12px;width:24px;height:24px;border-radius:50%;display:flex;align-items:center;justify-content:center;font-weight:700;font-size:13px;color:#111}
.n .l{font-weight:600}.n .s{color:var(--mute);font-size:11px}
.done .m{background:var(--done)}.avail .m{background:var(--avail)}.locked .m{background:var(--lock)}.unknown .m{background:var(--unk)}.alt .m{background:var(--alt)}.reward .m{background:var(--rew)}
.alt{border-style:dashed;border-color:#355e8c}.hdr{background:#2a241a;border-color:#6b5c40;padding-left:12px}
.goal{position:absolute;width:300px;padding:14px;text-align:center;border:2px solid var(--avail);border-radius:14px;background:#2a2115;cursor:pointer}
.goal .gm{width:46px;height:46px;border-radius:50%;margin:0 auto 6px;display:flex;align-items:center;justify-content:center;font-size:22px;font-weight:800;color:#111}
.goal.unknown .gm{background:var(--unk)}.goal.locked .gm{background:var(--lock)}.goal.avail .gm{background:var(--avail)}
.goal .gt{font-size:16px;font-weight:700}.goal .gs{color:var(--mute)}
svg#wires{position:absolute;left:0;top:0;overflow:visible;pointer-events:none}
#dock{width:340px;background:var(--panel);border-left:1px solid var(--line);padding:16px;overflow:auto}
#dock h2{margin:0 0 4px;font-size:16px}#dock .st{display:inline-block;padding:2px 8px;border-radius:10px;font-size:11px;font-weight:700;color:#111;margin-bottom:10px}
#dock h3{margin:14px 0 4px;font-size:11px;text-transform:uppercase;letter-spacing:.05em;color:var(--mute)}
#dock ul{margin:0;padding-left:18px}#dock a{color:#9cc3f0}#dock .scope{color:var(--mute);font-size:11px;margin-top:18px;border-top:1px solid var(--line);padding-top:10px}
</style></head><body>
<div id="stage"><div id="bar"><button id="zin">+</button><button id="zout">−</button><button id="fit">Fit</button><button id="goalbtn">Jump to goal</button><button id="back">Back</button><span class="t">__ACCOUNT__</span></div>
<div id="legend"><span><i style="background:var(--done)"></i>completed / have</span><span><i style="background:var(--avail)"></i>available</span><span><i style="background:var(--lock)"></i>locked / short</span><span><i style="background:var(--unk)"></i>? unknown</span><span><i style="background:var(--alt)"></i>optional / alternative</span><span><i style="background:var(--rew)"></i>reward</span></div>
<div id="world"><svg id="wires"></svg></div></div>
<aside id="dock"></aside>
<script>
const DATA=__DATA__;
const W=document.getElementById('world'),S=document.getElementById('stage'),D=document.getElementById('dock'),SV=document.getElementById('wires');
const COLS=[['pre','Prerequisites'],['items','Items to bring'],['rec','Recommended'],['combat','Combat prep (optional)']];
const CW=250,NH=58,TOP=200,GX=0;let colBottom=0;const pos={};const el={};
const glyph={done:'✓',avail:'!',locked:'✕',unknown:'?',alt:'·',reward:'★'};
const stName={done:'Completed / have',avail:'Available',locked:'Locked / short',unknown:'Unknown',alt:'Optional / alternative',reward:'Reward'};
const stColor={done:'var(--done)',avail:'var(--avail)',locked:'var(--lock)',unknown:'var(--unk)',alt:'var(--alt)',reward:'var(--rew)'};
const width=COLS.length*CW;const g=document.createElement('div');g.className='goal '+DATA.goalStatus;g.style.left=(width/2-150-10)+'px';g.style.top='20px';
g.innerHTML='<div class="gm">'+({unknown:'?',locked:'✕',avail:'!'}[DATA.goalStatus])+'</div><div class="gt">'+DATA.goal.name+'</div><div class="gs">'+DATA.goal.difficulty+' · '+DATA.goal.length+' · starts: '+DATA.goal.startPoint+'</div>';
g.onclick=()=>show({label:DATA.goal.name,status:DATA.goalStatus==='avail'?'avail':DATA.goalStatus,detail:{'Goal':DATA.scope,'Status':{unknown:'Some required evidence is unknown, so the goal is not shown as available.',locked:'At least one requirement is positively short.',avail:'Every tracked requirement is met.'}[DATA.goalStatus],sources:DATA.goalSources}});
W.appendChild(g);pos.goal={x:width/2-10,y:20+100};
COLS.forEach(([b,t],ci)=>{const x=ci*CW;const h=document.createElement('div');h.className='col-h';h.style.left=x+'px';h.style.top=(TOP-24)+'px';h.style.width='210px';h.textContent=t;W.appendChild(h);
 let y=TOP;DATA.nodes.filter(n=>n.branch===b).forEach(n=>{y+=place(n,x,y)+10;});colBottom=Math.max(colBottom,y);});
let ry=colBottom+70;
const rw=DATA.nodes.filter(n=>n.branch==='rewards');const rh=document.createElement('div');rh.className='col-h';rh.style.left='0';rh.style.width=width+'px';rh.style.top=(ry-24)+'px';rh.textContent='Rewards & unlocks — after completion';W.appendChild(rh);
const rb=[ry,ry,ry,ry];rw.forEach((n,i)=>{const c=i%4;rb[c]+=place(n,c*CW,rb[c])+10;});
function place(n,x,y){const d=document.createElement('div');d.className='n '+(n.status||'hdr')+(n.status?'':' hdr')+(n.status==='alt'?' alt':'');d.style.left=x+'px';d.style.top=y+'px';
 d.innerHTML=(n.status?'<span class="m">'+glyph[n.status]+'</span>':'')+'<div class="l">'+n.label+'</div>'+(n.sub?'<div class="s">'+n.sub+'</div>':'');
 d.onclick=e=>{e.stopPropagation();select(n.id)};W.appendChild(d);pos[n.id]={x:x+105,y:y+22};el[n.id]=d;return d.offsetHeight;}
const H=Math.max(...rb)+40;W.style.width=width+'px';W.style.height=H+'px';
let p='';const hdrs=['pre','items','rec','combat'];hdrs.forEach(h=>{const a=pos.goal,b=pos[h];p+=`M${a.x},${a.y} C${a.x},${a.y+40} ${b.x},${b.y-60} ${b.x},${b.y-22}`;});
p+=`M${pos.goal.x},${pos.goal.y} L${pos.goal.x},${ry-30}`;
SV.innerHTML='<path d="'+p+'" stroke="#5a4c35" stroke-width="2" fill="none" stroke-dasharray="0"/>';
const hist=[];let cur=null;
function select(id,push=true){const n=DATA.nodes.find(x=>x.id===id);if(!n)return;if(cur&&push)hist.push(cur);Object.values(el).forEach(e=>e.classList.remove('sel'));el[id].classList.add('sel');cur=id;show(n);}
function show(n){let h='<h2>'+n.label+'</h2>';if(n.status)h+='<span class="st" style="background:'+stColor[n.status]+'">'+stName[n.status]+'</span>';
 for(const[k,v]of Object.entries(n.detail||{})){if(k==='sources')continue;h+='<h3>'+k+'</h3>'+(Array.isArray(v)?'<ul>'+v.map(x=>'<li>'+x+'</li>').join('')+'</ul>':'<div>'+v+'</div>');}
 const s=(n.detail||{}).sources||[];if(s.length)h+='<h3>Sources</h3><ul>'+s.map(x=>'<li>'+(x.url?'<a href="'+x.url+'" target="_blank" rel="noopener">'+x.label+'</a>':x.label)+'</li>').join('')+'</ul>';
 h+='<div class="scope">'+DATA.scope+'</div>';D.innerHTML=h;}
let z=1,tx=0,ty=0;function ap(){W.style.transform=`translate(${tx}px,${ty}px) scale(${z})`;}
function fit(){const sw=S.clientWidth,sh=S.clientHeight;z=Math.min((sw-40)/width,(sh-90)/H,1.2);tx=(sw-width*z)/2;ty=56;ap();}
document.getElementById('zin').onclick=()=>{z*=1.2;ap()};document.getElementById('zout').onclick=()=>{z/=1.2;ap()};document.getElementById('fit').onclick=fit;
document.getElementById('goalbtn').onclick=()=>{z=1;tx=S.clientWidth/2-pos.goal.x;ty=40;ap();g.click()};
document.getElementById('back').onclick=()=>{const id=hist.pop();if(id)select(id,false)};
let dg=null;S.onmousedown=e=>{dg={x:e.clientX-tx,y:e.clientY-ty};S.classList.add('drag')};window.onmouseup=()=>{dg=null;S.classList.remove('drag')};
window.onmousemove=e=>{if(dg){tx=e.clientX-dg.x;ty=e.clientY-dg.y;ap()}};S.onwheel=e=>{e.preventDefault();const f=e.deltaY<0?1.1:1/1.1;tx=e.clientX-(e.clientX-tx)*f;ty=e.clientY-(e.clientY-ty)*f;z*=f;ap()};
fit();g.click();
</script></body></html>"""


def main():
    ref = json.load(open(sys.argv[1], encoding="utf-8"))
    acct = None if sys.argv[2] == "-" else json.load(open(sys.argv[2], encoding="utf-8"))
    nodes, edges, gs = build(ref, acct)
    data = {"goal": ref["goal"], "scope": ref["scope"], "goalStatus": gs, "nodes": nodes, "edges": edges,
            "goalSources": evidence_list(ref["goal"]["evidence"])}
    # Labels are plain text from the reference file; escape them before they reach innerHTML.
    for n in data["nodes"]:
        n["label"], n["sub"] = esc(n["label"]), esc(n["sub"])
        for k, v in list(n["detail"].items()):
            if k == "sources":
                for s in v:
                    s["label"] = esc(s["label"])
            elif isinstance(v, list):
                n["detail"][k] = [esc(x) for x in v]
            else:
                n["detail"][k] = esc(v)
    for k in ("name", "difficulty", "length", "startPoint"):
        data["goal"][k] = esc(data["goal"][k])
    data["scope"] = esc(data["scope"])
    label = "No account loaded — everything account-dependent shows ?" if acct is None else "Account: " + esc(acct.get("name", "fixture"))
    page = PAGE.replace("__DATA__", json.dumps(data, ensure_ascii=False).replace("</", "<\\/")).replace("__TITLE__", esc(ref["goal"]["name"]) + " — Pathfinder reference map").replace("__ACCOUNT__", label)
    open(sys.argv[3], "w", encoding="utf-8").write(page)


if __name__ == "__main__":
    main()
