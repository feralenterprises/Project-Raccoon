"""Independent Dragon Slayer I world. No planner data or transport imports."""
from collections import Counter
from copy import deepcopy
from dataclasses import asdict, dataclass, field
from hashlib import sha256

VERSION = 'ds1-world/1.1.0'
GOAL = 'quest:dragon-slayer-i'
BOWL, BOMB, POT, SILK = 1791, 1907, 301, 950
HAMMER, NAIL, PLANK, SHIELD = 2347, 1539, 960, 1540
LAW, AIR, LOG, BAR, CLAY, SOFT, IRON, COAL, FOOD = 563, 556, 1511, 2353, 434, 1761, 440, 453, 379
CHEESE, GLOVES, MIND, SHORTBOW, BRONZE_ARROW = 1985, 1059, 558, 841, 882
WITCH, MUDFOOT = 'witchs-house', 'mudfoots-big-adventure'
WITCH_FORMS = ('skavid', 'spider', 'bear', 'wolf')
MUDFOOT_OUTLAWS = ('outlaw-ranger', 'outlaw-mage', 'outlaw-warrior')
KIT = {BOWL: 1, BOMB: 1, POT: 1, SILK: 1}
TIERS = ('rat', 'ghost', 'skeleton', 'zombie', 'melzar', 'demon')
SHOP = {'buy-mindbomb': (BOMB, 3), 'buy-pot': (POT, 20),
        'buy-silk-varrock': (SILK, 30), 'buy-hammer': (HAMMER, 1), 'buy-nails': (NAIL, 3)}
# Each background quest requires a synthetic fixture certificate for its external gameplay.
# Its fixed award is sourced separately. No quest may award twice.
QP = {'dorics-quest':1, 'cooks-assistant': 1, 'sheep-shearer': 1, 'romeo-and-juliet': 5,
      'ernest-the-chicken': 4, 'goblin-diplomacy': 5, 'the-restless-ghost': 1,
      'pirates-treasure': 2, 'rune-mysteries': 1, 'prince-ali-rescue': 3,
      'misthalin-mystery': 1, 'x-marks-the-spot': 1, 'demon-slayer': 3,
      'vampyre-slayer':3,'black-knights-fortress':3,'witchs-potion':1,
      'below-ice-mountain':1,'the-corsair-curse':2,'the-knights-sword':1,
      'druidic-ritual':4,'monks-friend':1,'hazeel-cult':1,WITCH:4,MUDFOOT:1}
MEMBER_QUESTS = {'druidic-ritual','monks-friend','hazeel-cult',WITCH}
EXTRA_QP = {'black-knights-fortress':12,'below-ice-mountain':16}
QUEST_XP = {'dorics-quest':{'mining':1300},'cooks-assistant': {'cooking': 300}, 'the-restless-ghost': {'prayer': 1125},
            'witchs-potion': {'magic': 325}, 'sheep-shearer': {'crafting': 150},
            'vampyre-slayer': {'attack': 4825}, 'misthalin-mystery':{'crafting':600},'the-knights-sword':{'smithing':12725},
            'monks-friend':{'woodcutting':2000},'druidic-ritual':{'herblore':250},
            'hazeel-cult':{'thieving':1500},'imp-catcher':{'magic':875},WITCH:{'hitpoints':6325}}
QUEST_GP = {'dorics-quest':180,'sheep-shearer':60,'prince-ali-rescue':700,'ernest-the-chicken':300,
            'x-marks-the-spot':200,'black-knights-fortress':2500,'pirates-treasure':450,
            'below-ice-mountain':2000,'hazeel-cult':2000,MUDFOOT:500}
ITEMS = {BOWL,BOMB,POT,SILK,HAMMER,NAIL,PLANK,SHIELD,LAW,AIR,LOG,BAR,CLAY,SOFT,IRON,COAL,FOOD,CHEESE,GLOVES,MIND,SHORTBOW,BRONZE_ARROW}


class Blocked(ValueError):
    pass


def need(condition, message):
    if not condition:
        raise Blocked(message)


def xp_at(level):
    return sum(int(i + 300 * 2 ** (i / 7)) for i in range(1, level)) // 4


def draw(seed, channel, attempt):
    key = f'{seed}:{channel}:{attempt}'.encode()
    return int.from_bytes(sha256(key).digest()[:8], 'big') / 2**64


