"""Audit the pinned v1 hull declarations and real supplemental world receipts."""
from collections import Counter
from copy import deepcopy
import json
import subprocess

from interface_adapter import SCHEMA
from r1_compat import PATCHES, REPAIRS, SEAWORTHY
from r1_interface_adapter import ACTION_MODEL
from world import GOAL, HAMMER, NAIL, PLANK

MATERIALS = {f'item:{PLANK}': 1, f'item:{NAIL}': 30}
SHIP = 'stage:ds1:ship'


def exchange(java, jar, catalog, kind, **fields):
    request = {'schema': SCHEMA, 'type': kind, 'requestId': 'lab-hull-audit', **fields}
    response = json.loads(subprocess.check_output(
        [java, '-XX:-UsePerfData', '-jar', str(jar), 'interface'],
        input=json.dumps(request).encode(), timeout=12))
    if response.get('schema') != SCHEMA or response.get('requestId') != request['requestId']:
        raise ValueError('hull audit response envelope differs')
    pins = response.get('knowledge', {})
    if pins.get('actionModelSha256') != ACTION_MODEL or pins.get('catalogSha256') != catalog:
        raise ValueError('hull audit response knowledge pin differs')
    return response


def observed_repair(turn):
    """Build a protocol receipt only from an actual applied world turn."""
    frame = turn['request']
    before = turn['truth_before']
    previous, current = turn['truth_delta']['repairs']
    actual = current - previous
    consumed = turn['debits']
    rewards = {PATCHES: actual}
    step = turn['reply']['steps'][0]
    if step['id'] == 'ds1:ship' and previous < 3 and current == 3 and 'sailed' not in before['flags']:
        rewards[SHIP] = 1
    balances = {key: before['items'].get(key.removeprefix('item:'), 0) for key in consumed}
    after_items = turn['truth_delta']['items'][1]
    after = {key: after_items.get(key.removeprefix('item:'), 0) for key in consumed}
    balances[PATCHES], after[PATCHES] = previous, current
    if SHIP in rewards:
        balances[SHIP] = frame['facts'][SHIP]['value']
        after[SHIP] = 1
    return {'schema': 'pathfinder.engine.receipt/1', 'source': 'OBSERVED',
            'authority': frame['authority'], 'account': frame['account'], 'epoch': frame['epoch'],
            'baseRevision': frame['revision'], 'actionId': step['id'], 'attemptId': f'hull:{frame["account"]}',
            'outcome': 'SUCCEEDED', 'units': actual, 'consumed': consumed, 'rewards': rewards,
            'observedBefore': balances, 'observedAfter': after}


def audit(java, jar, catalog, rows):
    description = exchange(java, jar, catalog, 'DESCRIBE')
    declarations = {action['id']: action for action in description['actions']}
    batch = {}
    for key in REPAIRS:
        action = declarations[key]
        batch[key] = (action['batch'] is True and action['consumes'] == MATERIALS
                      and action['requires'].get(f'item:{HAMMER}') == 1
                      and action['produces'].get(PATCHES) == 1)
    sail = declarations['ds1:sail']
    batch['ds1:sail'] = sail['batch'] is False and sail['consumes'] == {PATCHES: 3}
    outcomes = {}
    for row in rows.values():
        for turn in row['candidate']['trace']:
            steps = turn.get('reply', {}).get('steps', ())
            if not steps or steps[0]['id'] not in REPAIRS or turn.get('outcome') != 'applied':
                continue
            receipt = observed_repair(turn)
            frame = turn['request']
            decision = exchange(java, jar, catalog, 'OUTCOME_REPORT', account=frame, receipt=receipt)
            wrong = dict(receipt, units=receipt['units'] + 1)
            rejected = exchange(java, jar, catalog, 'OUTCOME_REPORT', account=frame, receipt=wrong)
            unknown = deepcopy(frame)
            unknown['facts'].pop(PATCHES, None)
            withheld = exchange(java, jar, catalog, 'OUTCOME_REPORT', account=unknown, receipt=receipt)
            account = decision.get('account') or {}
            facts = account.get('facts', {})
            observed = receipt['observedAfter']
            advances = (facts.get(PATCHES, {}).get('value') == observed[PATCHES]
                        and account.get('revision') == frame['revision'] + 1)
            balances = decision.get('balances', {})
            materials_match = all(balances.get(key) == {'before': receipt['observedBefore'][key],
                                                       'after': observed[key], 'exact': True}
                                  for key in receipt['consumed'])
            hammer = f'item:{HAMMER}'
            has_hammer = account.get('containers', {}).get('inventory', {}).get('items', {}).get(hammer)
            retained = (has_hammer == frame['containers']['inventory']['items'][hammer]
                        == turn['truth_delta']['items'][1][str(HAMMER)])
            outcomes[row['scenario']] = {
                'receipt': receipt, 'verdict': decision['verdict'], 'reason': decision['reason'],
                'advanced_to_observed_counter': advances, 'materials_match': materials_match, 'hammer_retained': retained,
                'wrong_units': rejected['verdict'], 'unobserved_counter': withheld['verdict'],
            }
    compatibility = {}
    for label, case, value in [('legacy-seaworthy', 'hull-verified-3', 1),
                               ('legacy-damaged', 'hull-verified-2', 0),
                               ('contradictory', 'hull-verified-2', 1)]:
        frame = deepcopy(rows[case]['candidate']['trace'][0]['request'])
        if label != 'contradictory':
            frame['facts'].pop(PATCHES, None)
        frame['facts'][SEAWORTHY] = {'status': 'VERIFIED', 'value': value}
        response = exchange(java, jar, catalog, 'PLAN_REQUEST', account=frame,
                            goal={'mode': 'GOAL', 'id': GOAL})
        compatibility[label] = {'status': response.get('status'), 'observe': response.get('observe'),
                                'offer': (response.get('recommendation') or {}).get('actionId')}
    frame = deepcopy(rows['hull-verified-1']['candidate']['trace'][0]['request'])
    frame['account'] = 'hull-one-patch-short'
    frame['accountType']['value'] = 'MAIN'
    frame['facts']['gp']['value'] = 5000
    frame['containers']['inventory']['items'].update({**MATERIALS, 'item:995': 5000})
    response = exchange(java, jar, catalog, 'PLAN_REQUEST', account=frame, goal={'mode': 'GOAL', 'id': GOAL})
    stock_gains = Counter()
    repair = None
    for step in response['route']:
        if step['actionId'] == 'ds1:ship':
            repair = step['consumes']
            break
        stock_gains.update({key: amount for key, amount in step['produces'].items() if key in MATERIALS})
    short_stock = {'status': response['status'], 'materials_to_acquire': dict(stock_gains),
                   'repair_cost': repair}
    return {'declarations_match': batch, 'repair_receipts': outcomes,
            'compatibility': compatibility, 'one_patch_stock_shortfall': short_stock}
