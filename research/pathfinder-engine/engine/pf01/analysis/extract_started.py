"""PF-01 (read-only on frozen inputs): SIM-006 engine-arm turns after START_DS1 and before completion."""
import json, sys, pathlib, hashlib, collections
hist = pathlib.Path(sys.argv[1]); out = pathlib.Path(sys.argv[2])
cases, seen = [], set()
for f in sorted(hist.glob('DS1-*_engine.json')):
    h = json.loads(f.read_text())
    for t in h['trace']:
        st = t['observation']['state']
        if not st['started'] or st.get('finished') or st.get('complete'):
            continue
        req = h['calls'][t['call']]['request']
        key = hashlib.sha256(json.dumps(req, sort_keys=True).encode()).hexdigest()
        cases.append({'case': f"{h['profile']['id']}#t{t['event']['turn']}", 'key': key, 'request': req,
                      'actual_action': t['event']['action'], 'actual_outcome': t['event']['outcome'],
                      'source_file': f.name})
        seen.add(key)
out.write_text(json.dumps(cases, sort_keys=True))
print(len(cases), 'post-start turns;', len(seen), 'distinct requests;',
      len({c['case'].split('#')[0] for c in cases}), 'profiles')
print(collections.Counter(c['actual_action'] for c in cases).most_common(10))
