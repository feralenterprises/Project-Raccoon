package gg.feral.burrow.core;

import gg.feral.burrow.bib.SlayerTask;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.gearlab.TptOptimizerBridge;
import gg.feral.burrow.gearlab.data.GearItem;
import java.util.*;

/**
 * TPT-BGS-W05 diagnostic (owner live mismatch, Kree'arra). Pure: no RuneLite calls. Given what the host read on the
 * client thread, it answers "do TPT and Best Gear Setup see the same owned items, and if TPT had Best Gear Setup's
 * owned items, would it pick the same gear?". It runs the SAME adapter twice:
 * <ol>
 *   <li>on TPT's verified evidence (what Outfitter shows), and</li>
 *   <li>on Best Gear Setup's own persisted owned items (its RuneLite profile config: bank, inventory, worn, manual),
 *       with TPT's trust filter, levels, target, style and combat settings unchanged.</li>
 * </ol>
 * The first slot whose pick differs between the two runs is caused by owned-item inputs; a slot that still differs
 * from Best Gear Setup's on-screen result under (2) is caused by settings, version or TPT-only constraints.
 * No account names or hashes are written; item ids, levels and settings only.
 */
public final class BestBankDiagnostics {
    private BestBankDiagnostics() {}
    static final String[] SLOT = {"Head","Cape","Neck","Ammo","Weapon","Body","Shield","Legs","Gloves","Boots","Ring"};

