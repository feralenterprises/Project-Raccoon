"""Generator with frozen development and legacy-profile cohorts."""
import argparse
from dataclasses import asdict
import hashlib
import json
from pathlib import Path
import random

from world import State, KIT, HAMMER, NAIL, PLANK, LAW, AIR, BOWL, BOMB, POT, SILK, SHIELD, BAR, SOFT, FOOD, QP, xp_at

VERSION = 'ds1-accounts/1.0.0'
QUESTLINE = ['started','oziach','briefed','maze-key']
MAP = ['melzar','thalzar','lozar','map','ned']
PREP = {**KIT,HAMMER:1,NAIL:90,PLANK:3,FOOD:12}
QUOTES = {BOWL:120, BOMB:50, POT:30, SILK:40, SHIELD:85, BAR:450, SOFT:60,
          LAW:170, AIR:5, NAIL:12, PLANK:205}
DEFAULT = {'axe':True,'pickaxe':True,'water':True,'ranged':True}


def scenario(name, seed, **patch):
    options = {**DEFAULT,**patch.pop('options',{})}
    masks, events, preferences, expect = (patch.pop(k, d) for k,d in
        [('masks',{}),('events',[]),('preferences',[]),('expect',None)])
    refreshable = patch.pop('refreshable',True)
    base = State(seed=seed,items=dict(PREP),prices=dict(QUOTES),options=options,**{
        k:v for k,v in patch.items() if k not in ('items','prices')})
    base.items = dict(patch.get('items',base.items))
    base.prices = dict(patch.get('prices',base.prices))
    base.validate()
    return {'schema':VERSION,'id':name,'seed':seed,'state':asdict(base),
            'masks':masks,'events':events,'preferences':preferences,'expect':expect,'refreshable':refreshable}


def event(trigger, op, **args):
    return {'trigger':trigger,'op':op,**args}


def fixed():
    started = QUESTLINE[:]
    ready_ship = [*started,*MAP,'ship-owned']
    landed = [*ready_ship,'sailed']
    cases = [
        scenario('regular-pay',1,expect='feasible',preferences=['paid']),
        scenario('iron-exact-telegrab',2,iron=True,gp=2000,items={**PREP,LAW:1,AIR:1},
                 xp2={'magic':2*xp_at(33)},expect='feasible'),
        scenario('qp-boundary-31',3,qp=31,certified=['cooks-assistant'],expect='feasible'),
        scenario('qp-impossible-under-horizon',4,qp=31,certified=[],expect='infeasible'),
        scenario('empty-wallet-no-source',5,gp=0,expect='infeasible'),
        scenario('new-ironman',6,qp=1,gp=25,completed=['learning-the-ropes'],iron=True,items={},certified=list(QP),
                 xp2={'crafting':2*xp_at(8),'smithing':2*xp_at(34),'mining':2*xp_at(30)},stronghold=True,coin_runs=5,
                 expect=None),
        scenario('iron-smithing',7,gp=12500,iron=True,items={**PREP,NAIL:0,BAR:6},
                 xp2={'smithing':2*xp_at(34)},expect='feasible'),
        scenario('members-sawmill',8,iron=True,membership=True,member_world=True,gp=12500,
                 items={**PREP,NAIL:0},expect='feasible'),
        scenario('f2p-sawmill-order',9,iron=True,gp=12300,items={**PREP,PLANK:0},expect='feasible'),
        scenario('member-lapses',10,iron=True,membership=True,member_world=True,gp=12500,
                 items={**PREP,PLANK:0},events=[event('after:start','membership-lapse')],expect='feasible'),
        scenario('two-repairs-already-done',11,flags=[*started,'ship-owned'],repairs=2,gp=10000,
                 items={**PREP,NAIL:30,PLANK:1},expect='feasible'),
        scenario('oracle-door-already-open',12,flags=[*started,'oracle','door'],maze=2,
                 items={i:q for i,q in PREP.items() if i not in KIT},expect='feasible'),
        scenario('kill-without-head-required',13,flags=[*landed,'elvarg'],location='crandor',gp=0,
                 items={},expect='feasible'),
        scenario('already-completed',14,qp=34,flags=[*landed,'elvarg','finished','wall'],gp=0,
                 items={},expect='complete'),
        scenario('stale-inventory-refresh',15,masks={'inventory':{'status':'STALE'}},expect='feasible'),
        scenario('partial-inventory-refresh',16,masks={'inventory':{'status':'PARTIAL','items':{'item:2347':1}}},
                 expect='feasible'),
        scenario('conflict-state-refresh',17,masks={'stage:ds1:start':{'status':'CONFLICT'}},
                 expect='feasible'),
        scenario('fight-recovery-wall',18,flags=[*landed,'wall'],location='crandor',
                 items={**PREP,SHIELD:1},options={'forced_failures':1,'fight_food':4},expect='feasible'),
        scenario('fight-recovery-repair',19,flags=landed,location='crandor',
                 items={**PREP,SHIELD:1},options={'forced_failures':1,'fight_food':4},expect='feasible'),
        scenario('leave-before-fight',20,flags=ready_ship,repairs=3,items={**PREP,SHIELD:1},
                 events=[event('turn:1','lose-shield')],expect='feasible'),
        scenario('market-price-drifts',21,gp=12600,items={**PREP,PLANK:0},
                 preferences=['ge'],events=[event('commit:opt:plank-ge','price',item=PLANK,value=240)],expect='feasible'),
        scenario('cancel-by-player',22,events=[event('after:start','abandon')],expect='withdrawn'),
        scenario('take-supplies-away',23,iron=True,gp=12500,flags=[*started],items={**PREP,SHIELD:1,BAR:6},
                 xp2={'smithing':2*xp_at(34)},events=[event('after:melzar','lose-nails')],expect='feasible'),
        scenario('spare-runes-do-not-repeat',24,flags=[*started],gp=12000,
                 items={**PREP,AIR:3,LAW:2},xp2={'magic':2*xp_at(33)},preferences=['spell'],expect='feasible'),
        scenario('shield-no-hard-game-gate',25,flags=[*landed,'wall'],location='crandor',
                 items={},gp=0,expect='feasible'),
        scenario('method-forbidden-after-turn',26,membership=True,member_world=True,
                 items={**PREP,PLANK:0},gp=12500,preferences=['member-plank'],
                 events=[event('turn:2','world-f2p')],expect='feasible'),
        scenario('unknown-evidence-persistent',28,masks={'inventory':{'status':'UNKNOWN'},
                 'qp':{'status':'UNKNOWN'},'gp':{'status':'UNKNOWN'}},refreshable=False,expect='feasible'),
        scenario('wilderness-plank-alternative',29,iron=True,gp=12000,
                 items={**PREP,PLANK:0},options={'wilderness':True},expect='feasible'),
        scenario('air-staff-route',27,iron=True,gp=2000,items={**PREP,LAW:1},
                 xp2={'magic':2*xp_at(33)},options={'air_staff':True},expect='feasible'),
    ]
    for member in (False,True):
        for iron in (False,True):
            for started in (False,True):
                access = 'member' if member else 'f2p'
                mode = 'iron' if iron else 'main'
                stage = 'briefed' if started else 'fresh'
                row = scenario(f'captain-hidden-{access}-{mode}-{stage}',300+len(cases),
                               membership=member,member_world=member,iron=iron,gp=12000,
                               flags=QUESTLINE[:] if started else [],
                               masks={'stage:ds1:captain':{'status':'OMIT'}},refreshable=False,
                               expect='feasible')
                row['reveal_captain_at_map'] = True
                cases.append(row)
    return cases


