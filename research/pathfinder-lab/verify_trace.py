"""Replay archived recommendations and verify the independent truth and witness traces."""
import argparse
import json
from pathlib import Path

from evaluate import digest, episode, reference_episode
from transport import ContractError


def canonical(data):
    return json.dumps(json.loads(json.dumps(data)),sort_keys=True,separators=(',',':'))


def verify(suite, evidence):
    meta=json.loads((evidence/'manifest.json').read_text())
    if digest(suite)!=meta['scenario_sha256']:
        raise ValueError('scenario pin changed')
    cases=json.loads(suite.read_text())
    rows=[json.loads(line) for line in (evidence/'trace.jsonl').open()]
    if [r['scenario'] for r in rows]!=[c['id'] for c in cases]:
        raise ValueError('scenario identities or order changed')
    for case,row in zip(cases,rows):
        witness=reference_episode(case,meta['limit'])
        if canonical(witness)!=canonical(row['reference']):
            raise ValueError(f'unreproducible reference witness: {case["id"]}')
        replies=iter(t for t in row['candidate']['trace'] if 'request' in t)
        def replay(frame):
            step=next(replies)
            if frame!=step['request']:
                raise ValueError(f'unreproducible observation: {case["id"]}')
            if 'reply' not in step:
                raise ContractError(step['error'])
            return step['reply']

        result,_=episode(case,replay,meta['limit'])
        if next(replies,None) is not None or canonical(result)!=canonical(row['candidate']):
            raise ValueError(f'unreproducible candidate transition: {case["id"]}')
    print(f'OK {evidence.name}: {len(rows)} case traces and independent witnesses replayed exactly')


if __name__=='__main__':
    cli=argparse.ArgumentParser(description=__doc__)
    cli.add_argument('suite',type=Path)
    cli.add_argument('evidence',nargs='+',type=Path)
    args=cli.parse_args()
    for item in args.evidence:
        verify(args.suite,item)
