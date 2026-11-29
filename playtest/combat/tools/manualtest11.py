#!/usr/bin/env python3
"""Hand conversions for the ported Burrow tests (after down11.py). Root: the test source root."""
import sys, os, re
sys.path.insert(0, '/home/claude/tools')
root = sys.argv[1]
def sub(p, a, b):
    p = os.path.join(root, 'gg/feral/burrow', p); t = open(p, encoding='utf-8').read()
    if t.count(a) != 1: raise SystemExit('expected one match in %s for %s (found %d)' % (p, a[:80], t.count(a)))
    open(p, 'w', encoding='utf-8').write(t.replace(a, b))
sub('core/BurrowP1RegressionTest.java', 'if (exposed instanceof int[] a) {', 'if (exposed instanceof int[]) {\n            int[] a = (int[]) exposed;')
# text block + String.formatted (Java 15) -> String.format with the same literal (Java's text-block algorithm)
p = os.path.join(root, 'gg/feral/burrow/deathkeep/DeathKeepAccountScopeJUnitTest.java'); t = open(p, encoding='utf-8').read()
i = t.index('"""'); j = t.index('"""', i + 3)
raw = t[i + 3:j]; content = raw[raw.index('\n') + 1:]; lines = content.split('\n')
last_is_delim = lines[-1].strip() == ''
sig = [l for l in lines[:-1] if l.strip()] + ([lines[-1]] if last_is_delim else [])
ind = min(len(l) - len(l.lstrip(' \t')) for l in sig)
out = [l[ind:].rstrip(' \t') for l in lines]
text = '\n'.join(out[:-1]) + '\n' if last_is_delim else '\n'.join(out)
lit = '\n            + '.join('"' + pc.replace('\\', '\\\\').replace('"', '\\"') + ('\\n' if k < len(text.split('\n')) - 1 else '') + '"' for k, pc in enumerate(text.split('\n')) if not (k == len(text.split('\n')) - 1 and pc == ''))
rest = t[j + 3:]
assert rest.startswith('.formatted(')
t = t[:i] + 'String.format(' + lit + ', ' + rest[len('.formatted('):]
open(p, 'w', encoding='utf-8').write(t)
print('manualtest11: ok')
