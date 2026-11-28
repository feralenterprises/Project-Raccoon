import csv
import json
from pathlib import Path
import sys

root = Path(sys.argv[1])
out = csv.writer(sys.stdout, lineterminator="\n")
out.writerow(('fixture','original_status','original_next','original_plank','engine_status','engine_next',
              'engine_steps','engine_forecast','engine_plank','engine_lozar'))
for original in sorted(root.glob('*-original.json')):
    name = original.name.removesuffix('-original.json')
    old = json.loads(original.read_text())
    new = json.loads((root / (name + '-engine.json')).read_text())
    ids = [step['id'] for step in new['steps']]
    prefix = lambda s: next((id for id in ids if id.startswith(s)), '')
    out.writerow((name,old['status'],old['nextStepId'],old['summary'].get('routeChoices',{}).get('item:plank'),
                  new['status'],ids[0] if ids else '',len(ids),new['forecastGoal'],prefix('opt:plank'),prefix('opt:lozar')))
