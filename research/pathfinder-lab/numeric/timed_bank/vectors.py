"""Public semantic and wire-design fixtures. No candidate transport is loaded."""
from copy import deepcopy
from dataclasses import asdict
import json

from oracle import Contents, Fact, TimedBank
from reference import CAP

TIME = '2026-11-24T12:30:45Z'
HOST = 'ACCEPTED_HOST_CAPTURE'
RESTORE = 'SAME_ACCOUNT_STORE_RESTORE'

CONFIRMED = 'CONFIRMED_REACHABLE'
CONDITIONAL = 'CONDITIONAL_REACHABLE'
UNKNOWN = 'UNKNOWN_COVERAGE'


def contents(normal=0, oak=0, willow=0, maple=0, tool=0, *, notes=(0, 0, 0, 0, 0), complete=True):
    return Contents((normal, oak, willow, maple, tool), notes, complete)


def capture(stock, *, origin=HOST, at=TIME):
    return TimedBank(stock, at, origin)


def valid(value):
    return Fact('VERIFIED', value)


def projection(max_xp, minimum):
    return (max_xp, minimum)


def semantic():
    """Expected objectives are explicit. None means no projected witness or baseline as indicated."""
    return [
        ('current-only', dict(target=80, xp=valid(0), inventory=contents(2, tool=1)),
         ('INCOMPLETE', CONFIRMED, 'CURRENT', projection(80, 2), projection(80, 2))),
        ('same-form-history-larger', dict(target=120, xp=valid(0), inventory=contents(1, tool=1),
                                         bank=capture(contents(3))),
         ('INCOMPLETE', CONDITIONAL, 'CURRENT', projection(40, None), projection(120, 3))),
        ('same-form-current-larger', dict(target=160, xp=valid(0), inventory=contents(3, tool=1),
                                         bank=capture(contents(1))),
         ('INCOMPLETE', UNKNOWN, 'CURRENT', projection(120, None), projection(120, None))),
        ('same-form-identical', dict(target=160, xp=valid(0), inventory=contents(2, tool=1),
                                    bank=capture(contents(2), origin=RESTORE)),
         ('INCOMPLETE', UNKNOWN, 'CURRENT', projection(80, None), projection(80, None))),
        ('mixed-notes-in-current', dict(target=120, xp=valid(0),
                                        inventory=contents(1, tool=1, notes=(2, 0, 0, 0, 0)),
                                        bank=capture(contents(3))),
         ('INCOMPLETE', UNKNOWN, 'CURRENT', projection(40, None), projection(40, None))),
        ('mixed-notes-in-history', dict(target=120, xp=valid(0), inventory=contents(1, tool=1),
                                        bank=capture(contents(3, notes=(2, 0, 0, 0, 0)))),
         ('INCOMPLETE', UNKNOWN, 'CURRENT', projection(40, None), projection(40, None))),
        ('mixed-noted-only-current', dict(target=80, xp=valid(0),
                                          inventory=contents(tool=1, notes=(2, 0, 0, 0, 0)),
                                          bank=capture(contents(3))),
         ('INCOMPLETE', UNKNOWN, 'CURRENT', projection(0, None), projection(0, None))),
        ('mixed-noted-only-history', dict(target=80, xp=valid(0), inventory=contents(1, tool=1),
                                          bank=capture(contents(notes=(2, 0, 0, 0, 0)))),
         ('INCOMPLETE', UNKNOWN, 'CURRENT', projection(40, None), projection(40, None))),
        ('mixed-allows-unrelated-tier', dict(target=2511, xp=valid(2411),
                                            inventory=contents(1, tool=1, notes=(1, 0, 0, 0, 0)),
                                            bank=capture(contents(2, 1))),
         ('INCOMPLETE', CONDITIONAL, 'CURRENT', projection(2451, None), projection(2511, 2))),
        ('nonoverlap-notes-only', dict(target=40, xp=valid(0), inventory=contents(tool=1),
                                       bank=capture(contents(notes=(2, 0, 0, 0, 0)))),
         ('INCOMPLETE', UNKNOWN, 'CURRENT', projection(0, None), projection(0, None))),
        ('history-only-tool', dict(target=80, xp=valid(0), inventory=contents(2),
                                   bank=capture(contents(tool=1), origin=RESTORE)),
         ('INCOMPLETE', CONDITIONAL, 'HISTORICAL_ONLY', projection(80, 2), projection(80, 2))),
        ('noted-only-tool', dict(target=80, xp=valid(0), inventory=contents(2, notes=(0, 0, 0, 0, 1))),
         ('INCOMPLETE', UNKNOWN, 'UNKNOWN', projection(80, 2), projection(80, 2))),
        ('history-tool-and-fuel-without-inventory', dict(target=80, xp=valid(0),
                                                         bank=capture(contents(2, tool=1))),
         ('INCOMPLETE', CONDITIONAL, 'HISTORICAL_ONLY', projection(0, None), projection(80, 2))),
        ('current-tool-no-fuel-history', dict(target=80, xp=valid(0), inventory=contents(tool=1),
                                             bank=capture(contents())),
         ('INCOMPLETE', UNKNOWN, 'CURRENT', projection(0, None), projection(0, None))),
        ('partial-inventory-positive', dict(target=80, xp=valid(0),
                                            inventory=contents(2, tool=1, complete=False)),
         ('INCOMPLETE', CONFIRMED, 'CURRENT', projection(80, 2), projection(80, 2))),
        ('partial-history-positive', dict(target=80, xp=valid(0), inventory=contents(tool=1),
                                          bank=capture(contents(2, complete=False))),
         ('INCOMPLETE', CONDITIONAL, 'CURRENT', projection(0, None), projection(80, 2))),
        ('partial-history-insufficient', dict(target=120, xp=valid(0), inventory=contents(tool=1),
                                              bank=capture(contents(2, complete=False))),
         ('INCOMPLETE', UNKNOWN, 'CURRENT', projection(0, None), projection(80, None))),
        ('no-coverage-at-all', dict(target=80, xp=valid(0)),
         ('INCOMPLETE', UNKNOWN, 'UNKNOWN', projection(0, None), projection(0, None))),
        ('same-kind-xp-completion', dict(target=80, xp=valid(80), bank=capture(contents(1))),
         ('COMPLETE', 'OBSERVED_COMPLETE', 'UNKNOWN', projection(80, 0), projection(120, 0))),
        ('same-kind-level-completion', dict(target=15, level_goal=True, level=valid(15)),
         ('COMPLETE', 'OBSERVED_COMPLETE', 'UNKNOWN', projection(2411, 0), projection(2411, 0))),
        ('level-observation-shows-incomplete', dict(target=15, level_goal=True, xp=valid(2371),
                                                   level=valid(14), inventory=contents(1, tool=1)),
         ('INCOMPLETE', CONFIRMED, 'CURRENT', projection(2411, 1), projection(2411, 1))),
        ('cross-kind-cap', dict(target=99, level_goal=True, xp=valid(CAP), inventory=contents(1, tool=1)),
         ('UNRESOLVED', CONFIRMED, 'CURRENT', projection(CAP, 0), projection(CAP, 0))),
        ('cross-kind-level-floor', dict(target=2411, level=valid(15), inventory=contents(tool=1)),
         ('UNRESOLVED', CONFIRMED, 'CURRENT', projection(2411, 0), projection(2411, 0))),
        ('partial-xp-is-not-completion', dict(target=80, xp=Fact('PARTIAL', 80), inventory=contents(tool=1)),
         ('UNRESOLVED', CONFIRMED, 'CURRENT', projection(80, 0), projection(80, 0))),
        ('stale-xp-no-baseline', dict(target=80, xp=Fact('STALE', 80), bank=capture(contents(2, tool=1))),
         ('UNRESOLVED', 'UNKNOWN_PROGRESS', 'HISTORICAL_ONLY', None, None)),
        ('contradiction-precedes-projection', dict(target=15, level_goal=True, xp=valid(0), level=valid(15),
                                                  inventory=contents(2, tool=1)),
         ('CONFLICT', 'CONFLICT', 'CURRENT', None, None)),
        ('partial-lower-bound-conflicts', dict(target=15, level_goal=True, xp=Fact('PARTIAL', 2411),
                                              level=valid(14), bank=capture(contents(2, tool=1))),
         ('CONFLICT', 'CONFLICT', 'HISTORICAL_ONLY', None, None)),
        ('near-cap-history', dict(target=CAP, xp=valid(CAP - 1), inventory=contents(tool=1),
                                  bank=capture(contents(maple=2))),
         ('INCOMPLETE', CONDITIONAL, 'CURRENT', projection(CAP - 1, None), projection(CAP, 1))),
        ('gated-history', dict(target=80, xp=valid(0), inventory=contents(tool=1), bank=capture(contents(oak=2))),
         ('INCOMPLETE', UNKNOWN, 'CURRENT', projection(0, None), projection(0, None))),
    ]


