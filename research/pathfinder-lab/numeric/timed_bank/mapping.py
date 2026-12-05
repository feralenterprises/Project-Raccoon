"""Lab-owned PF-E05 wire mapping from its pinned addendum and examples."""
from copy import deepcopy

from adapter import ITEMS, METHODS_SHA, TOOL
from vectors import design_request

SCHEMA = 'pathfinder.numeric/2'
ACCOUNT_SCHEMA = 'pathfinder.engine.account/3'
KEYS = (*ITEMS, TOOL)
FENCE = ('authority', 'account', 'epoch', 'revision')


def quantities(counts):
    return {key: n for key, n in zip(KEYS, counts) if n}


def box(stock, scope):
    items = {}
    for item, unnoted, noted in zip(KEYS, stock.unnoted, stock.noted):
        count = {form: n for form, n in (('unnoted', unnoted), ('noted', noted)) if n}
        if count:
            items[item] = count
    return {'scope': scope, 'coverage': 'COMPLETE' if stock.complete else 'PARTIAL', 'items': items}


def provenance(bank):
    return {'kind': 'TIMED_BANK_CAPTURE', 'capturedAtUtc': bank.captured_at_utc, 'origin': bank.origin}


def encode(name, arguments):
    message = deepcopy(design_request())
    message['requestId'] = name
    goal = 'baseLevel' if arguments.get('level_goal') else 'xpClientAtLeast'
    message['goal'] = {'skill': 'firemaking', goal: arguments['target']}
    facts = {}
    for lab_name, wire_name in (('xp', 'xpObserved'), ('level', 'level')):
        if lab_name in arguments:
            fact = arguments[lab_name]
            cell = {'status': fact.status}
            if fact.value is not None:
                cell['value'] = fact.value
            facts[wire_name] = cell
    account = message['account']
    account['skills'] = {'firemaking': facts}
    containers = {}
    inventory, bank = arguments.get('inventory'), arguments.get('bank')
    if inventory is not None:
        containers['inventory'] = box(inventory, 'CURRENT')
    if bank is not None:
        containers['bank'] = dict(box(bank.contents, 'HISTORICAL'), provenance=provenance(bank))
    account['containers'] = containers
    return message


def completion(status):
    return {'COMPLETE': 'COMPLETE', 'NOT_COMPLETE': 'INCOMPLETE', 'CONFLICT': 'CONFLICT',
            'UNKNOWN': 'UNRESOLVED', 'INDETERMINATE': 'UNRESOLVED'}[status]


def tool(status):
    return {'AVAILABLE': 'CURRENT', 'HISTORICAL_ONLY': 'HISTORICAL_ONLY',
            'UNKNOWN': 'UNKNOWN', 'MISSING': 'UNKNOWN', 'NOTED_ONLY': 'UNKNOWN'}[status]


def check_response_fence(request, response):
    if (response['schema'], response['type'], response['requestId']) != (
            SCHEMA, 'NUMERIC_PLAN_RESPONSE', request['requestId']):
        raise ValueError('response schema, type or request identity mismatch')
    if response['fence'] != {key: request['account'][key] for key in FENCE}:
        raise ValueError('response account fence mismatch')
    if response['knowledge']['methodsSha256'] != METHODS_SHA:
        raise ValueError('numeric methods pin mismatch')
