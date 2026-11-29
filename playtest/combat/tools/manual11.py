#!/usr/bin/env python3
"""Hand conversions (Java 17 -> 11) that the mechanical translator leaves: pattern-matching instanceof, text blocks,
Java 17 APIs (HexFormat) and a switch expression mixing int arms into a double. Run after down11.py, from the
source root that contains gg/feral/burrow. Every replacement must match exactly once (fails loudly otherwise)."""
import re, sys, os

root = sys.argv[1]
def sub(p, a, b, count=1):
    p = os.path.join(root, 'gg/feral/burrow', p)
    t = open(p, encoding='utf-8').read()
    if t.count(a) != count: raise SystemExit('expected %d match(es) in %s for: %s (found %d)' % (count, p, a[:90], t.count(a)))
    open(p, 'w', encoding='utf-8').write(t.replace(a, b))

# deathkeep
sub('deathkeep/DeathKeepDecoder.java', 'if (args.length == 11 && args[0] instanceof Integer id && id == SCRIPT_INIT) o = 1;',
    'if (args.length == 11 && args[0] instanceof Integer && (Integer) args[0] == SCRIPT_INIT) o = 1;')
sub('deathkeep/DeathKeepDecoder.java', '''|| !(args[o + 4] instanceof String banner))
            return DeathKeepCapture.Toggles.unavailable();''', '''|| !(args[o + 4] instanceof String))
            return DeathKeepCapture.Toggles.unavailable();
        String banner = (String) args[o + 4];''')
sub('deathkeep/DeathKeepDecoder.java', 'private static Integer asInt(Object o) { return o instanceof Integer i ? i : null; }',
    'private static Integer asInt(Object o) { return o instanceof Integer ? (Integer) o : null; }')
sub('deathkeep/DeathKeepDecoder.java', 'if (onOp[i] instanceof String s) return s;', 'if (onOp[i] instanceof String) return (String) onOp[i];')
sub('deathkeep/DeathKeepJson.java', 'else if (v instanceof String s) str(b, s);', 'else if (v instanceof String) str(b, (String) v);')

# intelligence: the "if (!(x instanceof T v)) throw ...;" shape
P = re.compile(r'^(?P<ind>[ \t]*)if \(!\((?P<x>[^()]*(?:\([^()]*\))?[^()]*?) instanceof (?P<t>[A-Z][\w.]*(?:<[^>]*>)?) (?P<v>[a-z]\w*)\)\)\s*(?P<rest>throw [^;]*;)\s*$', re.M)
for f in ['intelligence/GearKnowledge.java', 'intelligence/IntelligenceCatalog.java']:
    p = os.path.join(root, 'gg/feral/burrow', f)
    t = open(p, encoding='utf-8').read()
    t = P.sub(lambda m: '%sif (!(%s instanceof %s)) %s\n%s%s %s = (%s) %s;' % (m['ind'], m['x'], m['t'], m['rest'], m['ind'], m['t'], m['v'], m['t'], m['x']), t)
    open(p, 'w', encoding='utf-8').write(t)
sub('intelligence/GearKnowledge.java', 'if (!(m.get("schema_version") instanceof Number n) || n.intValue()!=2)',
    'if (!(m.get("schema_version") instanceof Number) || ((Number) m.get("schema_version")).intValue()!=2)')
sub('intelligence/IntelligenceCatalog.java', 'if (!(m.get("schema_version") instanceof Number v) || v.intValue()!=1)',
    'if (!(m.get("schema_version") instanceof Number) || ((Number) m.get("schema_version")).intValue()!=1)')
sub('intelligence/GearKnowledge.java', '''                if (!(e.getKey() instanceof String key) || !(e.getValue() instanceof Number value) || value.doubleValue()!=value.intValue())
                    throw new IllegalArgumentException("Malformed skill gate");
                skills.put(key,value.intValue());''', '''                if (!(e.getKey() instanceof String) || !(e.getValue() instanceof Number)
                    || ((Number) e.getValue()).doubleValue()!=((Number) e.getValue()).intValue())
                    throw new IllegalArgumentException("Malformed skill gate");
                skills.put((String) e.getKey(),((Number) e.getValue()).intValue());''')