def design_request():
    return {
        'schema': 'pathfinder.numeric/2', 'type': 'NUMERIC_PLAN_REQUEST', 'requestId': 'design-test',
        'xpPrecision': 'UNKNOWN', 'goal': {'skill': 'firemaking', 'xpClientAtLeast': 80},
        'account': {'schema': 'pathfinder.engine.account/3', 'authority': 'independent-lab',
                    'account': 'timed-bank-synthetic', 'epoch': 1, 'revision': 5,
                    'skills': {'firemaking': {'xpObserved': {'status': 'VERIFIED', 'value': 0}}},
                    'containers': {
                        'inventory': {'scope': 'CURRENT', 'coverage': 'COMPLETE',
                                      'items': {'item:590': {'unnoted': 1}}},
                        'bank': {'scope': 'HISTORICAL', 'coverage': 'PARTIAL', 'items': {'item:1511': {'unnoted': 2}},
                                 'provenance': {'kind': 'TIMED_BANK_CAPTURE', 'capturedAtUtc': TIME, 'origin': HOST}}}},
    }


def wire():
    """Design-level requests; gate asserts policy outcome, not an implementation's error enum."""
    c = ('account', 'containers')
    b, i = (*c, 'bank'), (*c, 'inventory')
    p = (*b, 'provenance')
    source = design_request()
    rows = [('qualified-host-capture', 'ADMIT', source)]
    for label, disposition, path, value, remove in [
        ('qualified-restore', 'ADMIT', (*p, 'origin'), RESTORE, False),
        ('fractional-utc', 'ADMIT', (*p, 'capturedAtUtc'), '2026-11-24T12:30:45.123Z', False),
        ('bank-omitted', 'ADMIT', b, None, True),
        ('inventory-omitted', 'ADMIT', i, None, True),
        ('wrong-account-version', 'REFUSE', ('account', 'schema'), 'pathfinder.engine.account/2', False),
        ('wrong-request-version', 'REFUSE', ('schema',), 'pathfinder.numeric/1', False),
        ('current-bank', 'REFUSE', (*b, 'scope'), 'CURRENT', False),
        ('historical-inventory', 'REFUSE', (*i, 'scope'), 'HISTORICAL', False),
        ('additional-container', 'REFUSE', (*c, 'extra'), source['account']['containers']['bank'], False),
        ('unknown-coverage', 'REFUSE', (*b, 'coverage'), 'UNKNOWN', False),
        ('missing-bank-coverage', 'REFUSE', (*b, 'coverage'), None, True),
        ('unknown-origin', 'REFUSE', (*p, 'origin'), 'UNTRUSTED', False),
        ('origin-missing', 'REFUSE', (*p, 'origin'), None, True),
        ('capture-time-missing', 'REFUSE', (*p, 'capturedAtUtc'), None, True),
        ('capture-time-number', 'REFUSE', (*p, 'capturedAtUtc'), 123, False),
        ('capture-time-local', 'REFUSE', (*p, 'capturedAtUtc'), '2026-11-24T12:30:45', False),
        ('capture-time-invalid-date', 'REFUSE', (*p, 'capturedAtUtc'), '2026-02-30T12:30:45Z', False),
        ('capture-time-empty', 'REFUSE', (*p, 'capturedAtUtc'), '', False),
        ('capture-time-nonzero-offset', 'REFUSE', (*p, 'capturedAtUtc'), '2026-11-24T04:30:45-08:00', False),
        ('capture-time-zero-offset', 'REVIEW', (*p, 'capturedAtUtc'), '2026-11-24T12:30:45+00:00', False),
        ('claim-time-future', 'HOST_ONLY', (*p, 'capturedAtUtc'), '2099-01-01T01:00:00Z', False),
        ('provenance-missing', 'REFUSE', p, None, True),
        ('wrong-provenance-kind', 'REFUSE', (*p, 'kind'), 'REVISION', False),
        ('extra-provenance-field', 'REFUSE', (*p, 'clock'), 'client', False),
        ('historical-revision', 'REFUSE', (*b, 'capturedRevision'), 2, False),
        ('inventory-contains-provenance', 'REFUSE', (*i, 'provenance'),
         source['account']['containers']['bank']['provenance'], False),
        ('extra-bank-field', 'REFUSE', (*b, 'time'), TIME, False),
        ('extra-quantity-field', 'REFUSE', (*b, 'items', 'item:1511', 'tracked'), 1, False),
        ('negative-unnoted', 'REFUSE', (*b, 'items', 'item:1511', 'unnoted'), -1, False),
        ('extra-account-field', 'REFUSE', ('account', 'scene'), 'bank', False),
    ]:
        row = deepcopy(source)
        current = row
        for field in path[:-1]:
            current = current[field]
        if remove:
            del current[path[-1]]
        else:
            current[path[-1]] = deepcopy(value)
        row['requestId'] = label
        rows.append((label, disposition, row))
    return rows


