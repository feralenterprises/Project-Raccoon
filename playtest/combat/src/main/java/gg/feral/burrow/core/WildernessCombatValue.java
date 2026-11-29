package gg.feral.burrow.core;

import gg.feral.burrow.bib.SlayerTask;
import gg.feral.burrow.core.BestBankPlanner.GearCell;
import gg.feral.burrow.core.BestBankPlanner.Plan;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import java.util.*;
import java.util.function.IntFunction;

/**
 * FGL-P0-INTELLIGENCE-REPAIR / FGL-P0-FINAL-VERIFY: what each restricted worn item is worth in THIS fight, measured
 * with the same Feral Gear Lab engine that picks the gear (no second scorer).
 *
 * <p>For every worn item of the max-DPS set that the Wilderness kit rule would restrict, the item alone is removed from
 * the trusted stock and Feral Gear Lab re-picks the whole set. The DPS difference is that item's combat contribution.
 * The kit WANTS to protect the items that carry the damage. That is a preference only: what the game protects is
 * {@link WildernessProtection}'s job.
 *
 * <p>Weapon comparisons are made inside the final kit (same evidence, same restrictions, same combat assumptions):
 * the unrestricted full-bank DPS is shown separately and never compared against a restricted kit as if equivalent.
 *
 * <p>Deterministic. All selections go through one per-plan {@link Memo}, so an identical stock is never optimized
 * twice in one plan; nothing is cached across plans (the preloader already caches whole plans and drops them when
 * evidence, levels, settings, boss, method or the Wilderness model change).
 */
final class WildernessCombatValue {
    private WildernessCombatValue() {}

    static final String[] SLOTS = {"Head", "Cape", "Neck", "Ammo", "Weapon", "Body", "Shield", "Legs", "Hands", "Feet", "Ring"};

    /** One plan's Feral Gear Lab selections, keyed by the exact stock. Not shared between plans or threads. */
    static final class Memo {
        final String boss, method; final Tier tier; final AccountContext ctx; final Map<Integer, String> names;
        final OwnedGearStats.Focus focus; final SlayerTask task; final AttackType attackType; final CombatAssumptions assumptions;
        final TieredOutfitterCatalog.Selection chosen;
        private final Map<BankEvidence, FeralGearLabBestBank.Selection> cache = new HashMap<>();
        int runs;
        Memo(String boss, String method, Tier tier, AccountContext ctx, Map<Integer, String> names, OwnedGearStats.Focus focus,
             SlayerTask task, AttackType attackType, CombatAssumptions assumptions) {
            this.boss = boss; this.method = method; this.tier = tier; this.ctx = ctx; this.names = names; this.focus = focus;
            this.task = task; this.attackType = attackType; this.assumptions = assumptions;
            this.chosen = TieredOutfitterCatalog.find(boss, method, tier);
        }
        FeralGearLabBestBank.Selection select(BankEvidence evidence) {
            if (chosen == null) return null;
            return cache.computeIfAbsent(evidence, e -> {
                runs++;
                return FeralGearLabBestBank.select(boss, method, tier, chosen.profile(), e, ctx, names, focus, task, attackType, assumptions);
            });
        }
    }

