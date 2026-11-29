#!/usr/bin/env python3
"""Mechanical Java 17 -> Java 11 source translation for the Burrow combat closure.

Handles: records (incl. compact constructors, generics, nested/static), arrow switch statements and switch
expressions (via a typed immediately-evaluated lambda), multi-label case, Stream.toList(), sealed/permits.
Pattern-matching instanceof and text blocks are left for manual conversion (reported).
"""
import re, sys, os

# ---------------------------------------------------------------- lexer helpers
def code_mask(s):
    """Same length as s; string/char/comment contents replaced by spaces (delimiters kept)."""
    out = list(s); i = 0; n = len(s)
    while i < n:
        c = s[i]
        if s.startswith('"""', i):
            j = s.find('"""', i + 3)
            j = n - 3 if j < 0 else j
            for k in range(i + 3, j): out[k] = ' ' if s[k] != '\n' else '\n'
            i = j + 3; continue
        if c == '"' or c == "'":
            q = c; j = i + 1
            while j < n and s[j] != q:
                if s[j] == '\\': j += 1
                j += 1
            for k in range(i + 1, min(j, n)): out[k] = ' '
            i = j + 1; continue
        if s.startswith('//', i):
            j = s.find('\n', i); j = n if j < 0 else j
            for k in range(i, j): out[k] = ' '
            i = j; continue
        if s.startswith('/*', i):
            j = s.find('*/', i + 2); j = n - 2 if j < 0 else j
            for k in range(i, j + 2): out[k] = ' ' if s[k] != '\n' else '\n'
            i = j + 2; continue
        i += 1
    return ''.join(out)

PAIRS = {'(': ')', '{': '}', '[': ']', '<': '>'}

def match(m, i, open_c, close_c):
    d = 0
    for j in range(i, len(m)):
        if m[j] == open_c: d += 1
        elif m[j] == close_c:
            d -= 1
            if d == 0: return j
    raise ValueError('unbalanced %s at %d' % (open_c, i))

def split_top(text, mask, sep=','):
    parts = []; d = 0; start = 0
    for i, c in enumerate(mask):
        if c in '(<[{': d += 1
        elif c in ')>]}': d -= 1
        elif c == sep and d == 0:
            parts.append(text[start:i]); start = i + 1
    parts.append(text[start:])
    return [p for p in parts if p.strip()]

# ---------------------------------------------------------------- records
REC = re.compile(r'(?P<ind>^[ \t]*)(?P<pre>(?:@\w+(?:\([^)]*\))?\s+)*)(?P<mods>(?:(?:public|private|protected|static|final|strictfp)\s+)*)record\s+(?P<name>[A-Z]\w*)\s*(?P<gen><[^>{(]*(?:<[^>]*>[^>{(]*)*>)?\s*\(', re.M)

def enclosing_is_type(m, pos):
    """True when position pos is directly inside a type body (class/interface/enum/record), not a method/block."""
    d = 0; i = pos - 1
    while i >= 0:
        c = m[i]
        if c == '}': d += 1
        elif c == '{':
            if d == 0:
                head = m[max(0, i - 400):i]
                head = re.split(r'[;{}]', head)[-1]
                if re.search(r'\b(class|interface|enum|record)\b', head) and not re.search(r'\bnew\b', head): return True
                return False
            d -= 1
        i -= 1
    return False

