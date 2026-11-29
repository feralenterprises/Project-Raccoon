#!/usr/bin/env python3
"""Pattern-matching instanceof (Java 16) -> Java 11, for statement-scoped bindings on a simple identifier:

    if (o instanceof Observation.Chat chat) { ... chat.text() ... }   ->   if (o instanceof Observation.Chat) { ... ((Observation.Chat) o).text() ... }
    boolean b = o instanceof T t && t.ok();                           ->   boolean b = o instanceof T && ((T) o).ok();

The binding's scope is taken as the condition plus the then-part of an if (a block or one statement), or the rest of an
expression statement. Occurrences of the binding name in that region (not after '.') become a cast of the tested
identifier. A negated test whose binding escapes (if (!(x instanceof T v)) throw ...;) is NOT handled here: those are
converted by hand and the script refuses them. Strings, chars and comments are respected (down11.code_mask).
Usage: instanceof11.py FILE...   (javac --release 11 is the check)."""
import re, sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from down11 import code_mask

PAT = re.compile(r'\b([a-z]\w*)\s+instanceof\s+([A-Z][\w.]*(?:<[^<>]*>)?)\s+([a-z]\w*)\b')

def match_paren(m, i):
    d = 0
    for j in range(i, len(m)):
        if m[j] in '([{': d += 1
        elif m[j] in ')]}':
            d -= 1
            if d == 0: return j
    raise ValueError('unbalanced')

def statement_end(m, i):
    """End (exclusive) of the statement starting at i: a block, or up to ';' at depth 0."""
    while m[i].isspace(): i += 1
    if m[i] == '{': return match_paren(m, i) + 1
    if m.startswith('if', i) and not (m[i + 2].isalnum() or m[i + 2] == '_'):
        j = m.index('(', i); j = match_paren(m, j) + 1
        return statement_end(m, j)
    d = 0
    for j in range(i, len(m)):
        c = m[j]
        if c in '([{': d += 1
        elif c in ')]}': d -= 1
        elif c == ';' and d == 0: return j + 1
    raise ValueError('no statement end')

def region(m, at):
    """[start, end) where the binding introduced at `at` is in scope."""
    # enclosing if-condition?
    k = at; d = 0
    while k > 0:
        k -= 1
        c = m[k]
        if c == ')': d += 1
        elif c == '(':
            if d == 0:
                pre = m[:k].rstrip()
                if re.search(r'\bif$', pre):
                    close = match_paren(m, k)
                    return k, statement_end(m, close + 1)
            else: d -= 1
        elif c in ';{}' and d == 0:
            break
    # expression statement: up to ';'
    e = at
    d = 0
    while e < len(m):
        c = m[e]
        if c in '([{': d += 1
        elif c in ')]}':
            d -= 1
            if d < 0: break
        elif c == ';' and d == 0: break
        e += 1
    return at, e

def convert(src):
    while True:
        mask = code_mask(src)
        found = PAT.search(mask)
        if not found: return src
        x, t, v = found.group(1), found.group(2), found.group(3)
        pre = mask[:found.start()].rstrip()
        if pre.endswith('!(') or pre.endswith('! ('):
            raise SystemExit('negated binding (convert by hand): ' + src[found.start():found.end()])
        start, end = region(mask, found.start())
        cast = '((%s) %s)' % (t, x)
        head = src[:found.start()] + x + ' instanceof ' + t
        body = src[found.end():end]
        bmask = mask[found.end():end]
        out, last = [], 0
        for u in re.finditer(r'(?<![\w.])' + re.escape(v) + r'\b(?!\s*\()', bmask):  # a binding is never called: v( is a method
            out.append(body[last:u.start()]); out.append(cast); last = u.end()
        out.append(body[last:])
        src = head + ''.join(out) + src[end:]

if __name__ == '__main__':
    for p in sys.argv[1:]:
        s = open(p, encoding='utf-8').read()
        o = convert(s)
        if o != s: open(p, 'w', encoding='utf-8').write(o)
