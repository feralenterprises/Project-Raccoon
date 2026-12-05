"""PF-L08 audit of the isolated numeric artifact and its public protocol."""
import argparse
from concurrent.futures import ThreadPoolExecutor
from hashlib import sha256
import json
from pathlib import Path
import runpy
import stat
import subprocess
import sys
import tempfile
from unittest.mock import patch
from zipfile import ZipFile

import directed
import score
from adapter import METHODS_SHA

SOURCE_NAMES = ('Json', 'Values', 'XpTable', 'Numeric', 'NumericMain')
INNER = ('Evidence', 'Group', 'Method', 'Projection', 'Stock')
CLASS_NAMES = {f'pf/{name}.class' for name in SOURCE_NAMES}
CLASS_NAMES.update(f'pf/Numeric${name}.class' for name in INNER)
DIRECTORIES = {'META-INF/', 'numeric/', 'pf/'}
METHODS = 'numeric/firemaking-owned-stock.json'
META = 'META-INF/'
ENTRIES = CLASS_NAMES | DIRECTORIES | {METHODS, META + 'LICENSE', META + 'NOTICE', META + 'MANIFEST.MF'}
HOSTED_SHA = '39b5bc115b8454dfdb7940c5c8518b550094c889c9b503e0463ded4ab3154f9e'
PINNED_NOTICE = '449426b315dfdcb9c66935e7992a12bf811f8339'


def need(condition, label):
    if not condition:
        raise ValueError(label)


def inspect_package(java, jar, engine, facts):
    declared = (engine / 'package/numeric/ALLOWLIST').read_text().splitlines()
    sources = [f'src/main/java/pf/{name}.java' for name in SOURCE_NAMES]
    need(set((engine / 'package/numeric/SOURCES').read_text().splitlines()) == set(sources), 'source allowlist differs')
    with ZipFile(jar) as archive:
        names = archive.namelist()
        need(set(names) == ENTRIES and len(names) == len(ENTRIES), 'unexpected or duplicate ZIP entry')
        need(declared == sorted(names) and names[:2] == [META, META + 'MANIFEST.MF'], 'allowlist or entry order differs')
        for entry in archive.infolist():
            mode = entry.external_attr >> 16
            need(entry.date_time == (2000, 1, 1, 0, 0, 0) and entry.extra == b'', f'entry metadata: {entry.filename}')
            need((stat.S_ISDIR(mode) if entry.is_dir() else stat.S_ISREG(mode))
                 and stat.S_IMODE(mode) == (0o755 if entry.is_dir() else 0o644), f'entry mode: {entry.filename}')
        content = {name: archive.read(name) for name in names if name not in DIRECTORIES}

    for entry, source in {META + 'LICENSE': engine.parents[2] / 'LICENSE',
                          META + 'NOTICE': engine / 'package/numeric/NOTICE',
                          METHODS: engine / f'data/{METHODS}'}.items():
        need(content[entry] == source.read_bytes(), f'payload differs from pinned source: {entry}')
    manifest = dict(line.split(': ', 1) for line in content[META + 'MANIFEST.MF'].decode().splitlines() if line)
    need(manifest == {'Manifest-Version': '1.0', 'Main-Class': 'pf.NumericMain',
                      'Implementation-Title': 'pathfinder-numeric', 'Implementation-Version': 'pathfinder.numeric/1'},
         'manifest includes an unexpected target or classpath')
    notice = content[META + 'NOTICE'].decode()
    need(all(word in notice for word in ('RuneLite', 'Quest Helper', 'BSD-2-Clause', PINNED_NOTICE)), 'notice attribution missing')
    need(sha256(content[METHODS]).hexdigest() == METHODS_SHA, 'numeric methods digest differs')
    data = json.loads(content[METHODS])
    truth = json.loads(facts.read_bytes())
    expected = {(r['log'], r['consumes']['itemId'], r['requiredLevel'], r['xpTenths']) for r in truth['records']}
    actual = {(r['id'].removeprefix('fm:burn:'), int(r['consumes'].removeprefix('item:')),
               r['requiredLevel'], r['xpTenths']) for r in data['methods']}
    need(len(data['methods']) == 4 and actual == expected, 'bundled numeric tuples differ from their fact pin')
    need({r['reusableTool']['itemId'] for r in truth['records']} == {int(data['tool']['item'].removeprefix('item:'))}
         and data['tool']['role'] == 'reusable-tool' and not data['provenance']['liveObserved'], 'tool or evidence scope differs')

    jdeps = str(java.with_name('jdeps'))
    modules = subprocess.check_output([jdeps, '--multi-release', '11', '--print-module-deps', str(jar)]).decode().strip()
    missing = subprocess.check_output([jdeps, '--multi-release', '11', '--missing-deps', str(jar)]).decode().strip()
    need(modules == 'java.base' and not missing, 'dependency closure differs')
    with tempfile.TemporaryDirectory() as dest:
        root = Path(dest)
        empty = root / 'empty'
        empty.mkdir()
        subprocess.run([str(java.with_name('javac')), '--release', '11', '-encoding', 'UTF-8',
                        '-Xlint:all', '-Werror', '-implicit:none', '-sourcepath', str(empty),
                        '-classpath', str(empty), '-d', str(root), *(str(engine / p) for p in sources)], check=True)
        compiled = {p.relative_to(root).as_posix(): p.read_bytes() for p in root.rglob('*.class')}
    need(compiled == {p: content[p] for p in CLASS_NAMES}, 'archive classes differ from independent source compile')
    need(all(content[name][:8] == b'\xca\xfe\xba\xbe\x00\x00\x00\x37' for name in CLASS_NAMES), 'not Java 11 class files')
    return {'artifact_sha256': sha256(jar.read_bytes()).hexdigest(), 'hosted_sha256': HOSTED_SHA,
            'entries': len(ENTRIES), 'classes': len(CLASS_NAMES), 'dependency_modules': modules,
            'entry_sha256': {name: sha256(body).hexdigest() for name, body in sorted(content.items())}}


