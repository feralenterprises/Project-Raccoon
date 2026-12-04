"""Reproduce the public PF-E02 closed-loop qualification run."""
import argparse
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
from unittest.mock import patch

import e02_compat
import evaluate
from e02_interface_adapter import ACTION_MODEL
from verify_development import (
    COHORT, ENGINE_PATH, JAVA_RUNTIME, JAVA_VENDOR, JVM_FLAGS, capture, digest, extract, pin,
)
from verify_trace import verify

ENGINE = 'e01947624e43a96003d3d47158ec46a681da062b'
CATALOG = '8e09edadef10377cb05330f21318cd2024b779e13e3a6eb887e1c687cba7d96d'
LAB = Path(__file__).resolve().parent


def run(args):
    out = args.out.resolve()
    java_home = args.java_home.resolve()
    java = str(java_home / 'bin/java')
    env = dict(os.environ, JAVA_HOME=str(java_home), LC_ALL='C.UTF-8', JAVA_TOOL_OPTIONS=JVM_FLAGS)
    for option in ('_JAVA_OPTIONS', 'JDK_JAVA_OPTIONS', 'JDK_JAVAC_OPTIONS'):
        env.pop(option, None)
    settings = subprocess.run([java, '-XshowSettings:properties', '-version'], env=env,
                              capture_output=True, text=True, check=True).stderr
    for key, value in [('java.vendor', JAVA_VENDOR), ('java.runtime.version', JAVA_RUNTIME)]:
        pin(key, next((line.strip() for line in settings.splitlines()
                       if line.strip().startswith(key + ' = ')), None), f'{key} = {value}')
    out.mkdir(parents=True, exist_ok=False)
    name, generator = ('probes', 'e02_probes.py') if args.probes else ('development', 'development_cohort.py')
    suite = out / f'{name}-scenarios.json'
    subprocess.run([sys.executable, str(LAB / generator), '--out', str(suite)], check=True)
    if not args.probes:
        pin('development cohort', digest(suite), COHORT)
    evidence = out / name
    with tempfile.TemporaryDirectory(prefix='pf-e02-engine-') as temp:
        root = Path(temp)
        extract(args.repo, ENGINE, [f'{ENGINE_PATH}/{path}' for path in
                                    ('build.sh', 'src/main', 'data/catalog.json', 'data/action-model.json')], root)
        engine = root / ENGINE_PATH
        with (out / 'build.log').open('wb') as log:
            subprocess.run(['bash', str(engine / 'build.sh')], env=env, stdout=log,
                           stderr=subprocess.STDOUT, check=True)
        jar = engine / 'build/pathfinder-engine.jar'
        pin('catalog', capture(java, '-jar', str(jar), 'catalog-sha', env=env).decode().strip(), CATALOG)
        pin('action model', capture(java, '-jar', str(jar), 'action-model-sha', env=env).decode().strip(),
            ACTION_MODEL)
        adapter = LAB / 'e02_interface_adapter.py'
        argv = [str(LAB / 'evaluate.py'), str(suite), '--jar', str(jar), '--commit', ENGINE,
                '--jar-sha256', digest(jar), '--adapter', str(adapter), '--adapter-sha256', digest(adapter),
                '--catalog-sha256', CATALOG, '--java', java, '--jobs', str(args.jobs), '--out', str(evidence)]
        # Scope the candidate bindings to this process. Reference actions still go to the historical world.
        with (patch.dict(os.environ, env, clear=True), patch.object(sys, 'argv', argv),
              patch.multiple(evaluate, observation=e02_compat.observation,
                             translate=e02_compat.translate, run=e02_compat.run)):
            evaluate.main()
            verify(suite, evidence)
    summary = json.loads((evidence / 'summary.json').read_text())
    return int(summary['terminal'].get('contract-error', 0) > 0)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--repo', type=Path, default=Path.cwd())
    parser.add_argument('--java-home', type=Path, required=True)
    parser.add_argument('--out', type=Path, required=True)
    parser.add_argument('--probes', action='store_true', help='run supplemental public transport cases')
    parser.add_argument('--jobs', type=int, default=6)
    args = parser.parse_args()
    if args.jobs < 1:
        parser.error('--jobs must be positive')
    sys.exit(run(args))


if __name__ == '__main__':
    main()