sub('intelligence/GearKnowledge.java', '''        if (!(m.get(k) instanceof Number n) || n.doubleValue()!=n.intValue()) throw new IllegalArgumentException("Expected integer "+k);
        return n.intValue();''', '''        if (!(m.get(k) instanceof Number) || ((Number) m.get(k)).doubleValue()!=((Number) m.get(k)).intValue()) throw new IllegalArgumentException("Expected integer "+k);
        return ((Number) m.get(k)).intValue();''')

# core
sub('core/TripAccess.java', 'if (rule instanceof GrappleCrossing g) out = grapple(g, gear, inv, remaining, evidence, ctx, names);',
    'if (rule instanceof GrappleCrossing) out = grapple((GrappleCrossing) rule, gear, inv, remaining, evidence, ctx, names);')
sub('core/BestBankPlanner.java', 'if(o instanceof Map<?,?> m && m.get("item_id") instanceof Number n) out.add(n.intValue());',
    'if(o instanceof Map<?,?> && ((Map<?,?>) o).get("item_id") instanceof Number) out.add(((Number) ((Map<?,?>) o).get("item_id")).intValue());')
sub('core/ItemRequirementRegistry.java', 'if(wl instanceof Map<?,?> m) for(var e:m.entrySet())', 'if(wl instanceof Map<?,?>) for(var e:((Map<?,?>) wl).entrySet())')
sub('core/ItemRequirementRegistry.java', 'if(r.get("unlocks") instanceof List<?> l) for(Object u:l) unlocks.add(String.valueOf(u));',
    'if(r.get("unlocks") instanceof List<?>) for(Object u:(List<?>) r.get("unlocks")) unlocks.add(String.valueOf(u));')
sub('core/ItemRequirementRegistry.java', 'rev instanceof Number n?n.longValue():-1L', 'rev instanceof Number?((Number) rev).longValue():-1L')
sub('core/PathfinderAccountArchive.java', 'return HexFormat.of().formatHex(bytes);',
    'StringBuilder hex = new StringBuilder(bytes.length * 2);\n            for (byte x : bytes) hex.append(Character.forDigit((x >> 4) & 0xF, 16)).append(Character.forDigit(x & 0xF, 16));\n            return hex.toString();')

# text blocks -> literals (Java's algorithm: strip incidental indentation incl. the closing delimiter line; strip trailing spaces)
def text_blocks(f):
    p = os.path.join(root, 'gg/feral/burrow', f)
    t = open(p, encoding='utf-8').read()
    while '"""' in t:
        i = t.index('"""'); j = t.index('"""', i + 3)
        raw = t[i + 3:j]
        content = raw[raw.index('\n') + 1:]
        lines = content.split('\n')
        last_is_delim = lines[-1].strip() == ''
        sig = [l for l in lines[:-1] if l.strip()] + ([lines[-1]] if last_is_delim else [l for l in [lines[-1]] if l.strip()])
        ind = min((len(l) - len(l.lstrip(' \t')) for l in sig), default=0)
        out = [l[ind:].rstrip(' \t') for l in lines]
        text = '\n'.join(out[:-1]) + '\n' if last_is_delim else '\n'.join(out)
        if '\\\n' in text: raise SystemExit('line-continuation escape in ' + f)
        parts = text.split('\n'); pieces = []
        for k, pc in enumerate(parts):
            if k == len(parts) - 1 and pc == '': break
            pieces.append('"' + pc.replace('"', '\\"').replace('\\\\"', '\\"') + ('\\n' if k < len(parts) - 1 else '') + '"')
        t = t[:i] + ('\n        + '.join(pieces) if pieces else '""') + t[j + 3:]
    open(p, 'w', encoding='utf-8').write(t)
text_blocks('pathfinder/GuideData.java')
text_blocks('pathfinder/GuideQuestOrder.java')
# numeric switch expressions mixing int and double arms (Java 17 promotes to double)
sub('inventory/SupplySubstitutes.java', 'double minutes=pf.key().contains("venom")?gg.feral.burrow.Java11Compat.on(', 'double minutes=pf.key().contains("venom")?gg.feral.burrow.Java11Compat.onDouble(')
print('manual11: ok')
