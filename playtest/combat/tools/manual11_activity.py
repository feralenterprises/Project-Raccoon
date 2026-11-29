#!/usr/bin/env python3
"""Hand conversions for the Current Activity closure (negated instanceof bindings whose scope escapes the if).
Run after down11.py and before instanceof11.py, from the source root containing gg/feral/burrow."""
import sys, os
root = sys.argv[1]
def sub(p, a, b, count=1):
    p = os.path.join(root, 'gg/feral/burrow', p)
    t = open(p, encoding='utf-8').read()
    if t.count(a) != count: raise SystemExit('expected %d match(es) in %s for: %s (found %d)' % (count, p, a[:90], t.count(a)))
    open(p, 'w', encoding='utf-8').write(t.replace(a, b))

sub('core/CompletedSessionHistory.java', '''        if (!(root instanceof Map<?,?> m)) throw new IOException("root");
        if (!(m.get("schema") instanceof Number n) || (n.intValue() < 1 || n.intValue() > SCHEMA)) throw new IOException("schema");
        Object body = m.get("sessions");
        String digest = String.valueOf(m.get("sha256"));
        if (!(body instanceof List<?> list)) throw new IOException("sessions");''', '''        if (!(root instanceof Map<?,?>)) throw new IOException("root");
        Map<?,?> m = (Map<?,?>) root;
        if (!(m.get("schema") instanceof Number) || (((Number) m.get("schema")).intValue() < 1 || ((Number) m.get("schema")).intValue() > SCHEMA)) throw new IOException("schema");
        Number n = (Number) m.get("schema");
        Object body = m.get("sessions");
        String digest = String.valueOf(m.get("sha256"));
        if (!(body instanceof List<?>)) throw new IOException("sessions");
        List<?> list = (List<?>) body;''')
sub('core/CompletedSessionHistory.java', '''        if(!(value instanceof Map<?,?> m))return Activity.unknown();''', '''        if(!(value instanceof Map<?,?>))return Activity.unknown();
        Map<?,?> m = (Map<?,?>) value;''')
sub('core/CompletedSessionHistory.java', '''Object v = m.get(k); if (!(v instanceof Number n)) throw new IllegalArgumentException(k); return n; }''',
    '''Object v = m.get(k); if (!(v instanceof Number)) throw new IllegalArgumentException(k); return (Number) v; }''')
sub('core/WeeklyProgress.java', '''        if (!(root instanceof Map<?,?> m) || !(m.get("schema") instanceof Number n) || n.intValue() != SCHEMA) throw new IOException("schema");
        Object body = m.get("weeks");
        if (!(body instanceof Map<?,?> wm)) throw new IOException("weeks");''', '''        if (!(root instanceof Map<?,?>) || !(((Map<?,?>) root).get("schema") instanceof Number)
            || ((Number) ((Map<?,?>) root).get("schema")).intValue() != SCHEMA) throw new IOException("schema");
        Map<?,?> m = (Map<?,?>) root;
        Object body = m.get("weeks");
        if (!(body instanceof Map<?,?>)) throw new IOException("weeks");
        Map<?,?> wm = (Map<?,?>) body;''')

# a switch expression whose int literal arm feeds long arms (Java promotes; the generic helper cannot): run after down11
sub('core/activity/ProductionAdapter.java', '''case "bolts": return fletchedBolts(material, amount, inputs);
default: return 0;''', '''case "bolts": return fletchedBolts(material, amount, inputs);
default: return 0L;''')
