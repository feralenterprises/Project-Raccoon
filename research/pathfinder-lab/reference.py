"""Scripted independent reference player, positive witnesses and bounded blocker proofs."""
from world import Action, AIR, BAR, EXTRA_QP, BOMB, BOWL, CLAY, COAL, IRON, HAMMER, KIT, LAW, NAIL, PLANK, POT, QP, SHIELD, SILK, SOFT, TIERS

# Constructive route, ahead of candidate runs. Each returned action goes through world.run.
def next_action(s):
    n = lambda item: s.items.get(item,0)
    a = Action
    if s.done:
        return None
    if s.has('elvarg'):
        return a('oziach-report')
    if s.location == 'crandor':
        return a('fight-elvarg') if s.has('wall') else a('open-wall')
    if s.has('sailed') and s.has('wall'):
        return a('return-via-wall')
    if not s.has('started'):
        if s.qp >= 32:
            return a('guildmaster-start')
        available = [q for q in s.certified if s.can_attempt_background(q) and
                     (q != 'dorics-quest' or not s.iron or s.level('mining',15) or s.options.get('dwarf_iron_drop')) and
                     s.gp >= s.options.get('background_gp_spend',{}).get(q,0)
                     and s.qp >= EXTRA_QP.get(q,0)
                     and (q != 'the-knights-sword' or s.level('mining',10))]
        if available:
            return a('background-quest',item=max(available,key=lambda q:QP[q]))
        return None
    if not s.has('oziach'):
        return a('oziach-brief')
    if not s.has('briefed'):
        return a('guildmaster-brief')
    if not n(SHIELD):
        return a('duke-shield')
    remaining_ship = 0 if s.has('ship-owned') else 2000
    if s.gp < remaining_ship:
        return fund(s)
    if not s.has('ship-owned'):
        return a('buy-ship')
    if not s.has('melzar'):
        return a(TIERS[s.maze] if s.maze < len(TIERS) else 'maze-chest')
    if not s.has('thalzar'):
        if not s.has('oracle'):
            return a('ask-oracle')
        if s.has('door'):
            return a('oracle-chest')
        for item in KIT:
            if n(item):
                continue
            if item == BOWL:
                if s.level('crafting',8) and (n(SOFT) or s.options.get('water')):
                    if n(SOFT):
                        return a('shape-bowl')
                    if n(CLAY):
                        return a('soften-clay')
                    if s.options.get('pickaxe'):
                        return a('gather-clay')
                return buy(s, BOWL)
            if item == SILK and s.member_world and s.level('thieving',20):
                return a('steal-silk')
            name, price = {BOMB:('buy-mindbomb',3),POT:('buy-pot',20),SILK:('buy-silk-alkharid',13)}[item]
            return a(name) if s.gp >= price else fund(s)
        return a('oracle-door')
    if not s.has('lozar'):
        if (s.level('magic',33) or s.options.get('boosted_magic',0) >= 33) and s.options.get('ranged') and s.options.get('standard_spellbook', True):
            if n(LAW) and (s.options.get('air_staff') or n(AIR)):
                return a('telegrab-lozar')
            if not s.iron and not s.options.get('avoid_market'):
                item = LAW if not n(LAW) else AIR
                if s.prices.get(item,10001) < 10000:
                    return buy(s,item)
        return a('pay-wormbrain') if s.gp >= 10000 else fund(s)
    if s.repairs < 3:
        planks = 3 - s.repairs - n(PLANK)
        nails = (3 - s.repairs)*30 - n(NAIL)
        if not n(HAMMER):
            return a('buy-hammer') if s.gp else fund(s)
        if planks > 0:
            if s.member_world:
                return a('gather-planks-member',planks)
            if s.options.get('wilderness'):
                return a('gather-planks-wilderness',planks)
            if not s.has('f2p-plank-service') and (n(1511) >= planks or s.options.get('axe')):
                if n(1511) < planks:
                    return a('gather-logs',planks-n(1511))
                return a('mill-planks',planks) if s.gp >= 100*planks else fund(s)
            return buy(s,PLANK,planks)
        if nails > 0:
            bars = (nails+14)//15
            if s.level('smithing',34) and n(BAR):
                return a('smith-nails',min(bars,n(BAR)))
            if s.iron and s.level('smithing',34) and s.level('mining',30) and s.options.get('pickaxe'):
                if n(IRON) < bars:
                    return a('mine-iron',bars-n(IRON))
                if n(COAL) < bars*2:
                    return a('mine-coal',bars*2-n(COAL))
                return a('smelt-steel',bars)
            if s.member_world and s.options.get('sawmill_stock',1000) >= nails:
                return a('buy-nails',nails) if s.gp >= 3*nails else fund(s)
            return buy(s,NAIL,nails)
        return a('repair')
    if not s.has('map'):
        return a('assemble-map')
    if not s.has('ned'):
        return a('hire-ned')
    return a('sail')


def buy(s, item, amount=1):
    if s.iron or s.options.get('avoid_market') or item not in s.prices:
        return None
    return Action('market',amount,item) if s.gp >= s.prices[item]*amount else fund(s)


def fund(s):
    if s.stronghold and not s.has('stronghold-claimed'):
        return Action('claim-stronghold')
    if s.coin_runs:
        return Action('coin-spawn')
    return None


def impossible(s):
    """Explicit upper bounds for this finite world, with no judgment about all of OSRS."""
    if not s.has('started') and s.qp + sum(QP[q] for q in s.certified if q not in s.completed) < 32:
        return 'total accessible certified QP below 32'
    if (not s.has('ship-owned') and not s.has('sailed') and not s.done and s.gp < 2000 and
        not s.coin_runs and not (s.stronghold and not s.has('stronghold-claimed'))
        and set(s.certified) <= set(s.completed)):
        return 'no modeled source can fund mandatory 2000 GP ship purchase'
    if not s.has('melzar') and not s.options.get('maze_capable',True):
        return 'maze attempt permanently disabled by fixture'
    if not s.has('elvarg') and not s.options.get('fight_capable',True):
        return 'Elvarg attempt permanently disabled by fixture'
    return None
