package gg.feral.burrow.core;

import gg.feral.burrow.core.BestBankPlanner.GearCell;
import gg.feral.burrow.core.BestBankPlanner.Plan;
import gg.feral.burrow.core.BestBankPlanner.SupplyCell;
import gg.feral.burrow.core.BestBankPlanner.SupplyStatus;
import gg.feral.burrow.core.BestBankPlanner.Verdict;
import gg.feral.burrow.deathkeep.DeathKeepCategory;
import gg.feral.burrow.deathkeep.DeathKeepModel;
import gg.feral.burrow.deathkeep.DeathKeepObservation;
import gg.feral.burrow.deathkeep.DeathKeepRuleTable;
import java.util.ArrayList;
import net.runelite.api.gameval.ItemID;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/**
 * TPT-WILD-NATIVE-S3/S4: the Wilderness kit and its death risk.
 *
 * <p><b>Kit rule (owner, 2026-11-07):</b> Items kept unchanged in the owner's captures are SAFE. Other items are
 * evaluated by Ironman replacement difficulty or Main GP exposure, including repair fees and carried stack value.
 * Main reserves protected slots for costs above {@link #budgetPerItem} GP and unknown exposure.
 * The kit wears at most {@link #keepCount} HARD items, the most valuable ones, which an unskulled death protects;
 * every other slot is EASY or SAFE. Feral Gear Lab still picks the gear; this only removes over-budget items from the bank it
 * may pick from.
 *
 * <p><b>Risk:</b> exact outcomes come only from the owner's native captures (S2). Where captures do not cover a
 * scenario, a GE-price ESTIMATE is shown and labelled as such, and the kit can never read READY.
 */
public final class WildernessDeathRisk {

    public static final int DEFAULT_KEEP = 3;
    public static final long DEFAULT_BUDGET = 100_000L;

    /** Scenarios shown for every Wilderness plan. Both sides of level 20 are checked; the boss level is not assumed. */
    public enum Scenario {
        KILLED_BY_BOSS("Killed by boss", false, false, false),
        PKED_NO_PRAYER("PKed, not skulled", false, false, true),
        PKED("PKed, not skulled, Protect Item", false, true, true),
        PKED_SKULLED_PROTECT("PKed, skulled, Protect Item", true, true, true),
        PKED_SKULLED("PKed, skulled, no prayer", true, false, true);

        public final String label;
        final boolean skulled, protectItem, pvp;
        Scenario(String label, boolean skulled, boolean protectItem, boolean pvp) {
            this.label = label; this.skulled = skulled; this.protectItem = protectItem; this.pvp = pvp;
        }
        int slots() { return (skulled ? 0 : 3) + (protectItem ? 1 : 0); }
    }

