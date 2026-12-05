"""Score pinned PF-L09 public timed-bank cases without changing the lab oracle."""
import argparse
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime
from hashlib import sha256
import json
from pathlib import Path

from adapter import ITEMS
from mapping import KEYS, SCHEMA, check_response_fence, completion, encode, provenance, quantities, tool
from oracle import combine, evaluate
from package_audit import invoke
from reference import GATES, THRESHOLDS, base_level
from score import replay
from vectors import bundle, design_request, large, semantic, valid, wire

BUNDLE_SHA = '3bc7475b917a2497ccd700d5a50bb8925ecfd47f86c94aa1ad33050469041535'


def prepare():
    for name, arguments, expected in semantic():
        model = evaluate(**arguments)
        yield name, arguments, expected, model.stock, model.baseline_xp
    for name, inventory, bank, target, objectives in large():
        current, conditional, current_burns, conditional_burns = objectives
        reach = 'CONDITIONAL_REACHABLE' if conditional_burns is not None else 'UNKNOWN_COVERAGE'
        expected = ('INCOMPLETE', reach, 'CURRENT', (current, current_burns), (conditional, conditional_burns))
        yield name, {'target': target, 'xp': valid(0), 'inventory': inventory, 'bank': bank}, expected, combine(inventory, bank), 0


def instant(value):
    if value.endswith('Z'):
        clock = value[:-1]
    elif value.endswith('+00:00'):
        clock = value[:-6]
    else:
        raise ValueError('capture instant is not expressed in UTC')
    seconds, _, fraction = clock.partition('.')
    if fraction and not (fraction.isascii() and fraction.isdecimal()):
        raise ValueError('capture instant has invalid fractional seconds')
    return datetime.fromisoformat(seconds), fraction.rstrip('0')