def randomized(seed, count):
    rng = random.Random(seed)
    for i in range(count):
        player_seed = rng.randrange(2**63)
        member, iron = rng.choice((True,False)), rng.choice((True,False))
        stage = rng.choice(('fresh','briefed','landed','prepared'))
        qty = {**PREP}
        for item in list(qty):
            if rng.randrange(5) == 0:
                qty.pop(item)
        if rng.randrange(2):
            qty.update({LAW:1,AIR:1})
        if rng.randrange(2):
            qty.update({BAR:6,SOFT:1})
        flags = [] if stage=='fresh' else QUESTLINE[:]
        masks = rng.choice(({}, {'inventory':{'status':'STALE'}},{'world':{'status':'UNKNOWN'}},
                            {'gp':{'status':'STALE'},'inventory':{'status':'UNKNOWN'}}))
        events = []
        if member and rng.randrange(4)==0:
            events.append(event('after:start','world-f2p'))
        if rng.randrange(5)==0:
            events.append(event('after:melzar','lose-nails'))
        if stage == 'landed':
            flags += [*MAP,'ship-owned','sailed','wall']
        yield scenario(f'rng-{seed}-{i:03}',player_seed, membership=member,member_world=member,iron=iron,
                       gp=rng.choice((25,1999,2000,10000,12500,16000)),
                       qp=rng.choice((1,28,31,32,40)) if not flags else 32,
                       stronghold=rng.choice((False,True)),coin_runs=rng.randrange(6),
                       items=qty,flags=flags,location='crandor' if stage=='landed' else 'mainland',
                       certified=rng.sample(list(QP),rng.choice((0,3,len(QP)))),
                       xp2={k:2*xp_at(v) for k,v in {'magic':rng.choice((1,33)),
                            'crafting':rng.choice((1,8)), 'smithing':rng.choice((1,34)),
                            'thieving':rng.choice((1,20))}.items()},
                       masks=masks,events=events, options={'forced_failures':rng.randrange(2),
                          'fight_food':3,'wilderness':rng.randrange(4)==0})


def load_state(row):
    data = dict(row['state'])
    for key in ('prices','items'):
        data[key] = {int(k):v for k,v in data[key].items()}
    state = State(**data)
    state.validate()
    return state


def legacy(path):
    """Reuse frozen SIM-005 profile identity, seeds, entitlement and mode.
    Preserve the original initial QP and GP. New capabilities are explicit fixture assumptions.
    """
    raw = json.loads(Path(path).read_text())
    if hashlib.sha256(Path(path).read_bytes()).hexdigest() != 'e682cc5d9aa5300e5692f3d01c632548d40be666adb6846b205b37f36162946c':
        raise ValueError('legacy cohort checkpoint pin mismatch')
    for profile in raw['profiles']:
        member = profile['member']
        row = scenario('legacy-'+profile['id'].lower(),profile['seed'],membership=member,member_world=member,
                       iron=profile['mode']=='ironman',qp=0,gp=25,items={},certified=list(QP),
                       stronghold=True,coin_runs=5,
                       xp2={'crafting':2*xp_at(8),'smithing':2*xp_at(34),'mining':2*xp_at(30)},
                       options={'wilderness':False,'fight_success':1.0})
        row['legacy_profile'] = profile
        yield row


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--seed',type=int,default=20261203)
    parser.add_argument('--count',type=int,default=48)
    parser.add_argument('--legacy-checkpoint')
    parser.add_argument('--out',type=Path,required=True)
    args = parser.parse_args()
    rows = fixed()+list(randomized(args.seed,args.count))
    if args.legacy_checkpoint:
        rows.extend(legacy(args.legacy_checkpoint))
    args.out.write_text(json.dumps(rows,indent=2,sort_keys=True)+'\n')
