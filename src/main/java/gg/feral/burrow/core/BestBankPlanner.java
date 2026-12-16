package gg.feral.burrow.core;

import gg.feral.burrow.bib.AmmoRules;
import gg.feral.burrow.inventory.SupplyCatalog;
import gg.feral.burrow.bib.SlayerTask;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Profile;
import java.util.*;
import java.util.function.IntFunction;

/**
 * Build 19 Best in Bank trip solver. Pure Java: no RuneLite calls, safe on a worker thread.
 *
 * <p><b>TPT-C05:</b> worn equipment is chosen ONLY by the Feral Gear Lab optimizer through
 * {@link FeralGearLabBestBank}. The C04 equipment selectors described in the historical notes below (lower-tier
 * candidate ranking, tier-aware slot resolution, owned-stat fills, weapon/bolt/ammo/cape/Slayer-head pickers) were
 * removed from this class. What remains here is validation and planning around that setup: ownership and
 * quantity allocation, wear and quest requirements, mandatory protection, set effects, two-handed/shield coherence,
 * ammunition rules, inventory supplies and switches, encounter access and the verdict.
 *
 * <p>Historical C04 notes (selection items 1-2 no longer apply):
 * <p>Compares WHOLE candidate setups, never first-owned-by-slot:
 * <ol>
 *   <li>Candidates are the selected boss + method at the selected tier and each lower tier of the
 *       same combat style. Each candidate keeps its own source-consistent weapon / ammunition /
 *       offhand bundle. Only armour/accessory slots may take reviewed owned lower-tier items
 *       (existing {@link TierAwareBankResolver} rules), plus the validated F2P bow+arrow pairs.</li>
 *   <li>Physical stock is allocated ONCE across worn gear and all 28 inventory positions.</li>
 *   <li>Wear levels and quest gates come from the bundled FINAL-06 requirement registry and are
 *       checked against observed real levels and quest states; unknown stays unknown.</li>
 *   <li>Two-handed weapons cannot coexist with a shield; inventory switches are simulated slot by
 *       slot to prove the 28-slot transition fits.</li>
 *   <li>The verdict is READY only when every planned gear slot and switch is owned, usable and
 *       coherent and supplies are stocked. A lower tier is shown only when it scores better as a
 *       complete plan. Wiki profiles are never modified.</li>
 * </ol>
 */
