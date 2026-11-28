"""One-shot Java 11 plan transport for independent SIM-006 use."""
import argparse
import json
from pathlib import Path
import re
import subprocess


class ContractError(ValueError):
    """A request or response violated the planner transport contract."""


STATES = {
    'COMPLETE', 'READY', 'CHECKPOINT', 'NEEDS_EVIDENCE', 'UNSUPPORTED',
    'SEARCH_BUDGET', 'CONFLICT',
}
KINDS = {'EXACT', 'QUEST', 'ATTEMPT', 'EARN', 'TRAIN'}
FENCE_FIELDS = ('authority', 'account', 'epoch', 'revision')
MAX_BYTES = 2_000_000
ID = re.compile(r'[a-z][a-z0-9:_-]{0,127}\Z')
SHA = re.compile(r'[0-9a-f]{64}\Z')


def require(test, message):
    if not test:
        raise ContractError(message)


def fence_for(snapshot):
    require(isinstance(snapshot, dict), 'expected request object')
    require(snapshot.get('schema') in {'pathfinder.account/1', 'pathfinder.engine.account/1'},
            'unexpected request schema')
    fence = {key: snapshot.get(key) for key in FENCE_FIELDS}
    for field in ('authority', 'account'):
        require(isinstance(fence[field], str) and ID.fullmatch(fence[field]),
                'invalid fence ' + field)
    for field in ('epoch', 'revision'):
        require(type(fence[field]) is int and 0 <= fence[field] <= 10**12,
                'invalid fence ' + field)
    return fence


def validate(plan, fence, goal, catalog_digest):
    require(isinstance(plan, dict) and plan.get('schema') == 'pathfinder.engine.plan/1',
            'unexpected response schema')
    require(plan.get('catalogSha256') == catalog_digest and isinstance(catalog_digest, str)
            and SHA.fullmatch(catalog_digest), 'catalog pin mismatch')
    require(isinstance(goal, str) and ID.fullmatch(goal) and plan.get('goal') == goal, 'goal mismatch')
    echoed = plan.get('fence')
    require(isinstance(echoed, dict) and echoed == fence and
            all(type(echoed[field]) is type(fence[field]) for field in FENCE_FIELDS), 'scope fence mismatch')
    status = plan.get('status')
    require(isinstance(status, str) and status in STATES, 'unknown plan status')
    require(type(plan.get('forecastGoal')) is bool and type(plan.get('capped')) is bool, 'bad plan indicators')
    require(type(plan.get('expansions')) is int and plan['expansions'] >= 0, 'bad search receipt')
    reasons = plan.get('reasons')
    require(isinstance(reasons, list) and all(isinstance(x, str) for x in reasons), 'bad reasons')
    alternatives = plan.get('alternatives')
    require(isinstance(alternatives, dict) and all(isinstance(k, str) and ID.fullmatch(k)
            and isinstance(v, list) and all(isinstance(x, str) and ID.fullmatch(x) for x in v)
            for k,v in alternatives.items()), 'bad candidate methods')
    steps = plan.get('steps')
    require(isinstance(steps, list), 'missing plan steps')
    require(bool(steps) == (status in {'READY', 'CHECKPOINT'}), 'plan status and next step disagree')
    require(plan['forecastGoal'] == (status in {'COMPLETE','READY','CHECKPOINT'}),
            'plan status and forecast disagree')
    for index, step in enumerate(steps):
        require(isinstance(step, dict) and isinstance(step.get('id'), str) and ID.fullmatch(step['id']),
                'malformed step')
        require(isinstance(step.get('kind'), str) and step['kind'] in KINDS, 'invalid step kind')
        require(step.get('status') == ('FORECAST' if index else status), 'invalid step state')
        if not index and status == 'READY':
            require(step['kind'] in {'EXACT','QUEST'}, 'contingent action shown as ready')
        for field in ('requires','spendIfSelected','forecastOnly'):
            amounts = step.get(field)
            require(isinstance(amounts, dict) and all(isinstance(k, str) and ID.fullmatch(k)
                    and type(v) is int and 0 < v <= 2**53-1 for k,v in amounts.items()),
                    'invalid ' + field)
    return plan


def unpack(raw):
    def unique(pairs):
        result = {}
        for key,value in pairs:
            if key in result:
                raise ContractError('duplicate JSON key ' + key)
            result[key] = value
        return result
    try:
        return json.loads(raw, object_pairs_hook=unique)
    except (UnicodeError, json.JSONDecodeError) as exc:
        raise ContractError('malformed JSON') from exc


def plan(jar, snapshot, goal, catalog_digest, java='java', timeout=10):
    fence = fence_for(snapshot)
    require(isinstance(goal, str) and ID.fullmatch(goal), 'invalid goal')
    require(isinstance(catalog_digest, str) and SHA.fullmatch(catalog_digest), 'catalog pin required')
    body = json.dumps(snapshot, allow_nan=False).encode()
    require(len(body) <= MAX_BYTES, 'request exceeds cap')
    try:
        proc = subprocess.run([java, '-jar', str(Path(jar)), 'plan', goal],
                              input=body, capture_output=True, timeout=timeout, check=False)
    except (OSError, subprocess.TimeoutExpired) as exc:
        raise ContractError('planner launch failed or timed out') from exc
    require(proc.returncode == 0, 'planner rejected request: ' + proc.stderr.decode(errors='replace').strip())
    require(len(proc.stdout) <= MAX_BYTES, 'response exceeds cap')
    return validate(unpack(proc.stdout), fence, goal, catalog_digest)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('jar', type=Path)
    parser.add_argument('snapshot', type=Path)
    parser.add_argument('goal')
    parser.add_argument('catalog_sha256')
    parser.add_argument('--java', default='java')
    args = parser.parse_args()
    try:
        result = plan(args.jar, unpack(args.snapshot.read_bytes()), args.goal, args.catalog_sha256, args.java)
    except (ContractError, OSError) as error:
        parser.exit(2, str(error) + '\n')
    print(json.dumps(result))