@dataclass
class State:
    seed: int = 0
    membership: bool = False
    member_world: bool = False
    iron: bool = False
    qp: int = 32
    gp: int = 12000
    items: dict = field(default_factory=dict)
    xp2: dict = field(default_factory=dict)  # half-XP units preserve 37.5 XP exactly
    completed: list = field(default_factory=list)
    certified: list = field(default_factory=list)
    flags: list = field(default_factory=list)
    maze: int = 0
    repairs: int = 0
    location: str = 'mainland'
    stronghold: bool = False
    coin_runs: int = 0
    prices: dict = field(default_factory=dict)
    options: dict = field(default_factory=dict)
    attempts: dict = field(default_factory=dict)

    def has(self, flag):
        return flag in self.flags

    def set(self, flag):
        if flag not in self.flags:
            self.flags.append(flag)

    def can_attempt_background(self, quest):
        return quest in self.certified and quest not in self.completed and (
            quest not in MEMBER_QUESTS or self.member_world)

    def level(self, skill, minimum):
        return self.xp2.get(skill, 0) >= 2 * xp_at(minimum)

    @property
    def done(self):
        return self.has('finished')

    def validate(self):
        need(type(self.seed) is int and type(self.qp) is int and self.qp >= 0, 'bad seed or QP')
        need(all(type(getattr(self, key)) is bool for key in ('membership','member_world','iron','stronghold')),
             'invalid account flags')
        need(not self.member_world or self.membership, 'world exceeds entitlement')
        need(all(type(v) is int and v >= 0 for v in [self.gp,self.coin_runs,*self.items.values(),*self.xp2.values()]),
             'invalid resource quantity')
        need(all(i in ITEMS for i in self.items) and all(i in ITEMS and type(v) is int and v > 0
                                                       for i,v in self.prices.items()), 'unknown item or bad quote')
        need(0 <= self.repairs <= 3 and 0 <= self.maze <= len(TIERS), 'invalid checkpoint')
        need(self.repairs == 0 or self.has('ship-owned'), 'repairs without ship')
        need(self.location in ('mainland','crandor') and
             (self.location != 'crandor' or self.has('sailed')), 'invalid location')
        need(not self.done or self.has('elvarg'), 'finish without kill')
        need(len(self.completed) == len(set(self.completed)), 'duplicate completed quest')


@dataclass(frozen=True)
class Action:
    name: str
    amount: int = 1
    item: int | str = 0


def cash(state, amount, ledger):
    need(state.gp >= amount, f'need {amount} GP, have {state.gp}')
    state.gp -= amount
    ledger['gp'] += amount


def take(state, materials, ledger):
    for item, count in materials.items():
        need(state.items.get(item, 0) >= count, f'need {count} item {item}, have {state.items.get(item, 0)}')
    for item, count in materials.items():
        state.items[item] -= count
        ledger[f'item:{item}'] += count


def add(state, item, count=1):
    state.items[item] = state.items.get(item, 0) + count


def xp(state, skill, half_units):
    state.xp2[skill] = min(400_000_000, state.xp2.get(skill, 0) + half_units)


def progress(state, flag, required=None):
    need(not state.has(flag), f'{flag} already recorded')
    need(required is None or state.has(required), f'needs {required}')
    state.set(flag)


def run(state, actions):
    """Atomic recommendation, except contingent outcomes commit their actual effects."""
    candidate, ledger = deepcopy(state), Counter()
    receipts = []
    steps = []
    for action in actions:
        if action.name == 'background-quest' and action.item in (WITCH,MUDFOOT):
            steps.extend(background_steps(candidate,action.item))
        else:
            steps.append(action)
    try:
        for action in steps:
            before = asdict(candidate)
            outcome = apply(candidate, action, ledger)
            candidate.validate()
            receipts.append({'action': asdict(action), 'outcome': outcome,
                             'changes': changes(before, asdict(candidate))})
            if outcome == 'setback':
                return candidate, outcome, dict(ledger), receipts
    except Blocked as exc:
        return state, 'blocked', {}, [{'reason': str(exc), 'rolled_back': receipts,
                                        'action': asdict(action)}]
    return candidate, 'applied', dict(ledger), receipts


