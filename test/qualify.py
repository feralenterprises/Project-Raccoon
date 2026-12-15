"""Run isolated test mains against the clean Gradle JAR on Windows or Linux."""
import os
from pathlib import Path
import re
import subprocess
import zipfile

build = Path('build')
cp = (build / 'qualification.cp').read_text().strip()
if not cp:
    raise RuntimeError('Empty qualification classpath')
jar, = (build / 'libs').glob('*.jar')
with zipfile.ZipFile(jar) as z:
    if z.testzip() or jar.stat().st_size >= 10 * 1024 * 1024:
        raise RuntimeError('Invalid or oversized artifact')
    for entry in z.namelist():
        if entry.endswith('.class') and int.from_bytes(z.read(entry)[6:8], 'big') != 55:
            raise RuntimeError('Unexpected class version ' + entry)
# Keep loose classes and resources off the classpath to detect packaging omissions.
deps = [x for x in cp.split(os.pathsep) if x and build.resolve() not in Path(x).resolve().parents]
out = build / 'qualification'
out.mkdir(exist_ok=True)
sources = sorted(Path('test').rglob('*.java'))
classpath = os.pathsep.join([str(out), str(jar)] + deps)
subprocess.run(['javac', '--release', '11', '-encoding', 'UTF-8', '-cp', classpath,
                '-d', str(out), *map(str, sources)], check=True)
count = 0
for src in sources:
    code = src.read_text(encoding='utf-8')
    if 'static void main' in code:
        package = re.search(r'^package ([\w.]+);', code, re.M)
        name = (package[1] + '.' if package else '') + src.stem
        subprocess.run(['java', '-ea', '-Djava.awt.headless=true', '-cp', classpath, name],
                       timeout=120, check=True)
        count += 1
if count < 11:
    raise RuntimeError('Missing regression programs')
print(count, 'programs passed')
