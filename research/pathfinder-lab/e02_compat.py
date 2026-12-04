"""Map PF-E02 transport actions to the independently modelled world."""
from dataclasses import asdict

import bridge
import world
from world import Action


def observation(state, scenario, revision, masks):
    frame = bridge.observation(state, scenario, revision, masks)
    facts = frame['facts']
    evidence = {
        'stage:ds1:ship-bought': state.has('ship-owned'),
        'stage:ds1:f2p-planks': state.has('f2p-plank-service'),
        'stage:ds1:crandor-wall': state.has('wall'),
        'state:ds1:seaworthy': state.repairs == 3,
        'state:ds1:on-crandor': state.location == 'crandor',
    }
    for key, value in evidence.items():
        if key not in masks:
            facts[key] = bridge.verified(int(value))
    if 'mill' in scenario.get('preferences', ()) and not state.member_world:
        frame['preferences']['choices']['item:plank'] = 'opt:plank-sawmill:f2p'
    return frame


SPLIT = {
    'ds1:buy-ship': 'buy-ship',
    'ds1:ship': 'initial-repair',
    'ds1:repair-again': 'wreck-repair',
    'ds1:captain': 'hire-after-repair',
    'ds1:sail': 'e02-sail',
    'ds1:open-wall': 'open-wall',
    'ds1:return-via-wall': 'return-via-wall',
    'ds1:elvarg': 'fight-elvarg',
    'opt:plank-sawmill:f2p': 'mill-f2p',
}


def translate(step, state):
    action = SPLIT.get(step['id'])
    if action is not None:
        return [Action(action)]
    if step['id'] == 'opt:plank-sawmill' and not state.member_world:
        return [Action('mill-members')]
    return bridge.translate(step, state)


def run(state, actions):
    if len(actions) != 1:
        return world.run(state, actions)
    action = actions[0]
    name = action.name

    def reject(reason):
        return state, 'blocked', {}, [{'reason': reason, 'rolled_back': [], 'action': asdict(action)}]

    if name == 'mill-members':
        return reject('ordinary sawmill plank service requires a members world')
    if name == 'mill-f2p':
        if state.member_world:
            return reject('F2P plank exception requires a free world')
        actions = [Action('mill-planks', 3)]
    elif name in ('initial-repair', 'wreck-repair'):
        if state.location != 'mainland' or state.repairs == 3:
            return reject('repair requires a damaged ship at Port Sarim')
        if state.has('sailed') != (name == 'wreck-repair'):
            return reject('repair offer does not match the ship history')
        actions = [Action('repair')] * (3 - state.repairs)
    elif name == 'hire-after-repair':
        if state.repairs != 3:
            return reject('Ned requires the repaired ship before agreeing to sail')
        actions = bridge.milestones(state, 'ds1:captain')
    if name == 'e02-sail':
        actions = [Action('sail')]
    result, outcome, debits, receipts = world.run(state, actions)
    if name == 'e02-sail' and outcome == 'applied' and state.repairs == 3 and result.repairs == 0:
        # The planner spends seaworthiness explicitly. Observe the crash from the world.
        debits['state:ds1:seaworthy'] = 1
    return result, outcome, debits, receipts