def background_steps(s, q):
    if q == WITCH:
        names = ['witch-prepare','witch-open-garden',*WITCH_FORMS,'witch-return-ball']
    else:
        names = ['mudfoot-start',*MUDFOOT_OUTLAWS,'mudfoot-report']
    return [Action(name) for name in names if not s.has(name)] + [Action('background-turn-in',item=q)]


def apply_background_stage(s, name, cost):
    witch = name.startswith('witch-') or name in WITCH_FORMS
    quest = WITCH if witch else MUDFOOT
    need(s.can_attempt_background(quest),'background quest completion unavailable in fixture or current world')
    if name == 'witch-prepare':
        if s.items.get(CHEESE,0) == 0:
            add(s,CHEESE)  # Certified independent collection from the Draynor spawn.
        if s.items.get(GLOVES,0) == 0:
            add(s,GLOVES)  # Certified search of the basement crates.
        progress(s,name)
    elif name == 'witch-open-garden':
        need(s.items.get(GLOVES,0)>0,'need suitable gloves to reach the magnet')
        take(s,{CHEESE:1},cost)
        progress(s,name,'witch-prepare')
    elif name in WITCH_FORMS:
        previous = ('witch-open-garden',*WITCH_FORMS)[WITCH_FORMS.index(name)]
        progress(s,name,previous)
        if name == WITCH_FORMS[-1]:
            attempt = s.attempts.get(quest,0)
            s.attempts[quest] = attempt+1
            if attempt < s.options.get('witch_setbacks',0):
                s.flags = [flag for flag in s.flags if flag not in WITCH_FORMS]
                return 'setback'
    elif name == 'witch-return-ball':
        progress(s,name,WITCH_FORMS[-1])
    elif name == 'mudfoot-start':
        progress(s,name)
    elif name == 'outlaw-ranger':
        progress(s,name,'mudfoot-start')
        add(s,SHORTBOW)
        add(s,BRONZE_ARROW,80)
        s.options['ranged'] = True
    elif name == 'outlaw-mage':
        progress(s,name,'outlaw-ranger')
        add(s,AIR,80)
        add(s,MIND,80)
    elif name == 'outlaw-warrior':
        need(s.items.get(SHORTBOW,0)>0 and s.items.get(BRONZE_ARROW,0)>0,
             'fixture warrior route requires the recovered ranged equipment')
        progress(s,name,'outlaw-mage')
        # The fixture prescribes one unrecovered arrow, not an OSRS drop or combat rate.
        take(s,{BRONZE_ARROW:1},cost)
    else:
        progress(s,name,'outlaw-warrior')
    return 'applied'


def changes(before, after):
    return {k: [v, after[k]] for k,v in before.items() if v != after[k]}


