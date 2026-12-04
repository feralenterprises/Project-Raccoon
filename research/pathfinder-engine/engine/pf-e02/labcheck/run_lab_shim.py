#!/usr/bin/env python3
"""PF-E02 development cross-check against the independent Laboratory world (NOT qualifying evidence).

Runs dev/pathfinder-lab's own evaluate.py, unchanged world, scenarios and evaluator, with an engine-side shim that
(1) adds the new PF-E02 observation cells read from world state and (2) maps the new engine action IDs onto world
actions the Laboratory already defines. Both arms of a comparison must run through this same shim. Adoption, changes
or rejection of these mappings belong to the Laboratory owner.

usage: run_lab_shim.py LAB_DIR -- <evaluate.py arguments>
"""
import sys
from pathlib import Path

lab = Path(sys.argv[1]).resolve()
args = sys.argv[sys.argv.index('--') + 1:]
sys.path.insert(0, str(lab))
import bridge  # noqa: E402
from world import Action  # noqa: E402

ORIGINAL_OBSERVATION, ORIGINAL_TRANSLATE = bridge.observation, bridge.translate


def observation(state, scenario, revision, masks):
    frame = ORIGINAL_OBSERVATION(state, scenario, revision, masks)
    v = lambda x: {'status': 'VERIFIED', 'value': int(x)}
    extra = {'stage:ds1:ship-bought': v(state.has('ship-owned')), 'stage:ds1:crandor-wall': v(state.has('wall')),
             'stage:ds1:f2p-planks': v(state.has('f2p-plank-service')),
             'state:ds1:on-crandor': v(state.location == 'crandor'), 'state:ds1:seaworthy': v(state.repairs == 3)}
    for key, value in extra.items():
        if masks.get(key, {}).get('status') != 'OMIT':
            frame['facts'].setdefault(key, value)
    return frame


def translate(step, state):
    key = step['id']
    if key == 'ds1:buy-ship':
        return [Action('buy-ship')]
    if key == 'ds1:repair-again':
        return [Action('repair') for _ in range(3 - state.repairs)] or [Action('repair')]
    if key in ('ds1:sail', 'ds1:open-wall', 'ds1:return-via-wall'):
        return [Action(key.split(':', 1)[1])]
    if key == 'opt:plank-sawmill:f2p':
        return [Action('mill-planks', 3)]
    return ORIGINAL_TRANSLATE(step, state)


bridge.observation, bridge.translate = observation, translate
import evaluate  # noqa: E402  (binds the patched names)
evaluate.observation, evaluate.translate = observation, translate
sys.argv = [str(lab / 'evaluate.py'), *args]
evaluate.main()
