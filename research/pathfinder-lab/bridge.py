"""Translate evidence and action identifiers. The world owns all mechanics."""
from world import Action, AIR, BAR, BOMB, BOWL, HAMMER, LAW, NAIL, PLANK, POT, QP, SHIELD, SILK, SOFT, TIERS, GOAL
from transport import ContractError

SKILLS = ('agility','attack','construction','cooking','crafting','defence','farming','fishing',
          'herblore','hitpoints','hunter','magic','mining','prayer','smithing','strength','thieving','woodcutting')
PREFER = {'paid': ('choice:lozar-piece','opt:lozar-pay'),
          'spell': ('choice:lozar-piece','opt:lozar-telegrab'),
          'mill': ('item:plank','opt:plank-sawmill'),
          'ge': ('item:plank','opt:plank-ge'),
          'member-plank': ('item:plank','opt:plank-members-spawn'),
          'paid-shield': ('item:anti-dragon-shield','opt:shield-ge')}

MAP = {'opt:shield-duke':'duke-shield','opt:bowl-make':'shape-bowl',
       'opt:mindbomb-rising-sun':'buy-mindbomb','opt:pot-gerrant':'buy-pot',
       'opt:silk-thessalia':'buy-silk-varrock','opt:silk-alkharid:no-toll':'buy-silk-alkharid',
       'opt:silk-alkharid':'buy-silk-alkharid','opt:silk-steal':'steal-silk',
       'opt:hammer-store':'buy-hammer','opt:nails-smith':'smith-nails',
       'opt:nails-sawmill':'buy-nails','opt:plank-sawmill':'mill-planks',
       'opt:plank-graveyard':'gather-planks-wilderness','opt:plank-members-spawn':'gather-planks-member',
       'opt:lozar-pay':'pay-wormbrain','opt:lozar-telegrab':'telegrab-lozar',
       'gather:logs':'gather-logs','gather:clay':'gather-clay','make:soft-clay':'soften-clay',
       'mine:iron':'mine-iron','mine:coal':'mine-coal','smelt:steel':'smelt-steel',
       'earn:varrock-coins':'coin-spawn','cash:stronghold':'claim-stronghold',
       'ds1:finish':'oziach-report',
       # Optional extensions for subsequent engines using the current envelope.
       'lab:buy-ship':'buy-ship','lab:repair':'repair','lab:open-wall':'open-wall',
       'lab:sail':'sail','lab:return-via-wall':'return-via-wall'}
MARKET = {'opt:shield-ge':SHIELD,'opt:bowl-ge':BOWL,'opt:mindbomb-ge':BOMB,
          'opt:pot-ge':POT,'opt:silk-ge':SILK,'opt:nails-ge':NAIL,'opt:plank-ge':PLANK,
          'market:563':LAW,'market:556':AIR,'market:1761':SOFT,'market:2353':BAR}
BATCHES = {'opt:nails-smith': (NAIL,15),'opt:nails-sawmill':(NAIL,1),'opt:plank-sawmill':(PLANK,1),
           'opt:nails-ge':(NAIL,1),'opt:plank-ge':(PLANK,1)}


def verified(value):
    return {'status':'VERIFIED','value':value}


