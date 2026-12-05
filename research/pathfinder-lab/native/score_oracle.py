"""Score qualified PF-L10 adapter plans using the frozen PF-L09 oracle."""
import json
from pathlib import Path
import sys

from evaluate_candidate import mismatch_list
from oracle import evaluate
from vectors import capture, contents, valid

CAPTURE = '2026-12-04T09:00:00.123456789Z'
READ = '2026-12-05T11:59:59Z'
RESTORED = 'SAME_ACCOUNT_STORE_RESTORE'


def cases():
    zero = valid(0)
    two = contents(normal=2, tool=1)
    four = capture(contents(normal=4), at=CAPTURE)
    partial = contents(normal=2, tool=1, complete=False)
    return {
        'max-overlap': dict(target=160, xp=zero, level=valid(1), inventory=two, bank=four),
        'known-mixed': dict(target=160, xp=zero, level=valid(1),
                            inventory=contents(normal=2, tool=1, notes=(1, 0, 0, 0, 0)), bank=four),
        'partial-selected': dict(target=160, xp=zero, level=valid(1), inventory=partial,
                                 bank=capture(contents(normal=1, complete=False), at=READ)),
        'retained-selected': dict(target=160, xp=zero, level=valid(1), inventory=partial,
                                  bank=capture(contents(normal=4), at=CAPTURE, origin=RESTORED)),
        'zero-complete': dict(target=0, xp=zero, level=valid(1)),
        'level-only-xp': dict(target=0, level=valid(1)),
        'contradictory-skill': dict(target=0, xp=zero, level=valid(15)),
        'unknown-preserved': dict(target=160),
    }


def outcome(row, arguments):
    model = evaluate(**arguments)
    expected = (model.completion, model.reachability, model.stock.tool, *(
        (p.maximum_xp, p.fewest_burns) if p is not None else (None, None)
        for p in (model.current, model.conditional)))
    return mismatch_list(arguments, expected, model.stock, model.baseline_xp, row['request'], row['reply'])


def main(path):
    rows = json.loads(path.read_text())
    expected = cases()
    actual = {row['case']: row for row in rows if row['group'] == 'oracle'}
    if set(expected) != set(actual):
        raise ValueError('Independent oracle denominator changed')
    failures = {label: issues for label, args in expected.items()
                if (issues := outcome(actual[label], args))}
    if failures:
        print(json.dumps(failures, indent=2, sort_keys=True))
    print(f'PF-L10 frozen independent oracle: {len(expected) - len(failures)}/{len(expected)}')
    return bool(failures)


if __name__ == '__main__':
    sys.exit(main(Path(sys.argv[1])))
