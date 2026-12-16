package gg.feral.burrow.deathkeep;

import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * TPT-WILD-NATIVE-S2: per-item death rules learned ONLY from native captures (evidence tier C).
 *
 * <p>Nothing here comes from prices, the Wiki or guesses. Every fact keeps the capture IDs that taught it.
 * Two captures that disagree make that fact a CONFLICT, which the model treats as UNKNOWN.
 *
 * <ul>
 *   <li><b>Ranking:</b> each capture says "every protected item outranks every other carried item". Only those
 *       relations (and their transitive closure) are known. No value is invented.</li>
 *   <li><b>Fate:</b> the category of each unprotected item, keyed by PvP, beyond-level-20 and %ironman.</li>
 *   <li><b>Grave fee:</b> per-unit fee (marker quantity - 1), keyed by %ironman.</li>
 *   <li><b>Guide risk:</b> each capture is one linear equation "sum of non-kept items' guide values = VALUE".
 *       A new set's risk is known only when its item vector is an exact combination of observed equations.</li>
 *   <li><b>Exact kit:</b> a capture of the same carried set, toggles and %ironman is its own answer.</li>
 * </ul>
 */
public final class DeathKeepRuleTable {

    /** Scenario key for an unprotected item's fate. Skull and Protect Item only change WHICH items are protected. */
    public static final class FateKey {
	private final boolean pvp;
	private final boolean beyond20;
	private final Integer ironman;
	public FateKey(boolean pvp, boolean beyond20, Integer ironman) {
		this.pvp = pvp;
		this.beyond20 = beyond20;
		this.ironman = ironman;
	}
	public boolean pvp() { return pvp; }
	public boolean beyond20() { return beyond20; }
	public Integer ironman() { return ironman; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof FateKey)) return false;
		FateKey o = (FateKey) other;
		return pvp == o.pvp && beyond20 == o.beyond20 && java.util.Objects.equals(ironman, o.ironman);
	}
	@Override public int hashCode() { return java.util.Objects.hash(pvp, beyond20, ironman); }
	@Override public String toString() { return "FateKey[" + "pvp=" + pvp + ", " + "beyond20=" + beyond20 + ", " + "ironman=" + ironman + "]"; }
}

    /** A learned value with its evidence. {@code conflict} means captures disagreed; the value is then unusable. */
    public static final class Fact<T> {
	private final T value;
	private final List<String> evidence;
	private final boolean conflict;
	public Fact(T value, List<String> evidence, boolean conflict) {
		this.value = value;
		this.evidence = evidence;
		this.conflict = conflict;
	}
	public T value() { return value; }
	public List<String> evidence() { return evidence; }
	public boolean conflict() { return conflict; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Fact)) return false;
		Fact<?> o = (Fact<?>) other;
		return java.util.Objects.equals(value, o.value) && java.util.Objects.equals(evidence, o.evidence) && conflict == o.conflict;
	}
	@Override public int hashCode() { return java.util.Objects.hash(value, evidence, conflict); }
	@Override public String toString() { return "Fact[" + "value=" + value + ", " + "evidence=" + evidence + ", " + "conflict=" + conflict + "]"; }

        Fact<T> with(T v, String id) {
            List<String> ev = new ArrayList<>(evidence);
            ev.add(id);
            return new Fact<>(value, ev, conflict || !Objects.equals(value, v));
        }
        public boolean usable() { return !conflict; }
    }

    private final Map<Integer, Set<Integer>> below = new HashMap<>();
    private final Map<Integer, Map<FateKey, Fact<DeathKeepCategory>>> fates = new TreeMap<>();
    private final Map<Integer, Map<Integer, Fact<Long>>> fees = new TreeMap<>();
    private final RiskSystem risk = new RiskSystem();
    private final Map<List<Object>, Fact<DeathKeepObservation>> exact = new HashMap<>();
    private final List<String> conflicts = new ArrayList<>();
    private final List<String> sources = new ArrayList<>();
    private final List<String> skipped = new ArrayList<>();

    private DeathKeepRuleTable() {}

    public static DeathKeepRuleTable learn(Collection<DeathKeepObservation> observations) {
        DeathKeepRuleTable t = new DeathKeepRuleTable();
        for (DeathKeepObservation o : observations) if (o != null) t.add(o);
        t.risk.solve();
        if (t.risk.inconsistent) t.conflicts.add("GUIDE_RISK_NOT_ADDITIVE: observed equations contradict each other");
        for (int a : t.below.keySet())
            for (int b : t.below.keySet())
                if (a < b && t.reaches(a, b) && t.reaches(b, a)) t.conflicts.add("RANK_CYCLE " + a + " <-> " + b);
        return t;
    }

    private void add(DeathKeepObservation o) {
        Set<Integer> prot = new HashSet<>(o.protectedIds());
        if (!o.carried().keySet().containsAll(prot)) { skipped.add(o.id() + ": protected item not carried"); return; }
        sources.add(o.id());
        // Ranking: protected > every other carried, ranked item.
        for (int p : prot)
            for (int c : o.carried().keySet())
                if (!prot.contains(c) && rankedIn(o, c)) below.computeIfAbsent(p, k -> new HashSet<>()).add(c);
        for (int c : o.carried().keySet()) below.computeIfAbsent(c, k -> new HashSet<>());
        addExact(o, prot);
        FateKey key = new FateKey(o.scenario().pvp(), o.scenario().beyond20(), o.ironman());
        for (DeathKeepObservation.Outcome out : o.outcomes().values()) {
            Map<FateKey, Fact<DeathKeepCategory>> m = fates.computeIfAbsent(out.itemId(), k -> new HashMap<>());
            Fact<DeathKeepCategory> f = m.get(key);
            Fact<DeathKeepCategory> nf = f == null ? new Fact<>(out.category(), List.of(o.id()), false) : f.with(out.category(), o.id());
            if (nf.conflict() && (f == null || !f.conflict())) conflicts.add("FATE " + out.itemId() + " " + key);
            m.put(key, nf);
            if ((out.category() == DeathKeepCategory.GRAVE || out.category() == DeathKeepCategory.GRAVE_DOWNGRADED)
                && out.perUnitValue() != null && o.ironman() != null) {
                Map<Integer, Fact<Long>> fm = fees.computeIfAbsent(out.itemId(), k -> new HashMap<>());
                Fact<Long> ff = fm.get(o.ironman());
                Fact<Long> nff = ff == null ? new Fact<>(out.perUnitValue(), List.of(o.id()), false) : ff.with(out.perUnitValue(), o.id());
                if (nff.conflict() && (ff == null || !ff.conflict())) conflicts.add("FEE " + out.itemId() + " ironman=" + o.ironman());
                fm.put(o.ironman(), nff);
            }
        }
        Map<Integer, Integer> vector = riskVector(o);
        if (vector != null) risk.add(vector, o.guideRisk(), o.id());
    }

    /** Only a capture that accounts for every carried item exactly once; protected stacks stay unknown. */
    private void addExact(DeathKeepObservation o, Set<Integer> prot) {
        if (o.ironman() == null) return;
        for (int item : o.carried().keySet())
            if (prot.contains(item) == o.outcomes().containsKey(item) || prot.contains(item) && o.carried().get(item) != 1) return;
        List<Object> key = exactKey(o.scenario(), o.ironman(), o.carried());
        Fact<DeathKeepObservation> prior = exact.get(key);
        boolean conflict = prior != null && (prior.conflict() || !sameResult(prior.value(), o));
        List<String> evidence = new ArrayList<>(prior == null ? List.of() : prior.evidence());
        evidence.add(o.id());
        exact.put(key, new Fact<>(o, List.copyOf(evidence), conflict));
    }

    private static List<Object> exactKey(DeathKeepObservation.Scenario s, int ironman, Map<Integer, Integer> carried) {
        return List.of(s.skulled(), s.protectItem(), s.pvp(), s.beyond20(), ironman, new TreeMap<>(carried));
    }

    private static boolean sameResult(DeathKeepObservation a, DeathKeepObservation b) {
        return new HashSet<>(a.protectedIds()).equals(new HashSet<>(b.protectedIds())) && a.outcomes().equals(b.outcomes())
            && a.fee() == b.fee() && a.guideRisk() == b.guideRisk();
    }

    /** The native result for exactly this kit and scenario, or null when none was captured or captures disagree. */
    public DeathKeepObservation exact(DeathKeepObservation.Scenario scenario, Integer ironman, Map<Integer, Integer> carried) {
        Fact<DeathKeepObservation> f = ironman == null ? null : exact.get(exactKey(scenario, ironman, carried));
        return f == null || !f.usable() ? null : f.value();
    }

    /** Items that took a non-ranked path (kept by an item rule) say nothing about ranking. */
    private static boolean rankedIn(DeathKeepObservation o, int item) {
        DeathKeepObservation.Outcome out = o.outcomes().get(item);
        return out == null || !keptByRule(out.category());
    }

    /** Public form of the kept-by-item-rule test (always kept, kept downgraded, kept without ornament, bond). */
    public static boolean isKeptByRule(DeathKeepCategory c) { return keptByRule(c); }

    static boolean keptByRule(DeathKeepCategory c) {
        return c == DeathKeepCategory.ALWAYS_KEPT || c == DeathKeepCategory.KEPT_DOWNGRADED
            || c == DeathKeepCategory.KEPT_ORNAMENT_LOST || c == DeathKeepCategory.CLIENT_BOND_KEPT;
    }

    /**
     * Non-kept item vector for the risk equation. Null (no equation) when a protected item is a stack or any item was
     * kept by an item rule: how those count in guide risk is not established (research §2.3).
     */
    static Map<Integer, Integer> riskVector(DeathKeepObservation o) {
        Map<Integer, Integer> v = new TreeMap<>();
        for (var e : o.carried().entrySet()) {
            if (o.protectedIds().contains(e.getKey())) {
                if (e.getValue() != 1) return null;
                continue;
            }
            DeathKeepObservation.Outcome out = o.outcomes().get(e.getKey());
            if (out != null && keptByRule(out.category())) return null;
            v.put(e.getKey(), e.getValue());
        }
        return v;
    }

    /** True only when captures (transitively) show {@code a} ranked above {@code b} and never the reverse. */
    public boolean outranks(int a, int b) {
        return reaches(a, b) && !reaches(b, a);
    }

    private boolean reaches(int a, int b) {
        if (a == b) return false;
        Deque<Integer> q = new ArrayDeque<>(below.getOrDefault(a, Set.of()));
        Set<Integer> seen = new HashSet<>();
        while (!q.isEmpty()) {
            int x = q.poll();
            if (x == b) return true;
            if (seen.add(x)) q.addAll(below.getOrDefault(x, Set.of()));
        }
        return false;
    }

    public Fact<DeathKeepCategory> fate(int item, FateKey key) {
        Map<FateKey, Fact<DeathKeepCategory>> m = fates.get(item);
        return m == null ? null : m.get(key);
    }

    public Fact<Long> fee(int item, Integer ironman) {
        Map<Integer, Fact<Long>> m = fees.get(item);
        return m == null || ironman == null ? null : m.get(ironman);
    }

    /** Guide risk for a non-kept item vector, or null when observed captures do not determine it. */
    public Long risk(Map<Integer, Integer> vector) { return risk.value(vector); }

    /** Single-item guide values the captures pin down exactly (for reports). */
    public Map<Integer, Long> solvedItemValues() {
        Map<Integer, Long> out = new TreeMap<>();
        for (int item : risk.columns()) {
            Long v = risk.value(Map.of(item, 1));
            if (v != null) out.put(item, v);
        }
        return out;
    }

    public List<String> conflicts() { return List.copyOf(conflicts); }
    public List<String> sources() { return List.copyOf(sources); }
    public List<String> skipped() { return List.copyOf(skipped); }
    public Set<Integer> knownItems() { return new TreeSet<>(below.keySet()); }

    // ---------------------------------------------------------------------------------------------------------

    /** Exact rational linear algebra over the observed risk equations. */
    private static final class RiskSystem {
        private final List<Map<Integer, Integer>> rows = new ArrayList<>();
        private final List<Long> rhs = new ArrayList<>();
        private final List<Integer> cols = new ArrayList<>();
        private final List<Frac[]> rref = new ArrayList<>();
        private final List<Integer> pivots = new ArrayList<>();
        boolean inconsistent;

        void add(Map<Integer, Integer> v, long b, String id) {
            rows.add(v);
            rhs.add(b);
            for (int c : v.keySet()) if (!cols.contains(c)) cols.add(c);
        }

        List<Integer> columns() { return List.copyOf(cols); }

        void solve() {
            cols.sort(Integer::compare);
            int n = cols.size();
            List<Frac[]> m = new ArrayList<>();
            for (int r = 0; r < rows.size(); r++) {
                Frac[] row = new Frac[n + 1];
                for (int c = 0; c < n; c++) row[c] = Frac.of(rows.get(r).getOrDefault(cols.get(c), 0));
                row[n] = Frac.of(rhs.get(r));
                m.add(row);
            }
            int r = 0;
            for (int c = 0; c < n && r < m.size(); c++) {
                int p = -1;
                for (int k = r; k < m.size(); k++) if (!m.get(k)[c].zero()) { p = k; break; }
                if (p < 0) continue;
                Frac[] tmp = m.get(p); m.set(p, m.get(r)); m.set(r, tmp);
                Frac[] pr = m.get(r);
                Frac inv = pr[c].inverse();
                for (int k = 0; k <= n; k++) pr[k] = pr[k].mul(inv);
                for (int k = 0; k < m.size(); k++) {
                    if (k == r || m.get(k)[c].zero()) continue;
                    Frac f = m.get(k)[c];
                    for (int j = 0; j <= n; j++) m.get(k)[j] = m.get(k)[j].sub(f.mul(pr[j]));
                }
                pivots.add(c);
                r++;
            }
            for (int k = 0; k < m.size(); k++) {
                boolean allZero = true;
                for (int c = 0; c < n; c++) if (!m.get(k)[c].zero()) { allZero = false; break; }
                if (allZero && !m.get(k)[n].zero()) inconsistent = true;
            }
            for (int k = 0; k < r; k++) rref.add(m.get(k));
        }

        Long value(Map<Integer, Integer> vector) {
            if (inconsistent) return null;
            int n = cols.size();
            Frac[] v = new Frac[n];
            for (int c = 0; c < n; c++) v[c] = Frac.of(vector.getOrDefault(cols.get(c), 0));
            for (int item : vector.keySet()) if (vector.get(item) != 0 && !cols.contains(item)) return null;
            Frac total = Frac.of(0);
            for (int k = 0; k < rref.size(); k++) {
                int pc = pivots.get(k);
                Frac coef = v[pc];
                if (coef.zero()) continue;
                Frac[] row = rref.get(k);
                for (int c = 0; c < n; c++) v[c] = v[c].sub(coef.mul(row[c]));
                total = total.add(coef.mul(row[n]));
            }
            for (Frac f : v) if (!f.zero()) return null;
            return total.isInteger() ? total.longValue() : null;
        }
    }

    private static final class Frac {
	private final BigInteger n;
	private final BigInteger d;
	public Frac(BigInteger n, BigInteger d) {
		this.n = n;
		this.d = d;
	}
	public BigInteger n() { return n; }
	public BigInteger d() { return d; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Frac)) return false;
		Frac o = (Frac) other;
		return java.util.Objects.equals(n, o.n) && java.util.Objects.equals(d, o.d);
	}
	@Override public int hashCode() { return java.util.Objects.hash(n, d); }
	@Override public String toString() { return "Frac[" + "n=" + n + ", " + "d=" + d + "]"; }

        static Frac of(long v) { return new Frac(BigInteger.valueOf(v), BigInteger.ONE); }
        static Frac norm(BigInteger n, BigInteger d) {
            if (d.signum() < 0) { n = n.negate(); d = d.negate(); }
            BigInteger g = n.gcd(d);
            if (g.signum() == 0) return new Frac(BigInteger.ZERO, BigInteger.ONE);
            return new Frac(n.divide(g), d.divide(g));
        }
        boolean zero() { return n.signum() == 0; }
        Frac add(Frac o) { return norm(n.multiply(o.d).add(o.n.multiply(d)), d.multiply(o.d)); }
        Frac sub(Frac o) { return norm(n.multiply(o.d).subtract(o.n.multiply(d)), d.multiply(o.d)); }
        Frac mul(Frac o) { return norm(n.multiply(o.n), d.multiply(o.d)); }
        Frac inverse() { return norm(d, n); }
        boolean isInteger() { return d.equals(BigInteger.ONE); }
        long longValue() { return n.longValueExact(); }
    }
}
