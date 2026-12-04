"""Run the two exact private handback archives through the same independent suite."""
import argparse
from concurrent.futures import ThreadPoolExecutor
import io
import os
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory
from zipfile import ZipFile

from compare import compare
from evaluate import digest
from verify_trace import verify

CATALOG = 'cc163aae4f0c72c586f4c939958862a17641c0c8acea6bfaaf3455a54573da67'
ADAPTER = 'abbe480b0b1c501f23534b36744d65b219900a1001a81c5b90a9d56dbbb46597'
INPUTS = {
    'engine003': ('FERAL-PF-ENGINE-003','source/',
                  '926fef71f8347b21647abebf955a0167706fb586e043e104c22ee16881a20b4d',
                  'c166175b6de41bffe1b4a25d9e009daa402d9e52',
                  '8b85bd72e44fbc1c63996990a78526ce30731e84f007ead61bedb267857f38da'),
    'pf01': ('PF-01-Handback','',
             '98cb8b3a970c383095f13ff44e0ce3897fd9b59ffe714a66dd65b859a6b8c86d',
             '8517ff0b1a3a4f6db839954ba2758ce35a89461c',
             '0e9b4ff4ef226ab88fedcf71e85497470c3773106d48bb9c9cbd7faeb80babc8')
}
ROOT = Path(__file__).resolve().parent
JVM_OPTIONS = '-XX:ActiveProcessorCount=1 -XX:+UseSerialGC -Xms8m -Xmx64m'


def evaluate(label, archive, scratch, args):
    folder, prefix, archive_sha, commit, jar_sha = INPUTS[label]
    if digest(archive)!=archive_sha:
        raise ValueError(f'{label} original handback ZIP checksum differs')
    scratch.mkdir()
    jar, adapter = scratch/'engine.jar',scratch/'planner_adapter.py'
    with ZipFile(archive) as bundle:
        jar.write_bytes(bundle.read(f'{folder}/pathfinder-engine.jar'))
        with ZipFile(io.BytesIO(bundle.read(f'{folder}/source.zip'))) as source:
            adapter.write_bytes(source.read(f'{prefix}tools/sim006_adapter.py'))
    log = args.out/f'{label}.log'
    with log.open('w') as stream:
        subprocess.run([sys.executable,str(ROOT/'evaluate.py'),str(args.scenarios),
                        '--jar',str(jar),'--adapter',str(adapter),'--adapter-sha256',ADAPTER,
                        '--commit',commit,'--jar-sha256',jar_sha,'--catalog-sha256',CATALOG,
                        '--java',args.java,'--jobs',str(args.jobs),'--out',str(args.out/label)],
                       env={**os.environ,'JAVA_TOOL_OPTIONS':JVM_OPTIONS},
                       stdout=stream,stderr=subprocess.STDOUT,check=True)


def main():
    cli=argparse.ArgumentParser(description=__doc__)
    cli.add_argument('engine003',type=Path)
    cli.add_argument('pf01',type=Path)
    cli.add_argument('--scenarios',type=Path,default=ROOT/'paired-scenarios.json')
    cli.add_argument('--java',default='java')
    cli.add_argument('--jobs',type=int,default=4)
    cli.add_argument('--parallel',action='store_true')
    cli.add_argument('--out',type=Path,required=True)
    args=cli.parse_args()
    args.out.mkdir(parents=True,exist_ok=False)
    with TemporaryDirectory(prefix='ds1-private-') as work, ThreadPoolExecutor(max_workers=2 if args.parallel else 1) as pool:
        jobs=[pool.submit(evaluate,label,getattr(args,label),Path(work)/label,args) for label in INPUTS]
        for job in jobs:
            job.result()
    baseline,candidate=args.out/'engine003',args.out/'pf01'
    compare(baseline,candidate,args.out/'comparison')
    for arm in (baseline,candidate):
        verify(args.scenarios,arm)


if __name__=='__main__':
    main()
