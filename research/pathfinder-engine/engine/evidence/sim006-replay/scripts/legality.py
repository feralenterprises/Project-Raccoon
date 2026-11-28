"""Independent legality audit of offered first actions (own evidence reader; no engine code)."""
import json, sys, collections
reqs = {r['key']: r for r in json.load(open('all-requests.json'))}
e2 = {r['key']: r for r in json.load(open('all-engine002.json'))}
e3 = {r['key']: r for r in json.load(open('all-engine003.json'))}
cat = {a['id']: a for a in json.load(open(sys.argv[1]))['actions']}

def lower(req, key):
    if key.startswith('item:'):
        tot = 0
        for c in req.get('containers', {}).values():
            if c.get('coverage') in ('COMPLETE', 'PARTIAL'): tot += c.get('items', {}).get(key, 0)
        return tot
    f = req.get('facts', {}).get(key)
    v = f['value'] if f and f['status'] in ('VERIFIED', 'PARTIAL') else 0
    if key == 'gp': v = max(v, lower(req, 'item:995'))
    return v

def access(req, field):
    x = req.get(field)
    return x['value'] if isinstance(x, dict) and x.get('status') == 'VERIFIED' else 'UNKNOWN'

bad = collections.Counter(); offers = collections.Counter(); changed = collections.Counter(); examples = {}
for k, r3 in e3.items():
    req = reqs[k]['request']; r2 = e2[k]
    if r2['steps']:
        same = r3['steps'] and r3['steps'][0]['id'] == r2['steps'][0]['id'] and r3['status'] == r2['status']
        changed['ENGINE-002 offer preserved' if same else 'ENGINE-002 offer CHANGED'] += 1
        if not same: examples.setdefault('changed', (k[:12], r2['status'], r2['steps'][0]['id'], r3['status'], r3['steps'][0]['id'] if r3['steps'] else None))
    if not r3['steps']: continue
    s = r3['steps'][0]; a = cat[s['id']]
    offers[(r3['readiness']['basis'], r3['status'], s['id'])] += 1
    problems = []
    if a['access'] == 'MEMBERS':
        if access(req, 'membership') != 'MEMBERS': problems.append('members action without verified membership')
        if r3['status'] == 'READY' and access(req, 'world') != 'MEMBERS': problems.append('READY members action without verified world')
    if a['mode'] != 'ANY' and access(req, 'accountType') != a['mode']: problems.append('account mode')
    for key, n in s['requires'].items():
        if lower(req, key) < n: problems.append(f'gate {key}>={n} not evidenced ({lower(req, key)})')
    if r3['readiness']['basis'] == 'IMMEDIATE':
        once = a.get('once')
        f = req.get('facts', {}).get(once) if once else None
        if once and not (f and f['status'] == 'VERIFIED' and f['value'] == 0): problems.append('one-time token not verified incomplete')
        if a['kind'] in ('EARN', 'TRAIN') or a.get('batch'): problems.append('quantity-dependent immediate offer')
    for p in problems: bad[p] += 1
    if problems: examples.setdefault(problems[0], (k[:12], s['id']))
print('unique requests', len(e3))
print('ENGINE-002 statuses', collections.Counter(r['status'] for r in e2.values()))
print('ENGINE-003 statuses', collections.Counter(r['status'] for r in e3.values()))
print('ENGINE-003 feasibility', collections.Counter(r['feasibility']['status'] for r in e3.values()))
print('offers', dict(offers))
print('regression vs ENGINE-002 offers', dict(changed))
print('legality problems', dict(bad) or 'none', examples)
