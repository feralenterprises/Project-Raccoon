#!/usr/bin/env python3
"""Normalize the exact private DS1 research input into the common planner format."""
import argparse
import hashlib
import json
import math
from pathlib import Path

PIN = 'cb87e150099e89105fcf85882da4a0b362fc08b531005a84508ce13a646e00e4'
parser = argparse.ArgumentParser()
parser.add_argument('source', type=Path)
parser.add_argument('output', type=Path)
args = parser.parse_args()
raw = args.source.read_bytes()
if hashlib.sha256(raw).hexdigest() != PIN:
    parser.error('catalog bytes do not match the reviewed input')
ds = json.loads(raw)
actions, quest_names = [], {}
wiki = 'https://oldschool.runescape.wiki/w/'

def xp(level):
    return sum(math.floor(n + 300 * 2 ** (n / 7)) for n in range(1, level)) // 4

def skill(n):
    return 'xp:' + n.lower()

def skills(gates):
    result = {}
    for gate in gates:
        key = skill(gate['skill'])
        result[key] = max(result.get(key, 0), xp(gate['level']))
    return result

def item(n):
    return f'item:{n}'

def stage(n):
    return f'stage:{n}'

def add(id, label, source, grants, *, needs=None, spend=None, members=False,
        mode='ANY', kind='EXACT', effort=6, once=None, choice=None, risk=False, partner=False, quote=None, batch=False,
        on_failure=None, progress=None):
    row = dict(id=id, label=label, source=source, access='MEMBERS' if members else 'ANY',
               mode=mode, kind=kind, effort=effort, grants=grants)
    for key, value in dict(needs=needs, spend=spend, once=once, choice=choice, risk=risk, partner=partner, batch=batch,
                           onFailure=on_failure, progress=progress).items():
        if value:
            row[key] = value
    if quote:
        row.update(priceKey='price:' + str(quote[0]), priceQuantity=quote[1])
    actions.append(row)

def quest(id, label, src, rewards, **kwargs):
    quest_names[label] = id
    add(id, label, src, {**rewards, id: 1}, kind='QUEST', once=id, **kwargs)

for q in ds['quests']:
    grants = {'qp':q['qp']}
    reward = q.get('rewards', {})
    for g in reward.get('xp', []):
        grants[skill(g['skill'])] = g['xp']
    for g in reward.get('itemGrants', []):
        grants[item(g['itemId'])] = g['quantity']
    if reward.get('coins'):
        grants['gp'] = reward['coins']
    req = q['requirements']
    gates = skills(req.get('laterSkills', []))
    if req.get('questPoints'):
        gates['qp'] = req['questPoints']
    kwargs = dict(needs=gates, spend={'gp':q['costs']['coins']} if q.get('costs',{}).get('coins') else {},
                  members=q['members'], partner=req.get('partnerRequired',False),
                  effort=8 if q['length']=='Very Short' else 12)
    qid = q['id']
    source = q['source']
    if q.get('ironman',{}).get('skills'):
        # Main accounts and irons have different preparation requirements.
        quest(qid, q['name'], source, grants, mode='MAIN', **kwargs)
        iron_gates = dict(gates)
        for key, amount in skills(q['ironman']['skills']).items():
            iron_gates[key] = max(iron_gates.get(key,0),amount)
        quest_names[q['name']] = qid
        add(qid+':iron', q['name'], source, {**grants,qid:1}, mode='IRONMAN', kind='QUEST',
            once=qid, **{**kwargs,'needs':iron_gates})
    else:
        quest(qid, q['name'], source, grants, **kwargs)