def observation(state, scenario, revision, masks):
    stages = {'start':state.has('started'), 'melzar':state.has('melzar'),
              'thalzar':state.has('thalzar'), 'lozar':state.has('lozar'),
              'ship':state.repairs == 3 or state.has('sailed'), 'captain':state.has('ned'),
              'elvarg':state.has('elvarg'),'finish':state.done}
    unlocks = {'can-cut-logs':state.options.get('axe',False), 'can-mine':state.options.get('pickaxe',False),
               'water-container':state.options.get('water',False),
               'ranged-or-magic-attack':state.options.get('ranged',False),
               'varrock-coin-spawn':state.coin_runs > 0,
               'stronghold-cash-access':state.stronghold,
               'stronghold-cash-claimed':state.has('stronghold-claimed')}
    facts = {**{f'stage:ds1:{k}':verified(int(v)) for k,v in stages.items()},
             **{f'unlock:{k}':verified(int(v)) for k,v in unlocks.items()},
             **{f'xp:{k}':verified(state.xp2.get(k,0)//2) for k in SKILLS},
             **{f'price:{k}':verified(v) for k,v in state.prices.items()},
             **{f'quest:{k}':verified(1) for k in state.completed}, GOAL:verified(int(state.done)),
             'qp':verified(state.qp), 'gp':verified(state.gp)}
    items = {f'item:{k}':v for k,v in state.items.items() if v}
    if state.gp:
        items['item:995'] = state.gp
    frame = {
        'schema':'pathfinder.engine.account/1','authority':'independent-lab',
        'account':scenario['id'],'epoch':1,'revision':revision,
        'membership':verified('MEMBERS' if state.membership else 'F2P'),
        'world':verified('MEMBERS' if state.member_world else 'F2P'),
        'accountType':verified('IRONMAN' if state.iron else 'MAIN'),
        'questCoverage':'COMPLETE','facts':facts,
        'containers':{key:{'coverage':'COMPLETE','items': items if key=='inventory' else {}}
                      for key in ('bank','inventory','equipment')},
        'preferences':{'choices':dict(PREFER[k] for k in scenario.get('preferences',[])),
                       'allowWilderness':bool(state.options.get('wilderness')),
                       'avoidMarket':bool(state.options.get('avoid_market'))}
    }
    if 'inventory' in masks:
        mask = masks['inventory']
        frame['containers']['inventory'] = {'coverage':mask['status'], 'items':mask.get('items',{})}
    for key, value in masks.items():
        if key in ('membership','world','accountType'):
            frame[key] = value
        elif key != 'inventory':
            if value.get('status')=='OMIT':
                facts.pop(key,None)
            else:
                facts[key] = value
    return frame


def milestones(state, key):
    if key == 'ds1:start':
        return [Action(n) for n in ('guildmaster-start','oziach-brief','guildmaster-brief')]
    if key == 'ds1:melzar':
        return [*(Action(n) for n in TIERS[state.maze:]), Action('maze-chest')]
    if key == 'ds1:thalzar':
        return [Action(n) for n, flag in [('ask-oracle','oracle'),('oracle-door','door'),
                                         ('oracle-chest','thalzar')] if not state.has(flag)] or [Action('oracle-chest')]
    if key == 'ds1:ship':
        if state.repairs == 3:
            return [Action('repair')]
        return [*([Action('buy-ship')] if not state.has('ship-owned') else []),
                *[Action('repair') for i in range(3 - state.repairs)]]
    if key == 'ds1:captain':
        return [*([Action('assemble-map')] if not state.has('map') else []), Action('hire-ned')]
    if key == 'ds1:elvarg':
        navigation = []
        if state.location == 'mainland':
            navigation.append(Action('return-via-wall' if state.has('wall') else 'sail'))
        return [*navigation, Action('fight-elvarg')]
    return None


def translate(step, state):
    key = step['id']
    macro = milestones(state,key)
    if macro is not None:
        return macro
    amount = 1
    if key in BATCHES:
        item, output = BATCHES[key]
        requested = step['forecastOnly'].get(f'item:{item}',0)
        amount, remainder = divmod(requested,output)
        if amount < 1 or remainder:
            raise ContractError('malformed batch intent')
    if key in MARKET:
        return [Action('market',amount,MARKET[key])]
    if key in MAP:
        if key in ('opt:plank-graveyard','opt:plank-members-spawn'):
            amount = 3
        return [Action(MAP[key],amount)]
    prefix, _, suffix = key.partition(':')
    if key in ('quest:dorics-quest:iron','quest:the-knights-sword:iron'):
        if not state.iron:
            raise ContractError('wrong account variant for background quest')
        suffix = suffix.removesuffix(':iron')
    if prefix == 'quest' and suffix in QP:
        return [Action('background-quest',item=suffix)]
    if prefix == 'train' and suffix in SKILLS:
        return [Action('train',item=suffix)]
    return None