def invoke(java, jar, payload, *args):
    proc = subprocess.run([str(java), *score.JAVA_FLAGS, '-jar', str(jar), *args],
                          input=payload, capture_output=True, timeout=18)
    return proc.returncode, proc.stdout, proc.stderr


def check_protocol(args):
    engines = ((args.jar, ()), (args.jar, ('numeric',)),
               (args.full, ('numeric',)), (args.accepted, ('numeric',)))
    examples = {}
    files = sorted((args.engine / 'contract/numeric/examples').glob('*.request.json'))
    need(len(files) == 3, 'committed example count differs')
    for path in files:
        results = [invoke(args.java, jar, path.read_bytes(), *command)[:2] for jar, command in engines]
        code, body = results[0]
        expected = path.with_name(path.name.replace('.request.', '.response.')).read_bytes()
        formatted = (json.dumps(json.loads(body), indent=1, ensure_ascii=False) + '\n').encode()
        examples[path.name] = code == 0 and len(set(results)) == 1 and formatted == expected
    probe = files[0].read_bytes()
    no_arg = invoke(args.java, args.jar, probe)
    repeat = [invoke(args.java, args.jar, probe) for _ in range(2)]
    refusals = {}
    for tokens in (('interface',), ('catalog-sha',), ('numeric', 'extra')):
        code, out, err = invoke(args.java, args.jar, probe, *tokens)
        refusals[' '.join(tokens)] = code == 2 and not out and b'usage' in err
    padded = probe + b' ' * (2_000_000 - len(probe))
    size = {
        'exact_limit': invoke(args.java, args.jar, padded)[:2] == no_arg[:2],
        'one_byte_over': invoke(args.java, args.jar, padded + b' ')[:2] == (2, b''),
    }
    malformed = {}
    for payload in (b'', b'{', b'[]', b'null', b'\xc3\xa9'):
        code, out, _ = invoke(args.java, args.jar, payload)
        reply = json.loads(out)
        malformed[repr(payload)] = (code == 0 and reply.get('schema') == 'pathfinder.numeric/1'
                                    and reply.get('type') == 'ERROR' and reply.get('code') == 'MALFORMED')
    corpus_fn = runpy.run_path(str(args.engine / 'tools/numeric_equivalence.py'))['corpus']
    payloads = [(case if isinstance(case, str) else json.dumps(case, sort_keys=True)).encode() for case in corpus_fn()]
    need(len(payloads) == 244, 'supplemental engine corpus count differs')

    def compare(payload):
        replies = [invoke(args.java, jar, payload, *command)[:2]
                   for jar, command in (engines[0], *engines[2:])]
        return len(set(replies)) == 1, replies[0][1]

    with ThreadPoolExecutor(max_workers=6) as pool:
        matched = list(pool.map(compare, payloads))
    legacy = {}
    for path in sorted((args.engine / 'contract/interface/examples').glob('*.request.json')):
        outputs = [invoke(args.java, jar, path.read_bytes(), 'interface')[:2]
                   for jar in (args.full, args.accepted, args.legacy)]
        legacy[path.name] = outputs[0][0] == 0 and len(set(outputs)) == 1
    need(len(legacy) == 5, 'legacy example count differs')
    return {'examples': examples, 'legacy_three_way': legacy,
            'deterministic': all(x[:2] == no_arg[:2] for x in repeat),
            'argument_refusals': refusals, 'size': size, 'malformed': malformed,
            'engine_authored_corpus': {'cases': len(matched), 'byte_identical': sum(x[0] for x in matched),
                                       'output_sha256': sha256(b''.join(x[1] for x in matched)).hexdigest()}}


def frozen_directed(args):
    # Frozen numeric probes hit the isolated JAR. The existing legacy segment needs the full research executable.
    def routed(java, jar, message, command='numeric'):
        if command == 'interface' and jar == args.jar:
            jar = args.full
        return score.call(java, jar, message, command)

    argv = ['directed.py', '--java', str(args.java), '--jar', str(args.jar),
            '--legacy-jar', str(args.legacy), '--legacy-examples', str(args.engine / 'contract/interface/examples'),
            '--out', str(args.out / 'directed.json')]
    with patch.object(sys, 'argv', argv), patch.object(directed, 'call', routed):
        directed.main()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ('java', 'jar', 'full', 'accepted', 'legacy', 'engine', 'facts', 'out'):
        parser.add_argument(f'--{name}', type=Path, required=True)
    args = parser.parse_args()
    args.out.mkdir(parents=True, exist_ok=False)
    archive = inspect_package(args.java, args.jar, args.engine, args.facts)
    (args.out / 'archive.json').write_text(json.dumps(archive, indent=2, sort_keys=True) + '\n')
    frozen_directed(args)
    protocol = check_protocol(args)
    (args.out / 'protocol.json').write_text(json.dumps(protocol, indent=2, sort_keys=True) + '\n')


if __name__ == '__main__':
    main()
