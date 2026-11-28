#!/usr/bin/env python3
"""Compare on pinned DS1 fixtures with explicit supplemental simulated observations."""
import argparse
import json
from pathlib import Path

p = argparse.ArgumentParser()
p.add_argument('upstream', type=Path)
p.add_argument('output', type=Path)
args = p.parse_args()

def evidence(value):
    return dict(status='VERIFIED', value=value, observedAt='2026-11-28T12:00:00Z',
                source='synthetic fixture')

def augment(frame):
    frame['account'] = 'test-' + frame['label'].split()[-1]
    frame['authority'] = 'fixture'
    frame['epoch'] = 1
    frame['revision'] = 1
    frame['inventory'] = {'coverage':'COMPLETE','items':{}}
    frame['equipment'] = {'coverage':'COMPLETE','items':{}}
    frame['unlocks'] = {k:evidence(1) for k in (
        'unlock:can-cut-logs','unlock:can-mine','unlock:water-container','unlock:ranged-or-magic-attack',
        'unlock:varrock-coin-spawn','unlock:stronghold-cash-access')}
    frame['unlocks']['unlock:stronghold-cash-claimed'] = evidence(0)
    frame['prices'] = {str(i):evidence(n) for i,n in {
        1791:38,1539:10,960:220,563:150,556:5,1761:60,2353:400,1540:70,1907:40,301:40,950:30}.items()}
    return frame

args.output.mkdir(parents=True,exist_ok=True)
for path in sorted(args.upstream.glob('*-fresh.json')):
    frame = augment(json.loads(path.read_text()))
    frame['world'] = evidence('MEMBERS' if frame['members']['value'] else 'F2P')
    (args.output/path.name).write_text(json.dumps(frame,indent=2)+'\n')
unknown = json.loads((args.upstream/'unknown-everything.json').read_text())
(args.output/'unknown-everything.json').write_text(json.dumps(unknown,indent=2)+'\n')
bug = augment(json.loads((args.upstream/'members-ironman-fresh.json').read_text()))
bug['label'] = 'synthetic unknown preferred members action'
bug['account'] = 'test-membership'
bug['members'] = {'status':'UNKNOWN'}
bug['questPoints'] = evidence(32)
bug['coins'] = evidence(15000)
bug['bank']['items'] = {'995':15000,'1540':1,'1791':1,'1907':1,'950':1,'301':1,'2347':1,'1539':90,'1511':3}
bug['preferences']['choices'] = {'item:plank':'opt:plank-members-spawn'}
(args.output/'unknown-membership-preferred.json').write_text(json.dumps(bug,indent=2)+'\n')