    /**
     * gain: per restricted worn item the kit chose to want protected, the DPS it adds to the restricted kit at the
     * point it was added (greedy order); other candidates map to 0. baseDps/baseWeapon: the unrestricted full set.
     */
    static final class Result {
	private final double baseDps;
	private final int baseWeapon;
	private final Map<Integer, Double> gain;
	public Result(double baseDps, int baseWeapon, Map<Integer, Double> gain) {
		this.baseDps = baseDps;
		this.baseWeapon = baseWeapon;
		this.gain = gain;
	}
	public double baseDps() { return baseDps; }
	public int baseWeapon() { return baseWeapon; }
	public Map<Integer, Double> gain() { return gain; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Result)) return false;
		Result o = (Result) other;
		return Double.compare(baseDps, o.baseDps) == 0 && baseWeapon == o.baseWeapon && java.util.Objects.equals(gain, o.gain);
	}
	@Override public int hashCode() { return java.util.Objects.hash(baseDps, baseWeapon, gain); }
	@Override public String toString() { return "Result[" + "baseDps=" + baseDps + ", " + "baseWeapon=" + baseWeapon + ", " + "gain=" + gain + "]"; }

        static final Result NONE = new Result(Double.NaN, -1, Map.of());
        boolean measured() { return !Double.isNaN(baseDps); }
        /** Kept for callers that read the old name: the in-kit gain map. */
        Map<Integer, Double> dpsLoss() { return gain; }
    }

    /**
     * FGL-P0-FINAL-VERIFY: choose which restricted items the kit wants protected INSIDE the restricted kit. Start
     * from the trusted stock with every restricted item withheld, then {@code keep} times add back the candidate (a
     * restricted item the max-DPS set wears) that raises Feral Gear Lab's kit DPS most; ties keep slot order.
     * Removing one item from the full set is not additive (a near-equal substitute hides a weapon's value), which is
     * how a Callisto kit once protected a glory and left the Zombie axe out.
     */
    static Result measure(Memo memo, BankEvidence evidence, Plan solved, WildernessDeathRisk risk) {
        if (memo == null || memo.chosen == null || solved == null || risk == null || evidence == null
            || HybridRosters.find(memo.boss, memo.method) != null) return Result.NONE;
        var base = memo.select(evidence);
        if (base == null || !base.ok()) return Result.NONE;
        Map<Integer, String> n = new HashMap<>(memo.names == null ? Map.of() : memo.names);
        for (GearCell c : solved.gear()) if (c.shown() != null) n.putIfAbsent(c.shown().id(), c.shown().name());
        Map<Integer, Integer> owned = evidence.combined();
        Set<Integer> restricted = new LinkedHashSet<>();
        for (var e : owned.entrySet()) if (risk.restricted(e.getKey(), n, e.getValue())) restricted.add(e.getKey());
        List<Integer> candidates = new ArrayList<>();
        for (GearCell c : solved.gear())
            if (c.shown() != null && c.status().physicallyOwned() && restricted.contains(c.shown().id()) && !candidates.contains(c.shown().id()))
                candidates.add(c.shown().id());
        Map<Integer, Double> gain = new LinkedHashMap<>();
        for (int id : candidates) gain.put(id, 0.0);
        List<Integer> chosen = new ArrayList<>();
        double current = dps(memo.select(kitWith(evidence, restricted, chosen)));
        for (int round = 0; round < risk.keepCount() && chosen.size() < candidates.size(); round++) {
            Integer best = null; double bestDps = current;
            for (int id : candidates) {
                if (chosen.contains(id)) continue;
                List<Integer> trial = new ArrayList<>(chosen); trial.add(id);
                double d = dps(memo.select(kitWith(evidence, restricted, trial)));
                if (d > bestDps + 1e-9) { best = id; bestDps = d; }
            }
            if (best == null) break;
            chosen.add(best);
            gain.put(best, bestDps - current);
            current = bestDps;
        }
        var w = base.at(4);
        return new Result(base.damagePerSecond(), w == null ? -1 : w.itemId(), Collections.unmodifiableMap(gain));
    }

    private static BankEvidence kitWith(BankEvidence evidence, Set<Integer> restricted, List<Integer> allowed) {
        Set<Integer> drop = new LinkedHashSet<>(restricted);
        drop.removeAll(allowed);
        return without(evidence, drop);
    }

    private static double dps(FeralGearLabBestBank.Selection s) { return s != null && s.ok() ? s.damagePerSecond() : 0; }

    /**
     * One owner-readable line, every number from the same final kit: the weapon worn, the next feasible weapon in that
     * kit (same stock minus the weapon, so the alternative also covers a lower-exposure choice), the DPS difference,
     * the weapon's protection outcome, and separately the unrestricted full-bank figure.
     */
    static String weaponDecision(Memo memo, Result r, BankEvidence kitEvidence, WildernessProtection.Report report,
                                 Map<Integer, String> names, IntFunction<String> notCarriedWhy) {
        if (memo == null || kitEvidence == null) return null;
        var kit = memo.select(kitEvidence);
        if (kit == null || !kit.ok() || kit.at(4) == null) return null;
        var w = kit.at(4);
        var alt = memo.select(without(kitEvidence, Set.of(w.itemId())));
        StringBuilder out = new StringBuilder(String.format(Locale.ROOT, "Wilderness weapon: %s, %.2f DPS in this kit", w.name(), kit.damagePerSecond()));
        if (alt != null && alt.ok() && alt.at(4) != null)
            out.append(String.format(Locale.ROOT, " · next feasible in the same kit: %s, %.2f DPS (%s%.2f)", alt.at(4).name(),
                alt.damagePerSecond(), kit.damagePerSecond() >= alt.damagePerSecond() ? "−" : "+",
                Math.abs(kit.damagePerSecond() - alt.damagePerSecond())));
        else out.append(" · no other owned weapon fits this kit");
        if (report != null) out.append(" · protection: ").append(report.fate(w.itemId()).label);
        if (r != null && r.measured()) {
            if (r.baseWeapon() > 0 && r.baseWeapon() != w.itemId()) {
                String bn = names == null ? null : names.get(r.baseWeapon());
                out.append(String.format(Locale.ROOT, " · strongest owned set (%.2f DPS, unrestricted) uses %s, not carried: %s",
                    r.baseDps(), bn == null ? "item " + r.baseWeapon() : bn, notCarriedWhy == null ? "restricted" : notCarriedWhy.apply(r.baseWeapon())));
            } else out.append(String.format(Locale.ROOT, " · unrestricted full bank: %.2f DPS (not a Wilderness kit)", r.baseDps()));
        }
        return out.toString();
    }

    /**
     * Every equipment slot the final kit leaves empty, with the reason: an owned item withheld (and why), or no owned
     * item that can be added at the same DPS. Null when no slot is empty.
     */
    static String emptySlots(Plan solved, Plan kitPlan, Map<Integer, String> names, IntFunction<String> withheldWhy) {
        List<String> withheld = new ArrayList<>();
        int noDps = 0;
        for (int i = 0; i < Math.min(SLOTS.length, kitPlan.gear().size()); i++) {
            GearCell k = kitPlan.gear().get(i);
            if (k.shown() != null && k.status().physicallyOwned()) continue;
            GearCell s = solved.gear().get(i);
            if (s.shown() != null && s.status().physicallyOwned()) {
                String name = names == null ? null : names.get(s.shown().id());
                withheld.add(SLOTS[i] + ": " + (name == null ? s.shown().name() : name) + " withheld (" + withheldWhy.apply(s.shown().id()) + ")");
            } else noDps++;
        }
        if (withheld.isEmpty() && noDps == 0) return null;
        StringBuilder out = new StringBuilder("Empty slots in this kit");
        if (!withheld.isEmpty()) out.append(": ").append(String.join("; ", withheld));
        if (noDps > 0) out.append(withheld.isEmpty() ? ": " : "; ").append(noDps)
            .append(noDps == 1 ? " slot has" : " slots have").append(" no compatible addition at the chosen DPS");
        return out.toString();
    }

    static BankEvidence without(BankEvidence e, Collection<Integer> drop) {
        Map<Integer, Integer> bank = new TreeMap<>(e.bank()), inv = new TreeMap<>(e.inventory()), eq = new TreeMap<>(e.equipment());
        bank.keySet().removeAll(drop); inv.keySet().removeAll(drop); eq.keySet().removeAll(drop);
        return new BankEvidence(bank, inv, eq, e.population(), e.observedAtMillis(), e.bankStillOpen(), e.stale(),
            e.carriedAtMillis(), e.carriedObserved());
    }
}
