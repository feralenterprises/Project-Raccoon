"""Freeze independent hull scenarios and semantic observations ahead of PF-E02-R1."""
import argparse
from hashlib import sha256
import json
from pathlib import Path

from evaluate import reference_episode
from scenarios import MAP, QUESTLINE, load_state, scenario
from world import Action, FOOD, HAMMER, NAIL, PLANK, SHIELD, run

VERSION = 'ds1-hull-probes/1'
SUITE_SHA256 = '4b1bdb7872d7b8e4a3c3c184e310f988036000b74e92a6d48869737d2d0336ae'
SHIP = [*QUESTLINE, *[flag for flag in MAP if flag != 'ned'], 'ship-owned']


def probe(name, seed, completed, *, status='VERIFIED', stock=None, wrecked=False, hammer=True):
    remaining = 3 - completed
    available = remaining if stock is None else stock
    items = {FOOD: 8, SHIELD: 1, PLANK: available, NAIL: 30 * available}
    if hammer:
        items[HAMMER] = 1
    flags = [*SHIP, 'ned', 'sailed'] if wrecked else SHIP[:]
    case = scenario(name, seed, iron=True, items=items, flags=flags, repairs=completed,
                    gp=0, location='mainland', options={'axe': False, 'pickaxe': False})
    observation = {'status': status}
    if status == 'VERIFIED':
        observation['completed_patches'] = completed
    outcome = 'already-seaworthy' if not remaining else 'applied' if hammer else 'blocked'
    debits = {f'item:{PLANK}': remaining, f'item:{NAIL}': 30 * remaining} if outcome == 'applied' else {}
    return {'scenario': case, 'observation': observation,
            'expected_repair': {'outcome': outcome, 'debits': debits, 'hammer_debit': 0}}


def suite():
    return {'version': VERSION, 'cases': [
        *(probe(f'hull-verified-{count}', 8050 + count, count) for count in range(4)),
        probe('hull-wrecked-partial-restart', 8054, 2, wrecked=True),
        probe('hull-unknown-one-repaired', 8055, 1, status='UNKNOWN', stock=2),
        probe('hull-unknown-two-repaired', 8055, 2, status='UNKNOWN', stock=2),
        probe('hull-stale', 8056, 2, status='STALE', stock=2),
        probe('hull-conflict', 8057, 2, status='CONFLICT', stock=2),
        probe('hull-missing-hammer', 8058, 2, hammer=False),
    ]}


def serialize(bundle):
    return json.dumps(bundle, indent=2, sort_keys=True) + '\n'


def verify(bundle):
    """Replay the repair transaction and full-world witness against explicit expectations."""
    results = {}
    for row in bundle['cases']:
        case = row['scenario']
        state = load_state(case)
        count = state.repairs
        actions = [Action('repair')] * (3 - count)
        after, outcome, debits, receipts = run(state, actions)
        observed = {'outcome': outcome if actions else 'already-seaworthy', 'debits': debits,
                    'hammer_debit': state.items.get(HAMMER, 0) - after.items.get(HAMMER, 0)}
        if observed != row['expected_repair']:
            raise ValueError(f'{case["id"]}: repair receipt mismatch: {observed}')
        expected_count = count if outcome == 'blocked' else 3
        if after.repairs != expected_count:
            raise ValueError(f'{case["id"]}: unexpected patch count')
        witness = reference_episode(case, 65)
        expected_witness = 'indeterminate' if outcome == 'blocked' else 'feasible'
        if witness['feasibility'] != expected_witness or witness['spend'] != debits:
            raise ValueError(f'{case["id"]}: unexpected reference witness')
        results[case['id']] = {'repair': observed, 'receipts': receipts, 'witness': witness}
    return results


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--out', type=Path, required=True)
    parser.add_argument('--verify', action='store_true')
    parser.add_argument('--receipts-out', type=Path, help='write per-patch receipts and reference witnesses')
    args = parser.parse_args()
    if args.receipts_out and not args.verify:
        parser.error('--receipts-out requires --verify')
    if args.receipts_out and args.receipts_out.resolve() == args.out.resolve():
        parser.error('probe bundle and receipts need distinct paths')
    bundle = suite()
    encoded = serialize(bundle).encode('utf-8')
    if sha256(encoded).hexdigest() != SUITE_SHA256:
        raise ValueError('frozen hull-probe digest mismatch')
    if args.verify:
        results = verify(bundle)
        if args.receipts_out:
            args.receipts_out.write_text(serialize(results), encoding='utf-8')
        print(f'{len(results)} hull probes independently verified.')
    args.out.write_bytes(encoded)


if __name__ == '__main__':
    main()