def large():
    """Closed-form normal-log cases from the design, outside the ten-log oracle bound."""
    return [
        ('historical-80', contents(tool=1), capture(contents(80)), 1600, (0, 3200, None, 40)),
        ('withdrawal-30-of-80', contents(30, tool=1), capture(contents(80)), 1600,
         (1200, 3200, None, 40)),
        ('selected-partial-20', contents(tool=1),
         capture(contents(20, complete=False), at='2026-11-24T12:35:45Z'), 1600,
         (0, 800, None, None)),
        ('selected-retained-80', contents(tool=1), capture(contents(80)), 1600, (0, 3200, None, 40)),
    ]


def bundle():
    return {'version': 'pf-l09-prep/1',
            'semantic': [{'id': name,
                          'input': {key: asdict(value) if isinstance(value, (Fact, Contents, TimedBank)) else value
                                    for key, value in args.items()}, 'expected': expected}
                         for name, args, expected in semantic()],
            'large': [{'id': name, 'inventory': asdict(inventory), 'bank': asdict(bank),
                       'target': target, 'expected': expected}
                      for name, inventory, bank, target, expected in large()],
            'wire': [{'id': name, 'disposition': disposition, 'request': body}
                     for name, disposition, body in wire()]}


if __name__ == '__main__':
    print(json.dumps(bundle(), sort_keys=True, indent=2))
