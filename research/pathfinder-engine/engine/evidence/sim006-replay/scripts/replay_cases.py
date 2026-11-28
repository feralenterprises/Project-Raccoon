"""Replay frozen SIM-006 start cases through a planner jar. Read-only on inputs; writes one JSON result file."""
import json, subprocess, sys, pathlib, hashlib, collections
jar, cases_path, out, label = sys.argv[1], sys.argv[2], pathlib.Path(sys.argv[3]), sys.argv[4]
cases = json.loads(pathlib.Path(cases_path).read_text())
rows = []
for c in cases:
    p = subprocess.run(['java', '-jar', jar, 'plan', 'quest:dragon-slayer-i'], input=json.dumps(c['request']),
                       capture_output=True, text=True, timeout=120)
    if p.returncode != 0:
        rows.append({'case': c['case'], 'error': p.stderr.strip()[-300:]}); continue
    plan = json.loads(p.stdout)
    steps = plan.get('steps', [])
    first = steps[0] if steps else None
    rows.append({'case': c['case'], 'status': plan['status'],
                 'readiness': plan.get('readiness', {}).get('status') if isinstance(plan.get('readiness'), dict) else None,
                 'feasibility': plan.get('feasibility', {}).get('status') if isinstance(plan.get('feasibility'), dict) else None,
                 'first_action': first and (first.get('action') or first.get('id')),
                 'first_kind': first and first.get('kind'),
                 'reasons': plan.get('reasons', []), 'catalog': plan.get('catalogSha256')})
summary = {'label': label, 'jar_sha256': hashlib.sha256(pathlib.Path(jar).read_bytes()).hexdigest(),
           'cases_sha256': hashlib.sha256(pathlib.Path(cases_path).read_bytes()).hexdigest(), 'n': len(rows),
           'status': collections.Counter(r.get('status', 'ERROR') for r in rows),
           'readiness': collections.Counter(str(r.get('readiness')) for r in rows),
           'feasibility': collections.Counter(str(r.get('feasibility')) for r in rows),
           'first_action': collections.Counter(str(r.get('first_action')) for r in rows)}
out.write_text(json.dumps({'summary': summary, 'rows': rows}, indent=1, sort_keys=True))
print(json.dumps(summary, indent=1))
