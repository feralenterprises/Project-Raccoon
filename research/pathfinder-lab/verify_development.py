"""Rebuild an exact Git engine revision and verify it with the pinned public lab."""
import argparse
import hashlib
import io
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import tarfile
import tempfile

LAB = '0a4aed85ed6a54a28b1d3a451c6703f356afd038'
BASELINE = '996d576fcf1c6695ef3059053b512123a2375889'
LAB_PATH = 'research/pathfinder-lab'
ENGINE_PATH = 'research/pathfinder-engine/engine'
CATALOG = 'cc163aae4f0c72c586f4c939958862a17641c0c8acea6bfaaf3455a54573da67'
ACTION_MODEL = '6afb846e87c19098993eea51e25f8e0126a9bf01bd6dbc87d06f533704623e1f'
COHORT = 'c7f1e4c03b533eda213ce95d34113cd10600ddeb5ba45fe8dc08a484b3afa466'
ADAPTER = '20ddd6281d08d9a01eaeddaa3d024bd77267cec2b3749d80de37b6bd8c364dd1'
BASELINE_TRACE = 'c42d5c39dd059556f0ffb605749557e9f009beed3ec8c1845825d0a969a4ccd4'
JAVA_VENDOR = 'Amazon.com Inc.'
JAVA_RUNTIME = '11.0.33.1+1-LTS'
JVM_FLAGS = '-Dfile.encoding=UTF-8 -XX:ActiveProcessorCount=1 -XX:+UseSerialGC -Xms8m -Xmx64m'


def capture(*command, env=None):
    return subprocess.check_output(command, env=env)


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def pin(label, actual, expected):
    if actual != expected:
        raise ValueError(f'{label}: expected {expected}, got {actual}')


def extract(repo, revision, paths, target):
    pin('Git commit', capture('git', '-C', str(repo), 'rev-parse', '--verify',
                            revision + '^{commit}').decode().strip(), revision)
    archive = capture('git', '-C', str(repo), 'archive', '--format=tar', revision, *paths)
    with tarfile.open(fileobj=io.BytesIO(archive)) as source:
        source.extractall(target, filter='data')