def convert_record(src):
    while True:
        m = code_mask(src)
        mt = None
        for x in REC.finditer(m):
            mt = x; break
        if not mt: return src
        name = mt.group('name'); gen = (mt.group('gen') or '').strip()
        po = mt.end() - 1
        pc = match(m, po, '(', ')')
        comps_text = src[po + 1:pc]; comps_mask = m[po + 1:pc]
        comps = []
        for c in split_top(comps_text, comps_mask):
            c = ' '.join(c.split())
            annos = re.findall(r'@\w+(?:\([^)]*\))?', c)
            c2 = re.sub(r'@\w+(?:\([^)]*\))?\s*', '', c).strip()
            mm = re.match(r'(.+?)\s*(\.\.\.)?\s+(\w+)$', c2)
            if not mm: raise ValueError('component ' + c)
            typ = mm.group(1).strip() + ('[]' if mm.group(2) else ''); vn = mm.group(3)
            ptyp = mm.group(1).strip() + ('...' if mm.group(2) else '')
            comps.append((annos, typ, ptyp, vn))
        bo = m.find('{', pc)
        impl = src[pc + 1:bo].strip()
        bc = match(m, bo, '{', '}')
        body = src[bo + 1:bc]; bmask = m[bo + 1:bc]
        nested = enclosing_is_type(m, mt.start())
        mods = mt.group('mods').split()
        mods = [x for x in mods if x not in ('final', 'static')]
        mods = mods + (['static'] if nested else []) + ['final']
        # top-level (depth 0 within body) scan helpers
        def depth0(pattern):
            res = []
            for x in re.finditer(pattern, bmask, re.M):
                d = 0
                for ch in bmask[:x.start()]:
                    if ch == '{': d += 1
                    elif ch == '}': d -= 1
                if d == 0: res.append(x)
            return res
        params = ', '.join(p + ' ' + v for _, _, p, v in comps)
        assigns = ''.join('\n\t\tthis.%s = %s;' % (v, v) for *_, v in comps)
        # compact constructor
        cc = depth0(r'(?P<mod>(?:public|private|protected)\s+)?\b' + name + r'\s*\{')
        has_canonical = False
        for x in depth0(r'\b' + name + r'\s*\('):
            cpo = x.end() - 1; cpc = match(bmask, cpo, '(', ')')
            n = len(split_top(body[cpo + 1:cpc], bmask[cpo + 1:cpc]))
            if n == len(comps) and bmask[cpc + 1:].lstrip().startswith('{'): has_canonical = True
        if cc:
            x = cc[0]
            cbo = x.end() - 1; cbc = match(bmask, cbo, '{', '}')
            inner = body[cbo + 1:cbc]
            mod = (x.group('mod') or 'public ').strip()
            if re.search(r'\breturn\s*;', inner): raise ValueError('return in compact ctor of ' + name)
            newc = '%s %s(%s) {%s%s\n\t}' % (mod, name, params, inner.rstrip(), assigns)
            body = body[:x.start()] + newc + body[cbc + 1:]
            has_canonical = True
        bmask = code_mask(body)
        def depth0(pattern):
            res = []
            for x in re.finditer(pattern, bmask, re.M):
                d = 0
                for ch in bmask[:x.start()]:
                    if ch == '{': d += 1
                    elif ch == '}': d -= 1
                if d == 0: res.append(x)
            return res
        members = []
        for annos, typ, _, v in comps:
            members.append('\t%sprivate final %s %s;' % (''.join(a + ' ' for a in annos), typ, v))
        if not has_canonical:
            members.append('\tpublic %s(%s) {%s\n\t}' % (name, params, assigns))
        for _, typ, _, v in comps:
            if not depth0(r'\b' + v + r'\s*\(\s*\)\s*\{'):
                members.append('\tpublic %s %s() { return %s; }' % (typ, v, v))
        wild = '<' + ', '.join('?' for _ in split_top(gen[1:-1], code_mask(gen[1:-1]))) + '>' if gen else ''
        if not depth0(r'\bboolean\s+equals\s*\(\s*(final\s+)?Object\b'):
            if comps:
                cmp = ' && '.join(('%s == o.%s' if t in ('int', 'long', 'short', 'byte', 'char', 'boolean') else
                                   'Double.compare(%s, o.%s) == 0' if t == 'double' else
                                   'Float.compare(%s, o.%s) == 0' if t == 'float' else
                                   'java.util.Objects.equals(%s, o.%s)') % (v, v) for _, t, _, v in comps)
                members.append('\t@Override public boolean equals(Object other) {\n\t\tif (this == other) return true;\n\t\tif (!(other instanceof %s)) return false;\n\t\t%s%s o = (%s%s) other;\n\t\treturn %s;\n\t}' % (name, name, wild, name, wild, cmp))
            else:
                members.append('\t@Override public boolean equals(Object other) { return other instanceof %s; }' % name)
        if not depth0(r'\bint\s+hashCode\s*\(\s*\)'):
            members.append('\t@Override public int hashCode() { return java.util.Objects.hash(%s); }' % ', '.join(v for *_, v in comps))
        if not depth0(r'\bString\s+toString\s*\(\s*\)'):
            ts = ' + ", " + '.join('"%s=" + %s' % (v, ('java.util.Arrays.toString(%s)' % v) if False else v) for *_, v in comps)
            members.append('\t@Override public String toString() { return "%s[" + %s + "]"; }' % (name, ts if comps else '""'))
        header = mt.group('ind') + mt.group('pre') + ' '.join(mods) + ' class ' + name + gen + ((' ' + impl) if impl else '') + ' {'
        new = header + '\n' + '\n'.join(members) + '\n' + body + '}'
        src = src[:mt.start()] + new + src[bc + 1:]

