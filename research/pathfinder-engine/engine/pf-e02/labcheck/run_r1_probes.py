#!/usr/bin/env python3
"""PF-E02-R1 development cross-check on the Laboratory's public PF-L04 bindings (NOT qualifying evidence).

Uses dev/pathfinder-lab's own evaluate.py, world, e02_compat (observation/translate/run) and e02_probes, unchanged,
with the interface codec re-pinned to the candidate action model. Arm A: the Laboratory's observation as published
(binary seaworthiness only). Arm B: the same plus an engine-proposed observation of state:ds1:hull-patches (the
Laboratory's PF-L05 decides the real observation semantics).

usage: run_r1_probes.py LAB_DIR JAR {A|B} SUITE.json OUT_DIR
"""
import hashlib
import json
import subprocess
import sys
import tempfile
from pathlib import Path

lab, jar, arm, suite, out = Path(sys.argv[1]).resolve(), Path(sys.argv[2]).resolve(), sys.argv[3], sys.argv[4], sys.argv[5]
sys.path.insert(0, str(lab))
import bridge  # noqa: E402
import e02_compat  # noqa: E402
import evaluate  # noqa: E402

model = subprocess.run(['java', '-jar', str(jar), 'action-model-sha'], capture_output=True, text=True, check=True).stdout.strip()
catalog = subprocess.run(['java', '-jar', str(jar), 'catalog-sha'], capture_output=True, text=True, check=True).stdout.strip()
adapter = Path(tempfile.mkdtemp()) / 'r1_interface_adapter.py'
adapter.write_text((lab / 'e02_interface_adapter.py').read_text().replace(
    "ACTION_MODEL = '2dd3490d884260ae3478f79ce7980083e9993f91912f3e62d21b97aa6e59004c'", f"ACTION_MODEL = '{model}'")
    .replace("Path(__file__).with_name('interface_adapter.py')", repr(str(lab / 'interface_adapter.py'))))


def observation(state, scenario, revision, masks):
    frame = e02_compat.observation(state, scenario, revision, masks)
    if arm == 'B' and 'state:ds1:hull-patches' not in masks:
        frame['facts']['state:ds1:hull-patches'] = bridge.verified(state.repairs)
    return frame


digest = lambda p: hashlib.sha256(Path(p).read_bytes()).hexdigest()
evaluate.observation, evaluate.translate, evaluate.run = observation, e02_compat.translate, e02_compat.run
sys.argv = [str(lab / 'evaluate.py'), suite, '--jar', str(jar), '--commit', 'WORKTREE', '--jar-sha256', digest(jar),
            '--adapter', str(adapter), '--adapter-sha256', digest(adapter), '--catalog-sha256', catalog,
            '--jobs', '4', '--out', out]
evaluate.main()
