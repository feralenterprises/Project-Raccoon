"""Run the independent PF-L05 development cohort or frozen supplemental probes."""
import argparse
from copy import deepcopy
from hashlib import sha256
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
from unittest.mock import patch

import e02_compat
import evaluate
import hull_probes_v1
import r1_compat
import r1_receipts
from r1_interface_adapter import ACTION_MODEL
import verify_e02
from verify_development import (
    COHORT, ENGINE_PATH, JAVA_RUNTIME, JAVA_VENDOR, JVM_FLAGS, capture, digest, extract, pin,
)
from verify_trace import verify

ENGINE = 'd929b8b240188fc76df0287921bd1cfe5dacbef7'
CATALOG = 'f3f7a1e0e5643b155dc5f67140de7c2be8501ff1b376c13eb4bfd36af2b67091'
LAB = Path(__file__).resolve().parent


def probe_cases(bundle):
    cases = []
    for row in bundle['cases']:
        case = deepcopy(row['scenario'])
        observation = row['observation']
        if observation['status'] == 'VERIFIED':
            pin('verified probe count', observation['completed_patches'], case['state']['repairs'])
        else:
            case['masks'][r1_compat.PATCHES] = {'status': observation['status']}
            case['refreshable'] = False
        cases.append(case)
    return cases


def prepare(out, probes):
    if not probes:
        suite = out / 'development-scenarios.json'
        subprocess.run([sys.executable, str(LAB / 'development_cohort.py'), '--out', str(suite)], check=True)
        pin('development cohort', digest(suite), COHORT)
        return suite, out / 'development'
    bundle = hull_probes_v1.suite()
    encoded = hull_probes_v1.serialize(bundle).encode('utf-8')
    pin('independent probes', sha256(encoded).hexdigest(), hull_probes_v1.SUITE_SHA256)
    (out / 'hull-bundle.json').write_bytes(encoded)
    evaluate.dump(out / 'world-witnesses.json', hull_probes_v1.verify(bundle))
    suite = out / 'probes-scenarios.json'
    evaluate.dump(suite, probe_cases(bundle))
    return suite, out / 'probes'


def run(args):
    out = args.out.resolve()
    java_home = args.java_home.resolve()
    java = str(java_home / 'bin/java')
    env = dict(os.environ, JAVA_HOME=str(java_home), LC_ALL='C', JAVA_TOOL_OPTIONS=JVM_FLAGS)
    for option in ('_JAVA_OPTIONS', 'JDK_JAVA_OPTIONS', 'JDK_JAVAC_OPTIONS'):
        env.pop(option, None)
    settings = subprocess.run([java, '-XshowSettings:properties', '-version'], env=env,
                              capture_output=True, text=True, check=True).stderr
    for key, value in [('java.vendor', JAVA_VENDOR), ('java.runtime.version', JAVA_RUNTIME)]:
        pin(key, next((line.strip() for line in settings.splitlines()
                       if line.strip().startswith(key + ' = ')), None), f'{key} = {value}')
    out.mkdir(parents=True, exist_ok=False)
    suite, evidence = prepare(out, args.probes)
    revision, catalog, model = ((verify_e02.ENGINE, verify_e02.CATALOG, verify_e02.ACTION_MODEL)
                                if args.reference else (ENGINE, CATALOG, ACTION_MODEL))
    adapter = LAB / ('e02_interface_adapter.py' if args.reference else 'r1_interface_adapter.py')
    with tempfile.TemporaryDirectory(prefix='pf-l05-engine-') as temp:
        root = Path(temp)
        extract(args.repo, revision, [f'{ENGINE_PATH}/{path}' for path in
                                      ('build.sh', 'src/main', 'data/catalog.json', 'data/action-model.json')], root)
        engine = root / ENGINE_PATH
        with (out / 'build.log').open('wb') as log:
            subprocess.run(['bash', str(engine / 'build.sh')], env=env, stdout=log,
                           stderr=subprocess.STDOUT, check=True)
        jar = engine / 'build/pathfinder-engine.jar'
        pin('catalog', capture(java, '-jar', str(jar), 'catalog-sha', env=env).decode().strip(), catalog)
        pin('action model', capture(java, '-jar', str(jar), 'action-model-sha', env=env).decode().strip(), model)
        argv = [str(LAB / 'evaluate.py'), str(suite), '--jar', str(jar), '--commit', revision,
                '--jar-sha256', digest(jar), '--adapter', str(adapter), '--adapter-sha256', digest(adapter),
                '--catalog-sha256', catalog, '--java', java, '--jobs', str(args.jobs), '--out', str(evidence)]
        with (patch.dict(os.environ, env, clear=True), patch.object(sys, 'argv', argv),
              patch.multiple(evaluate, observation=r1_compat.reference_observation if args.reference
                             else r1_compat.observation, translate=e02_compat.translate,
                             run=e02_compat.run if args.reference else r1_compat.run)):
            evaluate.main()
            verify(suite, evidence)
            if args.probes and not args.reference:
                with (evidence / 'trace.jsonl').open() as stream:
                    rows = {row['scenario']: row for row in map(json.loads, stream)}
                evaluate.dump(out / 'interface-audit.json', r1_receipts.audit(java, jar, catalog, rows))
    summary = json.loads((evidence / 'summary.json').read_text())
    return int(summary['terminal'].get('contract-error', 0) > 0)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--repo', type=Path, default=Path.cwd())
    parser.add_argument('--java-home', type=Path, required=True)
    parser.add_argument('--out', type=Path, required=True)
    parser.add_argument('--probes', action='store_true')
    parser.add_argument('--reference', action='store_true', help='run the probes against PF-E02')
    parser.add_argument('--jobs', type=int, default=6)
    args = parser.parse_args()
    if args.jobs < 1:
        parser.error('--jobs must be positive')
    if args.reference and not args.probes:
        parser.error('use verify_e02.py for the frozen PF-E02 development run')
    sys.exit(run(args))


if __name__ == '__main__':
    main()