# ---------------------------------------------------------------- switch
SEL_N = 0

def convert_switches(src):
    changed = True
    while changed:
        changed = False
        m = code_mask(src)
        # innermost-first: find a switch whose body contains an arrow case and no nested arrow switch
        cands = []
        for x in re.finditer(r'\bswitch\s*\(', m):
            po = x.end() - 1; pc = match(m, po, '(', ')')
            bo = m.find('{', pc)
            if m[pc + 1:bo].strip(): continue
            bc = match(m, bo, '{', '}')
            body = m[bo + 1:bc]
            if not re.search(r'(^|[;{}:\s])(case\b[^;{}:]*?|default\s*)->', body): continue
            cands.append((x.start(), po, pc, bo, bc))
        if not cands: break
        # pick innermost (no other candidate strictly inside)
        inner = None
        for c in cands:
            if not any(o is not c and o[0] > c[3] and o[0] < c[4] for o in cands): inner = c; break
        s0, po, pc, bo, bc = inner
        sel = src[po + 1:pc]
        body = src[bo + 1:bc]; bmask = m[bo + 1:bc]
        arms = parse_arms(body, bmask)
        expr = is_expression(m, s0)
        out = []
        has_default = any(a[0] is None for a in arms)
        for labels, kind, content in arms:
            lab = ' '.join('case %s:' % l.strip() for l in labels) if labels is not None else 'default:'
            if expr:
                if kind == 'expr':
                    stmt = 'return %s;' % content.strip()
                elif kind == 'throw':
                    stmt = content.strip()
                else:
                    stmt = re.sub(r'\byield\b', 'return', content)
                out.append('%s %s' % (lab, stmt))
            else:
                if kind == 'block':
                    stmt = content + (' break;' if completes(content) else '')
                elif kind == 'throw':
                    stmt = content.strip()
                else:
                    stmt = content.strip() + '; break;'
                out.append('%s %s' % (lab, stmt))
        if expr and not has_default:
            out.append('default: throw new IncompatibleClassChangeError();')
        if expr:
            global SEL_N
            SEL_N += 1
            v = '__sel%d' % SEL_N
            sw = 'switch (%s) {\n%s\n}' % (v, '\n'.join(out))
            fn = 'onDouble' if re.search(r'\bdouble\s+\w+\s*=\s*$', m[:s0]) else 'on'
            rep = 'gg.feral.burrow.Java11Compat.%s(%s, %s -> { %s })' % (fn, sel.strip(), v, sw)
        else:
            sw = 'switch (%s) {\n%s\n}' % (sel, '\n'.join(out))
        if expr:
            pass
        else:
            rep = sw
        src = src[:s0] + rep + src[bc + 1:]
        changed = True
    return src