public final class BestBankPlanner {
    private BestBankPlanner() {}
    /** FGL-P0-INTELLIGENCE-REPAIR: owner-facing validity of a plan, derived from {@link Verdict}. */
    public enum Validity { VERIFIED, PROVISIONAL, INVALID, UNKNOWN, OFF }
    public enum Verdict { READY, READY_SHORT_SUPPLIES, VERIFY, NOT_READY, UNKNOWN,
        /** Build 20: Wilderness / unknown-risk boss. Best in Bank is never computed. */
        NOT_AVAILABLE_WILDERNESS }
    public enum GearStatus { OWNED, OWNED_VARIANT, OWNED_SUBSTITUTE, LOW_STOCK, LEVEL_UNMET, QUEST_UNMET,
        REQUIREMENT_UNKNOWN, NOT_OBSERVED, PARTIAL_STACK, EMPTY,
        /** CP-1: an optional (non-blocking) slot item not owned: the trip leaves this slot empty. */
        OPTIONAL_MISSING;
        /** The shown item is physically in the observed stock (worn in the planned set). */
        public boolean physicallyOwned() { return this!=NOT_OBSERVED && this!=OPTIONAL_MISSING && this!=EMPTY && this!=PARTIAL_STACK; }
    }
    public enum SupplyStatus { STOCKED, LOWER_DOSE, SHORT, NOT_OBSERVED, QUANTITY_UNSPECIFIED,
        VARIANT_UNSPECIFIED, EMPTY, SWITCH_OWNED, SWITCH_NOT_OBSERVED, SWITCH_REQUIREMENT_UNMET }
    public static final class GearCell {
	private final Item planned;
	private final Item shown;
	private final GearStatus status;
	private final String note;
	public GearCell(Item planned, Item shown, GearStatus status, String note) {
		this.planned = planned;
		this.shown = shown;
		this.status = status;
		this.note = note;
	}
	public Item planned() { return planned; }
	public Item shown() { return shown; }
	public GearStatus status() { return status; }
	public String note() { return note; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof GearCell)) return false;
		GearCell o = (GearCell) other;
		return java.util.Objects.equals(planned, o.planned) && java.util.Objects.equals(shown, o.shown) && java.util.Objects.equals(status, o.status) && java.util.Objects.equals(note, o.note);
	}
	@Override public int hashCode() { return java.util.Objects.hash(planned, shown, status, note); }
	@Override public String toString() { return "GearCell[" + "planned=" + planned + ", " + "shown=" + shown + ", " + "status=" + status + ", " + "note=" + note + "]"; }
}
    public enum SupplyWarning { NONE, CAUTION, SIGNIFICANT }

    public static final class SupplyCell {
	private final Item planned;
	private final Item shown;
	private final SupplyStatus status;
	private final String note;
	private final SupplyWarning warning;
	public SupplyCell(Item planned, Item shown, SupplyStatus status, String note) {
        this(planned, shown, status, note, SupplyWarning.NONE);
    }
    public SupplyCell(Item planned, Item shown, SupplyStatus status, String note, SupplyWarning warning) {
        this.warning = Objects.requireNonNull(warning);
        this.planned = planned;
		this.shown = shown;
		this.status = status;
		this.note = note;
	}
	public Item planned() { return planned; }
	public Item shown() { return shown; }
	public SupplyStatus status() { return status; }
    public SupplyWarning warning() { return warning; }
	public String note() { return note; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof SupplyCell)) return false;
		SupplyCell o = (SupplyCell) other;
		return java.util.Objects.equals(planned, o.planned) && java.util.Objects.equals(shown, o.shown) && java.util.Objects.equals(status, o.status) && java.util.Objects.equals(note, o.note) && warning == o.warning;
	}
	@Override public int hashCode() { return java.util.Objects.hash(planned, shown, status, note, warning); }
	@Override public String toString() { return "SupplyCell[" + "planned=" + planned + ", " + "shown=" + shown + ", " + "status=" + status + ", " + "note=" + note + "]"; }
}
    public static final class SwitchCheck {
	private final String label;
	private final boolean verified;
	private final boolean fits;
	private final int freeSlotsNeeded;
	public SwitchCheck(String label, boolean verified, boolean fits, int freeSlotsNeeded) {
		this.label = label;
		this.verified = verified;
		this.fits = fits;
		this.freeSlotsNeeded = freeSlotsNeeded;
	}
	public String label() { return label; }
	public boolean verified() { return verified; }
	public boolean fits() { return fits; }
	public int freeSlotsNeeded() { return freeSlotsNeeded; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof SwitchCheck)) return false;
		SwitchCheck o = (SwitchCheck) other;
		return java.util.Objects.equals(label, o.label) && verified == o.verified && fits == o.fits && freeSlotsNeeded == o.freeSlotsNeeded;
	}
	@Override public int hashCode() { return java.util.Objects.hash(label, verified, fits, freeSlotsNeeded); }
	@Override public String toString() { return "SwitchCheck[" + "label=" + label + ", " + "verified=" + verified + ", " + "fits=" + fits + ", " + "freeSlotsNeeded=" + freeSlotsNeeded + "]"; }
}
    public static final class Plan {
	private final String boss;
	private final String method;
	private final Tier selectedTier;
	private final Tier shownTier;
	private final Verdict verdict;
	private final List<GearCell> gear;
	private final List<SupplyCell> inventory;
	private final List<String> blockers;
	private final List<String> checks;
	private final List<String> shortages;
	private final int usedSlots;
	private final int freeSlots;
	private final List<SwitchCheck> switches;
	private final String trust;
	private final TierAwareBankResolver.Result tierResult;
	private final List<String> candidateSummaries;
	private final List<String> upgrades;
	private final List<String> options;
	private final List<HybridRosters.Stage> hybridStages;
	public String boss() { return boss; }
	public String method() { return method; }
	public Tier selectedTier() { return selectedTier; }
	public Tier shownTier() { return shownTier; }
	public Verdict verdict() { return verdict; }
	public List<GearCell> gear() { return gear; }
	public List<SupplyCell> inventory() { return inventory; }
	public List<String> blockers() { return blockers; }
	public List<String> checks() { return checks; }
	public List<String> shortages() { return shortages; }
	public int usedSlots() { return usedSlots; }
	public int freeSlots() { return freeSlots; }
	public List<SwitchCheck> switches() { return switches; }
	public String trust() { return trust; }
	public TierAwareBankResolver.Result tierResult() { return tierResult; }
	public List<String> candidateSummaries() { return candidateSummaries; }
	public List<String> upgrades() { return upgrades; }
	public List<String> options() { return options; }
	public List<HybridRosters.Stage> hybridStages() { return hybridStages; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Plan)) return false;
		Plan o = (Plan) other;
		return java.util.Objects.equals(boss, o.boss) && java.util.Objects.equals(method, o.method) && java.util.Objects.equals(selectedTier, o.selectedTier) && java.util.Objects.equals(shownTier, o.shownTier) && java.util.Objects.equals(verdict, o.verdict) && java.util.Objects.equals(gear, o.gear) && java.util.Objects.equals(inventory, o.inventory) && java.util.Objects.equals(blockers, o.blockers) && java.util.Objects.equals(checks, o.checks) && java.util.Objects.equals(shortages, o.shortages) && usedSlots == o.usedSlots && freeSlots == o.freeSlots && java.util.Objects.equals(switches, o.switches) && java.util.Objects.equals(trust, o.trust) && java.util.Objects.equals(tierResult, o.tierResult) && java.util.Objects.equals(candidateSummaries, o.candidateSummaries) && java.util.Objects.equals(upgrades, o.upgrades) && java.util.Objects.equals(options, o.options) && java.util.Objects.equals(hybridStages, o.hybridStages);
	}
	@Override public int hashCode() { return java.util.Objects.hash(boss, method, selectedTier, shownTier, verdict, gear, inventory, blockers, checks, shortages, usedSlots, freeSlots, switches, trust, tierResult, candidateSummaries, upgrades, options, hybridStages); }
	@Override public String toString() { return "Plan[" + "boss=" + boss + ", " + "method=" + method + ", " + "selectedTier=" + selectedTier + ", " + "shownTier=" + shownTier + ", " + "verdict=" + verdict + ", " + "gear=" + gear + ", " + "inventory=" + inventory + ", " + "blockers=" + blockers + ", " + "checks=" + checks + ", " + "shortages=" + shortages + ", " + "usedSlots=" + usedSlots + ", " + "freeSlots=" + freeSlots + ", " + "switches=" + switches + ", " + "trust=" + trust + ", " + "tierResult=" + tierResult + ", " + "candidateSummaries=" + candidateSummaries + ", " + "upgrades=" + upgrades + ", " + "options=" + options + ", " + "hybridStages=" + hybridStages + "]"; }

        public Plan(String boss, String method, Tier selectedTier, Tier shownTier, Verdict verdict, List<GearCell> gear, List<SupplyCell> inventory, List<String> blockers, List<String> checks, List<String> shortages, int usedSlots, int freeSlots, List<SwitchCheck> switches, String trust, TierAwareBankResolver.Result tierResult, List<String> candidateSummaries, List<String> upgrades, List<String> options, List<HybridRosters.Stage> hybridStages) {
            hybridStages=hybridStages==null?List.of():List.copyOf(hybridStages);
            options=options==null?List.of():List.copyOf(options);
            gear=List.copyOf(gear); inventory=List.copyOf(inventory); blockers=List.copyOf(blockers);
            checks=List.copyOf(checks); shortages=List.copyOf(shortages); switches=List.copyOf(switches);
            candidateSummaries=List.copyOf(candidateSummaries);
            upgrades=upgrades==null?List.of():List.copyOf(upgrades);
            if(gear.size()!=11 || inventory.size()!=28) throw new IllegalArgumentException("geometry");
		this.boss = boss;
		this.method = method;
		this.selectedTier = selectedTier;
		this.shownTier = shownTier;
		this.verdict = verdict;
		this.gear = gear;
		this.inventory = inventory;
		this.blockers = blockers;
		this.checks = checks;
		this.shortages = shortages;
		this.usedSlots = usedSlots;
		this.freeSlots = freeSlots;
		this.switches = switches;
		this.trust = trust;
		this.tierResult = tierResult;
		this.candidateSummaries = candidateSummaries;
		this.upgrades = upgrades;
		this.options = options;
		this.hybridStages = hybridStages;
	}
        public Plan(String boss,String method,Tier selectedTier,Tier shownTier,Verdict verdict,
                    List<GearCell> gear,List<SupplyCell> inventory,List<String> blockers,List<String> checks,
                    List<String> shortages,int usedSlots,int freeSlots,List<SwitchCheck> switches,String trust,
                    TierAwareBankResolver.Result tierResult,List<String> candidateSummaries,List<String> upgrades,List<String> options) {
            this(boss,method,selectedTier,shownTier,verdict,gear,inventory,blockers,checks,shortages,usedSlots,freeSlots,
                switches,trust,tierResult,candidateSummaries,upgrades,options,List.of());
        }
        /** CP-1 shape: no owned-gear options. */
        public Plan(String boss, String method, Tier selectedTier, Tier shownTier, Verdict verdict,
                    List<GearCell> gear, List<SupplyCell> inventory, List<String> blockers,
                    List<String> checks, List<String> shortages, int usedSlots, int freeSlots,
                    List<SwitchCheck> switches, String trust, TierAwareBankResolver.Result tierResult,
                    List<String> candidateSummaries, List<String> upgrades) {
            this(boss,method,selectedTier,shownTier,verdict,gear,inventory,blockers,checks,shortages,usedSlots,freeSlots,
                switches,trust,tierResult,candidateSummaries,upgrades,List.of());
        }
        /** Pre-CP-1 shape: no upgrade list. */
        public Plan(String boss, String method, Tier selectedTier, Tier shownTier, Verdict verdict,
                    List<GearCell> gear, List<SupplyCell> inventory, List<String> blockers,
                    List<String> checks, List<String> shortages, int usedSlots, int freeSlots,
                    List<SwitchCheck> switches, String trust, TierAwareBankResolver.Result tierResult,
                    List<String> candidateSummaries) {
            this(boss,method,selectedTier,shownTier,verdict,gear,inventory,blockers,checks,shortages,usedSlots,freeSlots,
                switches,trust,tierResult,candidateSummaries,List.of());
        }
        /**
         * FGL-P0-INTELLIGENCE-REPAIR: the recommendation's validity in one word. VERIFIED: every required constraint
         * met with enough account evidence. PROVISIONAL: a viable kit whose listed assumptions or short supplies remain.
         * INVALID: a hard constraint fails (missing required resource, impossible set, wrong-style dependency, missing
         * boss requirement); it is never shown as a Best in Bank recommendation.
         */
        public Validity validity() {
            return gg.feral.burrow.Java11Compat.on(verdict, __sel27 -> { switch (__sel27) {
case READY: return Validity.VERIFIED;
case READY_SHORT_SUPPLIES: case VERIFY: return Validity.PROVISIONAL;
case NOT_READY: return Validity.INVALID;
case UNKNOWN: return Validity.UNKNOWN;
case NOT_AVAILABLE_WILDERNESS: return Validity.OFF;
default: throw new IncompatibleClassChangeError();
} });
        }
        public boolean fallback() { return shownTier!=selectedTier; }
        public boolean playable() { return verdict==Verdict.READY || verdict==Verdict.READY_SHORT_SUPPLIES; }
        public String headline() {
            String tier=shownTier.label()+(fallback()?" fallback (selected "+selectedTier.label()+")":"");
            String up=upgrades.isEmpty()?"":" · "+upgrades.size()+" optional slot"+(upgrades.size()==1?"":"s")+" empty";
            return gg.feral.burrow.Java11Compat.on(verdict, __sel28 -> { switch (__sel28) {
case READY: return "KIT READY · "+tier+up;
case READY_SHORT_SUPPLIES: return "KIT SUPPLIES SHORT · "+tier+up;
case VERIFY: return "PROVISIONAL · VERIFY "+checks.size()+" · "+tier+up;
case NOT_READY: return "NOT RECOMMENDED · "+blockers.size()+" blocker"+(blockers.size()==1?"":"s");
case UNKNOWN: return "Bank Unknown · ownership cannot be established";
case NOT_AVAILABLE_WILDERNESS: return "BEST IN BANK OFF · WILDERNESS · Wiki/guide only";
default: throw new IncompatibleClassChangeError();
} });
        }
    }
    private static final String[] SLOT_NAMES = {"Head","Cape","Neck","Ammo","Weapon","Body","Shield","Legs","Gloves","Boots","Ring"};

    /** No trusted snapshot: return the unchanged Wiki layout labelled UNKNOWN. */
    public static Plan unknown(String boss, String method, Tier tier) {
        return referencePlan(boss, method, tier, true);
    }

    private static Plan referencePlan(String boss, String method, Tier tier, boolean ownedOnly) {
        var sel=TieredOutfitterCatalog.find(boss,method,tier);
        if(sel==null)throw new IllegalArgumentException("No supported tier");
        Profile p=sel.profile();
        List<GearCell> g=new ArrayList<>();
        for(Item i:p.gear()) g.add(new GearCell(i,i,i==null?GearStatus.EMPTY:GearStatus.NOT_OBSERVED,"No trusted bank snapshot"));
        List<SupplyCell> inv=new ArrayList<>();
        var facts = ItemFacts.catalogDerived();
        for (Item item : p.inventory()) {
            if (item == null || (ownedOnly && optionalSwitch(boss, method, item, facts))) inv.add(emptySupply());
            else inv.add(new SupplyCell(item, item, SupplyStatus.NOT_OBSERVED, "No trusted bank snapshot"));
        }
        int used=(int)inv.stream().filter(c -> c.shown() != null).count();
        return new Plan(boss,method,tier,tier,Verdict.UNKNOWN,g,inv,List.of(),List.of(),List.of(),used,28-used,
            List.of(),"No bank snapshot this login",null,List.of());
    }

    /** Unchanged Wiki layout, no ownership or readiness of any kind. */
    public static Plan wildernessBlocked(String boss, String method, Tier tier) {
        var u=referencePlan(boss, method, tier, false);
        List<GearCell> g=new ArrayList<>();
        for(var c:u.gear()) g.add(new GearCell(c.planned(),c.planned(),c.planned()==null?GearStatus.EMPTY:GearStatus.NOT_OBSERVED,"Wilderness: guide only"));
        List<SupplyCell> inv=new ArrayList<>();
        for(var c:u.inventory()) inv.add(new SupplyCell(c.planned(),c.planned(),c.planned()==null?SupplyStatus.EMPTY:SupplyStatus.NOT_OBSERVED,"Wilderness: guide only"));
        return new Plan(boss,method,tier,tier,Verdict.NOT_AVAILABLE_WILDERNESS,g,inv,List.of(),List.of(),List.of(),
            u.usedSlots(),u.freeSlots(),List.of(),"Best in Bank disabled for Wilderness bosses",null,List.of());
    }
    public static Plan plan(String boss, String method, Tier selected, BankEvidence evidence,
                            AccountContext context, ItemFacts facts) {
        return plan(boss,method,selected,evidence,context,facts,Map.of());
    }
    public static Plan plan(String boss, String method, Tier selected, BankEvidence evidence,
                            AccountContext context, ItemFacts facts, Map<Integer,String> names) {
        return plan(boss,method,selected,evidence,context,facts,names,Map.of(),OwnedGearStats.Focus.MATCH);
    }
    /**
     * CP-1: plus RuneLite names of the observed IDs (reviewed {@link NamedVariantRules}).
     * CP-7: plus RuneLite equipment stats of observed IDs and the owner's fill focus: slots the Wiki plan leaves empty
     * are filled with the player's own best item for that focus ({@link OwnedGearStats}).
     */
    public static Plan plan(String boss, String method, Tier selected, BankEvidence evidence,
                            AccountContext context, ItemFacts facts, Map<Integer,String> names,
                            Map<Integer,OwnedGearStats.Stats> stats, OwnedGearStats.Focus focus) {
        return plan(boss,method,selected,evidence,context,facts,names,stats,focus,SlayerTask.UNKNOWN);
    }
    /** Step 2: plus the live Slayer task. UNKNOWN keeps today's behaviour and never grants an on-task bonus. */
    public static Plan plan(String boss, String method, Tier selected, BankEvidence evidence,
                            AccountContext context, ItemFacts facts, Map<Integer,String> names,
                            Map<Integer,OwnedGearStats.Stats> stats, OwnedGearStats.Focus focus, SlayerTask task) {
        return plan(boss,method,selected,evidence,context,facts,names,stats,focus,task,AttackType.ANY_MELEE);
    }
    /** TPT-PARITY-W02: plus the selected attack type (Stab/Slash/Crush narrow a Melee search; others change nothing). */
    public static Plan plan(String boss, String method, Tier selected, BankEvidence evidence,
                            AccountContext context, ItemFacts facts, Map<Integer,String> names,
                            Map<Integer,OwnedGearStats.Stats> stats, OwnedGearStats.Focus focus, SlayerTask task,
                            AttackType attackType) {
        return plan(boss,method,selected,evidence,context,facts,names,stats,focus,task,attackType,CombatAssumptions.DEFAULT);
    }
    /** TPT-BGS-W04: plus the explicit combat assumptions shared with the reference (all objectives). */
    public static Plan plan(String boss, String method, Tier selected, BankEvidence evidence,
                            AccountContext context, ItemFacts facts, Map<Integer,String> names,
                            Map<Integer,OwnedGearStats.Stats> stats, OwnedGearStats.Focus focus, SlayerTask task,
                            AttackType attackType, CombatAssumptions assumptions) {
        if(assumptions==null)assumptions=CombatAssumptions.DEFAULT;
        if(attackType==null)attackType=AttackType.ANY_MELEE;
        if(task==null)task=SlayerTask.UNKNOWN;
        if(names==null)names=Map.of();
        if(focus==null)focus=OwnedGearStats.Focus.MATCH;
        Objects.requireNonNull(boss); Objects.requireNonNull(method); Objects.requireNonNull(selected);
        // Build 20 owner-locked rule, enforced in the solver itself (not only by hiding a button):
        // never derive an owned-item plan for a Wilderness or unregistered boss.
        if(!BossRegistry.bestBankAllowed(boss)) return wildernessBlocked(boss,method,selected);
        // TPT-WILD-NATIVE-S3: reached for a Wilderness boss only when the owner lifted the gate
        // (WildernessBestInBankPolicy). Gear is chosen exactly as for any boss; death risk is added afterwards.
        Plan solved=solve(boss,method,selected,evidence,context,facts,names,stats,focus,task,attackType,assumptions);
        if(!BossRegistry.wilderness(boss))return solved;
        WildernessDeathRisk risk=WildernessBestInBankPolicy.risk();
        if(risk==null || evidence==null || !evidence.planningInput()
            || solved.verdict()==Verdict.UNKNOWN || solved.verdict()==Verdict.NOT_AVAILABLE_WILDERNESS)
            return blighted(WildernessDeathRisk.annotate(solved,risk),evidence);
        // TPT-WILD-NATIVE-S4 owner rule: keep the most valuable items of the max-DPS pick, re-pick every other
        // slot from budget or locked gear. Feral Gear Lab still makes every gear choice.
        risk=risk.withReplacementEvidence(context,evidence.combined());
        // FGL-P0-INTELLIGENCE-REPAIR: which restricted items the kit WANTS protected is judged by the damage they carry.
        // FGL-P0-FINAL-VERIFY: one memo per plan, so an identical stock is never optimized twice.
        var memo=new WildernessCombatValue.Memo(boss,method,selected,context,names,focus,task,attackType,assumptions);
        var contribution=WildernessCombatValue.measure(memo,evidence,solved,risk);
        var kit=risk.kitBank(evidence,solved,names,contribution.dpsLoss());
        BankEvidence kitEvidence=kit.evidence();
        if ("Scorpia".equals(boss)) kitEvidence=ScorpiaSupplies.limit(kitEvidence,risk,names);
        Plan budget=kit.removed().isEmpty() && kitEvidence==kit.evidence()?solved
            :solve(boss,method,selected,kitEvidence,context,facts,names,stats,focus,task,attackType,assumptions);
        // OUTFITTER-SWEEP-02 L3: the engine wears the whole owned ammunition stack. Carried in the Wilderness, a whole
        // stack can never leave "one spare set in the bank", so every ammo was dropped and the crossbow with it
        // (Scorpia / Crazy archaeologist / Vet'ion / Calvar'ion / Spindel Ranged showed no weapon). Carry only what keeps
        // the risk rule satisfied, never below the 250-attack recommendation floor; otherwise name the shortage.
        List<String> ammoNotes=new ArrayList<>();
        Map<Integer,String> ammoWhy=new HashMap<>();
        budget=wildernessAmmo(budget,risk,kit.kept(),names,evidence.combined(),ammoNotes);
        // A stack (ammo) can pass by unit and still be over the limit at its carried amount: drop it and re-pick.
        for(int pass=0;pass<evidence.combined().size();pass++) {
            var hard=risk.stillHard(budget,kit.kept(),names,evidence.combined());
            if(hard.isEmpty())break;
            for(int id:hard) {
                var cell=budget.gear().get(SlotCriticality.AMMO);
                if(cell.shown()!=null && cell.shown().id()==id) {
                    int own=evidence.combined().getOrDefault(id,0);
                    String why="own "+own+": a Wilderness kit keeps one spare set banked, so at most "+(own/2)
                        +" can be risked, below the "+BossSupplyBudget.MIN_ATTACKS+"-attack floor";
                    ammoWhy.put(id,why);
                    ammoNotes.add("Ammo shortage: "+cell.shown().name()+" ("+why+"). Conditional: carrying "
                        +BossSupplyBudget.MIN_ATTACKS+" with no spare left is possible but not recommended");
                }
            }
            kitEvidence=WildernessCombatValue.without(kitEvidence,hard);
            budget=wildernessAmmo(solve(boss,method,selected,kitEvidence,context,facts,names,stats,focus,task,attackType,assumptions),
                risk,kit.kept(),names,evidence.combined(),ammoNotes);
        }
        // FGL-P0-FINAL-VERIFY: what the game actually does on the planned death. The kit's wish never makes an item
        // protected. When the evidence says a wanted item would NOT be protected, try the alternative first (withhold
        // the lower-priority item that takes its protected slot), and if that does not protect it, do not carry it.
        var scenario=WildernessProtection.DeathScenario.forKeep(risk.keepCount());
        Map<Integer,String> pn=new HashMap<>(names);
        var report=WildernessProtection.assess(risk,scenario,WildernessDeathRisk.carried(budget,pn,new ArrayList<>()),pn);
        List<String> conflictNotes=new ArrayList<>();
        Map<Integer,String> withheldWhy=new HashMap<>();
        withheldWhy.putAll(ammoWhy);
        for(int round=0;round<3;round++) {
            Integer conflict=null;
            for(int id:kit.kept()) if(wears(budget,id) && report.fate(id).atRisk()) { conflict=id; break; }
            if(conflict==null)break;
            List<Integer> occupiers=new ArrayList<>();
            for(var e:report.fates().entrySet())
                if((e.getValue()==WildernessProtection.Fate.PROTECTED_CAPTURED || e.getValue()==WildernessProtection.Fate.EXPECTED_PROTECTED_BY_VALUE)
                    && !kit.kept().contains(e.getKey()) && wears(budget,e.getKey())) occupiers.add(e.getKey());
            boolean resolved=false;
            if(!occupiers.isEmpty()) {
                var altEvidence=WildernessCombatValue.without(kitEvidence,occupiers);
                var alt=solve(boss,method,selected,altEvidence,context,facts,names,stats,focus,task,attackType,assumptions);
                Map<Integer,String> an=new HashMap<>(names);
                var altReport=WildernessProtection.assess(risk,scenario,WildernessDeathRisk.carried(alt,an,new ArrayList<>()),an);
                if(wears(alt,conflict) && !altReport.fate(conflict).atRisk()) {
                    for(int o:occupiers) withheldWhy.put(o,"would take the protected slot of "+pn.getOrDefault(conflict,"item "+conflict));
                    conflictNotes.add("Alternative kit: withheld "+names(occupiers,pn)+" so the game is not expected to protect it ahead of "
                        +pn.getOrDefault(conflict,"item "+conflict));
                    kitEvidence=altEvidence;budget=alt;report=altReport;pn=an;resolved=true;
                }
            }
            if(!resolved) {
                withheldWhy.put(conflict,"the game would protect other carried items first ("+report.fate(conflict).label+")");
                conflictNotes.add("Not carried: "+pn.getOrDefault(conflict,"item "+conflict)+"; the kit wanted it protected, but the game would protect "
                    +names(protectedOrExpected(report),pn)+" instead, so it would be lost");
                kitEvidence=WildernessCombatValue.without(kitEvidence,List.of(conflict));
                budget=solve(boss,method,selected,kitEvidence,context,facts,names,stats,focus,task,attackType,assumptions);
                pn=new HashMap<>(names);
                report=WildernessProtection.assess(risk,scenario,WildernessDeathRisk.carried(budget,pn,new ArrayList<>()),pn);
            }
        }
        final WildernessDeathRisk judged=risk;
        final Map<Integer,String> nm=pn;
        IntFunction<String> why=id->withheldWhy.getOrDefault(id,judged.judge(id,1,nm,evidence.combined().getOrDefault(id,0)).reason());
        List<String> notes=new ArrayList<>();
        String weaponLine=WildernessCombatValue.weaponDecision(memo,contribution,kitEvidence,report,pn,why);
        if(weaponLine!=null)notes.add(weaponLine);
        notes.addAll(kit.notes());
        // #295: a set effect the max-damage pick relied on (e.g. locked Void) must not disappear without a reason.
        notes.addAll(wildernessSetLossNotes(solved,budget,pn,why));
        notes.addAll(conflictNotes);
        notes.addAll(new LinkedHashSet<>(ammoNotes));
        notes.add(report.line(pn));
        notes.addAll(risk.explain(budget,kit.kept(),names,evidence.combined()));
        String empty=WildernessCombatValue.emptySlots(solved,budget,pn,why);
        if(empty!=null)notes.add(empty);
        // Protection is verified only for items the captures settle. Anything the kit relies on that is merely
        // expected (Wiki rule, GE value) or unknown keeps the plan PROVISIONAL and is named for the owner.
        List<String> protectionChecks=new ArrayList<>();
        if ("Scorpia".equals(boss)) {
            String pouch=RunePouchEvidence.wildernessNote(evidence,context,budget,risk);
            if (pouch!=null) protectionChecks.add(pouch);
        }
        List<Integer> relied=new ArrayList<>();
        for(int id:kit.kept()) if(wears(budget,id)) relied.add(id);
        for(var e:report.fates().entrySet())
            if((e.getValue()==WildernessProtection.Fate.LOCKED_NOT_LOST
                || e.getValue()==WildernessProtection.Fate.FIRE_CAPE_REPAIR
                || e.getValue()==WildernessProtection.Fate.CHANGED_FORM_CAPTURED)
                && !relied.contains(e.getKey())) relied.add(e.getKey());
        List<String> unverified=new ArrayList<>();
        for(int id:relied) if(!report.fate(id).verified()) unverified.add(pn.getOrDefault(id,"item "+id)+" ("+report.fate(id).label+")");
        if(!unverified.isEmpty()) protectionChecks.add("Protection not verified for "+String.join(", ",unverified)
            +": open Items Kept on Death with this kit");
        var remainingHard=risk.stillHard(budget,kit.kept(),names,evidence.combined());
        if(!remainingHard.isEmpty()) {
            var blocked=new ArrayList<>(budget.blockers());
            blocked.add("Wilderness limits: unresolved restricted worn items "+remainingHard);
            budget=new Plan(budget.boss(),budget.method(),budget.selectedTier(),budget.shownTier(),Verdict.NOT_READY,
                budget.gear(),budget.inventory(),blocked,budget.checks(),budget.shortages(),budget.usedSlots(),budget.freeSlots(),
                budget.switches(),budget.trust(),budget.tierResult(),budget.candidateSummaries(),budget.upgrades(),budget.options(),budget.hybridStages());
        }
        return blighted(WildernessDeathRisk.annotate(budget,risk,notes,protectionChecks,unverified.isEmpty()),
            "Scorpia".equals(boss) ? kitEvidence : evidence);
    }

    /**
     * Owner rule 2026-12-13: Wilderness bosses always take blighted supplies. Food becomes the blighted fish of the same
     * kind (blighted manta ray otherwise) and prayer and super restore potions become blighted super restore(4), same
     * count. They work only in the Wilderness and are far cheaper to lose. Units the bank does not hold are shown short.
     */
    static Plan blighted(Plan plan, BankEvidence evidence) {
        if(plan==null || plan.inventory()==null || plan.inventory().isEmpty())return plan;
        Map<Integer,Integer> owned=evidence==null?Map.of():evidence.combined();
        Map<Integer,Integer> used=new HashMap<>();
        // A guide may already include blighted food. Do not allocate those units a second time.
        for (SupplyCell c:plan.inventory()) if (LoadoutInventory.packed(c) && SupplyCatalog.wildernessOnly(c.shown().id()))
            used.merge(c.shown().id(),c.shown().amount(),Integer::sum);
        List<SupplyCell> out=new ArrayList<>();
        boolean changed=false;
        for(SupplyCell c:plan.inventory()) {
            Item base=c.shown()!=null?c.shown():c.planned();
            Item swap=base==null?null:blightedFor(base);
            if(swap==null){out.add(c);continue;}
            changed=true;
            int have=owned.getOrDefault(swap.id(),0), before=used.getOrDefault(swap.id(),0);
            used.put(swap.id(),before+swap.amount());
            boolean stocked=before+swap.amount()<=have;
            out.add(new SupplyCell(swap,stocked?swap:null,stocked?SupplyStatus.STOCKED:SupplyStatus.SHORT,
                stocked?"Blighted: works only in the Wilderness, cheaper to lose"
                    :"Buy "+swap.name()+" (Grand Exchange): Wilderness bosses use blighted supplies",
                SupplyWarning.NONE));
        }
        if(!changed)return plan;
        int count=(int)out.stream().filter(LoadoutInventory::packed).count();
        List<String> shortages=new ArrayList<>(plan.shortages());
        if (count<plan.usedSlots()) shortages.add("Blighted supplies short. Check bank stock before leaving.");
        Verdict verdict=plan.verdict()==Verdict.READY && !shortages.isEmpty()?Verdict.READY_SHORT_SUPPLIES:plan.verdict();
        return new Plan(plan.boss(),plan.method(),plan.selectedTier(),plan.shownTier(),verdict,plan.gear(),out,
            plan.blockers(),plan.checks(),shortages,count,28-count,plan.switches(),plan.trust(),
            plan.tierResult(),plan.candidateSummaries(),plan.upgrades(),plan.options(),plan.hybridStages());
    }

    private static final int BLIGHTED_MANTA=24589, BLIGHTED_ANGLERFISH=24592, BLIGHTED_KARAMBWAN=24595, BLIGHTED_RESTORE4=24598;

    static Item blightedFor(Item base) {
        if(gg.feral.burrow.inventory.SupplyCatalog.wildernessOnly(base.id()))return null; // already blighted
        var fam=gg.feral.burrow.inventory.SupplyCatalog.family(base.id());
        if(fam.isEmpty())return null;
        int n=Math.max(1,base.amount());
        String key=fam.get().key().toLowerCase(Locale.ROOT), name=fam.get().name().toLowerCase(Locale.ROOT);
        switch(fam.get().role()) {
            case FOOD:
                if(key.equals("brew") || key.equals("summerpie"))return null; // no blighted version
                if(name.contains("anglerfish"))return new Item(BLIGHTED_ANGLERFISH,"Blighted anglerfish",n);
                if(name.contains("karambwan"))return new Item(BLIGHTED_KARAMBWAN,"Blighted karambwan",n);
                return new Item(BLIGHTED_MANTA,"Blighted manta ray",n);
            case PRAYER:
                if(name.contains("super restore") || name.contains("prayer potion") || key.contains("restore") || key.equals("prayer"))
                    return new Item(BLIGHTED_RESTORE4,"Blighted super restore(4)",n);
                return null;
            default: return null;
        }
    }
    /**
     * OUTFITTER-SWEEP-02 L3: the largest carried amount of the worn ammunition the Wilderness risk rule accepts
     * (Ironman: one spare set stays banked; main: the GP limit per stack), never below the 250-attack floor.
     * Returns the plan unchanged when the stack already passes or no amount at or above the floor passes.
     */
    static Plan wildernessAmmo(Plan p,WildernessDeathRisk risk,List<Integer> kept,Map<Integer,String> names,
                               Map<Integer,Integer> owned,List<String> notes) {
        var cell=p.gear().get(SlotCriticality.AMMO);
        if(cell.shown()==null || !cell.status().physicallyOwned() || kept.contains(cell.shown().id()))return p;
        int id=cell.shown().id(), stack=Math.max(1,cell.shown().amount()), own=owned.getOrDefault(id,stack);
        Map<Integer,String> n=new HashMap<>(names);n.putIfAbsent(id,cell.shown().name());
        if(risk.judge(id,stack,n,own).kind()!=WildernessDeathRisk.Reacquire.HARD)return p;
        int floor=BossSupplyBudget.MIN_ATTACKS;
        int carry=-1;
        for(int c:new int[]{Math.min(stack,own/2),Math.min(stack,floor)})
            if(c>=floor && c>carry && risk.judge(id,c,n,own).kind()!=WildernessDeathRisk.Reacquire.HARD)carry=c;
        if(carry<0)return p;
        List<GearCell> gear=new ArrayList<>(p.gear());
        var it=cell.shown();
        gear.set(SlotCriticality.AMMO,new GearCell(cell.planned(),new Item(it.id(),it.name(),carry),cell.status(),cell.note()));
        notes.add("Wilderness ammo: carry "+carry+" "+it.name()+" (own "+own+"); the rest stays banked so a death is replaceable");
        return new Plan(p.boss(),p.method(),p.selectedTier(),p.shownTier(),p.verdict(),gear,p.inventory(),p.blockers(),p.checks(),
            p.shortages(),p.usedSlots(),p.freeSlots(),p.switches(),p.trust(),p.tierResult(),p.candidateSummaries(),p.upgrades(),
            p.options(),p.hybridStages());
    }
    /**
     * OUTFITTER-SWEEP-02 L8 (live: Royal Titans Melee "Switch Eclipse moon helm not observed", Nightmare Melee "Wrath rune
     * below the planned amount", Hespori Melee "essential Iron knife", Doom Ranged "Purging staff"): a blocked hybrid keeps
     * its Wiki blockers, and the owned single-style Feral Gear Lab plan for its primary style is offered as a conditional
     * alternative with its weapon, verdict and DPS, so the owner sees what they CAN do instead of only what is missing.
     */
    static Plan standaloneAlternative(Plan hp,String boss,String method,Tier selected,BankEvidence evidence,AccountContext context,
                                      ItemFacts facts,Map<Integer,String> names,Map<Integer,OwnedGearStats.Stats> stats,
                                      OwnedGearStats.Focus focus,SlayerTask task,AttackType attackType,CombatAssumptions assumptions) {
        if(hp.verdict()!=Verdict.NOT_READY)return hp;
        var styles=MethodStyles.of(boss,method);
        if(!styles.hybrid() || styles.primary()==null)return hp;
        String alone=EngineStyleMethods.name(styles.primary());
        if(!EngineStyleMethods.isEngineOnly(boss,alone))return hp;
        Plan alt;
        try { alt=solve(boss,alone,Tier.RECOMMENDED,evidence,context,facts,names,stats,focus,task,attackType,assumptions); }
        catch(RuntimeException e){ return hp; }
        var w=alt.gear().get(SlotCriticality.WEAPON).shown();
        if(w==null)return hp;
        String dps=alt.options().stream().filter(o->o.startsWith("Result: ")).findFirst()
            .map(o->o.substring(8,Math.max(8,o.indexOf(" DPS")))+" DPS").orElse("DPS not computed");
        List<String> options=new ArrayList<>(hp.options());
        options.add("Conditional alternative: without this method's "+otherStyles(styles)+" switch, the owned "
            +styles.primary().label()+"-only plan (\""+alone+"\") uses "+w.name()+" · "+alt.verdict().name().replace('_',' ')
            +" · "+dps+" · it ignores the switch mechanic, so check the encounter guide first");
        return new Plan(hp.boss(),hp.method(),hp.selectedTier(),hp.shownTier(),hp.verdict(),hp.gear(),hp.inventory(),hp.blockers(),
            hp.checks(),hp.shortages(),hp.usedSlots(),hp.freeSlots(),hp.switches(),hp.trust(),hp.tierResult(),hp.candidateSummaries(),
            hp.upgrades(),options,hp.hybridStages());
    }
    private static String otherStyles(CombatStyle.Styles styles) {
        List<String> out=new ArrayList<>();
        for(var s:styles.required()) if(s!=styles.primary()) out.add(s.label());
        return String.join(" / ",out);
    }
    /**
     * #295: named sets (Void, Barrows, Inquisitor...) the max-damage pick wore in full but the Wilderness kit does not.
     * Display only: the kit decision is unchanged. Each missing piece is named with the kit's own reason for it.
     */
    static List<String> wildernessSetLossNotes(Plan maxDps,Plan kit,Map<Integer,String> names,IntFunction<String> why) {
        List<String> out=new ArrayList<>();
        if(maxDps==null || kit==null)return out;
        for(var set:SlotCriticality.SetEffect.values()) {
            List<Item> before=wornSetPieces(maxDps,set);
            if(before.isEmpty())continue;
            if(!wornSetPieces(kit,set).isEmpty())continue;
            List<String> parts=new ArrayList<>();
            for(Item piece:before) {
                if(wears(kit,piece.id()))continue;
                String reason=why==null?null:why.apply(piece.id());
                parts.add(names.getOrDefault(piece.id(),piece.name())+(reason==null||reason.isBlank()?"":": "+reason));
            }
            String label=set.keyword.substring(0,1).toUpperCase(Locale.ROOT)+set.keyword.substring(1);
            out.add("Wilderness kit: the max-damage pick wore the full "+label+" set, but the kit does not"
                +(parts.isEmpty()?"":" (not carried: "+String.join("; ",parts)+")")
                +"; the set effect is not counted in this kit's damage");
        }
        return out;
    }

    /** Pieces of {@code set} physically worn in {@code p}, or empty unless the whole set (and its weapon) is worn. */
    private static List<Item> wornSetPieces(Plan p,SlotCriticality.SetEffect set) {
        List<Item> pieces=new ArrayList<>();
        for(int i=0;i<p.gear().size() && i<11;i++) {
            if(i==SlotCriticality.WEAPON || i==SlotCriticality.AMMO)continue;
            var c=p.gear().get(i);
            if(c.shown()==null || !c.status().physicallyOwned() || c.shown().name()==null)continue;
            if(brokenPiece(c.shown()))continue;
            if(c.shown().name().toLowerCase(Locale.ROOT).contains(set.keyword))pieces.add(c.shown());
        }
        if(pieces.size()<set.armourPieces)return List.of();
        if(set.needsWeapon()) {
            var w=p.gear().size()>SlotCriticality.WEAPON?p.gear().get(SlotCriticality.WEAPON):null;
            if(w==null || w.shown()==null || !w.status().physicallyOwned() || !set.matchingWeapon(w.shown()))return List.of();
            pieces.add(w.shown());
        }
        return pieces;
    }

    /** RuneLite's fully degraded Barrows name ("... 0") or an explicit broken state: never a working set piece. */
    private static boolean brokenPiece(Item shown) {
        String n=shown==null||shown.name()==null?"":shown.name().toLowerCase(Locale.ROOT).trim();
        return n.endsWith(" 0") || n.matches(".*\\bbroken\\b.*");
    }

    private static boolean wears(Plan p,int id) {
        for(GearCell c:p.gear()) if(c.shown()!=null && c.status().physicallyOwned() && c.shown().id()==id) return true;
        return false;
    }
    private static List<Integer> protectedOrExpected(WildernessProtection.Report r) {
        List<Integer> out=new ArrayList<>(r.with(WildernessProtection.Fate.PROTECTED_CAPTURED));
        out.addAll(r.with(WildernessProtection.Fate.EXPECTED_PROTECTED_BY_VALUE));
        return out;
    }
    private static String names(Collection<Integer> ids,Map<Integer,String> n) {
        if(ids.isEmpty())return "other items";
        List<String> out=new ArrayList<>();
        for(int id:ids) out.add(n.getOrDefault(id,"item "+id));
        return String.join(", ",out);
    }
    private static Plan solve(String boss, String method, Tier selected, BankEvidence evidence,
                              AccountContext context, ItemFacts facts, Map<Integer,String> names,
                              Map<Integer,OwnedGearStats.Stats> stats, OwnedGearStats.Focus focus, SlayerTask task,
                              AttackType attackType, CombatAssumptions assumptions) {
        // BQA-901 BF-04: only a missing observation is UNKNOWN. A legacy SINGLE_READ fixture with an empty
        // bank carries no attestation and stays UNKNOWN; a stable live read of an empty bank is planned.
        if(context==null) context=AccountContext.UNKNOWN;
        if(evidence==null || !evidence.planningInput()) {
            Plan empty=unknown(boss,method,selected);
            List<String> blocked=new ArrayList<>(),unchecked=new ArrayList<>();
            EncounterAccess.review(boss,method,context,task,blocked,unchecked);
            return new Plan(empty.boss(),empty.method(),selected,empty.shownTier(),
                blocked.isEmpty()?Verdict.UNKNOWN:Verdict.NOT_READY,empty.gear(),empty.inventory(),blocked,unchecked,
                empty.shortages(),empty.usedSlots(),empty.freeSlots(),empty.switches(),empty.trust(),
                empty.tierResult(),empty.candidateSummaries(),empty.upgrades(),empty.options());
        }
        if(facts==null) facts=ItemFacts.catalogDerived();
        var hybrid=HybridRosters.find(boss,method);
        if(hybrid!=null && selected==Tier.RECOMMENDED) {
            if(evidence.stale())return unknown(boss,method,selected);
            Plan hp=LoadoutInventory.complete(HybridBankPlanner.plan(hybrid,method,selected,evidence,context,facts,task,names,focus,attackType,assumptions),evidence,context,facts);
            return standaloneAlternative(hp,boss,method,selected,evidence,context,facts,names,stats,focus,task,attackType,assumptions);
        }
        var chosen=TieredOutfitterCatalog.find(boss,method,selected);
        if(chosen==null)throw new IllegalArgumentException("No supported tier");
        String style=chosen.profile().style();
        // TPT-C05: the ONLY equipment decision, made once for the selected boss/method/tier by Feral Gear Lab.
        var sel=FeralGearLabBestBank.select(boss,method,selected,chosen.profile(),evidence,context,names,focus,task,attackType,assumptions);
        // The selected tier and each lower tier of the same style are then evaluated as SUPPLY/REFERENCE plans
        // around that one fixed worn setup: their Wiki inventory, switches and reference items differ, the worn
        // equipment cannot (every candidate is built from the same selection). The C04 whole-plan comparison
        // below therefore only picks which tier's inventory plan is shown; it never chooses or ranks gear.
        List<Plan> candidates=new ArrayList<>();
        for(int t=selected.ordinal();t>=0;t--) {
            Tier tier=Tier.values()[t];
            var tierSel=TieredOutfitterCatalog.find(boss,method,tier);
            if(tierSel==null || !style.equals(tierSel.profile().style()))continue;
            Plan candidate=evaluate(boss,method,selected,tier,tierSel.profile(),evidence,context,facts,names,task,sel);
            candidate=LoadoutInventory.complete(candidate,evidence,context,facts);
            candidates.add(gg.feral.burrow.intelligence.BestBankIntelligenceBridge.enrich(candidate,evidence,context));
        }
        Plan best=candidates.get(0);
        for(Plan p:candidates) if(betterSupplyPlan(p,best)) best=p; // ties keep higher tier
        List<String> summaries=new ArrayList<>();
        for(Plan p:candidates) summaries.add(p.shownTier().label()+": "+p.verdict()+
            (p.blockers().isEmpty()?"":" ("+p.blockers().size()+" blocker"+(p.blockers().size()==1?"":"s")+": "
                +String.join("; ",p.blockers().subList(0,Math.min(2,p.blockers().size())))+(p.blockers().size()>2?"; ...":"")+")")
            +(p.upgrades().isEmpty()?"":" ["+p.upgrades().size()+" optional empty]")
            +(p==best?" <- shown":""));
        summaries.add(sel.summary());
        return new Plan(best.boss(),best.method(),selected,best.shownTier(),best.verdict(),best.gear(),best.inventory(),
            best.blockers(),best.checks(),best.shortages(),best.usedSlots(),best.freeSlots(),best.switches(),
            best.trust(),best.tierResult(),summaries,best.upgrades(),best.options());
    }
    /**
     * C04 CP-1 whole-plan comparison, kept for the SUPPLY plan only (TPT-C05): usable beats unusable, then the better
     * verdict; ties keep the higher tier. All candidates share one worn setup. C04's "fewer empty optional slots"
     * criterion is not used: it measured each tier's Wiki gear reference, which no longer decides equipment.
     */
    static boolean betterSupplyPlan(Plan a, Plan b) {
        boolean ua=usable(a.verdict()), ub=usable(b.verdict());
        if(ua!=ub) return ua;
        return rank(a.verdict())>rank(b.verdict());
    }
    private static boolean usable(Verdict v) { return v==Verdict.READY || v==Verdict.READY_SHORT_SUPPLIES || v==Verdict.VERIFY; }
    /**
     * TPT-INVENTORY-W08: a Wiki slot whose count the source does not give used to show the WHOLE bank stack in one
     * cell (138 prayer potions in one slot). Non-stackable supplies now get one item per slot: prayer restoration
     * 4 (3 taken from the plan's own food slots, counted from the end), everything else 1. Stackables keep the stack.
     */
    static List<String> countUnknownSupplies(List<Item> inv) {
        List<String> out=new ArrayList<>();
        for(int i=0;i<inv.size();i++) {
            Item it=inv.get(i);
            if(it==null || it.amount()>=0 || it.id()<=0) continue;
            var fam=gg.feral.burrow.inventory.SupplyCatalog.family(it.id());
            var item=gg.feral.burrow.inventory.SupplyCatalog.item(it.id());
            if(fam.isEmpty() || item.isEmpty()) {
                // TPT-AUDIT-W09: any other single item (a rune pouch, a looting bag, a switch) is one item, not the bank stack.
                if(!stackableName(it.name())) inv.set(i,new Item(it.id(),it.name(),1));
                continue;
            }
            if(item.get().stackable()) continue;
            Item one=new Item(it.id(),it.name(),1);
            inv.set(i,one);
            int target=fam.get().role()==gg.feral.burrow.inventory.SupplyCatalog.Role.PRAYER?4:1, added=0;
            for(int j=inv.size()-1;j>i && added<target-1;j--) {
                Item q=inv.get(j);
                if(q==null || q.amount()!=1) continue;
                var qf=gg.feral.burrow.inventory.SupplyCatalog.family(q.id());
                if(qf.isEmpty() || qf.get().role()!=gg.feral.burrow.inventory.SupplyCatalog.Role.FOOD || qf.get().potion()) continue;
                inv.set(j,one); added++;
            }
            out.add("Inventory: the Wiki gives no count for "+it.name()+"; TPT packs "+(1+added)
                +(added>0?" ("+added+" in place of food)":"")+", one per slot");
        }
        return out;
    }

    /**
     * TPT-INVENTORY-W08: bolts, arrows, darts or javelins in the Wiki inventory are kept only when the worn weapon or
     * a ranged weapon in the inventory can fire them (AmmoRules). Otherwise the slot goes to the plan's food.
     */
    static List<String> dropUnusableAmmo(List<Item> inv,Item wornWeapon) { return dropUnusableAmmo(inv,wornWeapon,null); }
    /** {@code owned}: ids in the bank/carried; an inventory launcher counts only when owned (null = assume owned). */
    static List<String> dropUnusableAmmo(List<Item> inv,Item wornWeapon,Set<Integer> owned) {
        List<String> launchers=new ArrayList<>();
        // The worn weapon counts when it is ranged, or when the catalogue does not know it (never drop on a guess).
        if(wornWeapon!=null && wornWeapon.name()!=null && (gg.feral.burrow.gearlab.TptOptimizerBridge.catalogItem(wornWeapon.id())==null
                || gg.feral.burrow.gearlab.TptOptimizerBridge.weaponClasses(wornWeapon.id()).contains(gg.feral.burrow.gearlab.data.CombatClass.RANGED)))
            launchers.add(wornWeapon.name());
        for(Item it:inv) if(it!=null && it.id()>0 && it.name()!=null && (owned==null || owned.contains(it.id()))
                && gg.feral.burrow.gearlab.TptOptimizerBridge.weaponClasses(it.id()).contains(gg.feral.burrow.gearlab.data.CombatClass.RANGED))
            launchers.add(it.name());
        Item food=null;
        for(Item it:inv) if(it!=null && it.amount()==1) {
            var f=gg.feral.burrow.inventory.SupplyCatalog.family(it.id());
            if(f.isPresent() && f.get().role()==gg.feral.burrow.inventory.SupplyCatalog.Role.FOOD && !f.get().potion()) food=it;
        }
        List<String> out=new ArrayList<>();
        for(int i=0;i<inv.size();i++) {
            Item it=inv.get(i);
            if(it==null || it.name()==null || !ammoName(it.name())) continue;
            boolean usable=false;
            for(String l:launchers) {
                var st=AmmoRules.check(l,it.name());
                if(st==AmmoRules.Status.OK || st==AmmoRules.Status.UNKNOWN_WEAPON) { usable=true; break; }
            }
            if(usable) continue;
            inv.set(i,food==null?null:new Item(food.id(),food.name(),1));
            out.add("Inventory: "+it.name()+" left out: nothing in this setup fires it (worn weapon: "
                +(wornWeapon==null?"none":wornWeapon.name())+")"+(food==null?"":"; slot given to "+food.name()));
        }
        return out;
    }
    /** These are actual OSRS item IDs, not invented ownership from a Wiki reference.
     * Divine Rune pouch (l) = 27509; Divine = 27281; Rune pouch (l) = 24416;
     * Rune pouch = 12791. A locked upgraded pouch is preferred when observed.
     */
    static boolean runePouchReference(Item item) {
        return item!=null && RunePouchEvidence.isPouch(item.id());
    }

    static Optional<Item> preferredObservedRunePouch(Item planned,Map<Integer,Integer> stock) {
        if(!runePouchReference(planned) || stock==null)return Optional.empty();
        int[] ids={27509,27281,24416,12791};
        for(int id:ids)
            if(stock.getOrDefault(id,0)>0)return Optional.of(new Item(id,RunePouchEvidence.label(id),1));
        return Optional.empty();
    }

    /** Items that stack in the inventory (runes, ammunition, thrown weapons, tablets, cannonballs, coins). */
    static boolean stackableName(String name) {
        if(name==null) return false;
        String n=name.toLowerCase(Locale.ROOT);
        return n.endsWith(" rune") || ammoName(name) || FeralGearLabBestBank.thrownWeapon(name) || n.contains("tablet")
            || n.endsWith(" teleport") || n.contains("cannonball") || n.equals("coins") || n.contains("chinchompa");
    }
    private static boolean ammoName(String name) {
        String n=name.toLowerCase(Locale.ROOT);
        return n.contains(" bolts") || n.contains(" arrow") || n.endsWith(" dart") || n.contains(" javelin");
    }

    /** CP-1: this many empty optional slots turns a playable trip into VERIFY rather than READY. */
    static final int WEAK_TRIP_EMPTY_SLOTS = 3;
    /** Verdict order for headline summaries (Pathfinder input). Not used to choose equipment. */
    static int rank(Verdict v) {
        return gg.feral.burrow.Java11Compat.on(v, __sel29 -> { switch (__sel29) {
case READY: return 4;
case READY_SHORT_SUPPLIES: return 3;
case VERIFY: return 2;
case NOT_READY: return 1;
case UNKNOWN: case NOT_AVAILABLE_WILDERNESS: return 0;
default: throw new IncompatibleClassChangeError();
} });
    }

    private static Plan evaluate(String boss,String method,Tier selected,Tier tier,Profile profile,
                                 BankEvidence evidence,AccountContext ctx,ItemFacts facts,Map<Integer,String> names,
                                 SlayerTask task,FeralGearLabBestBank.Selection sel) {
        Map<Integer,Integer> combined=evidence.combined();
        Map<Integer,Integer> remaining=new HashMap<>(combined);
        List<String> blockers=new ArrayList<>(), checks=new ArrayList<>(), shortages=new ArrayList<>(), upgrades=new ArrayList<>();
        if(StyleMethodPicker.isEngineOnly(boss,method) && !MoonSupplies.applies(boss))
            checks.add("Engine-only gear: no researched trip inventory; verify access, food, prayer supplies, runes, switches and escape");
        if(DagannothKingEngineMethods.isEngineOnly(boss,method))
            checks.add("Dagannoth Kings: verify the Waterbirth route, antipoison, other kings and Spinolyps; equipment search models one target only");
        List<GearCell> gear=new ArrayList<>(11);
        List<String> options=new ArrayList<>();
        Set<Integer> chargeIds=chargedItemIds(boss,method,tier);
        // The worn setup is the Feral Gear Lab selection made in plan(); nothing below picks equipment.
        checks.addAll(sel.checks());
        options.addAll(sel.notes());
        String weaponChoice=FeralGearLabBestBank.weaponChoiceLine(sel);
        if(weaponChoice!=null)options.add(weaponChoice);
        // Owner suitability policy: a basic Strike spell is a rebuild option, not a
        // practical Mole boss recommendation. Keep the owned result visible for diagnosis.
        if ("Giant Mole".equals(boss) && sel.spellName() != null
            && Set.of("wind strike","water strike","earth strike","fire strike")
                .contains(sel.spellName().toLowerCase(Locale.ROOT)))
            blockers.add("Mole Magic: " + sel.spellName()
                + " is a basic rebuild option, not recommended for routine bossing. Use a stronger stocked spell or another owned combat style.");
        // Same vocabulary as C04's missing-weapon blocker, so downstream readers (Pathfinder, Experience) classify it alike.
        boolean strategyRefusal=sel.failure()!=null && sel.failure().startsWith("Strategy lock:");
        if(!sel.ok()) {
            if(strategyRefusal) blockers.add(sel.failure());
            else {
                Item wikiWeapon=profile.gear().get(4);
                boolean rangedWeaponHeld=sel.combatClass()==gg.feral.burrow.gearlab.data.CombatClass.RANGED && wikiWeapon!=null
                    && combined.getOrDefault(wikiWeapon.id(),0)>0 && gg.feral.burrow.gearlab.TptOptimizerBridge.firesAmmoSlot(wikiWeapon.id());
                boolean blowpipe=rangedWeaponHeldInternal(sel,wikiWeapon,combined);
                blockers.add(blowpipe?"CORE Ammo: "+wikiWeapon.name()+" needs darts and none are held; darts already loaded in it cannot be read from the bank"
                    :rangedWeaponHeld?"CORE Ammo: "+wikiWeapon.name()+" needs ammo and none usable is owned · "+sel.failure()
                    :"CORE Weapon: no owned setup computed · "+sel.failure());
            }
        }
        StrategyGearLock.match(boss,method).ifPresent(rule -> { if(rule.warning()!=null) checks.add(rule.warning()); });
        Item fglWeapon=sel.at(4)==null?null:new Item(sel.at(4).itemId(),sel.at(4).name(),1);
        for(int i=0;i<11;i++) {
            Item planned=profile.gear().get(i);
            var pick=sel.at(i);
            if(pick==null) {
                if(planned==null){gear.add(new GearCell(null,null,GearStatus.EMPTY,"No item planned"));continue;}
                if(strategyRefusal) {
                    boolean held=remaining.getOrDefault(planned.id(),0)>0;
                    if(held) {
                        allocate(remaining,planned.id(),1);
                        var lockedReq=requirement(planned.id(),planned.id(),ctx);
                        if(isUnmet(lockedReq)) {
                            // Held but not wearable (known level/quest gate): never present it as a usable OWNED piece.
                            gear.add(new GearCell(planned,planned,lockedReq.status,lockedReq.text));
                            checks.add(SLOT_NAMES[i]+": "+lockedReq.text+"; not worn");
                        } else gear.add(new GearCell(planned,planned,GearStatus.OWNED,"Held, but this strategy still requires the rest of the locked set"));
                    } else gear.add(new GearCell(planned,planned,GearStatus.NOT_OBSERVED,"Required for this method; not observed"));
                    continue;
                }
                if(i==6 && fglWeapon!=null && !SlotCriticality.blocking(boss,i,planned)) {
                    var chosen=gg.feral.burrow.gearlab.TptOptimizerBridge.catalogItem(sel.at(4).catalogueId());
                    if(chosen!=null && chosen.isTwoHanded()) {
                        // A two-handed weapon cannot take an off-hand: never present the Wiki off-hand as a missing upgrade,
                        // and check this before the owned-but-unwearable branch so an unmet off-hand is not shown beside it.
                        gear.add(new GearCell(planned,null,GearStatus.EMPTY,fglWeapon.name()+" is two-handed · Wiki plan: "+planned.name()));
                        continue;
                    }
                }
                boolean ownedPlanned=remaining.getOrDefault(planned.id(),0)>0;
                String excluded=FeralGearLabBestBank.exclusion(sel,planned.id());
                var unmet=requirement(planned.id(),planned.id(),ctx);
                if(ownedPlanned && excluded!=null && isUnmet(unmet)) {
                    // Owned but not wearable (known level/quest gate): shown with its reason, never worn, never READY.
                    gear.add(new GearCell(planned,planned,unmet.status,unmet.text));
                    checks.add(SLOT_NAMES[i]+": "+unmet.text+"; not worn");
                    continue;
                }
                if(sel.ok() && ownedPlanned) {
                    // Owned, but the optimizer's setup leaves this slot empty: say so, never claim it is missing.
                    gear.add(new GearCell(planned,null,GearStatus.EMPTY,"Feral Gear Lab leaves this slot empty · Wiki plan: "+planned.name()+" (owned)"));
                    continue;
                }
                if(i==3 && fglWeapon!=null && !gg.feral.burrow.gearlab.TptOptimizerBridge.firesAmmoSlot(sel.at(4).catalogueId())) {
                    gear.add(new GearCell(planned,null,GearStatus.EMPTY,fglWeapon.name()+" does not use the ammo slot · Wiki plan: "+planned.name()));
                    continue;
                }
                if(sel.ok() && i!=3 && i!=4 && SlotCriticality.blocking(boss,i,planned)) {
                    // C04 rule kept: missing mandatory protection blocks the trip.
                    blockers.add((isCore(i)?"CORE ":"")+SLOT_NAMES[i]+": "+planned.name()+" not observed");
                    gear.add(new GearCell(planned,planned,GearStatus.NOT_OBSERVED,"Required protection not observed"));
                    continue;
                }
                upgrades.add(SLOT_NAMES[i]+": "+planned.name()+" not owned; slot left empty");
                gear.add(new GearCell(planned,planned,GearStatus.OPTIONAL_MISSING,sel.ok()
                    ?"Not in the Feral Gear Lab setup; Wiki plan item not observed":"No owned setup computed"));
                continue;
            }
            Item shown=new Item(pick.itemId(),pick.name(),pick.quantity());
            allocate(remaining,shown.id(),Math.max(1,shown.amount()));
            GearStatus status=planned==null?GearStatus.OWNED_SUBSTITUTE
                :shown.id()==planned.id()?GearStatus.OWNED
                :sameEntry(pick,planned)?GearStatus.OWNED_VARIANT:GearStatus.OWNED_SUBSTITUTE;
            String note="Feral Gear Lab pick"+(planned!=null && status!=GearStatus.OWNED?" · Wiki plan: "+planned.name():"");
            if(i==3 && planned!=null && planned.amount()>shown.amount()) {
                status=GearStatus.LOW_STOCK;
                shortages.add(SLOT_NAMES[i]+": Low stock: "+shown.name()+" "+shown.amount()+" of "+planned.amount()+" observed");
                note=shown.amount()+" of "+planned.amount()+" observed · "+note;
            }
            var req=requirement(shown.id(),shown.id(),ctx);
            if(req.status!=null) {
                status=req.status;
                note=req.text;
                if(req.status==GearStatus.REQUIREMENT_UNKNOWN) checks.add(SLOT_NAMES[i]+": "+req.text);
                else blockers.add(SLOT_NAMES[i]+": "+req.text);
            }
            String lower=shown.name().toLowerCase(Locale.ROOT);
            if(lower.contains("slayer helm") || lower.contains("black mask")) {
                // C04 Step 2 notes kept (not its head picker): a confirmed task clears the reminder; a known
                // non-matching task says so. Feral Gear Lab already scored the helmet with the same on-task flag.
                boolean onTask=sel.trace()!=null && sel.trace().onSlayerTask();
                if(!onTask) checks.add(SLOT_NAMES[i]+": "+shown.name()+" bonus applies only on a matching Slayer task");
                if(!onTask && task.state==SlayerTask.State.NONE) options.add("No active Slayer task: the Slayer helmet gives no bonus");
                else if(!onTask && task.state==SlayerTask.State.ACTIVE) options.add("Your current task does not confirm a bonus at "+boss);
            }
            if(chargeCheckForSelectedItem(pick,planned,chargeIds))
                checks.add(SLOT_NAMES[i]+": "+shown.name()+" charges cannot be read from the bank; check before leaving");
            gear.add(new GearCell(planned,shown,status,note));
        }
        var weaponCell=gear.get(4);
        if(sel.at(4)!=null && gg.feral.burrow.gearlab.TptOptimizerBridge.poweredStaff(sel.at(4).catalogueId())
                && checks.stream().noneMatch(c->c.startsWith("Weapon: "+sel.at(4).name()+" charges")))
            checks.add("Weapon: "+sel.at(4).name()+" charges cannot be read from the bank; check before leaving");
        if(weaponCell.shown()!=null && weaponCell.planned()!=null && weaponCell.status()==GearStatus.OWNED_SUBSTITUTE
                && !wikiWeaponOfMethod(boss,method,profile.style(),weaponCell.shown().id()))
            checks.add("Weapon: Feral Gear Lab chose "+weaponCell.shown().name()+" (Wiki method: "+weaponCell.planned().name()
                +"); confirm it suits \""+method+"\"");
        // Step 2 (validation only, no reselection): every Ranged weapon's ammo slot is checked against typed weapon rules.
        reviewAmmoRules(sel,gear,blockers,checks);
        BossSupplyBudget.reviewAmmo(sel, "", blockers);
        // W07 independent sanity: Kree'arra tank's source has a Twisted bow fallback
        // without a trip-sized arrow quantity. The same-boss Tbow row establishes
        // an arrow TYPE, not how many arrows are enough for a visit. A synthetic
        // bank holding one arrow must never make this entry plan TRIP READY.
        if (profile.notes().stream().anyMatch(n -> n.startsWith(
                "Ammo: Kree'arra tank table has no Twisted bow arrows;")))
            checks.add("Ammo: Kree'arra Twisted bow source gives no trip arrow quantity; verify stack before leaving");
        reviewProtection(boss,gear,blockers,checks);
        // CP-1: set effects need every planned piece of the set; a partial set loses the effect.
        boolean[] ownedSet=new boolean[11];
        for(int i=0;i<11;i++) {
            var c=gear.get(i);
            // Step 2: occupancy is not membership; a substitute only counts when it is really part of the set.
            ownedSet[i]=c.shown()!=null && c.status().physicallyOwned() && c.status()!=GearStatus.LEVEL_UNMET && c.status()!=GearStatus.QUEST_UNMET
                && (i == SlotCriticality.WEAPON ? SlotCriticality.sameSetWeapon(c.planned(), c.shown())
                    : SlotCriticality.sameSet(c.planned(), c.shown()))
                // #294: "Guthan's helm 0" still contains the set name but gives no set effect until repaired.
                && !SlotCriticality.brokenSetPiece(c.shown());
        }
        // #294: a set weapon carried as an inventory switch (Rex Recommended: Guthan armour worn with a trident,
        // warspear in the pack) is part of the set. Count it only when an exact or reviewed usable copy is
        // physically observed in stock left after the worn setup; broken/unreviewed copies never count.
        java.util.function.Predicate<SlotCriticality.SetEffect> inventorySetWeaponOwned = set -> {
            Item w=SlotCriticality.setWeapon(set,profile.inventory());
            return w!=null && w.id()>0 && observedUsableSwitch(w,remaining,names,evidence);
        };
        Set<Item> unusableSetSwitches=new HashSet<>();
        for(var sc:SlotCriticality.setEffects(method,profile.gear(),ownedSet,profile.inventory(),inventorySetWeaponOwned)) {
            if(sc.complete())continue;
            Item switchWeapon=SlotCriticality.setWeapon(sc.set(),profile.inventory());
            if(switchWeapon!=null) {
                // The set effect is the reason this switch is carried. Without the whole set it is an unusable
                // phase: never present it as a working healing switch and never spend an inventory slot on it.
                unusableSetSwitches.add(switchWeapon);
                List<String> missing=missingSetPieces(sc.set(),profile.gear(),ownedSet,switchWeapon,
                    inventorySetWeaponOwned.test(sc.set()));
                String label=sc.set().name().charAt(0)+sc.set().name().substring(1).toLowerCase(Locale.ROOT);
                String text=label+" switch unavailable: missing "+String.join(", ",missing)
                    +" ("+sc.owned()+"/"+sc.planned()+" usable pieces owned); the set effect needs all "+sc.planned();
                if(sc.methodDepends()) {
                    blockers.add(text);
                    if("Dagannoth Kings".equals(boss))
                        options.add("No full "+label+" set: this method's Entry or Optimal tier, or Rex · Melee/Ranged (engine-only), "
                            +"plans Rex without "+label+" healing; sustain is not equivalent");
                } else checks.add(text);
                continue;
            }
            if(sc.methodDepends()) blockers.add(sc.text());
            else if(!sc.partial()) continue;
            else checks.add(sc.text());
        }
        // Two-handed weapon with an occupied shield slot is never a valid worn set.
        Item weapon=gear.get(4).shown(), shield=gear.get(6).shown();
        if(weapon!=null && shield!=null && gear.get(4).status().physicallyOwned() && gear.get(6).status().physicallyOwned()) {
            var wf=facts.find(weapon.id());
            if(wf.isPresent() && wf.get().hands()==ItemFacts.Hands.TWO)
                blockers.add("Weapon "+weapon.name()+" is two-handed and cannot be worn with "+shield.name());
        }
        // Inventory: allocate remaining physical stock once; never reorder or lock real slots.
        // CP-1: a switch item that is now WORN is not needed again in the pack. TPT-C05: any slot, because Feral Gear
        // Lab may wear a Wiki switch item (e.g. switch boots or cape) as part of its worn setup.
        Set<Integer> wornSubstitutes=new HashSet<>();
        for(int i=0;i<11;i++) {
            var c=gear.get(i);
            if(c.shown()!=null && (c.status()==GearStatus.OWNED_SUBSTITUTE || c.status()==GearStatus.LOW_STOCK) && c.status().physicallyOwned())
                wornSubstitutes.add(c.shown().id());
        }
        List<SupplyCell> inv=new ArrayList<>(28);
        Map<String,Integer> substituted=new LinkedHashMap<>();
        // FGL-P0-INTELLIGENCE-REPAIR: a single-style plan carries only boosts that help that style (or its Defence).
        // A Wiki template potion of another style is never packed or substituted blindly.
        Set<Character> offensive=planOffensiveSkills(profile);
        Set<String> styleNotes=new LinkedHashSet<>();
        // TPT-INVENTORY-W08: fix the Wiki inventory before matching it to the bank: potions with no Wiki count get a
        // per-slot count (never the whole bank stack in one cell), and ammo nothing in this setup can fire is dropped.
        List<Item> plannedInv=new ArrayList<>(profile.inventory());
        if (ctx.worldAccess() == gg.feral.burrow.pathfinder.SuggestionEngine.WorldAccess.FREE) {
            plannedInv.replaceAll(item -> {
                if (item == null) return null;
                var family = gg.feral.burrow.inventory.SupplyCatalog.family(item.id()).orElse(null);
                if (gg.feral.burrow.inventory.SupplyCatalog.membersConsumable(item.id())) {
                    if (family != null && family.role() == gg.feral.burrow.inventory.SupplyCatalog.Role.FOOD)
                        return new Item(373, "Swordfish", item.amount());
                    return null;
                }
                // The inherited giant-boss trip templates include the members-only house tablet.
                return item.id() == 8013 ? null : item;
            });
        }
        EncounterAmmoSwitch ammoSwitch=sel.ammoSwitch();
        if(ammoSwitch!=null) ammoSwitch.clearReference(plannedInv);
        options.addAll(dropUnusableAmmo(plannedInv,gear.get(4).status().physicallyOwned()?gear.get(4).shown():null,combined.keySet()));
        options.addAll(countUnknownSupplies(plannedInv));
        String spell = sel.spellName();
        Map<Integer,Integer> combatRunes = spell == null ? null : RexSpellCosts.required(spell,
            sel.at(4) == null ? null : sel.at(4).name(), sel.at(6) == null ? null : sel.at(6).name());
        if ("Scorpia".equals(boss)) {
            ScorpiaSupplies.prepare(plannedInv,gear,remaining,ctx,checks);
            if (BossSupplyBudget.iceSacks(boss,spell,remaining))
                combatRunes=Map.of(BossSupplyBudget.ICE_SACK,1);
        }
        var carriedPouch = RunePouchEvidence.forSpell(boss,method,evidence,ctx);
        var funded = carriedPouch.covered(combatRunes);
        if (combatRunes != null && !EngineInventory.applies(boss, method)) {
            // Allocate one real pouch cell in place of the covered stacks. Keep all other rune requirements.
            if (!funded.isEmpty()) {
                int id=carriedPouch.itemId();
                plannedInv.replaceAll(it -> runePouchReference(it) || it!=null && funded.contains(it.id()) ? null : it);
                BossSupplyBudget.reserve(plannedInv,new Item(id,RunePouchEvidence.label(id),1));
            }
            Map<Integer,Integer> loose=new TreeMap<>(combatRunes);
            loose.keySet().removeAll(funded);
            BossSupplyBudget.reserveSpellRunes(plannedInv,loose);
        }
        boolean pouchUnread = ctx.runePouch().contentsUnread(evidence.bank(), false)
            || ctx.runePouch().contentsUnread(evidence.inventory(), evidence.carriedObserved() && !evidence.stale());
        int used=0;
        boolean runePouchPacked=false;
        List<String> omittedRunes=new ArrayList<>();
        for(int i=0;i<28;i++) {
            Item reference=plannedInv.get(i);
            Item planned=knownSupply(reference);
            if(planned==null){inv.add(new SupplyCell(null,null,SupplyStatus.EMPTY,""));continue;}
            if (gg.feral.burrow.inventory.SupplyCatalog.family(planned.id()).orElse(null)
                    == gg.feral.burrow.inventory.SupplyCatalog.GUTHIX_REST
                    && ctx.quest("One Small Favour") != AccountContext.Check.MET) {
                inv.add(new SupplyCell(planned, null, SupplyStatus.EMPTY, "Guthix rest use unlock is unverified."));
                continue;
            }
            // Older melee references include the reward chest key in the trip inventory.
            if (ctx.verifiedGiantAccess().contains(boss)
                    && (("Obor".equals(boss) && planned.id() == 20754) || ("Bryophyta".equals(boss) && planned.id() == 22374))) {
                options.add(planned.name() + " optional for the reward chest. Lair access verified.");
                inv.add(emptySupply());
                continue;
            }
            // A single pouch can contain multiple rune types. Do not pack redundant
            // Wiki placeholders or claim several physical pouches belong to this account.
            if(runePouchPacked && runePouchReference(planned)) {
                inv.add(new SupplyCell(planned,null,SupplyStatus.EMPTY,"One rune pouch per loadout"));
                continue;
            }
            // The Rex Entry reference specifies Iban's fire/death runes. A selected powered staff
            // uses charges instead; do not put the reference spell's rune stack in its bank kit.
            Item referenceWeapon=profile.gear().get(4);
            if("Dagannoth Kings".equals(boss) && "dagannoth rex".equals(sel.target())
                    && sel.at(4)!=null && gg.feral.burrow.gearlab.TptOptimizerBridge.poweredStaff(sel.at(4).catalogueId())
                    && referenceWeapon!=null && referenceWeapon.name().toLowerCase(Locale.ROOT).contains("iban")
                    && (planned.id()==554 || planned.id()==560)) {
                inv.add(new SupplyCell(planned,null,SupplyStatus.EMPTY,"Reference Iban runes omitted for selected powered staff"));
                continue;
            }
            String runeOmitted=ReferenceSpellRunes.omit(boss,method,tier,profile,sel,combatRunes,planned);
            if(runeOmitted!=null) {
                if(omittedRunes.isEmpty())options.add(ReferenceSpellRunes.note(List.of(runeOmitted)));
                omittedRunes.add(runeOmitted);
                inv.add(new SupplyCell(planned,null,SupplyStatus.EMPTY,runeOmitted));
                continue;
            }
            if(gg.feral.burrow.inventory.SupplySubstitutes.irrelevantBoost(planned.id(),offensive)) {
                inv.add(new SupplyCell(planned,null,SupplyStatus.EMPTY,"Omitted: "+planned.name()+" boosts nothing a "
                    +profile.style()+" plan uses"));
                styleNotes.add("Inventory: "+planned.name()+" omitted; it does not boost "+profile.style());
                continue;
            }
            if(unusableSetSwitches.contains(planned)) {
                inv.add(new SupplyCell(planned,null,SupplyStatus.EMPTY,"Omitted: "+planned.name()
                    +" is only useful with the full set, which this bank does not provide"));
                continue;
            }
            if(wornSubstitutes.remove(planned.id())) {
                inv.add(new SupplyCell(planned,null,SupplyStatus.EMPTY,"Worn instead: "+planned.name()+" is already in the worn setup"));
                continue;
            }
            int need = Math.max(1, planned.amount());
            if (runePouchReference(planned)) {
                var pouch=!funded.isEmpty() && remaining.getOrDefault(carriedPouch.itemId(),0)>0
                    ? Optional.of(planned) : preferredObservedRunePouch(planned,remaining);
                if (pouch.isPresent()) {
                    Item chosen=pouch.get();
                    allocate(remaining,chosen.id(),1);
                    inv.add(new SupplyCell(planned,chosen,SupplyStatus.STOCKED,
                        chosen.name()+" · "+(RunePouchEvidence.locked(chosen.id())?"locked":"unlocked")
                        +" · "+RunePouchEvidence.capacity(chosen.id())+" types"
                        +(funded.isEmpty()?" · verify support runes":" · covers "+funded.size()+" combat rune stacks")));
                    runePouchPacked=true;
                    used++;
                    if (RunePouchEvidence.capacity(planned.id())>RunePouchEvidence.capacity(chosen.id()))
                        checks.add("Rune pouch: owned regular pouch holds three rune types, not the four listed for the Wiki Divine pouch; verify rune requirements");
                    continue;
                }
            }
            boolean moonWeapon = MoonSupplies.applies(boss) && method.startsWith("Wiki · Melee")
                && gg.feral.burrow.gearlab.TptOptimizerBridge.catalogEntryFor(planned.id()) != null
                && gg.feral.burrow.gearlab.TptOptimizerBridge.catalogEntryFor(planned.id()).getSlot()
                    == gg.feral.burrow.gearlab.data.Slot.WEAPON;
            boolean switchItem = equipmentSwitch(planned, facts) || moonWeapon;
            // Eclipse's own guide permits the standard weapon in the clone phase.
            boolean optional = moonWeapon || (switchItem && optionalExtra(boss, method, planned));
            var reviewed = switchItem && remaining.getOrDefault(planned.id(), 0) < need
                ? reviewedSwitchVariant(planned, remaining, names, evidence, optional, need) : Optional.<NamedVariantRules.Hit>empty();
            if (optional && reviewed.isEmpty()
                && (remaining.getOrDefault(planned.id(), 0) < need || !verifiedOptionalStock(evidence, planned.id(), need))) {
                inv.add(emptySupply());
                continue;
            }
            used++;
            if(planned.id()<=0) {
                checks.add("Inventory: "+planned.name()+" exact item variant unspecified by source");
                inv.add(new SupplyCell(planned,planned,SupplyStatus.VARIANT_UNSPECIFIED,"Exact variant unspecified"));continue;
            }
            if(planned.amount()<0) {
                int have=remaining.getOrDefault(planned.id(),0);
                if(have>0){allocate(remaining,planned.id(),have);
                    inv.add(new SupplyCell(planned,new Item(planned.id(),planned.name(),have),SupplyStatus.QUANTITY_UNSPECIFIED,
                        have+" observed; source gives no trip quantity"));
                    checks.add("Inventory: "+planned.name()+" quantity not specified by source ("+have+" observed)");
                } else {
                    shortages.add(planned.name()+" not observed");
                    inv.add(new SupplyCell(planned,planned,SupplyStatus.NOT_OBSERVED,"Not observed in snapshot"));
                }
                continue;
            }
            int itemId = reviewed.map(NamedVariantRules.Hit::itemId).orElse(ItemVariantPolicy.ownedLootingBag(planned.id(), remaining));
            int exact=remaining.getOrDefault(itemId,0);
            boolean membersBlocked=!switchItem && !ctx.membersEquipmentAllowedFor(boss)
                && gg.feral.burrow.inventory.SupplyCatalog.membersConsumable(planned.id());
            if(!membersBlocked && exact>=need) {
                allocate(remaining,itemId,need);
                if(!switchItem && gg.feral.burrow.inventory.SupplySubstitutes.crossStyleBoost(itemId,offensive))
                    styleNotes.add("Inventory: "+planned.name()+" packed for its Defence boost only; its other boost does not apply to "+profile.style());
                Item shown = itemId == planned.id() ? planned : new Item(itemId,
                    reviewed.map(NamedVariantRules.Hit::ownedName).orElse(planned.name()), need);
                SupplyStatus st=switchItem?SupplyStatus.SWITCH_OWNED:SupplyStatus.STOCKED;
                String note=reviewed.map(NamedVariantRules.Hit::note).orElse(switchItem?"Owned switch":"Stocked");
                // #296: a reviewed route tool is carried to reach the boss, not to fight it; say so.
                String route=switchItem?null:routeToolNote(boss,planned.id());
                if(route!=null)note=route;
                if(switchItem) {
                    var req=requirement(itemId,planned.id(),ctx);
                    if(req.status==GearStatus.LEVEL_UNMET || req.status==GearStatus.QUEST_UNMET) {
                        st=SupplyStatus.SWITCH_REQUIREMENT_UNMET;note=req.text;blockers.add("Switch "+req.text);
                    } else if(req.status==GearStatus.REQUIREMENT_UNKNOWN) checks.add("Switch "+req.text);
                    if(chargeIds.contains(planned.id()))
                        checks.add("Switch "+planned.name()+" charges cannot be read from the bank");
                }
                inv.add(new SupplyCell(planned,shown,st,note));continue;
            }
            if(!switchItem && !membersBlocked) {
                Integer dose=null;
                for(int candidate:DoseFamilies.candidates(planned.id())) {
                    if(candidate==planned.id())continue;
                    if(remaining.getOrDefault(candidate,0)>=need){dose=candidate;break;}
                }
                if(dose!=null) {
                    allocate(remaining,dose,need);
                    shortages.add(planned.name()+": using "+DoseFamilies.doses(dose)+"-dose");
                    inv.add(new SupplyCell(planned,new Item(dose,planned.name().replaceAll("\\(\\d\\)","("+DoseFamilies.doses(dose)+")"),need),
                        SupplyStatus.LOWER_DOSE,"Lower dose of the same potion"));
                    continue;
                }
            }
            // A small Rex-only set of reviewed supply alternatives; always allocate actual observed stock.
            // Do not infer that different food or potion doses sustain the same trip length.
            if(exact==0 && "Dagannoth Kings".equals(boss) && "dagannoth rex".equals(sel.target())) {
                Item alternative=RexTripSupplies.alternative(planned,remaining);
                if(alternative!=null) {
                    allocate(remaining,alternative.id(),alternative.amount());
                    checks.add("Rex supplies: using owned alternatives; verify healing and prayer budget");
                    inv.add(new SupplyCell(planned,alternative,SupplyStatus.STOCKED,
                        "Owned alternative to "+planned.name()+"; effects or doses may differ"));
                    continue;
                }
            }
            if((exact==0 || membersBlocked) && !switchItem) {
                // TPT-INVENTORY-W07: the Wiki supply is not owned; pack an owned supply that does the same job
                // (food for food, restore for prayer, the same or stronger protection, a boost covering the same skills).
                boolean freeToPlay=!ctx.membersEquipmentAllowedFor(boss);
                var sub=gg.feral.burrow.inventory.SupplySubstitutes.find(planned.id(),remaining,need,offensive,freeToPlay);
                if(sub.isEmpty() && gg.feral.burrow.inventory.SupplySubstitutes.crossStyleBoost(planned.id(),offensive))
                    sub=gg.feral.burrow.inventory.SupplySubstitutes.bestStyleBoost(planned.id(),remaining,need,offensive,freeToPlay);
                if(sub.isPresent()) {
                    var c=sub.get();
                    allocate(remaining,c.item().id(),need);
                    if(!c.equivalent()) shortages.add(planned.name()+": using owned "+c.item().name());
                    substituted.merge(planned.name()+" -> "+c.item().name(),need,Integer::sum);
                    inv.add(new SupplyCell(planned,new Item(c.item().id(),c.item().name(),need),SupplyStatus.STOCKED,c.note()));
                    continue;
                }
            }
            if (pouchUnread && !membersBlocked && RunePouchEvidence.canStore(planned.id())) {
                if (exact > 0) allocate(remaining, planned.id(), exact);
                String note = exact + " loose observed · rune pouch contents unread";
                checks.add(planned.name() + ": " + note);
                inv.add(new SupplyCell(planned, exact == 0 ? planned : new Item(planned.id(), planned.name(), exact),
                    exact == 0 ? SupplyStatus.NOT_OBSERVED : SupplyStatus.SHORT, note));
                continue;
            }
            if(exact>0 && !membersBlocked) {
                allocate(remaining,planned.id(),exact);
                shortages.add(planned.name()+": "+exact+" of "+need);
                inv.add(new SupplyCell(planned,new Item(planned.id(),planned.name(),exact),SupplyStatus.SHORT,exact+" of "+need+" observed"));
                continue;
            }
            if(switchItem && travelTeleport(boss,planned)) {
                // Equippable, but carried only to leave or re-bank: a missing teleport is a shortage, never a combat blocker.
                shortages.add(planned.name()+" not observed (travel teleport, not a combat switch)");
                inv.add(new SupplyCell(planned,planned,SupplyStatus.NOT_OBSERVED,"Travel teleport not observed"));
            } else if(switchItem) {
                blockers.add("Switch "+planned.name()+" not observed");
                inv.add(new SupplyCell(planned,planned,SupplyStatus.SWITCH_NOT_OBSERVED,"Switch not observed"));
            } else {
                String route=routeToolNote(boss,planned.id());
                shortages.add(planned.name()+" not observed"+(route==null?"":" ("+route+")"));
                inv.add(new SupplyCell(planned,planned,SupplyStatus.NOT_OBSERVED,route==null?"Not observed in snapshot":"Not observed · "+route));
            }
        }
        if(ammoSwitch!=null && gear.get(SlotCriticality.AMMO).status().physicallyOwned())
            ammoSwitch.pack(inv,remaining,checks);
        if(sel.ok() && EngineInventory.applies(boss,method)) {
            // TPT-INVENTORY-W01: engine-only Wave 1 methods get a bank-aware inventory (route, protection, prayer,
            // boosts, runes and food) from stock left after the worn setup. Never a researched trip or READY.
            EngineInventory.fill(boss,method,sel,gear,inv,remaining,evidence,checks,shortages,options);
        } else if(sel.ok() && "Dagannoth Kings".equals(boss) && "dagannoth rex".equals(sel.target())) {
            RexTripSupplies.addRoute(inv,remaining,checks);
            checks.add("Rex supplies: verify charges and any additional travel or support-spell runes; Wiki supplies may differ");
        } else if(sel.ok() && DagannothKingEngineMethods.isEngineOnly(boss,method)) {
            RexTripSupplies.addRoute(inv,remaining,checks,"Dagannoth Kings");
        }
        // W07: source plan cells may be placeholders for absent bank items. Do not
        // count them as physically packed or use them to 'prove' a switch fits.
        options.addAll(styleNotes);
        if(!substituted.isEmpty()) {
            List<String> parts=new ArrayList<>();
            substituted.forEach((k,v)->parts.add(v+" x "+k));
            options.add("Inventory: Wiki supplies you don't own replaced by owned ones: "+String.join(", ",parts));
        }
        // AFK-P06: Dusk requires a finishing tool, NOT the boss's rare Granite hammer drop.
        // Pack an observed rock hammer / thrownhammer / Granite hammer without changing Feral Gear Lab's worn set.
        GargoyleFinisherPacking.review(boss,gear,inv,remaining,blockers,checks,options);
        // AFK-P07: if physically owned, offer a Ghommal's hilt 2+ switch for Barrows prayer drain.
        // Optional, not a blocker or a replacement for Feral Gear Lab's combat setup.
        BarrowsHiltPacking.review(boss,gear,inv,remaining,options);
        // TPT-INV2-20261107: verified entry mechanics (Kree'arra grapple + crossbow) as stage-checked travel gear.
        // The combat equipment above is never changed; travel items take free cells (else plain-food cells).
        var trip=TripAccess.apply(boss,gear,inv,remaining,evidence,ctx,names);
        BossSupplyBudget.reviewSpell(spell, combatRunes, inv, blockers, checks, carriedPouch);
        blockers.addAll(trip.blockers()); checks.addAll(trip.checks()); options.addAll(trip.notes());
        used=(int)inv.stream().filter(c -> gg.feral.burrow.Java11Compat.on(c.status(), __sel30 -> { switch (__sel30) {
case STOCKED: case LOWER_DOSE: case SHORT: case QUANTITY_UNSPECIFIED: case SWITCH_OWNED: case SWITCH_REQUIREMENT_UNMET: return c.shown()!=null && c.shown().id()>0;
default: return false;
} })).count();
        int free=28-used;
        List<Item> presentSwitches=new ArrayList<>();
        for(SupplyCell c:inv) if(c.status()==SupplyStatus.SWITCH_OWNED && c.shown()!=null
                && (c.note()==null || !c.note().startsWith("Access:")) // TPT-INV2: travel gear has its own stage check
                && !routeOnlyItem(boss,c.shown().id()))
            presentSwitches.add(c.shown());
        List<SwitchCheck> switches=simulateSwitches(gear,presentSwitches,free,facts);
        for(var sw:switches) {
            if(!sw.verified()) checks.add(sw.label()+": hand count unknown, switch space unverified");
            else if(!sw.fits()) blockers.add(sw.label()+" needs "+sw.freeSlotsNeeded()+" free inventory slot(s); plan leaves "+free);
        }
        // TPT-INVENTORY-W01: catalog Wave 1 plans keep their Wiki inventory and gain dose/healing totals only.
        if(EngineInventory.wave1(boss) && !EngineInventory.applies(boss,method))
            options.addAll(EngineInventory.summarize(inv));
        StrategyGearLock.match(boss,method).ifPresent(rule -> {
            if(!sel.ok()) return;
            for(var req:rule.required()) {
                var cell=gear.get(req.slot());
                if(req.mustBeEmpty()) {
                    if(cell.shown()!=null && cell.status().physicallyOwned())
                        blockers.add("Strategy lock: "+req.name());
                } else if(cell.shown()==null || !req.accepts(cell.shown().id()) || !cell.status().physicallyOwned())
                    blockers.add("Strategy lock: "+req.name()+" was not worn");
            }
        });
        // FGL-P0-INTELLIGENCE-REPAIR: final combat-method consistency gate. A single-style kit that still depends on
        // another style (a boost it cannot use, a spell for a Melee/Ranged weapon) is INVALID, never a recommendation.
        if(sel.ok() && offensive!=null) {
            for(SupplyCell c:inv)
                if(LoadoutInventory.packed(c) && gg.feral.burrow.inventory.SupplySubstitutes.irrelevantBoost(c.shown().id(),offensive))
                    blockers.add("Method: "+c.shown().name()+" does not boost "+profile.style());
            if(sel.spellName()!=null && sel.combatClass()!=gg.feral.burrow.gearlab.data.CombatClass.MAGIC)
                blockers.add("Method: "+profile.style()+" plan depends on the spell "+sel.spellName());
        }
        EncounterAccess.review(boss,method,ctx,task,blockers,checks);
        reviewMethodEvidence(boss,method,tier,checks);
        if(evidence.historicalArchive())checks.add("Historical bank memory: current availability unverified; reopen bank and refresh before treating the kit as ready");
        if(evidence.stale()) checks.add("Inventory or worn gear changed after the bank closed; reopen bank to refresh");
        // CP-1: playable, but not silently "ready" when much of the Wiki protection/damage gear is missing.
        if(upgrades.size()>=WEAK_TRIP_EMPTY_SLOTS)
            checks.add(upgrades.size()+" optional slots empty: noticeably weaker than the Wiki plan; check your defence and damage");
        Verdict verdict=!blockers.isEmpty()?Verdict.NOT_READY:!checks.isEmpty()?Verdict.VERIFY:
            !shortages.isEmpty()?Verdict.READY_SHORT_SUPPLIES:Verdict.READY;
        // TPT-C05: no tier resolver result; plan() adds the tier summaries and the Feral Gear Lab engine line.
        return new Plan(boss,method,selected,tier,verdict,gear,inv,dedupe(blockers),dedupe(checks),dedupe(shortages),
            used,free,switches,evidence.trustLine()+" · kit quantities, no trip-duration guarantee · equipment: Feral Gear Lab",
            null,List.of(),dedupe(upgrades),options);
    }
    /**
     * FGL-P0-INTELLIGENCE-REPAIR: offensive skills (A, S, R, M) a single-style plan attacks with. A planned inventory
     * weapon switch of another style (Tormented Demons' Melee plan carries a Scorching bow) is a demonstrated reason
     * for that style's boosts. Null for multi-style methods: every boost may matter there.
     */
    static Set<Character> planOffensiveSkills(Profile profile) {
        var own=gg.feral.burrow.inventory.SupplySubstitutes.offensiveSkills(profile.style());
        if(own==null)return null;
        Set<Character> out=new HashSet<>(own);
        var ownClass=gg.feral.burrow.gearlab.data.CombatClass.valueOf(profile.style().toUpperCase(Locale.ROOT));
        for(Item it:profile.inventory()) {
            if(it==null || it.id()<=0)continue;
            var classes=gg.feral.burrow.gearlab.TptOptimizerBridge.weaponClasses(it.id());
            if(classes.isEmpty() || classes.contains(ownClass))continue;
            for(var c:classes)out.addAll(gg.feral.burrow.inventory.SupplySubstitutes.offensiveSkills(c.getDisplayName()));
        }
        return Set.copyOf(out);
    }
    /** AccountContext has levels/quests, but no spellbook witness. */
    private static void reviewMethodEvidence(String boss,String method,Tier tier,List<String> checks) {
        var meta=Final06ProfileMetadata.find(boss,method,tier);
        if(meta==null)return;
        if(!meta.spells().isEmpty() || !meta.runePouchContents().isEmpty())
            checks.add("Method: confirm "+meta.spellbook()+" spellbook, spell unlocks and any unverified rune or charge requirements");
        // Offensive prayer recommendations are optional DPS advice. Keep the profile guidance
        // for display, but never turn an unobserved unlock into a VERIFY verdict.
    }
    private static Item knownSupply(Item reference) {
        if(reference==null || reference.id()>0)return reference;
        return gg.feral.burrow.inventory.SupplyCatalog.consumableReference(reference.name())
            .map(item->new Item(item.id(),item.name(),Math.max(1,reference.amount()))).orElse(reference);
    }

    static boolean shieldRequired(String boss,List<GearCell> gear) {
        var shield=gear.get(SlotCriticality.SHIELD);
        return SlotCriticality.demandsDragonfireWitness(boss)
            || (shield.planned()!=null && SlotCriticality.blocking(boss,SlotCriticality.SHIELD,shield.planned()));
    }
    /** Step 2: final gate on the finished setup, so no earlier swap can quietly drop required protection. */
    private static void reviewProtection(String boss,List<GearCell> gear,List<String> blockers,List<String> checks) {
        for(int i=0;i<11;i++) {
            if(i==SlotCriticality.AMMO || i==SlotCriticality.WEAPON)continue;
            var c=gear.get(i);
            if(c.planned()==null || !SlotCriticality.blocking(boss,i,c.planned()))continue;
            boolean kept=c.shown()!=null && c.status().physicallyOwned() && SlotCriticality.blocking(boss,i,c.shown());
            String slot=SLOT_NAMES[i]+":";
            if(!kept && blockers.stream().noneMatch(b->b.startsWith(slot)||b.startsWith("CORE "+slot)))
                blockers.add(slot+" required protection "+c.planned().name()+" is not in the final setup");
        }
        // W02-01: an encounter-level gate, independent of the chosen Wiki method's offhand.
        // A one-handed defender template, a missing shield, and any 2H fallback cannot silently
        // become READY just because that specific template did not list an anti-dragon shield.
        // Potions and temporary protection states are not observed by this source-only solver.
        if(SlotCriticality.demandsDragonfireWitness(boss)) {
            var offhand=gear.get(SlotCriticality.SHIELD);
            boolean owned=offhand!=null && offhand.shown()!=null && offhand.status()!=null
                && (offhand.status()==GearStatus.OWNED || offhand.status()==GearStatus.OWNED_VARIANT
                    || offhand.status()==GearStatus.OWNED_SUBSTITUTE);
            if(!owned || !SlotCriticality.witnessedDragonfireShield(offhand.shown())) {
                String text="Shield: Vorkath dragonfire protection is not verified on the worn setup; "
                    +"potion-only or two-handed alternatives require separate review";
                // Shieldless melee can work using a verified super-antifire + Protect from Magic
                // combination. This planner has bank items but NO active-prayer or potion-timer
                // witness, so return VERIFY, not READY or an assertion the fight is impossible.
                if(!checks.contains(text)) checks.add(text);
            } else {
                String name=offhand.shown().name().toLowerCase(Locale.ROOT);
                if(name.contains("dragonfire shield") || name.contains("dragonfire ward")) {
                    checks.add("Shield: verify dragonfire gear charges/active variant before a trip");
                }
            }
        }
        var cape=gear.get(1);
        if("Shellbane gryphon".equals(boss)) {
            // OUTFITTER-SWEEP-02 L5 (live: neither requirement was mentioned). Burrow has no item weights, so the 40 kg
            // rule is a check the owner confirms in game; the Tortugan shield is named whether or not the method plans it.
            checks.add("Weight: verify 40 kg or more of worn equipment to prevent knockback. Inventory weight does not count.");
            boolean tortugan=cape.shown()!=null && cape.status().physicallyOwned() && cape.shown().name()!=null
                && cape.shown().name().toLowerCase(Locale.ROOT).contains("tortugan shield");
            boolean planned=cape.planned()!=null && cape.planned().name()!=null && cape.planned().name().toLowerCase(Locale.ROOT).contains("tortugan shield");
            if(!tortugan && !planned)
                checks.add("Cape: Tortugan shield (Troubled Tortugans) is recommended here and is not in this setup");
        }
        if(cape.planned()!=null && cape.planned().name()!=null && cape.planned().name().toLowerCase(Locale.ROOT).contains("tortugan shield")
            && !(cape.shown()!=null && cape.status().physicallyOwned() && cape.shown().name()!=null
                && cape.shown().name().toLowerCase(Locale.ROOT).contains("tortugan shield")))
            checks.add("Cape: Tortugan shield is recommended here; without it melee damage gets through Protect from Melee");
        if("Alchemical Hydra".equals(boss)) {
            var feet=gear.get(9);
            String n=feet.shown()==null||feet.shown().name()==null||!feet.status().physicallyOwned()?"":feet.shown().name().toLowerCase(Locale.ROOT);
            if(!(n.contains("boots of stone")||n.contains("boots of brimstone")||n.contains("granite boots")))
                checks.add("Boots: Karuulm heat needs boots of stone, brimstone or granite unless the elite Kourend & Kebos diary is done");
        }
    }
    /** A held Wiki ranged weapon that loads darts internally (blowpipe family): its contents are not bank-visible. */
    private static boolean rangedWeaponHeldInternal(FeralGearLabBestBank.Selection sel,Item wikiWeapon,Map<Integer,Integer> combined) {
        return sel.combatClass()==gg.feral.burrow.gearlab.data.CombatClass.RANGED && wikiWeapon!=null
            && combined.getOrDefault(wikiWeapon.id(),0)>0
            && AmmoRules.internalResource(wikiWeapon.name())==AmmoRules.InternalResource.DARTS_AND_SCALES;
    }
    /** The weapon is the Wiki weapon of some tier of this same method and style (no extra "suits the method" check). */
    private static boolean wikiWeaponOfMethod(String boss,String method,String style,int id) {
        for(Tier t:Tier.values()) {
            var s=TieredOutfitterCatalog.find(boss,method,t);
            if(s!=null && style.equals(s.profile().style()) && s.profile().gear().get(4)!=null && s.profile().gear().get(4).id()==id) return true;
        }
        return false;
    }
    /** Two catalogue ids belong to the same Feral Gear Lab entry (ornament, charge or recolour folded together). */
    private static boolean sameEntry(FeralGearLabBestBank.Pick pick,Item planned) {
        if(planned==null)return false;
        var entry=gg.feral.burrow.gearlab.TptOptimizerBridge.catalogItem(pick.catalogueId());
        return entry!=null && (entry.getId()==planned.id() || (entry.getVariants()!=null && entry.getVariants().contains(planned.id())));
    }
    /** A reference item's charge requirement cannot transfer to an unrelated selected substitute. */
    static boolean chargeCheckForSelectedItem(FeralGearLabBestBank.Pick pick,Item planned,Set<Integer> chargeIds) {
        if(pick==null || chargeIds==null)return false;
        if(chargeIds.contains(pick.itemId()) || chargeIds.contains(pick.catalogueId()))return true;
        return planned!=null && chargeIds.contains(planned.id()) && sameEntry(pick,planned);
    }
    /**
     * Step 2 ammunition rules as a VALIDATION of the Feral Gear Lab setup (TPT-C05): a wrong or missing projectile can
     * never leave a plan READY. Unlike C04 this never picks different ammunition; the optimizer already chose it.
     */
    private static void reviewAmmoRules(FeralGearLabBestBank.Selection sel,List<GearCell> gear,List<String> blockers,List<String> checks) {
        if(sel.combatClass()!=gg.feral.burrow.gearlab.data.CombatClass.RANGED)return;
        var weapon=gear.get(4);
        if(weapon.shown()==null || !weapon.status().physicallyOwned())return;
        String w=weapon.shown().name();
        var ammo=gear.get(3);
        boolean owned=ammo.shown()!=null && ammo.status().physicallyOwned();
        var status=AmmoRules.check(w,owned?ammo.shown().name():null);
        var internal=AmmoRules.internalResource(w);
        if(internal==AmmoRules.InternalResource.DARTS_AND_SCALES)
            checks.add("Weapon: "+w+" needs darts and scales loaded; contents cannot be read from the bank");
        else if(internal==AmmoRules.InternalResource.WEAPON_CHARGES && checks.stream().noneMatch(c->c.startsWith("Weapon: "+w)))
            checks.add("Weapon: "+w+" charges cannot be read from the bank; check before leaving");
        switch (status) {
case OK: case NOT_REQUIRED: {} break;
case UNKNOWN_WEAPON: case UNKNOWN_AMMO: checks.add("Ammo: "+(owned?ammo.shown().name():"empty slot")+" with "+w+" not confirmed by the weapon rules"); break;
default: {
                String text=status==AmmoRules.Status.MISSING?"CORE Ammo: "+w+" needs ammo and none usable is owned"
                    :"CORE Ammo: "+ammo.shown().name()+" cannot be used with "+w+" · Method Unavailable";
                if(blockers.stream().noneMatch(b->b.startsWith("CORE Ammo"))) blockers.add(text);
                if(owned) gear.set(3,new GearCell(ammo.planned(),ammo.shown(),GearStatus.NOT_OBSERVED,text.substring(5)));
            } break;
}
    }
    private static boolean isUnmet(Req req) { return req.status==GearStatus.LEVEL_UNMET || req.status==GearStatus.QUEST_UNMET; }
    /** Step 2: a swapped-in item keeps a VERIFY check when its requirements are unknown or unlisted. */
    private static void noteUnknownRequirement(String slot,int itemId,AccountContext ctx,List<String> checks) {
        var req=requirement(itemId,itemId,ctx);
        if(req.status==GearStatus.REQUIREMENT_UNKNOWN) checks.add(slot+": "+req.text);
        else if(req.status==null && ItemRequirementRegistry.find(itemId).isEmpty()) checks.add(slot+": swapped item's wear requirements are not in the registry; check them");
    }
    /**
     * Owner rule: a missing dream item is an upgrade. In a Wiki setup only the Switch rows and mechanic protection are
     * required. Spec weapons and other carried gear are extras. Curated methods keep every switch, because their names
     * describe the switch the method depends on.
     */
    private static boolean equipmentSwitch(Item item, ItemFacts facts) {
        return item.id() > 0 && (ItemRequirementRegistry.isEquipment(item.id()) || facts.find(item.id()).isPresent());
    }

    private static final List<String> TRAVEL_TELEPORTS = List.of("ring of dueling", "games necklace", "skills necklace",
        "digsite pendant", "necklace of passage", "ring of returning");
    /**
     * Charged teleport jewellery with no combat statistics (absent from the Feral Gear Lab equipment catalogue), planned
     * in the inventory of a non-Wilderness encounter. Wilderness escapes keep their existing blocking rules.
     */
    static boolean travelTeleport(String boss, Item item) {
        if (item == null || item.name() == null || BossRegistry.wilderness(boss)) return false;
        String n = item.name().toLowerCase(Locale.ROOT);
        return TRAVEL_TELEPORTS.stream().anyMatch(n::startsWith)
            && gg.feral.burrow.gearlab.TptOptimizerBridge.catalogItem(item.id()) == null;
    }

    private static boolean optionalSwitch(String boss, String method, Item item, ItemFacts facts) {
        return equipmentSwitch(item, facts) && optionalExtra(boss, method, item);
    }

    private static SupplyCell emptySupply() {
        return new SupplyCell(null, null, SupplyStatus.EMPTY, "");
    }

    /** #294: exact planned id, or a reviewed usable variant (locked, degraded 100-25), physically left in stock. */
    static boolean observedUsableSwitch(Item planned, Map<Integer,Integer> remaining, Map<Integer,String> names,
            BankEvidence evidence) {
        if(planned==null || planned.id()<=0)return false;
        String exactName=names==null?null:names.get(planned.id());
        if(remaining.getOrDefault(planned.id(),0)>=1
                && !SlotCriticality.brokenSetPiece(exactName==null?planned:new Item(planned.id(),exactName,1)))
            return true;
        return reviewedSwitchVariant(planned,remaining,names,evidence,false,1).isPresent();
    }

    /** Names of the set pieces this plan cannot use, in worn-slot order then the carried switch weapon. */
    static List<String> missingSetPieces(SlotCriticality.SetEffect set, List<Item> plannedGear, boolean[] ownedSet,
            Item switchWeapon, boolean switchOwned) {
        List<String> out=new ArrayList<>();
        String key=set.name().toLowerCase(Locale.ROOT);
        for(int i=0;i<plannedGear.size() && i<11;i++) {
            if(i==SlotCriticality.WEAPON || i==SlotCriticality.AMMO)continue;
            Item it=plannedGear.get(i);
            if(it==null || it.name()==null || !it.name().toLowerCase(Locale.ROOT).contains(key))continue;
            if(ownedSet==null || i>=ownedSet.length || !ownedSet[i])out.add(it.name());
        }
        if(switchWeapon!=null && !switchOwned)out.add(switchWeapon.name());
        return out;
    }

    /**
     * #296: non-combat tools a reviewed Wiki strategy carries only to REACH the boss. Deranged archaeologist
     * (Wiki Strategies, Transportation): an axe cuts the thick swamp vine and a rake clears the smaller vines,
     * unless the player arrives by the Magic Mushtree or a rubber cap mushroom. Null for every other item.
     */
    static String routeToolNote(String boss,int itemId) {
        if(!"Deranged archaeologist".equals(boss))return null;
        if(itemId==5341)return "Route tool: clears the small tar-swamp vines; not needed via the Magic Mushtree";
        if(itemId==1359)return "Route tool: any axe cuts the thick swamp vine; not needed via the Magic Mushtree";
        return null;
    }

    static Optional<NamedVariantRules.Hit> reviewedSwitchVariant(Item planned, Map<Integer,Integer> remaining,
        Map<Integer,String> names, BankEvidence evidence, boolean optional, int quantity) {
        return NamedVariantRules.classify(planned, remaining, names).stream()
            .filter(hit -> hit.usable() && remaining.getOrDefault(hit.itemId(), 0) >= quantity)
            .filter(hit -> !optional || verifiedOptionalStock(evidence, hit.itemId(), quantity))
            .findFirst();
    }

    static boolean verifiedOptionalStock(BankEvidence evidence, int id, int quantity) {
        if (evidence == null || evidence.stale()) return false;
        boolean liveBank = evidence.bankStillOpen() &&
            evidence.population() == BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT;
        long observed = liveBank ? evidence.bank().getOrDefault(id, 0) : 0;
        if (evidence.carriedObserved() && (liveBank || evidence.carriedLive())) {
            observed += (long) evidence.inventory().getOrDefault(id, 0) + evidence.equipment().getOrDefault(id, 0);
        }
        return observed >= quantity;
    }

    private static boolean optionalExtra(String boss,String method,Item item) {
        if(!method.startsWith("Wiki · ") || SlotCriticality.blocking(boss,1,item))return false;
        return !WikiStrategyLoadouts.requiredSwitch(boss,method,item.name());
    }
    private static boolean setPiece(Item it) {
        if(it==null || it.name()==null)return false;
        String n=it.name().toLowerCase(Locale.ROOT);
        for(var se:SlotCriticality.SetEffect.values()) if(n.contains(se.keyword))return true;
        return false;
    }
    private static boolean isCore(int catalogIndex) { return catalogIndex==3 || catalogIndex==4 || catalogIndex==6; }
    private static List<String> dedupe(List<String> in) { return new ArrayList<>(new LinkedHashSet<>(in)); }
    private static void allocate(Map<Integer,Integer> remaining,int id,int amount) {
        remaining.computeIfPresent(id,(k,v)->v-amount>0?v-amount:null);
    }

    static final class Req {
	private final GearStatus status;
	private final String text;
	public Req(GearStatus status, String text) {
		this.status = status;
		this.text = text;
	}
	public GearStatus status() { return status; }
	public String text() { return text; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Req)) return false;
		Req o = (Req) other;
		return java.util.Objects.equals(status, o.status) && java.util.Objects.equals(text, o.text);
	}
	@Override public int hashCode() { return java.util.Objects.hash(status, text); }
	@Override public String toString() { return "Req[" + "status=" + status + ", " + "text=" + text + "]"; }
}
    /** Wear-level and quest-gate check for an OWNED item. TPT-C05: also the adapter's known-unmet input filter. */
    static Req requirement(int shownId,int plannedId,AccountContext ctx) {
        var entry=ItemRequirementRegistry.find(shownId).or(()->ItemRequirementRegistry.find(plannedId));
        if(entry.isEmpty())return new Req(null,null);
        var e=entry.get();
        List<String> unmet=new ArrayList<>(), unknown=new ArrayList<>();
        boolean questUnmet=false;
        for(var lv:e.wearLevels().entrySet()) {
            var c=ctx.level(lv.getKey(),lv.getValue());
            if(c==AccountContext.Check.UNMET) unmet.add(lv.getValue()+" "+lv.getKey()+" (observed "+ctx.levelOf(lv.getKey())+")");
            else if(c==AccountContext.Check.UNKNOWN) unknown.add(lv.getValue()+" "+lv.getKey());
        }
        for(String u:e.unlocks()) {
            if(!ctx.knowsQuest(u))continue; // diaries, kill counts and acquisition notes: possession proves acquisition
            if(ctx.quest(u)==AccountContext.Check.UNMET){unmet.add(u+" not completed");questUnmet=true;}
        }
        if(!unmet.isEmpty()) {
            boolean levels=unmet.stream().anyMatch(x->x.contains("observed"));
            return new Req(levels?GearStatus.LEVEL_UNMET:GearStatus.QUEST_UNMET,e.name()+" needs "+String.join(", ",unmet));
        }
        if(!unknown.isEmpty()) return new Req(GearStatus.REQUIREMENT_UNKNOWN,e.name()+" needs "+String.join(", ",unknown)+" (level not observed)");
        return new Req(null,null);
    }

    /** Charged-state requirements recorded in FINAL-06 metadata for this exact profile. */
    private static Set<Integer> chargedItemIds(String boss,String method,Tier tier) {
        var meta=Final06ProfileMetadata.find(boss,method,tier);
        if(meta==null)return Set.of();
        Set<Integer> out=new HashSet<>();
        for(String json:meta.chargedStateRequirements()) {
            try {
                Object o=MiniJson.parse(json);
                if(o instanceof Map<?,?> && ((Map<?,?>) o).get("item_id") instanceof Number) out.add(((Number) ((Map<?,?>) o).get("item_id")).intValue());
            } catch(RuntimeException malformed) { /* informational only */ }
        }
        return out;
    }

    /**
     * Simulates equipping each inventory switch group from the worn set, one item at a time,
     * counting physical inventory cells. Equipping frees the item's own cell; every displaced worn
     * item (same slot, or shield displaced by a two-handed weapon, or 2H weapon displaced by a
     * shield) needs a free cell. Visual guidance only: RuneLite cannot reserve or move slots.
     */
    /**
     * OUTFITTER-SWEEP-01 (owner sweep 2026-11-17: every Dagannoth Kings plan blocked by "Switch to Pet rock needs 1 free
     * inventory slot; plan leaves 0"): the Waterbirth door route items are used on the way in (pet rock placed on the
     * pressure pad, rune thrownaxe thrown at the door) before combat, like Kree'arra's grapple. They are route gear,
     * not combat equipment switches, so they never reserve combat switch space.
     */
    static final Set<Integer> WATERBIRTH_ROUTE_ITEMS=Set.of(3695,805);
    static boolean routeOnlyItem(String boss,int id) {
        return "Dagannoth Kings".equals(boss) && WATERBIRTH_ROUTE_ITEMS.contains(id);
    }
    static List<SwitchCheck> simulateSwitches(List<GearCell> gear,List<Item> inventory,int free,ItemFacts facts) {
        Map<Integer,Integer> worn=new HashMap<>();
        for(int i=0;i<11;i++) {
            var c=gear.get(i);
            // CP-1: only gear that is actually owned is worn; an unowned optional slot is empty during switches.
            if(c.shown()!=null && (c.status()==GearStatus.OWNED || c.status()==GearStatus.OWNED_VARIANT
                || c.status()==GearStatus.OWNED_SUBSTITUTE || c.status()==GearStatus.LOW_STOCK))
                worn.put(ItemFacts.CATALOG_TO_SLOT[i],c.shown().id());
        }
        List<Item> weapons=new ArrayList<>(), others=new ArrayList<>();
        for(Item it:inventory) {
            if(it==null || it.id()<=0)continue;
            var f=facts.find(it.id());
            if(f.isEmpty())continue;
            if(f.get().equipmentSlot()==ItemFacts.WEAPON) weapons.add(it); else if(f.get().equipmentSlot()!=ItemFacts.AMMO) others.add(it);
        }
        List<SwitchCheck> out=new ArrayList<>();
        if(weapons.isEmpty() && !others.isEmpty()) out.add(simulate("Armour switch",others,worn,free,facts));
        for(Item w:weapons) {
            List<Item> group=new ArrayList<>(); group.add(w);
            var hands=facts.find(w.id()).map(ItemFacts.Fact::hands).orElse(ItemFacts.Hands.UNKNOWN);
            for(Item o:others) {
                int slot=facts.find(o.id()).get().equipmentSlot();
                if(slot==ItemFacts.SHIELD && hands==ItemFacts.Hands.TWO)continue;
                group.add(o);
            }
            out.add(simulate("Switch to "+w.name(),group,worn,free,facts));
        }
        return out;
    }
    private static SwitchCheck simulate(String label,List<Item> group,Map<Integer,Integer> wornStart,int free,ItemFacts facts) {
        Map<Integer,Integer> worn=new HashMap<>(wornStart);
        int cells=free, lowest=free;
        boolean verified=true;
        for(Item it:group) {
            var f=facts.find(it.id()).orElseThrow();
            cells+=1; // item leaves its inventory cell
            Integer displaced=worn.put(f.equipmentSlot(),it.id());
            if(displaced!=null) cells-=1;
            if(f.equipmentSlot()==ItemFacts.WEAPON && worn.containsKey(ItemFacts.SHIELD)) {
                if(f.hands()==ItemFacts.Hands.TWO){worn.remove(ItemFacts.SHIELD);cells-=1;}
                else if(f.hands()==ItemFacts.Hands.UNKNOWN) verified=false;
            }
            if(f.equipmentSlot()==ItemFacts.SHIELD && worn.containsKey(ItemFacts.WEAPON)) {
                var wf=facts.find(worn.get(ItemFacts.WEAPON));
                var h=wf.map(ItemFacts.Fact::hands).orElse(ItemFacts.Hands.UNKNOWN);
                if(h==ItemFacts.Hands.TWO){worn.remove(ItemFacts.WEAPON);cells-=1;}
                else if(h==ItemFacts.Hands.UNKNOWN) verified=false;
            }
            lowest=Math.min(lowest,cells);
        }
        int needed=lowest<0?free-lowest:0;
        return new SwitchCheck(label,verified,lowest>=0,needed);
    }
}