def run(args):
    out = args.out.resolve()
    java_home = args.java_home.resolve()
    java = str(java_home / 'bin/java')
    env = dict(os.environ, JAVA_HOME=str(java_home), LC_ALL='C.UTF-8', JAVA_TOOL_OPTIONS=JVM_FLAGS)
    env.pop('_JAVA_OPTIONS', None)
    env.pop('JDK_JAVA_OPTIONS', None)
    env.pop('JDK_JAVAC_OPTIONS', None)
    java_settings = subprocess.run([java, '-XshowSettings:properties', '-version'], env=env,
                                   capture_output=True, text=True, check=True).stderr
    settings = dict(re.findall(r'^\s*(java\.(?:runtime\.version|vendor)) = (.+)$', java_settings, re.M))
    pin('Java vendor', settings.get('java.vendor'), JAVA_VENDOR)
    pin('Java runtime', settings.get('java.runtime.version'), JAVA_RUNTIME)
    out.mkdir(parents=True, exist_ok=False)
    suite = out / 'development-scenarios.json'
    with tempfile.TemporaryDirectory(prefix='pathfinder-development-') as temp:
        root = Path(temp)
        extract(args.repo, LAB, [LAB_PATH], root)
        extract(args.repo, args.engine_sha,
                [f'{ENGINE_PATH}/{path}' for path in
                 ('build.sh', 'src/main', 'data/catalog.json', 'data/action-model.json')], root)
        lab, engine = root / LAB_PATH, root / ENGINE_PATH
        subprocess.run([sys.executable, str(lab / 'development_cohort.py'), '--out', str(suite)],
                       env=env, check=True)
        pin('Development cohort', digest(suite), COHORT)
        adapter = lab / 'interface_adapter.py'
        pin('Lab adapter', digest(adapter), ADAPTER)
        with (out / 'build.log').open('wb') as log:
            subprocess.run(['bash', str(engine / 'build.sh')], cwd=engine, env=env,
                           stdout=log, stderr=subprocess.STDOUT, check=True)
        jar = engine / 'build/pathfinder-engine.jar'
        model = capture(java, '-jar', str(jar), 'action-model-sha', env=env).decode().strip()
        pin('Action-model compatibility', model, ACTION_MODEL)
        catalog = capture(java, '-jar', str(jar), 'catalog-sha', env=env).decode().strip()
        pin('Catalog', catalog, args.catalog_sha256)
        evidence = out / 'development'
        with (out / 'evaluation.log').open('wb') as log:
            subprocess.run([sys.executable, str(lab / 'evaluate.py'), str(suite), '--jar', str(jar),
                            '--commit', args.engine_sha, '--jar-sha256', digest(jar), '--adapter', str(adapter),
                            '--adapter-sha256', ADAPTER, '--catalog-sha256', catalog, '--java', java,
                            '--jobs', str(args.jobs), '--out', str(evidence)],
                           env=env, stdout=log, stderr=subprocess.STDOUT, check=True)
        subprocess.run([sys.executable, str(lab / 'verify_trace.py'), str(suite), str(evidence)],
                       env=env, check=True)

    manifest = json.loads((evidence / 'manifest.json').read_text())
    summary = json.loads((evidence / 'summary.json').read_text())
    trace = digest(evidence / 'trace.jsonl')
    metrics = summary['metrics']
    report = {
        'lab_commit': LAB, 'engine_commit': args.engine_sha, 'jar_sha256': manifest['jar_sha256'],
        'catalog_sha256': catalog, 'action_model_sha256': model, 'cohort_sha256': COHORT,
        'adapter_sha256': ADAPTER, 'trace_sha256': trace, 'java': settings,
        'cases': summary['cases'], 'feasible_unfinished': summary['denominator'],
        'completions': summary['candidate_completions'], 'trace_replay': 'PASSED',
        'baseline_exact_reproduction': (
            'NOT_APPLICABLE' if args.engine_sha != BASELINE else
            'PASSED' if trace == BASELINE_TRACE else 'FAILED'),
        'coverage_gaps': {'unmapped_stops': summary['terminal'].get('unmapped', 0),
                          'background_spend': metrics.get('background_coverage_differences', 0),
                          'fixture_capability_blocks': metrics.get('fixture_capability_blocks', 0)},
        'engine_findings': {'world_rule_blocks': metrics.get('world_rule_blocks', 0),
                            'false_complete': metrics.get('false_complete', 0)},
        'observed_advice': {'false_ready': metrics.get('false_readiness', 0),
                            'deadlocks': summary['terminal'].get('deadlock', 0)},
        'transport_errors': summary['terminal'].get('contract-error', 0),
        'engine_unit_tests': 'DELEGATED_TO_ENGINE_CI', 'private_checks': 'NOT_RUN',
        'qualification': 'DEVELOPMENT_EVIDENCE_ONLY',
    }
    rendered = json.dumps(report, indent=2, sort_keys=True) + '\n'
    (out / 'verification.json').write_text(rendered)
    print(rendered, end='')
    return int(report['baseline_exact_reproduction'] == 'FAILED' or report['transport_errors'] > 0)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--repo', type=Path, default=Path.cwd(), help='Git repository containing the exact commits')
    parser.add_argument('--java-home', type=Path, required=True)
    parser.add_argument('--out', type=Path, required=True, help='new directory outside the checkout')
    parser.add_argument('--engine-sha', default=BASELINE)
    parser.add_argument('--catalog-sha256', default=CATALOG)
    parser.add_argument('--jobs', type=int, default=6)
    args = parser.parse_args()
    if not re.fullmatch(r'[0-9a-f]{40}', args.engine_sha):
        parser.error('--engine-sha must be a full Git SHA')
    if not re.fullmatch(r'[0-9a-f]{64}', args.catalog_sha256) or args.jobs < 1:
        parser.error('catalog digest and job count must be valid')
    try:
        return run(args)
    except (ValueError, OSError, subprocess.SubprocessError) as exc:
        parser.exit(1, f'development verification failed: {exc}\n')


if __name__ == '__main__':
    sys.exit(main())