def completes(block):
    """Rough: a block whose last statement is return/throw/continue/break does not complete normally."""
    b = code_mask(block).strip()
    if b.startswith('{') and b.endswith('}'): b = b[1:-1].strip()
    last = re.split(r';', b.rstrip(';').rstrip())[-1] if b else ''
    # last statement keyword search on the final top-level statement
    tail = b.rstrip()
    mm = re.search(r'(?:^|[;{}])\s*(return|throw|continue|break)\b[^;{}]*;\s*$', tail)
    return not mm

def parse_arms(body, bmask):
    arms = []; i = 0; n = len(body)
    pat = re.compile(r'\s*(case\b|default\b)')
    while True:
        x = pat.match(bmask, i)
        if not x:
            if bmask[i:].strip(): raise ValueError('unparsed switch body: ' + body[i:i + 80])
            break
        j = x.end()
        arrow = bmask.find('->', j)
        colon = bmask.find(':', j)
        if arrow < 0 or (0 <= colon < arrow and x.group(1) == 'default'):
            raise ValueError('mixed switch: ' + body[x.start():x.start() + 80])
        labels = None if x.group(1).startswith('default') else [l for l in split_top(body[j:arrow], bmask[j:arrow])]
        k = arrow + 2
        while bmask[k].isspace(): k += 1
        if bmask[k] == '{':
            e = match(bmask, k, '{', '}')
            arms.append((labels, 'block', body[k:e + 1])); i = e + 1
        else:
            d = 0; e = k
            while e < n:
                ch = bmask[e]
                if ch in '({[': d += 1
                elif ch in ')}]': d -= 1
                elif ch == ';' and d == 0: break
                e += 1
            content = body[k:e + 1]
            kind = 'throw' if re.match(r'throw\b', bmask[k:]) else 'expr'
            arms.append((labels, kind, content if kind == 'throw' else body[k:e])); i = e + 1
    return arms

def is_expression(m, s0):
    before = m[:s0].rstrip()
    if before.endswith('->'): return True          # an arrow arm's value is an expression (statements need a block)
    if before.endswith(':') and re.search(r'(\bcase\b[^;:{}]*|\bdefault\s*):$', before[-120:]): return False
    return bool(re.search(r'(=|\breturn|\(|,|\?|:|\+|&&|\|\|)$', before))

# ---------------------------------------------------------------- misc
def convert_misc(src):
    m = code_mask(src)
    out = []; last = 0
    for x in re.finditer(r'(?<!Collectors)\.toList\(\)', m):
        out.append(src[last:x.start()]); out.append('.collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList))'); last = x.end()
    out.append(src[last:]); src = ''.join(out)
    src = re.sub(r'\bsealed\s+(interface|class)', r'\1', src)
    src = re.sub(r'\bnon-sealed\s+', '', src)
    m = code_mask(src)
    src = re.sub(r'\s+permits\s+[\w.,\s]+(?=\{)', ' ', src) if 'permits' in m else src
    # multi-label classic case "case A, B:" -> "case A: case B:"
    def ml(x):
        labs = [l.strip() for l in x.group(1).split(',')]
        return x.group(0)[:x.start(1) - x.start(0) - 5] + ' '.join('case %s:' % l for l in labs)
    src = re.sub(r'\bcase\s+([A-Z_][\w.]*(?:\s*,\s*[A-Z_][\w.]*)+)\s*:', lambda x: ' '.join('case %s:' % l.strip() for l in x.group(1).split(',')), src)
    return src

def main(paths):
    report = []
    for p in paths:
        s = open(p, encoding='utf-8').read(); o = s
        s = convert_record(s)
        s = convert_switches(s)
        s = convert_misc(s)
        if s != o: open(p, 'w', encoding='utf-8').write(s)
        mm = code_mask(s)
        if re.search(r'instanceof\s+[A-Z][\w.<>?, ]*\s+[a-z]\w*\s*[)&|;:?]', mm): report.append('pattern-instanceof ' + p)
        if '"""' in s: report.append('text-block ' + p)
        if '__T__' in s: report.append('switch-expr-type ' + p)
    print('\n'.join(report))

if __name__ == '__main__':
    main(sys.argv[1:])
