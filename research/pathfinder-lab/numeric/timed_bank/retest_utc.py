"""Compare PF-L09-R1 traces and UTC spellings without changing the frozen gate."""

import argparse
from copy import deepcopy
from hashlib import sha256
import json
from pathlib import Path
import re
from subprocess import check_output
from zipfile import ZipFile

from evaluate_candidate import check_wire, instant, report


ORIGINAL_TRACES = {
    'semantic.jsonl': 'ed32597d47785208d6c4f97a6616bfef087d9b391566cb5b01ff1f5a98693378',
    'wire.jsonl': 'aad38edce8f2aca0fc1a35924f9c8d5efdaa3ab9bd062de49b8deef7735c300e',
    'zero-offset.jsonl': '71f06f565d6bebadd5932b8a3251760563050de04920783b306b0609b56a3534',
}
OLD_MESSAGE = 'capturedAtUtc must be an ISO-8601 UTC instant ending in Z'
NEW_MESSAGE = OLD_MESSAGE + ' or +00:00'


def require(condition, detail):
    if not condition:
        raise ValueError(detail)


def json_lines(path):
    return [json.loads(line) for line in path.read_text().splitlines()]


def compare_frozen(original, repaired):
    for name, expected in ORIGINAL_TRACES.items():
        require(sha256((original / name).read_bytes()).hexdigest() == expected, f'Original trace changed: {name}')
    require((original / 'semantic.jsonl').read_bytes() == (repaired / 'semantic.jsonl').read_bytes(),
            'Semantic trace changed')
    before = json_lines(original / 'wire.jsonl')
    after = json_lines(repaired / 'wire.jsonl')
    require(len(before) == len(after) == 29, 'Wire case count changed')
    wording = []
    for prior, current in zip(before, after):
        require(current['matches_full'] and not current['failures'], current['case'])
        if prior != current:
            require(prior['reply'].get('message') == OLD_MESSAGE, f'Unexpected wire change: {prior["case"]}')
            prior['reply']['message'] = NEW_MESSAGE
            prior['stdout'] = prior['stdout'].replace(OLD_MESSAGE, NEW_MESSAGE)
            require(prior == current, f'Wire change beyond wording: {prior["case"]}')
            wording.append(prior['case'])

    old_zero, = json_lines(original / 'zero-offset.jsonl')
    new_zero, = json_lines(repaired / 'zero-offset.jsonl')
    require(old_zero['request'] == new_zero['request'], 'Binding UTC request changed')
    require(old_zero['matches_full'] and old_zero['failures'] and old_zero['reply'].get('code') == 'MALFORMED',
            'Original binding failure differs')
    require(new_zero['matches_full'] and not new_zero['failures'], 'Binding UTC admission failed')
    before_extra = json.loads((original / 'supplemental.json').read_text())
    after_extra = json.loads((repaired / 'supplemental.json').read_text())
    require(before_extra == after_extra, 'Original supplemental output changed')
    for row in after_extra[:2]:
        reply = row['reply']
        require(row['matches_full'] and row['exit'] == 0
                and (reply['schema'], reply['type'], reply['code'], reply['requestId']) ==
                ('pathfinder.numeric/1', 'ERROR', 'MALFORMED', None)
                and 'projection' not in reply, f'Raw parser boundary changed: {row["case"]}')
    return json.loads(new_zero['request']), wording


def check_controls(args, binding_request):
    rows = []

    def probe(label, disposition, timestamp):
        request = deepcopy(binding_request)
        request['account']['containers']['bank']['provenance']['capturedAtUtc'] = timestamp
        row = check_wire(args, label, disposition, request)
        rows.append(row)
        return row

    for fraction in ('', '.7', '.123456789'):
        clock = '2026-11-24T12:30:45' + fraction
        replies = []
        for designator in ('Z', '+00:00'):
            timestamp = clock + designator
            row = probe(f'utc:{timestamp}', 'ADMIT', timestamp)
            if row['failures'] or not row['matches_full']:
                continue
            reply = deepcopy(row['reply'])
            observed = reply['stock']['historicalSource'].pop('capturedAtUtc')
            if observed != timestamp or instant(observed) != instant(timestamp):
                row['failures'].append('Original timestamp spelling or precision lost')
            replies.append(reply)
        if len(replies) == 2 and replies[0] != replies[1]:
            rows[-1]['failures'].append('Equivalent UTC spellings changed the response beyond the timestamp')

    for label, timestamp in {
        'positive-offset': '2026-11-24T12:30:45+01:00',
        'negative-offset': '2026-11-24T12:30:45-08:00',
        'negative-zero': '2026-11-24T12:30:45-00:00',
        'local': '2026-11-24T12:30:45',
        'calendar': '2026-02-30T12:30:45+00:00',
        'hour-24': '2026-11-24T24:00:00+00:00',
        'second-60': '2026-11-24T12:30:60+00:00',
        'no-seconds': '2026-11-24T12:30+00:00',
        'empty-fraction': '2026-11-24T12:30:45.+00:00',
        'excess-fraction': '2026-11-24T12:30:45.1234567890+00:00',
        'stacked-offset': '2026-11-24T12:30:45+00:00Z',
    }.items():
        probe(label, 'REFUSE', timestamp)
    return rows


def class_without_line_numbers(javap, jar, entry):
    class_name = entry.removesuffix('.class').replace('/', '.')
    listing = check_output([str(javap), '-p', '-v', '-classpath', str(jar), class_name], text=True)
    return [line for line in listing.splitlines()
            if not re.match(r'^Classfile |^  MD5 checksum |^\s+line \d+: \d+$', line)]


def archive_changes(javap, original, repaired):
    with ZipFile(original) as prior, ZipFile(repaired) as current:
        require(prior.namelist() == current.namelist() and len(prior.namelist()) == 17, 'Archive entries changed')
        changed = {name: [sha256(prior.read(name)).hexdigest(), sha256(current.read(name)).hexdigest()]
                   for name in prior.namelist() if prior.read(name) != current.read(name)}
    require('pf/Numeric.class' in changed, 'Timestamp implementation payload did not change')
    for name in changed.keys() - {'pf/Numeric.class'}:
        require(name.startswith('pf/Numeric$') and name.endswith('.class')
                and class_without_line_numbers(javap, original, name) ==
                class_without_line_numbers(javap, repaired, name), f'Unexpected changed payload: {name}')
    return changed


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for flag in ('java', 'jar', 'full', 'original-traces', 'repaired-traces', 'original-jar', 'out'):
        parser.add_argument(f'--{flag}', required=True, type=Path)
    args = parser.parse_args()
    args.out.mkdir(parents=True, exist_ok=False)
    request, wording = compare_frozen(args.original_traces, args.repaired_traces)
    rows = check_controls(args, request)
    controls = report(args.out / 'utc-controls.jsonl', rows)
    summary = {'controls': controls, 'wording_only': wording,
               'archive_changes': archive_changes(args.java.with_name('javap'), args.original_jar, args.jar)}
    summary_text = json.dumps(summary, indent=2, sort_keys=True) + '\n'
    (args.out / 'summary.json').write_text(summary_text)
    print(summary_text, end='')
    require(controls['passed'] == controls['cases'], 'UTC control failed. See utc-controls.jsonl')


if __name__ == '__main__':
    main()