    /** Best Gear Setup's persisted owned-item lists as read from RuneLite config (null = key absent). */
    public static final class ReferenceOwned {
	private final String group;
	private final Map<Integer,Long> bank;
	private final Map<Integer,Long> inventory;
	private final Map<Integer,Long> worn;
	private final Set<Integer> manual;
	public ReferenceOwned(String group, Map<Integer,Long> bank, Map<Integer,Long> inventory, Map<Integer,Long> worn, Set<Integer> manual) {
		this.group = group;
		this.bank = bank;
		this.inventory = inventory;
		this.worn = worn;
		this.manual = manual;
	}
	public String group() { return group; }
	public Map<Integer,Long> bank() { return bank; }
	public Map<Integer,Long> inventory() { return inventory; }
	public Map<Integer,Long> worn() { return worn; }
	public Set<Integer> manual() { return manual; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof ReferenceOwned)) return false;
		ReferenceOwned o = (ReferenceOwned) other;
		return java.util.Objects.equals(group, o.group) && java.util.Objects.equals(bank, o.bank) && java.util.Objects.equals(inventory, o.inventory) && java.util.Objects.equals(worn, o.worn) && java.util.Objects.equals(manual, o.manual);
	}
	@Override public int hashCode() { return java.util.Objects.hash(group, bank, inventory, worn, manual); }
	@Override public String toString() { return "ReferenceOwned[" + "group=" + group + ", " + "bank=" + bank + ", " + "inventory=" + inventory + ", " + "worn=" + worn + ", " + "manual=" + manual + "]"; }

        public boolean found() { return group != null; }
        public Map<Integer,Long> combined() {
            Map<Integer,Long> all = new TreeMap<>();
            for (var m : List.of(bank, inventory, worn)) m.forEach((k, v) -> all.merge(k, v, (a, b) -> a + b));
            for (int id : manual) all.merge(id, 1L, Math::max);
            return all;
        }
    }

    /** Raw carried containers read directly from the client at diagnosis time (null = container absent). */
    public static final class LiveCarried {
	private final Map<Integer,Integer> inventory;
	private final Map<Integer,Integer> worn;
	public LiveCarried(Map<Integer,Integer> inventory, Map<Integer,Integer> worn) {
		this.inventory = inventory;
		this.worn = worn;
	}
	public Map<Integer,Integer> inventory() { return inventory; }
	public Map<Integer,Integer> worn() { return worn; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof LiveCarried)) return false;
		LiveCarried o = (LiveCarried) other;
		return java.util.Objects.equals(inventory, o.inventory) && java.util.Objects.equals(worn, o.worn);
	}
	@Override public int hashCode() { return java.util.Objects.hash(inventory, worn); }
	@Override public String toString() { return "LiveCarried[" + "inventory=" + inventory + ", " + "worn=" + worn + "]"; }
}

    /** "id:qty,id:qty" (Best Gear Setup format; a bare id counts as 1). Corrupt entries are skipped. */
    public static Map<Integer,Long> parseQuantities(String value) {
        Map<Integer,Long> out = new TreeMap<>();
        if (value == null || value.isBlank()) return out;
        for (String part : value.split(",")) {
            String[] f = part.trim().split(":", 2);
            try {
                long q = f.length > 1 ? Long.parseLong(f[1].trim()) : 1;
                if (q > 0) out.merge(Integer.parseInt(f[0].trim()), q, Long::sum);
            } catch (NumberFormatException ignored) { }
        }
        return out;
    }
    public static Set<Integer> parseIds(String value) {
        Set<Integer> out = new TreeSet<>();
        if (value == null || value.isBlank()) return out;
        for (String part : value.split(",")) {
            try { out.add(Integer.parseInt(part.trim())); } catch (NumberFormatException ignored) { }
        }
        return out;
    }

    /**
     * Build the report. {@code canonical} maps an observed id to the id Best Gear Setup stores for it (RuneLite
     * ItemManager.canonicalize); identity when unavailable.
     */
    public static String report(String boss, String method, Tier tier, BankEvidence evidence, AccountContext ctx,
                                Map<Integer,String> names, SlayerTask task, AttackType attackType,
                                CombatAssumptions assumptions, ReferenceOwned reference, LiveCarried live,
                                java.util.function.IntUnaryOperator canonical, String buildLabel) {
        StringBuilder o = new StringBuilder();
        o.append("TRASHPANDA BEST IN BANK DIAGNOSTIC\n");
        o.append("build: ").append(buildLabel).append('\n');
        o.append("boss: ").append(boss).append(" | method: ").append(method).append(" | tier: ").append(tier)
            .append(" | attack type: ").append("Melee".equals(TieredOutfitterCatalog.style(boss, method)) ? String.valueOf(attackType) : "n/a (not melee)").append('\n');
        o.append("engine: ").append(TptOptimizerBridge.ENGINE).append('\n');
        o.append("combat settings: thrall=").append(assumptions.thrall()).append(" markOfDarkness=").append(assumptions.markOfDarkness())
            .append(" specialsDuringKill=").append(assumptions.killSpecials()).append(" prayerUnlocks=")
            .append(assumptions.prayerUnlocks() == null ? "not observed" : assumptions.prayerUnlocks())
            .append(" kandarinHard=").append(assumptions.kandarinHardDiary()).append(" kourendElite=").append(assumptions.kourendEliteDiary()).append('\n');
        o.append("levels: ").append(new TreeMap<>(ctx.realLevels())).append('\n');
        if (assumptions.bestGearSetupSettings() == null) {
            o.append("Best Gear Setup settings: NOT FOUND (group bestgearsetup) - TPT used Best Gear Setup defaults with the Outfitter toggles\n");
        } else {
            var ref = new gg.feral.burrow.gearlab.ReferenceSettings(assumptions.bestGearSetupSettings());
            o.append("Best Gear Setup settings used: mode ").append(ref.mode()).append(ref.mode() == gg.feral.burrow.gearlab.calc.SearchMode.OWNED_ONLY ? "" : " (TPT searches owned items only; Best Gear Setup may suggest items you don't own)")
                .append(" | changed from default: ").append(ref.nonDefault().isEmpty() ? "none" : ref.nonDefault()).append('\n');
        }
        o.append("slayer task: ").append(task == null ? "unknown" : task.identity("")).append('\n');

        // ---- 1. inputs: what each plugin counts as owned ----
        o.append("\n== 1. OWNED-ITEM INPUTS ==\n");
        if (evidence == null) { o.append("TPT evidence: NONE (no bank read)\n"); return o.toString(); }
        o.append("TPT evidence: ").append(evidence.trustLine()).append('\n');
        o.append("TPT evidence carried observed: ").append(evidence.carriedObserved())
            .append(" | bank types ").append(evidence.bank().size()).append(" | inventory ").append(evidence.inventory())
            .append(" | worn ").append(evidence.equipment()).append('\n');
        o.append("client NOW inventory: ").append(live == null || live.inventory() == null ? "none reported (empty, or not loaded yet)" : live.inventory()).append('\n');
        o.append("client NOW worn: ").append(live == null || live.worn() == null ? "none reported (empty, or not loaded yet)" : live.worn()).append('\n');
        Map<Integer,Long> tptCanonical = new TreeMap<>();
        evidence.combined().forEach((id, q) -> tptCanonical.merge(canonical.applyAsInt(id), (long) q, Long::sum));
        if (reference == null || !reference.found()) {
            o.append("Best Gear Setup saved owned items: NOT FOUND in this RuneLite profile (groups tried: bestgearsetup, feralgearlab).\n");
        } else {
            o.append("Best Gear Setup saved owned items (config group '").append(reference.group()).append("'): bank ")
                .append(reference.bank().size()).append(" types, inventory ").append(reference.inventory())
                .append(", worn ").append(reference.worn()).append(", marked owned by hand ").append(reference.manual()).append('\n');
            Map<Integer,Long> ref = reference.combined();
            List<String> onlyRef = new ArrayList<>(), onlyTpt = new ArrayList<>();
            for (int id : ref.keySet()) if (!tptCanonical.containsKey(id)) onlyRef.add(label(id, names) + where(id, reference));
            for (int id : tptCanonical.keySet()) if (!ref.containsKey(id)) onlyTpt.add(label(id, names));
            o.append("owned by Best Gear Setup but NOT by TPT (").append(onlyRef.size()).append("): ");
            o.append(onlyRef.isEmpty() ? "none" : String.join("; ", onlyRef.subList(0, Math.min(200, onlyRef.size())))).append('\n');
            o.append("owned by TPT but NOT by Best Gear Setup (").append(onlyTpt.size()).append("): ");
            o.append(onlyTpt.isEmpty() ? "none" : String.join("; ", onlyTpt.subList(0, Math.min(200, onlyTpt.size())))).append('\n');
        }

        // ---- 2. same adapter, two owned-item inputs ----
        var chosen = TieredOutfitterCatalog.find(boss, method, tier);
        if (chosen == null) { o.append("\nNo catalogue profile for this selection.\n"); return o.toString(); }
        var profile = chosen.profile();
        var tptSel = FeralGearLabBestBank.select(boss, method, tier, profile, evidence, ctx, names,
            OwnedGearStats.Focus.DPS, task, attackType, assumptions);
        FeralGearLabBestBank.Selection refSel = null;
        if (reference != null && reference.found()) {
            Map<Integer,Integer> refBank = new TreeMap<>();
            reference.combined().forEach((k, v) -> refBank.put(k, (int) Math.min(Integer.MAX_VALUE, v)));
            var refEvidence = new BankEvidence(refBank, Map.of(), Map.of(), BankEvidence.Population.STABLE_READ,
                Math.max(1L, evidence.observedAtMillis()), true, false);
            refSel = FeralGearLabBestBank.select(boss, method, tier, profile, refEvidence, ctx, names,
                OwnedGearStats.Focus.DPS, task, attackType, assumptions);
        }
        o.append("\n== 2. PER-SLOT PICKS (catalogue id / observed id) ==\n");
        o.append("TPT run:      ").append(tptSel.ok() ? tptSel.summary() : "FAILED: " + tptSel.failure()).append('\n');
        o.append("BGS-items run: ").append(refSel == null ? "not run (Best Gear Setup items not found)" : refSel.ok() ? refSel.summary() : "FAILED: " + refSel.failure()).append('\n');
        o.append(String.format(Locale.ROOT, "%-7s| %-38s| %-38s| %s%n", "slot", "TPT (your Outfitter)", "same engine on BGS-owned items", "note"));
        String firstDivergence = null;
        for (int i = 0; i < 11; i++) {
            var a = tptSel.ok() ? tptSel.at(i) : null;
            var b = refSel != null && refSel.ok() ? refSel.at(i) : null;
            String note = "";
            if (refSel != null && refSel.ok() && !Objects.equals(a == null ? null : a.catalogueId(), b == null ? null : b.catalogueId())) {
                note = "DIFFERS";
                if (b != null) {
                    int id = b.catalogueId();
                    boolean tptHas = holds(tptCanonical, id, canonical);
                    String excluded = tptSel.trace() == null ? null : firstExclusion(tptSel, id);
                    note += excluded != null ? " - TPT excluded it: " + excluded
                        : tptHas ? " - TPT owns it; engine chose otherwise (check settings/locks)" : " - TPT does not see this item as owned";
                }
                if (firstDivergence == null) firstDivergence = SLOT[i] + ": " + note;
            }
            o.append(String.format(Locale.ROOT, "%-7s| %-38s| %-38s| %s%n", SLOT[i], pick(a), pick(b), note));
        }
        o.append("\nFIRST DIVERGENCE: ").append(firstDivergence == null
            ? (refSel == null ? "unknown (no Best Gear Setup items to compare)" : "none - with Best Gear Setup's own owned items TPT picks the same set; any remaining on-screen difference is a setting, target or version difference")
            : firstDivergence).append('\n');

        // ---- 3. TPT-only filters ----
        o.append("\n== 3. TPT TRUST FILTER AND LOCKS ==\n");
        if (tptSel.trace() != null) {
            o.append("excluded before the engine: ").append(tptSel.trace().excluded().isEmpty() ? "none" : labelled(tptSel.trace().excluded(), names)).append('\n');
            o.append("locks: ").append(tptSel.trace().locks()).append('\n');
            o.append("target: ").append(tptSel.trace().target()).append(" | class ").append(tptSel.trace().combatClass())
                .append(" | prayers ").append(tptSel.trace().prayers()).append(" | boosted ").append(tptSel.trace().boostedLevels()).append('\n');
        }
        o.append("checks: ").append(tptSel.checks()).append('\n');
        o.append("notes: ").append(tptSel.notes()).append('\n');
        // ---- 4. replay fixture: the exact engine request, for the reference-vs-TPT kit ----
        o.append("\n== 4. REPLAY (exact engine request; feed to FERAL-TPT-W06-REPLAY) ==\n");
        o.append("REPLAY ").append(tptSel.trace() == null ? "{}" : tptSel.trace().replay()).append('\n');
        return o.toString();
    }

    private static boolean holds(Map<Integer,Long> tptCanonical, int catalogueId, java.util.function.IntUnaryOperator canonical) {
        if (tptCanonical.containsKey(catalogueId)) return true;
        GearItem g = TptOptimizerBridge.catalogItem(catalogueId);
        return g != null && g.getVariants() != null && g.getVariants().stream().anyMatch(v -> tptCanonical.containsKey(canonical.applyAsInt(v)));
    }
    private static String firstExclusion(FeralGearLabBestBank.Selection s, int catalogueId) {
        var ex = s.trace().excluded();
        if (ex.containsKey(catalogueId)) return ex.get(catalogueId);
        GearItem g = TptOptimizerBridge.catalogItem(catalogueId);
        if (g != null && g.getVariants() != null) for (int v : g.getVariants()) if (ex.containsKey(v)) return ex.get(v);
        return null;
    }
    private static String pick(FeralGearLabBestBank.Pick p) {
        if (p == null) return "-";
        String s = p.catalogueId() + "/" + p.itemId() + " " + p.catalogueName();
        return s.length() > 37 ? s.substring(0, 37) : s;
    }
    private static String where(int id, ReferenceOwned r) {
        List<String> w = new ArrayList<>();
        if (r.bank().containsKey(id)) w.add("bank");
        if (r.inventory().containsKey(id)) w.add("inv");
        if (r.worn().containsKey(id)) w.add("worn");
        if (r.manual().contains(id)) w.add("marked by hand");
        return " [" + String.join("+", w) + "]";
    }
    private static String label(int id, Map<Integer,String> names) {
        String n = names == null ? null : names.get(id);
        if (n == null) { GearItem g = TptOptimizerBridge.catalogItem(id); n = g == null ? null : g.getName(); }
        return id + (n == null ? "" : " " + n);
    }
    private static String labelled(Map<Integer,String> m, Map<Integer,String> names) {
        List<String> out = new ArrayList<>();
        m.forEach((id, why) -> out.add(label(id, names) + " (" + why + ")"));
        return String.join("; ", out);
    }
}