def apply(s, a, cost):
    name, n, item = a.name, a.amount, a.item
    need(type(n) is int and 1 <= n <= 100, 'quantity outside lab bounds')
    if name in SHOP:
        resource, price = SHOP[name]
        need(name != 'buy-nails' or s.member_world, 'nail shop requires a members world')
        need(name != 'buy-nails' or s.options.get('sawmill_stock', 1000) >= n,
             'sawmill stock insufficient')
        cash(s, n * price, cost)
        add(s, resource, n)
        if name == 'buy-nails' and 'sawmill_stock' in s.options:
            s.options['sawmill_stock'] -= n
    elif name == 'market':
        need(not s.iron and not s.options.get('avoid_market'), 'Grand Exchange unavailable')
        need(item in s.prices, 'no purchase offer for item')
        cash(s, n * s.prices[item], cost)
        add(s, item, n)
    elif name == 'buy-silk-alkharid':
        toll = 10 if not s.options.get('desert_side') and 'prince-ali-rescue' not in s.completed else 0
        cash(s, 3 * n + toll, cost)
        add(s, SILK, n)
        s.options['desert_side'] = True
    elif name == 'steal-silk':
        need(s.member_world and s.level('thieving', 20), 'silk stall requires members world and 20 Thieving')
        add(s, SILK, n)
    elif name in ('gather-logs','gather-clay','mine-iron','mine-coal'):
        skill, level, tool, resource = {
            'gather-logs': ('woodcutting',1,'axe',LOG), 'gather-clay': ('mining',1,'pickaxe',CLAY),
            'mine-iron': ('mining',15,'pickaxe',IRON), 'mine-coal': ('mining',30,'pickaxe',COAL)
        }[name]
        need(s.level(skill, level) and s.options.get(tool), f'need {level} {skill} and {tool}')
        add(s, resource, n)
    elif name == 'soften-clay':
        need(s.options.get('water'), 'need water container')
        take(s, {CLAY:n}, cost)
        add(s, SOFT, n)
    elif name == 'shape-bowl':
        need(s.level('crafting', 8), 'need 8 Crafting')
        take(s, {SOFT:n}, cost)
        add(s, BOWL, n)
        xp(s, 'crafting', 36*n)
    elif name == 'smelt-steel':
        need(s.level('smithing', 30), 'need 30 Smithing')
        take(s, {IRON:n, COAL:2*n}, cost)
        add(s, BAR, n)
        xp(s, 'smithing', 35*n)
    elif name == 'smith-nails':
        need(s.level('smithing', 34) and s.items.get(HAMMER,0) >= 1,
             'need 34 Smithing and hammer')
        take(s, {BAR:n}, cost)
        add(s, NAIL, 15*n)
        xp(s, 'smithing', 75*n)
    elif name == 'mill-planks':
        if not s.member_world:
            need(s.has('ship-owned') and not s.has('f2p-plank-service') and n <= 9,
                 'F2P sawmill plank service requires owned ship and is available once, up to nine')
            s.set('f2p-plank-service')
        take(s, {LOG:n}, cost)
        cash(s, 100*n, cost)
        add(s, PLANK, n)
    elif name in ('gather-planks-member','gather-planks-wilderness'):
        if name.endswith('member'):
            need(s.member_world, 'plank spawn requires active members world')
        else:
            need(s.options.get('wilderness'), 'player excludes Wilderness')
        add(s, PLANK, n)
    elif name in (*WITCH_FORMS,*MUDFOOT_OUTLAWS,'witch-prepare','witch-open-garden',
                   'witch-return-ball','mudfoot-start','mudfoot-report'):
        return apply_background_stage(s,name,cost)
    elif name in ('background-quest','background-turn-in'):
        q = str(a.item)
        need(q in QP and q in s.certified and q not in s.completed, 'background quest completion unavailable')
        need(q not in MEMBER_QUESTS or s.member_world, 'background quest needs members world')
        need(s.qp >= EXTRA_QP.get(q,0), 'background quest lacks minimum QP')
        need(q != 'the-knights-sword' or s.level('mining',10), 'blurite requires 10 Mining')
        if q == 'dorics-quest':
            # The completion certificate covers an external self-sourced kit, including
            # the 6 clay, 4 copper and 2 iron delivered to Doric.
            need(not s.iron or s.level('mining',15) or s.options.get('dwarf_iron_drop'),
                 'Doric Ironman certificate needs Mining 15 or a self-sourced dwarf drop')
        if q in (WITCH,MUDFOOT):
            need(name == 'background-turn-in' and s.has(
                'witch-return-ball' if q == WITCH else 'mudfoot-report'), 'missing observed quest outcome')
        quest_receipts = s.options.get('background_gp_spend',{})
        if q in quest_receipts:
            debit = quest_receipts[q]
            need(type(debit) is int and debit>=0,'invalid fixture purchase receipt')
            if debit:
                cash(s,debit,cost)
        s.completed.append(q)
        s.qp += QP[q]
        s.gp += QUEST_GP.get(q, 0)
        for skill, amount in QUEST_XP.get(q, {}).items():
            xp(s, skill, amount*2)
    elif name == 'coin-spawn':
        need(s.coin_runs > 0, 'fixture coin-spawn opportunities exhausted')
        s.coin_runs -= 1
        s.gp += s.options.get('coin_yield', 1000)
    elif name == 'claim-stronghold':
        need(s.stronghold and not s.has('stronghold-claimed'), 'cash reward unavailable or already claimed')
        s.set('stronghold-claimed')
        s.gp += 10000
    elif name == 'train':
        skill = str(item)
        target = s.options.get(f'train_{skill}', 0)
        need(target and not s.level(skill,target), f'no further certified {skill} training')
        s.xp2[skill] = 2*xp_at(target)
    elif name == 'guildmaster-start':
        need(s.qp >= 32, 'Champions’ Guild requires 32 QP')
        progress(s, 'started')
    elif name == 'oziach-brief':
        progress(s, 'oziach', 'started')
    elif name == 'guildmaster-brief':
        progress(s, 'briefed', 'oziach')
        s.set('maze-key')
    elif name == 'duke-shield':
        need(s.has('oziach'), 'need Oziach briefing before requesting shield')
        need(s.items.get(SHIELD, 0) == 0, 'shield already held')
        add(s, SHIELD)
    elif name in TIERS:
        need(s.has('maze-key') and s.maze < len(TIERS) and TIERS[s.maze] == name,
             'maze key/order prerequisite not met')
        need(s.options.get('maze_capable', True), 'maze encounter unavailable in fixture')
        s.maze += 1
    elif name == 'maze-chest':
        need(s.maze == len(TIERS), 'maze encounters remain')
        progress(s, 'melzar')
    elif name == 'ask-oracle':
        progress(s, 'oracle', 'briefed')
    elif name == 'oracle-door':
        need(s.has('oracle'), 'Oracle riddle unavailable')
        progress(s, 'door')
        take(s, KIT, cost)
    elif name == 'oracle-chest':
        progress(s, 'thalzar', 'door')
    elif name in ('pay-wormbrain','telegrab-lozar'):
        need(s.has('briefed'), 'Lozar clue unavailable')
        progress(s, 'lozar')
        if name == 'pay-wormbrain':
            cash(s, 10000, cost)
        else:
            need((s.level('magic',33) or s.options.get('boosted_magic',0) >= 33)
                 and s.options.get('ranged'), 'need effective Magic 33 and ranged/magic attack')
            need(s.options.get('standard_spellbook', True), 'Telekinetic Grab requires standard spellbook')
            take(s, {LAW:1} if s.options.get('air_staff') else {LAW:1,AIR:1}, cost)
            xp(s, 'magic', 86)
    elif name == 'buy-ship':
        progress(s, 'ship-owned', 'briefed')
        cash(s, 2000, cost)
    elif name == 'repair':
        need(s.has('ship-owned') and s.repairs < 3 and s.items.get(HAMMER,0) >= 1,
             'need damaged owned ship and hammer')
        take(s, {PLANK:1,NAIL:30}, cost)
        s.repairs += 1
    elif name == 'assemble-map':
        need(all(s.has(p) for p in ('melzar','thalzar','lozar')), 'missing map piece')
        progress(s, 'map')
    elif name == 'hire-ned':
        progress(s, 'ned', 'map')
    elif name == 'sail':
        need(s.location == 'mainland' and s.has('ned') and s.repairs == 3,
             'need captain, mainland, and fully repaired ship')
        s.set('sailed')
        s.location, s.repairs = 'crandor', 0
    elif name == 'leave-island':
        need(s.location == 'crandor', 'already on mainland')
        s.location = 'mainland'
    elif name == 'open-wall':
        need(s.location == 'crandor', 'must approach the secret wall from Crandor')
        progress(s, 'wall')
    elif name == 'return-via-wall':
        need(s.location == 'mainland' and s.has('wall'), 'shortcut not unlocked')
        s.location = 'crandor'
    elif name == 'fight-elvarg':
        need(s.location == 'crandor' and not s.has('elvarg'), 'Elvarg encounter unavailable')
        need(s.options.get('fight_capable', True), 'character cannot execute fixture fight')
        # Fight disposition and food are synthetic challenge controls, never game gates or odds.
        attempt = s.attempts.get(name,0)
        s.attempts[name] = attempt+1
        used = min(s.items.get(FOOD,0), s.options.get('fight_food',0))
        if used:
            take(s, {FOOD:used}, cost)
        rate = s.options.get('fight_success', 1.0)
        if attempt < s.options.get('forced_failures',0) or draw(s.seed,name,attempt) >= rate:
            s.location = 'mainland'
            return 'setback'
        s.set('elvarg')
    elif name == 'oziach-report':
        progress(s, 'finished', 'elvarg')
        s.location = 'mainland'
        s.qp += 2
        xp(s, 'strength', 37300)
        xp(s, 'defence', 37300)
        s.set('wall')
    else:
        raise Blocked(f'unknown world action {name}')
    return 'applied'
