"""Extract SIM-006 START_DS1-eligible engine-arm turns (same predicate as analyze.py:156). Read-only."""
import json, sys, pathlib, hashlib
hist = pathlib.Path(sys.argv[1]); out = pathlib.Path(sys.argv[2])
cases = []
for f in sorted(hist.glob('DS1-*_engine.json')):
    h = json.loads(f.read_text())
    for i, t in enumerate(h['trace']):
        if not t['observation']['state']['started'] and t['before']['qp'] >= 32:
            c = h['calls'][t['call']]
            cases.append({'case': f"{h['profile']['id']}#t{t['event']['turn']}", 'profile': h['profile']['id'],
                'member': h['profile']['member'], 'mode': h['profile']['mode'], 'turn': t['event']['turn'],
                'call': t['call'], 'sim006_status': c['plan']['status'], 'sim006_reasons': c['plan']['reasons'],
                'actual_action': t['event']['action'], 'actual_outcome': t['event']['outcome'],
                'request': c['request'], 'source_file': f.name,
                'source_sha256': hashlib.sha256(f.read_bytes()).hexdigest()})
out.write_text(json.dumps(cases, indent=1, sort_keys=True))
print(len(cases), 'cases;', len({c['profile'] for c in cases}), 'profiles;',
      len({json.dumps(c['request'], sort_keys=True) for c in cases}), 'distinct requests')
from collections import Counter
print(Counter(c['sim006_status'] for c in cases)); print(Counter(c['actual_action'] for c in cases).most_common(8))