def mismatch_list(arguments, expected, stock, baseline, request, response):
    mismatches = []

    def equal(label, actual, value):
        if actual != value:
            mismatches.append({'field': label, 'expected': value, 'actual': actual})

    try:
        check_response_fence(request, response)
        expected_completion, expected_reach, expected_tool, current, conditional = expected
        equal('observed.status', completion(response['observed']['status']), expected_completion)
        equal('reachability', response['reachability'], expected_reach)
        prereq = response['prerequisites']
        equal('reusable-tool identities', [(p['item'], p['role']) for p in prereq], [(KEYS[-1], 'reusable-tool')])
        equal('tool availability', tool(prereq[0]['status']), expected_tool)
        target = arguments['target']
        threshold = THRESHOLDS[target - 1] if arguments.get('level_goal') else target
        equal('goal', response['goal'], dict(request['goal'], thresholdXp=threshold))

        observed = response['stock']
        bank = arguments.get('bank')
        historic = bank.contents.unnoted if bank else (0,) * len(KEYS)
        remaining_history = tuple(0 if omit else amount for omit, amount in zip(stock.excluded_history, historic))
        equal('stock.usableCurrent', observed['usableCurrent'], quantities(stock.current))
        equal('stock.usableHistorical', observed['usableHistorical'], quantities(remaining_history))
        equal('stock.notedOwned', observed['notedOwned'], quantities(stock.current_noted))
        equal('stock.historicalNoted', observed['historicalNoted'], quantities(stock.historical_noted))
        excluded = [{'item': key, 'reason': 'MIXED_FORM_OVERLAP'}
                    for key, omit in zip(KEYS, stock.excluded_history) if omit]
        equal('stock.historicalExcluded', sorted(observed['historicalExcluded'], key=lambda row: row['item']),
              sorted(excluded, key=lambda row: row['item']))
        equal('stock.coverage', observed['coverage'], {
            'inventory': 'UNKNOWN' if stock.inventory_coverage == 'UNKNOWN' else f'CURRENT_{stock.inventory_coverage}',
            'bank': 'UNKNOWN' if stock.bank_coverage == 'UNKNOWN' else f'HISTORICAL_{stock.bank_coverage}'})
        history_source = observed.get('historicalSource')
        if bank:
            expected_source = dict(provenance(bank), container='bank', coverage=stock.bank_coverage)
            if history_source:
                equal('historical instant', instant(history_source['capturedAtUtc']), instant(bank.captured_at_utc))
                equal('historical provenance', {k: v for k, v in history_source.items() if k != 'capturedAtUtc'},
                      {k: v for k, v in expected_source.items() if k != 'capturedAtUtc'})
            else:
                equal('historical provenance', history_source, expected_source)
        else:
            equal('historical provenance', history_source, None)

        projected = response['projection']
        equal('projection.baselineXp', projected.get('baselineXp'), baseline)
        if baseline is None:
            equal('no confirmed projection', projected.get('confirmed'), None)
            equal('no conditional projection', projected.get('conditional'), None)
            return mismatches
        equal('projection.objective', projected['objective'], 'FEWEST_ACTIONS')
        for name, result, supply in (('confirmed', current, stock.current), ('conditional', conditional, stock.conditional)):
            row = projected[name]
            maximum, burns = result
            equal(f'{name}.maximumReachableXpTenths', row['maximumReachableXpTenths'], maximum * 10)
            equal(f'{name}.maximumReachableLevel', row['maximumReachableLevel'], base_level(maximum))
            equal(f'{name}.reachesTarget', row['reachesTarget'], burns is not None)
            end, used = replay(baseline, supply[:-1], row)
            if burns is None:
                equal(f'{name}.shortfall witness maximum', end, maximum)
            else:
                equal(f'{name}.minimum burns', used, burns)
                if end < threshold:
                    mismatches.append({'field': f'{name}.witness below goal', 'expected': threshold, 'actual': end})
            locked = {key: n for key, n, gate in zip(ITEMS, supply, GATES) if n and maximum < gate}
            equal(f'{name}.level-locked stock', row['unusableStock'], locked)

        conditional_row = projected['conditional']
        equal('conditional.basis', conditional_row['basis'], 'CONDITIONAL_ESTIMATE')
        excess = quantities(tuple(b - a for a, b in zip(stock.current, stock.conditional)))
        equal('conditional.historicalUnitsRelied', conditional_row['historicalUnitsRelied'], excess)
        overlap = [item for item, a, b in zip(KEYS, stock.current, remaining_history) if a and b]
        equal('conditional.overlapNotSummed', sorted(conditional_row['overlapNotSummed']), sorted(overlap))
    except (KeyError, IndexError, TypeError, ValueError) as exc:
        mismatches.append({'field': 'response/replay failure', 'actual': str(exc)})
    return mismatches


def body_of(message):
    return json.dumps(message, sort_keys=True, ensure_ascii=False).encode('utf-8')


def compare(args, label, payload):
    isolated = invoke(args.java, args.jar, payload)
    full = invoke(args.java, args.full, payload, 'numeric')
    return {'case': label, 'request': payload.decode('utf-8'), 'stdout': isolated[1].decode('utf-8'),
            'exit': isolated[0], 'matches_full': isolated[:2] == full[:2], 'reply': json.loads(isolated[1])}


def check_wire(args, label, disposition, message):
    record = compare(args, label, body_of(message))
    reply = record['reply']
    expected_type = 'NUMERIC_PLAN_RESPONSE' if disposition == 'ADMIT' else 'ERROR'
    expected_code = None
    if disposition == 'REFUSE':
        expected_code = 'SCHEMA' if label in ('wrong-request-version', 'wrong-account-version') else 'MALFORMED'
    expected_schema = message['schema']
    issues = []
    if (record['exit'], reply.get('schema'), reply.get('type'), reply.get('requestId'), reply.get('code')) != (
            0, expected_schema, expected_type, message['requestId'], expected_code):
        issues.append('wire outcome or identified schema')
    if disposition == 'REFUSE' and ('projection' in reply or reply.get('reachability') == 'OBSERVED_COMPLETE'):
        issues.append('usable response on refused input')
    if disposition == 'ADMIT':
        try:
            check_response_fence(message, reply)
            bank = message['account']['containers'].get('bank')
            src = reply['stock'].get('historicalSource')
            if bank:
                if instant(src['capturedAtUtc']) != instant(bank['provenance']['capturedAtUtc']):
                    issues.append('original instant differs')
            elif src is not None:
                issues.append('historical source without admitted bank')
        except (KeyError, TypeError, ValueError) as exc:
            issues.append(str(exc))
    return dict(record, disposition=disposition, failures=issues)


