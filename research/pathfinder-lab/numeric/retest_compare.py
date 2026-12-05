"""Pair the frozen PF-L07 reports with a fresh corrective candidate run."""
import argparse
from collections import Counter
from hashlib import sha256
import json
from pathlib import Path

ORIGINAL_SHA = '452b120e5fecc3f607f2d79dc44ff4bd87e09fb9f1877a5741ecc774a25c3d35'
CLASSIFICATION_FIELDS = {'unusedStock', 'unusableStock'}
CAP_FAILURES = {'confirmed_locked_stock', 'conditional_locked_stock'}


def compare_grid(root):
    original_trace = root / 'original-grid/grid.jsonl'
    candidate_trace = root / 'candidate-grid/grid.jsonl'
    if sha256(original_trace.read_bytes()).hexdigest() != ORIGINAL_SHA:
        raise ValueError('original scored trace failed its PF-L07 digest pin')
    counts = Counter()
    with original_trace.open() as baseline, candidate_trace.open() as candidate:
        for before, after in zip(map(json.loads, baseline), map(json.loads, candidate), strict=True):
            for field in ('case', 'input', 'expected'):
                if before[field] != after[field]:
                    raise ValueError(f'paired {field} differs for {before["case"]}')
            old_pass, new_pass = not before['failures'], not after['failures']
            counts['cases'] += 1
            counts['original_pass'] += old_pass
            counts['candidate_pass'] += new_pass
            counts['regressions'] += old_pass and not new_pass
            if set(before['failures']) == CAP_FAILURES:
                counts['original_cap_cases'] += 1
                counts['repaired_cap_cases'] += new_pass
            old, new = (row['actual'].get('projection', {}) for row in (before, after))
            for tier in ('confirmed', 'conditional'):
                if tier in old and tier in new:
                    a, b = ({k: v for k, v in source[tier].items() if k not in CLASSIFICATION_FIELDS}
                            for source in (old, new))
                    counts['unchanged_projection_paths'] += a == b
    if counts['cases'] != 3291:
        raise ValueError('matched grid is incomplete')
    print(dict(counts))
    for path in (original_trace, candidate_trace):
        print(path.relative_to(root), sha256(path.read_bytes()).hexdigest())


def compare_directed(root):
    before, after = (json.loads((root / f'{arm}-directed.json').read_text())
                     for arm in ('original', 'candidate'))
    original, candidate = before['probes'], after['probes']
    if len(original) != 44 or len(candidate) != 44:
        raise ValueError('directed suite is incomplete')
    repaired, regressions = [], []
    for old, new in zip(original, candidate, strict=True):
        if old['case'] != new['case'] or old['input'] != new['input']:
            raise ValueError(f'directed test changed for {old["case"]}')
        if not old['pass'] and new['pass']:
            repaired.append(old['case'])
        if old['pass'] and not new['pass']:
            regressions.append(old['case'])
    print('directed', len(candidate), sum(r['pass'] for r in original), sum(r['pass'] for r in candidate),
          'repaired', repaired, 'regressions', regressions)
    print('candidate determinism', after['deterministic'])
    print('candidate legacy', after['legacy'])
    for row in candidate:
        if row['case'].startswith('large'):
            plan = row['actual'].get('projection', {}).get('confirmed', {})
            print(row['case'], row['pass'], plan.get('burns'), len(plan.get('groups', [])), round(row['seconds'], 3))


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('root', type=Path, help='directory containing original and candidate reports')
    args = parser.parse_args()
    compare_grid(args.root)
    compare_directed(args.root)