source = ds['goal']['source']
for row in ds['items']:
    for opt in row['options']:
        needs = skills(opt.get('skills', []))
        spend = {item(x['itemId']): x['quantity'] for x in opt.get('inputs', [])}
        if opt.get('afterStage'):
            needs['stage:'+opt['afterStage']] = 1
        cost = opt.get('coinCost', 0)
        # Keep both toll states explicit, with a conservative funded branch.
        if opt.get('extraCoinCostUnlessQuest'):
            with_gate = {**needs,'quest:prince-ali-rescue':1}
            add(opt['id']+':no-toll','Buy silk at the Al Kharid trader with toll unlocked',row['source'],
                {item(row['itemId']):1},needs=with_gate,spend={'gp':cost},choice=row['id'],effort=3)
            cost += opt['extraCoinCostUnlessQuest']['coins']
        if cost: spend['gp'] = cost
        # Per-unit batches prevent a partial stack from forcing a full re-purchase.
        units = row['quantity']
        batched = opt['id'] in {'opt:nails-ge','opt:plank-ge','opt:nails-sawmill','opt:plank-sawmill','opt:nails-smith'}
        if batched:
            divisor = 6 if opt['id']=='opt:nails-smith' else units
            units //= divisor
            spend = {k:v//divisor for k,v in spend.items()}
        if opt['id']=='opt:nails-smith':
            needs[item(2347)] = 1
        dynamic = (opt['marketItemId'],1) if opt.get('marketItemId') else None
        label = 'Acquire ' + row['name'] + ' via ' + opt['method'].lower().replace('_',' ')
        add(opt['id'],label,row['source'],{item(row['itemId']):units},needs=needs,spend=spend,
            # PF-E02: on a free world the sawmill operator converts planks only after the DS1 ship is
            # bought (opt:plank-sawmill:f2p below); the unrestricted service is a members-world action.
            members=opt['membersOnly'] or opt['id']=='opt:plank-sawmill',mode=opt['accounts'][0] if len(opt['accounts'])==1 else 'ANY',
            risk=opt.get('wilderness',False),choice=row['id'],quote=dynamic,batch=batched,
            effort=3 if opt['method'] in {'SHOP','SPAWN','MARKET'} else 5)

for id, label, src, gates, spent, got in [
    ('gather:logs','Gather regular logs',wiki+'Logs',{'unlock:can-cut-logs':1},{},{item(1511):3}),
    ('gather:clay','Mine clay',wiki+'Clay',{'unlock:can-mine':1},{},{item(434):1}),
    ('make:soft-clay','Soften clay using a water source/container',wiki+'Soft_clay',{'unlock:water-container':1},{item(434):1},{item(1761):1}),
    ('mine:iron','Mine iron ore',wiki+'Iron_ore',{'unlock:can-mine':1,skill('Mining'):xp(15)},{},{item(440):1}),
    ('mine:coal','Mine coal',wiki+'Coal',{'unlock:can-mine':1,skill('Mining'):xp(30)},{},{item(453):2}),
    ('smelt:steel','Smelt a steel bar',wiki+'Steel_bar',{skill('Smithing'):xp(30)},{item(440):1,item(453):2},{item(2353):1}),
]:
    add(id,label,src,got,needs=gates,spend=spent,effort=4)
for rid in (563,556,1761,2353):
    add(f'market:{rid}',f'Buy item {rid}',wiki+'Grand_Exchange',{item(rid):1},mode='MAIN',quote=(rid,1),effort=3)

# DS1 stage milestones use the same primitive format as all other actions.
def ds_stage(name, label, *, needs=None, spend=None, more=None, kind='EXACT', choice=None, id=None, on_failure=None,
             progress=None):
    token = stage('ds1:'+name)
    add(id or 'ds1:'+name,label,source,{token:1,**(more or {})},needs=needs,spend=spend,
        once=token,kind=kind,choice=choice,effort=4,on_failure=on_failure,progress=progress)

start = {stage('ds1:start'):1}
ds_stage('start','Start Dragon Slayer I at the Champions’ Guild',needs={'qp':32})
ds_stage('melzar','Obtain Melzar’s map piece',needs=start,kind='QUEST')
ds_stage('thalzar','Obtain Thalzar’s map piece',needs=start,
         spend={item(r):1 for r in (1791,1907,950,301)})
ds_stage('lozar','Pay Wormbrain for Lozar’s piece',needs=start,spend={'gp':10000},
         choice='choice:lozar-piece',id='opt:lozar-pay')
ds_stage('lozar','Defeat Wormbrain at range and Telekinetic Grab the piece',
         needs={**start,skill('Magic'):xp(33),'unlock:ranged-or-magic-attack':1},spend={item(563):1,item(556):1},
         choice='choice:lozar-piece',id='opt:lozar-telegrab',kind='QUEST')
# PF-E02. Klarense sells the Lady Lumbridge (2,000 coins) separately from repair. The hull takes three patches, each a
# plank and 30 steel nails, with a hammer. Ned sails only with a repaired ship and the map; the ship crashes on Crandor.
# A wall reached from Crandor opens a return through Karamja Volcano; without it the ship must be repaired again.
# state: keys are catalog-internal, consumable world state (location, hull patches), not permanent milestones.
# PF-E02-R1: the hull counter (0-3 patches applied) replaces binary seaworthiness: repairs charge one plank and
# 30 nails per remaining patch (Laboratory PF-L04 rules, dev/pathfinder-lab@a11d086; same totals as before), the hammer
# is required and kept, sailing consumes all three patches (the crash). An observer that reports only seaworthiness
# stays compatible through the declared equivalence seaworthy = 1 <-> three patches.
SHIP_BOUGHT, SEAWORTHY, ON_CRANDOR = stage('ds1:ship-bought'), 'state:ds1:seaworthy', 'state:ds1:on-crandor'
HULL, PATCHES = 'state:ds1:hull-patches', 3
WALL, F2P_PLANKS = stage('ds1:crandor-wall'), stage('ds1:f2p-planks')
patch = {item(960):1,item(1539):30}
hull_progress = dict(key=HULL,target=PATCHES)
ds_stage('ship-bought','Buy the Lady Lumbridge from Klarense',needs=start,spend={'gp':2000},id='ds1:buy-ship')
ds_stage('ship','Repair the ship’s hull (the remaining patches)',needs={SHIP_BOUGHT:1,item(2347):1},spend=patch,
         more={HULL:1},progress=hull_progress)
# Hiring needs the ship milestone; three patches are implied then (no one can sail before hiring Ned). Stating the
# hull count here as well is redundant and reorders the unresolved-route diagnostics of the frozen START cases.
ds_stage('captain','Hire Ned after assembling the map and repairing the ship',
         needs={stage('ds1:'+s):1 for s in ('melzar','thalzar','lozar','ship')})
add('ds1:repair-again','Repair the wrecked ship again (the remaining patches) to return to Crandor',source,{HULL:1},
    needs={stage('ds1:captain'):1,item(2347):1},spend=patch,effort=6,progress=hull_progress)
add('ds1:sail','Sail to Crandor with Ned (the ship crashes on arrival)',source,{ON_CRANDOR:1},
    needs={stage('ds1:captain'):1},spend={HULL:PATCHES},effort=4)
ds_stage('crandor-wall','Open the secret wall on Crandor for a return through Karamja Volcano',
         needs={ON_CRANDOR:1},id='ds1:open-wall')
add('ds1:return-via-wall','Return to Crandor through Karamja Volcano and the opened wall',source,{ON_CRANDOR:1},
    needs={WALL:1},effort=3)
# Elvarg keeps the explicit captain requirement (true, and it lets the immediate-readiness walk reach the start).
ds_stage('elvarg','Prepare for and defeat Elvarg',needs={stage('ds1:captain'):1,ON_CRANDOR:1,WALL:1,item(1540):1},kind='QUEST',
         on_failure={ON_CRANDOR:1})
add('opt:plank-sawmill:f2p','Convert logs to planks at the sawmill on a free world (once, after buying the ship)',
    wiki+'Sawmill_operator',{item(960):3,F2P_PLANKS:1},needs={SHIP_BOUGHT:1},spend={item(1511):3,'gp':300},
    once=F2P_PLANKS,choice='item:plank',effort=5)
qid = ds['goal']['id']
quest_names['Dragon Slayer I'] = qid
ds_stage('finish','Return to Oziach',needs={stage('ds1:elvarg'):1},
         more={qid:1,'qp':2,'xp:strength':18650,'xp:defence':18650,
               'unlock:crandor':1,'unlock:ds1-equipment':1})

add('earn:varrock-coins','Collect direct coin spawns until this goal’s next expense is covered',
    ds['moneyMaking']['methods'][-1]['source'],{'gp':10000},needs={'unlock:varrock-coin-spawn':1},
    mode='MAIN',kind='EARN',effort=45)
add('cash:stronghold','Claim unclaimed Stronghold of Security cash rewards',
    wiki+'Stronghold_of_Security',{'gp':10000,'unlock:stronghold-cash-claimed':1},
    needs={'unlock:stronghold-cash-access':1},once='unlock:stronghold-cash-claimed',kind='QUEST',effort=30)

# Direct quest gates in the reviewed SOTE path. Individual quest kits/combat remain checkpoints.
elf = [
    ('biohazard','Biohazard',['plague-city']),
    ('underground-pass','Underground Pass',['biohazard']),
    ('regicide','Regicide',['underground-pass']),
    ('roving-elves','Roving Elves',['regicide','waterfall-quest']),
    ('big-chompy-bird-hunting','Big Chompy Bird Hunting',[]),
    ('sheep-herder','Sheep Herder',[]),
    ('mournings-end-part-i',"Mourning’s End Part I",['roving-elves','big-chompy-bird-hunting','sheep-herder']),
    ('mournings-end-part-ii',"Mourning’s End Part II",['mournings-end-part-i']),
    ('priest-in-peril','Priest in Peril',[]),
    ('making-history','Making History',['priest-in-peril','the-restless-ghost']),
]
for id,label,requirements in elf:
    gates = {'quest:'+q:1 for q in requirements}
    # Milestone macros remain checklists: no generic QP, costs or rewards inferred.
    quest('quest:'+id,label,wiki+'Song_of_the_Elves',{},members=True,needs=gates,effort=24)
sote = 'quest:song-of-the-elves'
sote_skills = ['Agility','Construction','Farming','Herblore','Hunter','Mining','Smithing','Woodcutting']
quest(sote,'Song of the Elves',wiki+'Song_of_the_Elves',{},members=True,effort=40,
      needs={'quest:mournings-end-part-ii':1,'quest:making-history':1,**{skill(s):xp(70) for s in sote_skills}})
bow = wiki+'Bow_of_Faerdhinen'
gauntlet = wiki+'The_Gauntlet'
add('attempt:corrupted-gauntlet','Attempt Corrupted Gauntlet for the enhanced seed',gauntlet,{item(25859):1},
    needs={sote:1},members=True,kind='ATTEMPT',effort=28,choice='method:seed')
add('attempt:regular-gauntlet','Attempt regular Gauntlet for the enhanced seed',gauntlet,{item(25859):1},
    needs={sote:1},members=True,kind='ATTEMPT',effort=32,choice='method:seed')
add('attempt:crystal-shards','Gather crystal shards from an eligible Prifddinas activity and verify stock',wiki+'Crystal_shard',{item(23962):25},
    needs={sote:1},members=True,kind='ATTEMPT',effort=12)
add('market:enhanced-seed','Buy an enhanced crystal weapon seed',bow,{item(25859):1},
    members=True,mode='MAIN',quote=(25859,1),effort=4,choice='method:seed')
add('market:inactive-bowfa','Buy an inactive Bow of Faerdhinen',bow,{item(25862):1},
    members=True,mode='MAIN',quote=(25862,1),effort=4,choice='method:bowfa')
for id,n,cost,delta in [('self',100,8,{'xp:crafting':5000,'xp:smithing':5000}),('elf',150,12,{})]:
    gates = {sote:1}
    if id=='self':
        gates.update({'xp:crafting':xp(82),'xp:smithing':xp(82)})
    add('bowfa:sing-'+id,'Sing the bow yourself' if id=='self' else 'Have the elf sing the bow',bow,{item(25865):1,**delta},
        needs=gates,spend={item(25859):1,item(23962):n},members=True,choice='method:bowfa',effort=cost)
training = {key for a in actions for key in a.get('needs',{}) if key.startswith('xp:')}
members_skills = {skill(s) for s in ['Agility','Construction','Farming','Herblore','Hunter','Thieving','Slayer','Fletching']}
for key in sorted(training):
    add('train:'+key[3:],'Train '+key[3:]+' to the required XP threshold','manual:training-method-and-outcome',
        {key:200_000_000},members=key in members_skills,kind='TRAIN',effort=25)

goals = {ds["goal"]["id"]:[ds["goal"]["id"]], "item:bowfa":[item(i) for i in (25862,25865,25867,25869,25884,25886,25888,25890,25892,25894,25896)]}
references = {k for a in actions for k in a.get('needs',{})} | {k for a in actions for k in a.get('spend',{})}
references |= {k for t in goals.values() for k in t} | {a['priceKey'] for a in actions if 'priceKey' in a}
# Permanent progression implications. Never infer these from temporary action gates or items.
progression = {
    **{stage('ds1:'+name): [stage('ds1:start')] for name in ('melzar','thalzar','lozar','ship-bought')},
    stage('ds1:ship'): [stage('ds1:ship-bought')],
    stage('ds1:f2p-planks'): [stage('ds1:ship-bought')],
    stage('ds1:crandor-wall'): [stage('ds1:captain')],
    stage('ds1:captain'): [stage('ds1:start')],
    stage('ds1:elvarg'): [stage('ds1:captain')],
    stage('ds1:finish'): [stage('ds1:elvarg'), ds['goal']['id']],
    ds['goal']['id']: [stage('ds1:finish')],
}
args.output.write_text(json.dumps(dict(schema='pathfinder.engine.catalog/1',version='feral-pf-engine-002.1',
    actions=actions,goals=goals,questNames=quest_names,external=sorted(references | {SEAWORTHY}),progressionRequires=progression,
    bounds={HULL:PATCHES},aliases=[dict(observed=SEAWORTHY,value=1,implies=HULL,equals=PATCHES)]),indent=2)+'\n')