    /** One scenario's result. {@code prediction} is null unless both sides of level 20 are COMPLETE and agree. */
    public static final class Line {
	private final Scenario scenario;
	private final DeathKeepModel.Prediction prediction;
	private final Long estimatedLoss;
	private final String text;
	public Line(Scenario scenario, DeathKeepModel.Prediction prediction, Long estimatedLoss, String text) {
		this.scenario = scenario;
		this.prediction = prediction;
		this.estimatedLoss = estimatedLoss;
		this.text = text;
	}
	public Scenario scenario() { return scenario; }
	public DeathKeepModel.Prediction prediction() { return prediction; }
	public Long estimatedLoss() { return estimatedLoss; }
	public String text() { return text; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Line)) return false;
		Line o = (Line) other;
		return java.util.Objects.equals(scenario, o.scenario) && java.util.Objects.equals(prediction, o.prediction) && java.util.Objects.equals(estimatedLoss, o.estimatedLoss) && java.util.Objects.equals(text, o.text);
	}
	@Override public int hashCode() { return java.util.Objects.hash(scenario, prediction, estimatedLoss, text); }
	@Override public String toString() { return "Line[" + "scenario=" + scenario + ", " + "prediction=" + prediction + ", " + "estimatedLoss=" + estimatedLoss + ", " + "text=" + text + "]"; }

        public boolean known() { return prediction != null && prediction.status() == DeathKeepModel.Status.COMPLETE; }
    }

    private final DeathKeepRuleTable table;
    private final Integer ironman;
    private final int captureCount;
    private final Map<Integer, Long> prices;
    private final long budgetPerItem;
    private final int keepCount;
    private final AccountModePreference.Mode accountMode;
    private final AccountContext replacementContext;
    private final Map<Integer,Integer> replacementStock;
    private final List<DeathKeepObservation> observations;

    private WildernessDeathRisk(DeathKeepRuleTable table, Integer ironman, int captureCount, Map<Integer, Long> prices,
                                long budgetPerItem, int keepCount, AccountModePreference.Mode mode, AccountContext context, Map<Integer,Integer> stock,
                                List<DeathKeepObservation> observations) {
        this.table = table; this.ironman = ironman; this.captureCount = captureCount;
        this.prices = Map.copyOf(prices); this.budgetPerItem = budgetPerItem; this.keepCount = keepCount;
        this.accountMode=Objects.requireNonNull(mode);this.replacementContext=context==null?AccountContext.UNKNOWN:context;
        this.replacementStock=Map.copyOf(stock);
        this.observations=List.copyOf(observations);
    }

    /** FGL-P0-FINAL-VERIFY: the owner's COMPLETE captures, for exact-kit protection evidence. */
    List<DeathKeepObservation> observations() { return observations; }

    /**
     * Build from one account's COMPLETE captures. The account type is the %ironman value those captures share;
     * mixed or missing values leave it unknown. Null when there is no evidence.
     */
    public static WildernessDeathRisk fromObservations(List<DeathKeepObservation> observations) {
        List<DeathKeepObservation> usable = new ArrayList<>();
        for (DeathKeepObservation o : observations) if (o != null) usable.add(o);
        if (usable.isEmpty()) return null;
        Set<Integer> types = new HashSet<>();
        for (DeathKeepObservation o : usable) types.add(o.ironman());
        Integer ironman = types.size() == 1 ? types.iterator().next() : null;
        return new WildernessDeathRisk(DeathKeepRuleTable.learn(usable), ironman, usable.size(), Map.of(), DEFAULT_BUDGET, DEFAULT_KEEP, AccountModePreference.Mode.IRONMAN, AccountContext.UNKNOWN, Map.of(), usable);
    }

    /**
     * Owner decision 2026-12-13: Wilderness Best in Bank works without any Items Kept on Death reading. Standard game
     * rules only (most valuable items kept, locked items and the Fire cape repaired); readings, when present, refine it.
     */
    public static WildernessDeathRisk standardRules() {
        return new WildernessDeathRisk(DeathKeepRuleTable.learn(List.of()), null, 0, Map.of(), DEFAULT_BUDGET, DEFAULT_KEEP,
            AccountModePreference.Mode.IRONMAN, AccountContext.UNKNOWN, Map.of(), List.of());
    }

    /** Same captures with a GE price snapshot of owned items (id to price per unit; missing = unknown). */
    public WildernessDeathRisk withPrices(Map<Integer, Long> snapshot) {
        return new WildernessDeathRisk(table, ironman, captureCount, snapshot == null ? Map.of() : snapshot, budgetPerItem, keepCount, accountMode, replacementContext, replacementStock, observations);
    }

    /** Owner settings: GP limit for each risked item, and how many valuable items to keep (protected). */
    public WildernessDeathRisk withKit(long budget, int keep) {
        return new WildernessDeathRisk(table, ironman, captureCount, prices, Math.max(0, budget), Math.max(0, Math.min(4, keep)), accountMode, replacementContext, replacementStock, observations);
    }

    public WildernessDeathRisk withAccountMode(AccountModePreference.Mode mode) {
        return new WildernessDeathRisk(table,ironman,captureCount,prices,budgetPerItem,keepCount,mode,replacementContext,replacementStock, observations);
    }
    WildernessDeathRisk withReplacementEvidence(AccountContext context,Map<Integer,Integer> stock) {
        return new WildernessDeathRisk(table,ironman,captureCount,prices,budgetPerItem,keepCount,accountMode,context,stock, observations);
    }
    public AccountModePreference.Mode accountMode(){return accountMode;}
    public String modeLabel(){return accountMode==AccountModePreference.Mode.MAIN?"Main: GP limit":"Ironman: replacement difficulty";}

    public int captureCount() { return captureCount; }
    public Integer ironman() { return ironman; }
    public DeathKeepRuleTable table() { return table; }
    public boolean hasPrices() { return !prices.isEmpty(); }
    Map<Integer, Long> prices() { return prices; }
    public boolean samePricing(WildernessDeathRisk other) {
        return other!=null && prices.equals(other.prices) && budgetPerItem==other.budgetPerItem && keepCount==other.keepCount && accountMode==other.accountMode;
    }
    public long budgetPerItem() { return budgetPerItem; }
    public int keepCount() { return keepCount; }

    // ---------------------------------------------------------------------------------------------------------
    // Kit selection
    // ---------------------------------------------------------------------------------------------------------

    /** A display name flags a variant for review. It does not establish its death outcome. */
    static boolean lockedByName(String name) {
        if (name == null) return false;
        String variant = name.strip().toLowerCase(Locale.ROOT);
        return variant.endsWith(" (l)") || variant.endsWith("(l)(or)") || variant.endsWith("(l) (or)");
    }

    // OSRS Wiki (broken) and (mangled): the ordinary Fire cape breaks even above level 20.
    static final int FIRE_CAPE = 6570;
    static final long FIRE_CAPE_REPAIR = 150_000L;

    boolean repairableInPvp(int id, Map<Integer, String> names) {
        if (capturedKeptInPvp(id) || (id != FIRE_CAPE && !reviewedTrouverVariant(id))) return false;
        for (boolean beyond : new boolean[]{false, true}) {
            var fate = table.fate(id, new DeathKeepRuleTable.FateKey(true, beyond, ironman));
            if (fate != null && (!fate.usable()
                || (!keptUnchanged(fate.value()) && fate.value() != DeathKeepCategory.KEPT_DOWNGRADED))) return false;
        }
        return true;
    }

    /** Exact currently lockable IDs reviewed against the Trouver and mangled item tables. */
    private static boolean reviewedTrouverVariant(int id) {
        if (RunePouchEvidence.locked(id)) return true;
        switch (id) {
            case ItemID.PEST_VOID_KNIGHT_TOP_TROUVER:
            case ItemID.PEST_VOID_KNIGHT_ROBES_TROUVER:
            case ItemID.ELITE_VOID_KNIGHT_TOP_TROUVER:
            case ItemID.ELITE_VOID_KNIGHT_ROBES_TROUVER:
            case ItemID.PEST_VOID_KNIGHT_GLOVES_TROUVER:
            case ItemID.GAME_PEST_MAGE_HELM_TROUVER:
            case ItemID.GAME_PEST_ARCHER_HELM_TROUVER:
            case ItemID.GAME_PEST_MELEE_HELM_TROUVER:
            case ItemID.INFERNAL_CAPE_TROUVER:
            case ItemID.SKILLCAPE_MAX_INFERNALCAPE_TROUVER:
            case ItemID.BARBASSAULT_PENANCE_FIGHTER_TORSO_TROUVER:
                return true;
            default: return false;
        }
    }

    private static boolean keptUnchanged(DeathKeepCategory category) {
        return category == DeathKeepCategory.ALWAYS_KEPT || category == DeathKeepCategory.CLIENT_BOND_KEPT;
    }

    /** A shared kit covers both level scopes; one kept capture cannot override a loss or an unknown scope. */
    boolean capturedKeptInPvp(int id) {
        for (boolean beyond : new boolean[]{false, true}) {
            var f = table.fate(id, new DeathKeepRuleTable.FateKey(true, beyond, ironman));
            if (f == null || !f.usable() || !keptUnchanged(f.value())) return false;
        }
        return true;
    }

    /** Any captured loss, changed form or conflict overrides the name-based locked-item exemption. */
    boolean capturedLostInPvp(int id) {
        for (boolean beyond : new boolean[]{false, true}) {
            var f = table.fate(id, new DeathKeepRuleTable.FateKey(true, beyond, ironman));
            if (f != null && (!f.usable() || !keptUnchanged(f.value()))) return true;
        }
        return false;
    }

    private boolean capturedFormChangeInPvp(int id) {
        for (boolean beyond : new boolean[]{false, true}) {
            var f = table.fate(id, new DeathKeepRuleTable.FateKey(true, beyond, ironman));
            if (f != null && f.usable() && f.value().changedForm()) return true;
        }
        return false;
    }


    /** Drops at least this rare (expected kills) are hard to reacquire, whatever their GE price. */
    public static final int RARE_DROP_DENOMINATOR = 100;
    private static volatile Map<Integer, String> rareDrops;

    /** Item id to "Boss 1/N" for every boss drop at least 1/{@value #RARE_DROP_DENOMINATOR}, including equivalent ids. */
    static Map<Integer, String> rareDrops() {
        Map<Integer, String> r = rareDrops;
        if (r != null) return r;
        Map<Integer, String> out = new HashMap<>();
        for (RareDropTable.Encounter e : RareDropTable.all())
            for (RareDropTable.Drop d : e.drops()) {
                if (d.perRoll() * d.rolls() > 1.0 / RARE_DROP_DENOMINATOR) continue;
                String why = e.boss() + " " + d.rateText();
                for (int id : RareDropTable.equivalentIds(d.itemId())) out.putIfAbsent(id, why);
                out.putIfAbsent(d.itemId(), why);
            }
        rareDrops = Map.copyOf(out);
        return rareDrops;
    }

    public enum Reacquire { SAFE, EASY, HARD }

    /** How replaceable {@code quantity} of an item is, with the reason shown to the owner. */
    public static final class Judgement {
	private final Reacquire kind;
	private final String reason;
	public Judgement(Reacquire kind, String reason) {
		this.kind = kind;
		this.reason = reason;
	}
	public Reacquire kind() { return kind; }
	public String reason() { return reason; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Judgement)) return false;
		Judgement o = (Judgement) other;
		return java.util.Objects.equals(kind, o.kind) && java.util.Objects.equals(reason, o.reason);
	}
	@Override public int hashCode() { return java.util.Objects.hash(kind, reason); }
	@Override public String toString() { return "Judgement[" + "kind=" + kind + ", " + "reason=" + reason + "]"; }
}

    public Judgement judge(int id, long quantity, Map<Integer, String> names) { return judge(id, quantity, names, 0L); }

    /**
     * {@code owned} = total copies owned (bank + carried), 0 if unknown. Owner rule (2026-11-07): when you own at least
     * one spare set of what you carry, losing it is replaced straight from the bank, so it counts as EASY, even for a
     * rare drop. Locked gear and captured outcomes are judged first.
     */
    public Judgement judge(int id, long quantity, Map<Integer, String> names, long owned) {
        if (capturedKeptInPvp(id)) return new Judgement(Reacquire.SAFE, "kept unchanged in both Wilderness level scopes (your captures)");
        if (RunePouchEvidence.isPouch(id)) {
            if (!RunePouchEvidence.locked(id) || !repairableInPvp(id,names))
                return new Judgement(Reacquire.HARD,"pouch is unlocked or protection conflicts with observed death rules");
            boolean within = accountMode==AccountModePreference.Mode.IRONMAN || budgetPerItem>=500_000L;
            return new Judgement(within ? Reacquire.EASY : Reacquire.HARD,
                "Allow 500,000 GP for possible deep Wilderness repair.");
        }
        if (repairableInPvp(id, names)) {
            String reason = id == FIRE_CAPE
                ? "retained broken if unprotected in PvP; Perdu repair 150,000 GP"
                : "locked (l): unprotected PvP death requires Perdu repair; broken fee varies, mangled repair 500,000 GP";
            boolean withinBudget = id == FIRE_CAPE && Math.max(1, quantity) <= budgetPerItem / FIRE_CAPE_REPAIR;
            return new Judgement(accountMode == AccountModePreference.Mode.IRONMAN || withinBudget
                ? Reacquire.EASY : Reacquire.HARD, reason);
        }
        long carriedQty = Math.max(1, quantity);
        if(accountMode==AccountModePreference.Mode.IRONMAN) {
            if(owned / carriedQty >= 2)return new Judgement(Reacquire.EASY,"spare in bank (own "+owned+")");
            var route=IronmanReplacementRules.route(id);
            if(route!=null)return route.available(replacementContext,replacementStock,carriedQty)
                ?new Judgement(Reacquire.EASY,"verified replacement: "+route.reason())
                :new Judgement(Reacquire.HARD,"replacement requires verified unlocks and remaining materials: "+route.reason());
            String rare=rareDrops().get(id);
            if(rare!=null)return new Judgement(Reacquire.HARD,"rare drop: "+rare);
            return new Judgement(Reacquire.HARD,"replacement route unverified; GE value does not establish Ironman replaceability");
        }
        Long p = prices.get(id);
        if (p == null || p <= 0) return new Judgement(Reacquire.HARD, "value unknown");
        long total;
        try { total = Math.multiplyExact(p, carriedQty); }
        catch (ArithmeticException overflow) { return new Judgement(Reacquire.HARD, "carried value exceeds supported range"); }
        if (total > budgetPerItem) return new Judgement(Reacquire.HARD, "worth " + gp(roundK(total)));
        return new Judgement(Reacquire.EASY, "worth " + gp(roundK(total)));
    }

    /** Hard to reacquire by unit (bank filtering: the carried amount of a stack is not known yet). */
    private boolean expensive(int id, Map<Integer, String> names, long owned) {
        return judge(id, 1, names, owned).kind() == Reacquire.HARD;
    }

    /** The bank the Wilderness kit may pick from, plus what was decided, for the owner to read. */
    public static final class KitBank {
	private final BankEvidence evidence;
	private final List<Integer> kept;
	private final List<Integer> removed;
	private final List<String> notes;
	public KitBank(BankEvidence evidence, List<Integer> kept, List<Integer> removed, List<String> notes) {
		this.evidence = evidence;
		this.kept = kept;
		this.removed = removed;
		this.notes = notes;
	}
	public BankEvidence evidence() { return evidence; }
	public List<Integer> kept() { return kept; }
	public List<Integer> removed() { return removed; }
	public List<String> notes() { return notes; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof KitBank)) return false;
		KitBank o = (KitBank) other;
		return java.util.Objects.equals(evidence, o.evidence) && java.util.Objects.equals(kept, o.kept) && java.util.Objects.equals(removed, o.removed) && java.util.Objects.equals(notes, o.notes);
	}
	@Override public int hashCode() { return java.util.Objects.hash(evidence, kept, removed, notes); }
	@Override public String toString() { return "KitBank[" + "evidence=" + evidence + ", " + "kept=" + kept + ", " + "removed=" + removed + ", " + "notes=" + notes + "]"; }
}

    /**
     * Keep the {@link #keepCount} most valuable over-limit items the max-DPS plan wears; remove every other
     * over-limit item from the bank so Feral Gear Lab re-picks budget or safe gear for those slots.
     */
    public KitBank kitBank(BankEvidence evidence, Plan maxDps, Map<Integer, String> names) {
        return kitBank(evidence, maxDps, names, Map.of());
    }

    /** True when the kit rule would restrict this item (HARD to reacquire by unit) unless it is one of the kept items. */
    boolean restricted(int id, Map<Integer, String> names, long owned) { return expensive(id, names, owned); }

    /**
     * FGL-P0-INTELLIGENCE-REPAIR: as above, but the protected items are chosen by what they are worth IN THIS FIGHT.
     * {@code dpsLoss} is, per worn item, how much DPS the best owned set loses without it (Feral Gear Lab re-picks the
     * slot). Items that carry the damage are kept first; GP value only breaks ties; slot order is the final tie-break.
     * Previously the order was GP value alone, so with no price snapshot (every Ironman kit) the first three slots
     * (head, cape, neck) were always kept and the weapon was always removed.
     */
    public KitBank kitBank(BankEvidence evidence, Plan maxDps, Map<Integer, String> names, Map<Integer, Double> dpsLoss) {
        Map<Integer, Double> loss = dpsLoss == null ? Map.of() : dpsLoss;
        Map<Integer, String> n = new HashMap<>(names == null ? Map.of() : names);
        for (GearCell c : maxDps.gear()) if (c.shown() != null) n.putIfAbsent(c.shown().id(), c.shown().name());
        List<Integer> wornExpensive = new ArrayList<>();
        Map<Integer, Integer> owned = evidence.combined();
        for (GearCell c : maxDps.gear())
            if (c.shown() != null && c.status().physicallyOwned() && expensive(c.shown().id(), n, owned.getOrDefault(c.shown().id(), 0))
                && !wornExpensive.contains(c.shown().id()))
                wornExpensive.add(c.shown().id());
        // Stable sort: combat contribution, then GP value (unknown first, as before), then slot order.
        wornExpensive.sort(Comparator.comparingDouble((Integer id) -> -Math.max(0, loss.getOrDefault(id, 0.0)))
            .thenComparing(Comparator.comparingLong((Integer id) -> prices.getOrDefault(id, Long.MAX_VALUE)).reversed()));
        List<Integer> kept = new ArrayList<>(wornExpensive.subList(0, Math.min(keepCount, wornExpensive.size())));
        Set<Integer> removed = new LinkedHashSet<>();
        for (int id : owned.keySet()) if (!kept.contains(id) && expensive(id, n, owned.get(id))) removed.add(id);
        List<String> notes = new ArrayList<>();
        // FGL-P0-FINAL-VERIFY: "wants protected" is the kit's choice by combat value; the game protects by item value.
        notes.add("Wilderness kit: wants protected " + label(kept, n, loss) + (accountMode==AccountModePreference.Mode.MAIN
            ?"; other risked gear must meet the "+gp(budgetPerItem)+" GP limit per carried item/stack; spares do not bypass it"
            :"; other gear needs observed spares or a verified affordable replacement route; unknown routes are restricted"));
        notes.add("Wilderness account mode: "+modeLabel()+"; protected-slot ordering still depends on game item values");
        for (int id : evidence.combined().keySet())
            if (lockedByName(n.get(id)) && capturedLostInPvp(id) && !repairableInPvp(id, n))
                notes.add("Warning: your captures do not keep " + n.get(id) + " unchanged in PvP, so it is not treated as safe");
        return new KitBank(new BankEvidence(without(evidence.bank(), removed), without(evidence.inventory(), removed),
            without(evidence.equipment(), removed), evidence.population(), evidence.observedAtMillis(), evidence.bankStillOpen(),
            evidence.stale(), evidence.carriedAtMillis(), evidence.carriedObserved()), kept, List.copyOf(removed), notes);
    }

    /**
     * After a re-pick: worn items still HARD by their carried amount (a stack over the limit) that are not kept.
     * The planner removes these and picks again.
     */
    public List<Integer> stillHard(Plan kitPlan, List<Integer> kept, Map<Integer, String> names, Map<Integer, Integer> owned) {
        Map<Integer, String> n = new HashMap<>(names == null ? Map.of() : names);
        Map<Integer, Long> worn = new TreeMap<>();
        for (GearCell c : kitPlan.gear())
            if (c.shown() != null && c.status().physicallyOwned()) {
                worn.merge(c.shown().id(), (long) Math.max(1, c.shown().amount()), Long::sum);
                n.putIfAbsent(c.shown().id(), c.shown().name());
            }
        List<Integer> out = new ArrayList<>();
        for (var e : worn.entrySet())
            if (!kept.contains(e.getKey()) && judge(e.getKey(), e.getValue(), n, owned.getOrDefault(e.getKey(), 0)).kind() == Reacquire.HARD)
                out.add(e.getKey());
        if(accountMode==AccountModePreference.Mode.IRONMAN) {
            Map<Integer,Integer> physical=carried(kitPlan,new HashMap<>(),new ArrayList<>());
            Map<Integer,Long> needed=new HashMap<>();Map<Integer,List<Integer>> consumers=new HashMap<>();
            for(var e:worn.entrySet()) {
                int id=e.getKey();var route=IronmanReplacementRules.route(id);
                if(route==null || kept.contains(id) || capturedKeptInPvp(id) || repairableInPvp(id,n) || owned.getOrDefault(id,0)/Math.max(1,e.getValue())>=2
                    || judge(id,e.getValue(),n,owned.getOrDefault(id,0)).kind()!=Reacquire.EASY)continue;
                route.materials().forEach((material,count)->{needed.merge(material,(long)count,Long::sum);
                    consumers.computeIfAbsent(material,k->new ArrayList<>()).add(id);});
            }
            needed.forEach((material,count)->{if(count>Math.max(0L,(long)replacementStock.getOrDefault(material,0)-physical.getOrDefault(material,0)))
                out.addAll(consumers.get(material));});
        }
        return new ArrayList<>(new LinkedHashSet<>(out));
    }

    /** Owner-readable lines: why each worn item is safe / easy / hard, and a protection-order warning. */
    public List<String> explain(Plan kitPlan, List<Integer> kept, Map<Integer, String> names, Map<Integer, Integer> owned) {
        Map<Integer, String> n = new HashMap<>(names == null ? Map.of() : names);
        Map<Integer, Long> worn = new TreeMap<>();
        for (GearCell c : kitPlan.gear())
            if (c.shown() != null && c.status().physicallyOwned()) {
                worn.merge(c.shown().id(), (long) Math.max(1, c.shown().amount()), Long::sum);
                n.putIfAbsent(c.shown().id(), c.shown().name());
            }
        List<String> safe = new ArrayList<>(), hard = new ArrayList<>(), spare = new ArrayList<>();
        long lowestKept = Long.MAX_VALUE, highestRisked = -1;
        String riskedName = null;
        for (var e : worn.entrySet()) {
            Judgement j = judge(e.getKey(), e.getValue(), n, owned.getOrDefault(e.getKey(), 0));
            String name = n.getOrDefault(e.getKey(), "item " + e.getKey());
            Long unit = prices.get(e.getKey());
            if (j.kind() == Reacquire.SAFE) { safe.add(name + " (" + j.reason() + ")"); continue; }
            if (j.reason().startsWith("spare in bank")) spare.add(name);
            if (kept.contains(e.getKey())) {
                hard.add(name + " (" + j.reason() + ")");
                if (unit != null) lowestKept = Math.min(lowestKept, unit);
            } else if (unit != null && unit > highestRisked) { highestRisked = unit; riskedName = name; }
        }
        List<String> out = new ArrayList<>();
        // FGL-P0-FINAL-VERIFY: these are the kit's wishes and reacquisition judgements, not death outcomes; the
        // separate "Protection if ..." line says what the game does.
        if (!hard.isEmpty()) out.add((accountMode==AccountModePreference.Mode.MAIN?"Kit wants protected (over GP limit): ":"Kit wants protected (hard to reacquire): ") + String.join(", ", hard));
        if (!safe.isEmpty()) out.add("Not lost: " + String.join(", ", safe));
        if (!spare.isEmpty()) out.add("Risked but spare in bank: " + String.join(", ", spare));
        if (riskedName != null && lowestKept != Long.MAX_VALUE && highestRisked >= lowestKept)
            out.add("Warning: " + riskedName + " may out-value a kept item, so the game could protect it instead");
        return out;
    }

    private static Map<Integer, Integer> without(Map<Integer, Integer> m, Set<Integer> drop) {
        Map<Integer, Integer> out = new TreeMap<>(m);
        out.keySet().removeAll(drop);
        return out;
    }

    private static String label(List<Integer> ids, Map<Integer, String> names) { return label(ids, names, Map.of()); }

    private static String label(List<Integer> ids, Map<Integer, String> names, Map<Integer, Double> loss) {
        if (ids.isEmpty()) return "no high-value item";
        List<String> out = new ArrayList<>();
        for (int id : ids) {
            Double d = loss.get(id);
            out.add(names.getOrDefault(id, "item " + id) + (d != null && d >= 0.005
                ? String.format(java.util.Locale.ROOT, " (+%.2f DPS to the kit)", d) : ""));
        }
        return String.join(", ", out);
    }

    static String gp(long v) {
        if (v >= 1_000_000 && v % 100_000 == 0) return (v / 1_000_000.0 % 1 == 0 ? String.valueOf(v / 1_000_000) : String.valueOf(v / 1_000_000.0)) + "m";
        if (v >= 1_000 && v % 1_000 == 0) return (v / 1_000) + "k";
        return String.format("%,d", v);
    }

    // ---------------------------------------------------------------------------------------------------------
    // Risk lines
    // ---------------------------------------------------------------------------------------------------------

    public List<Line> assess(Map<Integer, Integer> carried, Map<Integer, String> names) {
        List<Line> out = new ArrayList<>();
        for (Scenario scenario : Scenario.values()) out.add(assessBothDepths(scenario, carried, names));
        return out;
    }

    private Line assessBothDepths(Scenario s, Map<Integer, Integer> carried, Map<Integer, String> names) {
        var low = DeathKeepModel.predict(table, new DeathKeepObservation.Scenario(s.skulled, s.protectItem, s.pvp, 0), ironman, carried);
        var high = DeathKeepModel.predict(table, new DeathKeepObservation.Scenario(s.skulled, s.protectItem, s.pvp, 21), ironman, carried);
        boolean lowOk = low.status() == DeathKeepModel.Status.COMPLETE, highOk = high.status() == DeathKeepModel.Status.COMPLETE;
        if (lowOk && highOk && !carried.isEmpty() && carried.size() <= s.slots()) {
            var assumed = new WildernessProtection.DeathScenario(s.skulled, s.protectItem);
            var captured = WildernessProtection.exactCapture(this, assumed, carried, s.pvp);
            if (!Objects.equals(captured, low.protectedIds())) {
                return new Line(s, null, null, s.label + ": UNKNOWN, this kit's protection was not captured at both Wilderness depths");
            }
        }
        LossEstimate estimate = s.pvp ? estimateLoss(carried, names, s.slots()) : new LossEstimate(null, null);
        Long est = estimate.amount();
        String estText = est != null ? " · est. ~" + gp(roundK(est)) + " loss (GE prices and applicable repair fees)"
            : estimate.reason() == null ? "" : " · GE estimate unavailable: " + estimate.reason();
        if (lowOk && highOk && same(low, high)) {
            String shallowRepair = s.pvp ? repairSummary(low, carried, false) : "";
            String deepRepair = s.pvp ? repairSummary(high, carried, true) : "";
            String repair = shallowRepair.equals(deepRepair) ? shallowRepair
                : " · level 1–20" + shallowRepair + " · level 21+" + deepRepair;
            return new Line(s, low, null, s.label + ": " + summary(low, names) + repair);
        }
        else if (lowOk && highOk) return new Line(s, null, est, s.label + ": UNKNOWN, differs by Wilderness level" + estText);
        else return new Line(s, null, est, s.label + ": UNKNOWN, " + why(lowOk ? high : low, lowOk) + estText);
    }

    private static long roundK(long v) { return v >= 10_000 && v <= Long.MAX_VALUE - 500 ? ((v + 500) / 1_000) * 1_000 : v; }

    /**
     * GE estimate with complete quantities and checked arithmetic. Protected-stack rules and changed-form loss are
     * not determined by the captures: those return unknown rather than inventing a zero or truncating quantities.
     */
    Long estimatedLoss(Map<Integer, Integer> carried, Map<Integer, String> names, int slots) {
        return estimateLoss(carried, names, slots).amount();
    }

    private static final class LossEstimate {
	private final Long amount;
	private final String reason;
	public LossEstimate(Long amount, String reason) {
		this.amount = amount;
		this.reason = reason;
	}
	public Long amount() { return amount; }
	public String reason() { return reason; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof LossEstimate)) return false;
		LossEstimate o = (LossEstimate) other;
		return java.util.Objects.equals(amount, o.amount) && java.util.Objects.equals(reason, o.reason);
	}
	@Override public int hashCode() { return java.util.Objects.hash(amount, reason); }
	@Override public String toString() { return "LossEstimate[" + "amount=" + amount + ", " + "reason=" + reason + "]"; }
}

    /** PvP preview and Outfitter use the same scenario evaluator. Null depth checks both sides of level 20. */
    public Line assessPvp(Scenario scenario, Map<Integer, Integer> carried, Map<Integer, String> names, Integer depth) {
        if (!scenario.pvp) throw new IllegalArgumentException("PvP scenario required");
        return depth == null ? assessBothDepths(scenario, carried, names)
            : assessScenario(scenario, carried, names, depth);
    }

    private Line assessScenario(Scenario scenario, Map<Integer, Integer> carried, Map<Integer, String> names, int depth) {
        var prediction = DeathKeepModel.predict(table,
            new DeathKeepObservation.Scenario(scenario.skulled, scenario.protectItem, true, depth), ironman, carried);
        if (prediction.status() == DeathKeepModel.Status.COMPLETE)
            return new Line(scenario, prediction, null, summary(prediction, names) + repairSummary(prediction, carried, depth > 20));
        LossEstimate estimate = estimateLoss(carried, names, scenario.slots(), depth > 20);
        String text = estimate.amount() == null ? "Risk unknown · " + estimate.reason() : "Estimated loss " + gp(estimate.amount()) + " gp";
        return new Line(scenario, null, estimate.amount(), text);
    }

    /**
     * The native guide-risk number is not a receipt for Perdu repair fees. For a captured downgrade, total
     * exposure only from known fates, prices and exact repair rules, without adding an unverified guide-risk
     * component or presenting a partial loss as a total. Unknown depth needs agreement at both depths.
     */
    public Long pvpExposure(Line line, Map<Integer, Integer> carried, Integer depth) {
        if (!line.known()) return line.estimatedLoss();
        var prediction = line.prediction();
        if (!prediction.outcomes().containsValue(DeathKeepCategory.KEPT_DOWNGRADED)) return prediction.guideRisk();
        if (depth != null) return capturedExposure(prediction, carried, depth > 20);
        Long low = capturedExposure(prediction, carried, false);
        Long high = capturedExposure(prediction, carried, true);
        return Objects.equals(low, high) ? low : null;
    }

    private Long capturedExposure(DeathKeepModel.Prediction prediction, Map<Integer, Integer> carried, boolean deep) {
        long total = 0;
        try {
            for (var entry : prediction.outcomes().entrySet()) {
                Long perItem;
                switch (entry.getValue()) {
                    case KEPT_DOWNGRADED: perItem = repairFee(entry.getKey(), deep); break;
                    case LOST_OR_DROPPED: perItem = prices.get(entry.getKey()); break;
                    case ALWAYS_KEPT: case CLIENT_BOND_KEPT: continue;
                    default: return null; // Other value/form changes need separate evidence.
                }
                Integer quantity = carried.get(entry.getKey());
                if (perItem == null || perItem < 0 || quantity == null || quantity <= 0) return null;
                total = Math.addExact(total, Math.multiplyExact(perItem, quantity.longValue()));
            }
            return total;
        } catch (ArithmeticException overflow) {
            return null;
        }
    }

    private static String repairSummary(DeathKeepModel.Prediction prediction, Map<Integer, Integer> carried, boolean deep) {
        long total = 0;
        boolean unknown = false;
        try {
            for (var entry : prediction.outcomes().entrySet()) {
                if (entry.getValue() != DeathKeepCategory.KEPT_DOWNGRADED) continue;
                Long fee = repairFee(entry.getKey(), deep);
                if (fee == null) { unknown = true; continue; }
                total = Math.addExact(total, Math.multiplyExact(fee, (long) carried.getOrDefault(entry.getKey(), 0)));
            }
        } catch (ArithmeticException overflow) {
            return " · repair fee unverified";
        }
        String known = total == 0 ? "" : " · " + gp(total) + " gp" + (unknown ? " known repair" : " repair");
        return known + (unknown ? " · repair fee unverified" : "");
    }

    /** Perdu repair fees for reviewed exact IDs. Other variants require separate evidence. */
    static Long repairFee(int itemId, boolean deep) {
        if (itemId == FIRE_CAPE) return FIRE_CAPE_REPAIR;
        switch (itemId) {
            // https://oldschool.runescape.wiki/w/Elite_void_top and /w/Elite_void_robe
            case ItemID.ELITE_VOID_KNIGHT_TOP_TROUVER:
            case ItemID.ELITE_VOID_KNIGHT_ROBES_TROUVER:
                return deep ? 500_000L : 250_000L;
            default: return null;
        }
    }

    private LossEstimate estimateLoss(Map<Integer, Integer> carried, Map<Integer, String> names, int slots) {
        LossEstimate shallow = estimateLoss(carried, names, slots, false);
        LossEstimate deep = estimateLoss(carried, names, slots, true);
        return Objects.equals(shallow.amount(), deep.amount()) ? shallow
            : new LossEstimate(null, "repair fees differ by Wilderness level");
    }

    private LossEstimate estimateLoss(Map<Integer, Integer> carried, Map<Integer, String> names, int slots, boolean deep) {
        if (carried.keySet().stream().anyMatch(RunePouchEvidence::isPouch))
            return new LossEstimate(null,"pouch contents and repair costs are separate from carried item prices");

        List<Long> protectedCandidates = new ArrayList<>();
        long total = 0;
        for (var e : carried.entrySet()) {
            if (e.getValue() <= 0) continue;
            if (capturedKeptInPvp(e.getKey())) continue;
            if (repairableInPvp(e.getKey(), names)) {
                Long fee = repairFee(e.getKey(), deep);
                if (fee == null || slots > 0)
                    return new LossEstimate(null, "Perdu repair fee depends on protection, item and Wilderness level");
                try { total = Math.addExact(total, Math.multiplyExact(fee, e.getValue().longValue())); }
                catch (ArithmeticException overflow) { return new LossEstimate(null, "repair fees exceed supported range"); }
                continue;
            }
            if (capturedFormChangeInPvp(e.getKey()) || lockedByName(names.get(e.getKey())))
                return new LossEstimate(null, "item variant has an unverified death outcome");
            Long p = prices.get(e.getKey());
            if (p == null || p < 0) return new LossEstimate(null, "item value unknown");
            if (slots > 0 && e.getValue() > 1) return new LossEstimate(null, "stack protection not captured");
            try { total = Math.addExact(total, Math.multiplyExact(p, (long) e.getValue())); }
            catch (ArithmeticException overflow) { return new LossEstimate(null, "quantity/value exceeds supported range"); }
            if (slots > 0) protectedCandidates.add(p);
        }
        protectedCandidates.sort(Comparator.reverseOrder());
        for (int i = 0; i < Math.min(Math.max(0, slots), protectedCandidates.size()); i++) total -= protectedCandidates.get(i);
        return new LossEstimate(total, null);
    }

    private static boolean same(DeathKeepModel.Prediction a, DeathKeepModel.Prediction b) {
        return Objects.equals(a.protectedIds(), b.protectedIds()) && a.outcomes().equals(b.outcomes())
            && Objects.equals(a.fee(), b.fee()) && Objects.equals(a.guideRisk(), b.guideRisk());
    }

    private static String why(DeathKeepModel.Prediction p, boolean onlyHighMissing) {
        if (onlyHighMissing && p.protectedIds() != null && !p.unknownItems().isEmpty()) return "level 21+ not captured";
        if (!p.unknownItems().isEmpty()) return p.unknownItems().size() + " item" + (p.unknownItems().size() == 1 ? "" : "s") + " never captured";
        for (String r : p.reasons()) {
            if (r.startsWith("RANKING")) return "which items are protected is not captured";
            if (r.startsWith("STACK")) return "stacked items: protection rule not captured";
            if (r.startsWith("ACCOUNT_TYPE")) return "account type not known from captures";
            if (r.startsWith("ULTIMATE")) return "Ultimate Ironman not captured";
            if (r.startsWith("GUIDE_RISK")) return "guide risk for this set not captured";
            if (r.startsWith("NO_FEE")) return "grave fee not captured";
        }
        if (onlyHighMissing) return "level 21+ not captured";
        return p.reasons().isEmpty() ? "not captured" : p.reasons().get(0);
    }

    private static String summary(DeathKeepModel.Prediction p, Map<Integer, String> names) {
        List<String> kept = new ArrayList<>();
        for (int id : p.protectedIds()) kept.add(names.getOrDefault(id, "item " + id));
        int lost = 0, grave = 0, keptByRule = 0, other = 0;
        for (DeathKeepCategory c : p.outcomes().values()) {
            switch (c) {
case LOST_OR_DROPPED: lost++; break;
case GRAVE: case GRAVE_DOWNGRADED: case COINS: grave++; break;
case ALWAYS_KEPT: case KEPT_DOWNGRADED: case KEPT_ORNAMENT_LOST: case CLIENT_BOND_KEPT: keptByRule++; break;
default: other++; break;
}
        }
        StringBuilder b = new StringBuilder();
        b.append(kept.isEmpty() ? "keep nothing" : "keep " + String.join(", ", kept));
        if (keptByRule > 0) b.append(" +").append(keptByRule).append(" kept by item rule");
        if (lost > 0) b.append(" · ").append(lost).append(" lost");
        if (grave > 0) b.append(" · ").append(grave).append(" to grave (fee ").append(String.format("%,d", p.fee())).append(')');
        if (other > 0) b.append(" · ").append(other).append(" deleted/other");
        b.append(" · native guide risk ").append(String.format("%,d", p.guideRisk()));
        return b.toString();
    }

    /** The carried set a plan would take: owned worn gear plus stocked inventory. */
    static Map<Integer, Integer> carried(Plan plan, Map<Integer, String> names, List<String> notes) {
        Map<Integer, Integer> out = new TreeMap<>();
        for (GearCell c : plan.gear()) {
            if (c.shown() == null || !c.status().physicallyOwned()) continue;
            out.merge(c.shown().id(), Math.max(1, c.shown().amount()), Integer::sum);
            names.putIfAbsent(c.shown().id(), c.shown().name());
        }
        boolean uncertain = false;
        for (SupplyCell c : plan.inventory()) {
            if (c.shown() == null) continue;
            SupplyStatus s = c.status();
            if (s == SupplyStatus.STOCKED || s == SupplyStatus.LOWER_DOSE || s == SupplyStatus.SWITCH_OWNED) {
                out.merge(c.shown().id(), Math.max(1, c.shown().amount()), Integer::sum);
                names.putIfAbsent(c.shown().id(), c.shown().name());
            } else if (s != SupplyStatus.EMPTY) uncertain = true;
        }
        if (uncertain) notes.add("Risk counts only stocked inventory: short or unconfirmed supplies are left out");
        return out;
    }

    /**
     * Add death-risk lines (and kit notes) to a Wilderness plan. With no capture-backed model the Build-20 blocked plan
     * is returned. READY / READY_SHORT_SUPPLIES become VERIFY unless every scenario is known from captures.
     */
    public static Plan annotate(Plan plan, WildernessDeathRisk risk) { return annotate(plan, risk, List.of()); }

    public static Plan annotate(Plan plan, WildernessDeathRisk risk, List<String> kitNotes) {
        return annotate(plan, risk, kitNotes, List.of(), true);
    }

    /**
     * FGL-P0-FINAL-VERIFY: {@code protectionChecks} name items whose protection the kit relies on but the captures do
     * not settle; {@code protectionVerified} false keeps the plan from ever reading VERIFIED.
     */
    public static Plan annotate(Plan plan, WildernessDeathRisk risk, List<String> kitNotes, List<String> protectionChecks, boolean protectionVerified) {
        if (risk == null) return BestBankPlanner.wildernessBlocked(plan.boss(), plan.method(), plan.selectedTier());
        if (plan.verdict() == Verdict.UNKNOWN || plan.verdict() == Verdict.NOT_AVAILABLE_WILDERNESS) return plan;
        Map<Integer, String> names = new TreeMap<>();
        List<String> notes = new ArrayList<>();
        List<Line> lines = risk.assess(carried(plan, names, notes), names);
        // FGL-P0-INTELLIGENCE-REPAIR: checks are things the owner must act on or that keep the kit unverified;
        // kit explanations are informational options. Before, every kit note and five identical UNKNOWN scenario
        // lines were counted as separate "issues" (22-24 on a native Venenatis plan).
        List<String> checks = new ArrayList<>(), info = new ArrayList<>();
        Set<String> unknownReasons = new LinkedHashSet<>();
        for (Line l : lines) {
            if (l.known()) info.add("Death risk · " + l.text());
            else {
                String t = l.text();
                int at = t.indexOf(": ");
                String reason = at < 0 ? t : t.substring(at + 2).replaceFirst("^UNKNOWN, ", "");
                int estimate = reason.indexOf(" · ");
                unknownReasons.add(estimate < 0 ? reason : reason.substring(0, estimate));
            }
        }
        if (!unknownReasons.isEmpty()) {
            int unknown = (int) lines.stream().filter(l -> !l.known()).count();
            String why = unknownReasons.size() == 1 ? unknownReasons.iterator().next() : unknownReasons.iterator().next() + "; other scenarios differ";
            checks.add("Death risk · " + unknown + " of " + lines.size() + " scenarios unknown (" + why
                + "): open Items Kept on Death with this kit to capture them");
            if (unknown < lines.size() || unknownReasons.size() > 1)
                for (Line l : lines) if (!l.known()) info.add("Death risk · " + l.text());
        }
        for (String n : kitNotes) (n.startsWith("Warning:") ? checks : info).add(n);
        info.addAll(notes);
        if (kitNotes.stream().noneMatch(n -> n.startsWith("Wilderness account mode:")))
            info.add("Wilderness account mode: "+risk.modeLabel());
        if (!risk.hasPrices()) checks.add("No GE price snapshot: protection order and GP loss remain unverified; item restrictions still apply");
        // Supplies left out of the count make every line incomplete, however exact the captured part is.
        checks.addAll(protectionChecks == null ? List.of() : protectionChecks);
        boolean allKnown = protectionVerified && risk.hasPrices() && notes.isEmpty() && kitNotes.stream().noneMatch(n->n.startsWith("Warning:")) && lines.stream().allMatch(Line::known);
        if (!allKnown && unknownReasons.isEmpty()) checks.add(risk.captureCount() == 0
            ? "Death outcomes use standard rules: your most valuable items are kept. Open Items Kept on Death with this kit to confirm"
            : "Some death outcomes are unknown: open Items Kept on Death with this kit to capture them");
        checks.addAll(plan.checks());
        List<String> options = new ArrayList<>(info);
        options.addAll(plan.options());
        Verdict v = plan.verdict();
        if (!allKnown && (v == Verdict.READY || v == Verdict.READY_SHORT_SUPPLIES)) v = Verdict.VERIFY;
        String trust = plan.trust() + (risk.captureCount() == 0 ? " · Wilderness: standard death rules"
            : " · Wilderness: death risk from " + risk.captureCount() + " of your Items Kept on Death captures");
        return new Plan(plan.boss(), plan.method(), plan.selectedTier(), plan.shownTier(), v, plan.gear(), plan.inventory(),
            plan.blockers(), new ArrayList<>(new LinkedHashSet<>(checks)), plan.shortages(), plan.usedSlots(), plan.freeSlots(), plan.switches(), trust,
            plan.tierResult(), plan.candidateSummaries(), plan.upgrades(), new ArrayList<>(new LinkedHashSet<>(options)), plan.hybridStages());
    }
}
