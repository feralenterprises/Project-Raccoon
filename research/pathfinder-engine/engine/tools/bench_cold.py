import csv
from pathlib import Path
import subprocess
import sys
import time

writer = csv.writer(sys.stdout, lineterminator="\n")
writer.writerow(('fixture','sample','ns','status','expansions','steps'))
for fixture in ('members-main-fresh','f2p-ironman-fresh','unknown-membership-preferred'):
    body = (Path('fixtures') / (fixture + '.json')).read_bytes()
    for sample in range(9):
        before = time.perf_counter_ns()
        proc = subprocess.run([sys.argv[1], '-Xmx128m', '-jar', 'build/pathfinder-engine.jar',
                               'plan', 'quest:dragon-slayer-i'], input=body,capture_output=True,check=True)
        elapsed = time.perf_counter_ns() - before
        import json
        reply = json.loads(proc.stdout)
        writer.writerow((fixture,sample,elapsed,reply['status'],reply['expansions'],len(reply['steps'])))