def report(path, rows):
    with path.open('w', encoding='utf-8') as stream:
        for row in rows:
            stream.write(json.dumps(row, sort_keys=True, default=str) + '\n')
    return {'cases': len(rows), 'passed': sum(not row['failures'] and row['matches_full'] for row in rows),
            'sha256': sha256(path.read_bytes()).hexdigest()}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for flag in ('java', 'jar', 'full', 'examples', 'out'):
        parser.add_argument(f'--{flag}', required=True, type=Path)
    args = parser.parse_args()
    if sha256((json.dumps(bundle(), sort_keys=True, indent=2) + '\n').encode()).hexdigest() != BUNDLE_SHA:
        raise ValueError('public timed-bank vector digest changed')
    args.out.mkdir(parents=True, exist_ok=False)

    def semantic_record(case):
        label, arguments, wanted, stock, baseline = case
        message = encode(label, arguments)
        record = compare(args, label, body_of(message))
        failures = mismatch_list(arguments, wanted, stock, baseline, message, record['reply'])
        return dict(record, expected=wanted, failures=failures)

    with ThreadPoolExecutor(max_workers=6) as pool:
        semantic_summary = report(args.out / 'semantic.jsonl', list(pool.map(semantic_record, prepare())))
        inputs = [(label, disposition, body) for label, disposition, body in wire()
                  if disposition in ('ADMIT', 'REFUSE')]
        wire_summary = report(args.out / 'wire.jsonl',
                              list(pool.map(lambda case: check_wire(args, *case), inputs)))

    label, _, request = next(case for case in wire() if case[1] == 'REVIEW')
    utc = check_wire(args, label, 'ADMIT', request)
    utc_summary = report(args.out / 'zero-offset.jsonl', [utc])

    examples = {}
    for path in sorted(args.examples.glob('*.request.json')):
        raw = path.read_bytes()
        record = compare(args, path.stem, raw)
        expected = path.with_name(path.name.replace('.request.', '.response.')).read_bytes()
        formatted = (json.dumps(record['reply'], indent=1, ensure_ascii=False) + '\n').encode()
        examples[path.name] = record['exit'] == 0 and record['matches_full'] and formatted == expected

    sample = body_of(design_request())
    repeats = [invoke(args.java, args.jar, sample)[:2] for _ in range(3)]
    malformed = {
        'duplicate-key': b'{"schema":"pathfinder.numeric/2","account":{},"account":{}}',
        'truncated-envelope': b'{"schema":"pathfinder.numeric/2",',
    }
    extra = [compare(args, name, raw) for name, raw in malformed.items()]
    precise = design_request()
    precise['requestId'] = 'fractional-utc-nine-digits'
    precise['account']['containers']['bank']['provenance']['capturedAtUtc'] = '2026-11-24T12:30:45.123456789Z'
    precise_result = check_wire(args, precise['requestId'], 'ADMIT', precise)
    extra.append(precise_result)
    (args.out / 'supplemental.json').write_text(json.dumps(extra, indent=2, sort_keys=True) + '\n')
    summary = {'semantic': semantic_summary, 'wire': wire_summary, 'zero_offset': utc_summary,
               'examples': examples, 'deterministic': len(set(repeats)) == 1, 'host_only_unexecuted': 1,
               'nine_digit_precise_instant': not precise_result['failures'] and precise_result['matches_full']}
    (args.out / 'summary.json').write_text(json.dumps(summary, indent=2, sort_keys=True) + '\n')
    print(json.dumps(summary, indent=2, sort_keys=True))


if __name__ == '__main__':
    main()
