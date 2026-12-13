package gg.feral.burrow.core;

import com.google.common.cache.CacheBuilder;
import gg.feral.burrow.bib.BossTaskMatrix;
import gg.feral.burrow.bib.SlayerTask;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Profile;
import gg.feral.burrow.gearlab.OwnershipRules;
import gg.feral.burrow.gearlab.TptOptimizerBridge;
import gg.feral.burrow.gearlab.calc.FillMode;
import gg.feral.burrow.gearlab.calc.Loadout;
import gg.feral.burrow.gearlab.calc.SetupResult;
import gg.feral.burrow.gearlab.calc.SlotLock;
import gg.feral.burrow.gearlab.calc.WeaponRules;
import gg.feral.burrow.gearlab.data.CombatClass;
import gg.feral.burrow.gearlab.data.GearItem;
import gg.feral.burrow.gearlab.data.Slot;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * TPT-C05 Best in Bank equipment authority adapter.
 *
 * <p>Outfitter selection + trusted bank evidence are translated into one Feral Gear Lab optimizer request
 * ({@link TptOptimizerBridge#optimize}); the optimizer's worn setup is translated back into the eleven Outfitter
 * slots. This class contains no equipment ranking: it only (1) maps a TPT boss/method to the Feral Gear Lab
 * target and combat class, (2) removes untrusted or known-unusable stock before the optimizer sees it, (3) maps
 * the existing Fill focus and live Slayer task to the optimizer's own settings, and (4) resolves each chosen
 * catalogue entry back to a physically observed item id and quantity.
 *
 * <p>Fail-closed: no trusted evidence, an unsupported boss/method, missing game data or an empty optimizer result
 * all return {@link Selection#ok()} == false with a stated reason. The legacy C04 selector is never consulted.
 */
public final class FeralGearLabBestBank {
    private FeralGearLabBestBank() {}

    /** Per-preloader optimisation memory. Supply allocation and withdrawal checks are always rerun. */
    public static final class Memo {
        // Cover the supported roster and its multi-phase selections without evicting the first
        // researched bosses just as the general preloader finishes. Still bounded per login.
        private static final int LIMIT = 1024;
        private final Map<MemoKey,Selection> selections = new LinkedHashMap<>(32, .75f, true);
        private final Map<TptOptimizerBridge.Request,String> alternatives = new LinkedHashMap<>(32, .75f, true);
        private long epoch, hits, misses;
        public synchronized void clear() { epoch++; selections.clear(); alternatives.clear(); }
        public synchronized long hits() { return hits; }
        public synchronized long misses() { return misses; }
        public synchronized int size() { return selections.size(); }
        public <T> T use(java.util.function.Supplier<T> work) {
            return use(() -> true,work);
        }
        public <T> T use(java.util.function.BooleanSupplier valid, java.util.function.Supplier<T> work) {
            Memo previous = ACTIVE_MEMO.get();
            java.util.function.BooleanSupplier previousGuard=MEMO_VALID.get();
            ACTIVE_MEMO.set(this);
            MEMO_VALID.set(valid);
            try { return work.get(); }
            finally {
                if (previous == null) ACTIVE_MEMO.remove(); else ACTIVE_MEMO.set(previous);
                if (previousGuard == null) MEMO_VALID.remove(); else MEMO_VALID.set(previousGuard);
            }
        }
        private Selection select(MemoKey key, String evidence, java.util.function.Supplier<Selection> work) {
            java.util.function.BooleanSupplier guard=MEMO_VALID.get();
            if(guard!=null && !guard.getAsBoolean())throw new CancellationException();
            long started;
            synchronized (this) {
                Selection found = selections.get(key);
                if (found != null) { hits++; return withEvidence(found, evidence); }
                misses++; started = epoch;
            }
            Selection result = work.get();
            synchronized (this) {
                if (started == epoch && result.ok() && (guard==null || guard.getAsBoolean())) {
                    selections.put(key, result);
                    while (selections.size() > LIMIT) selections.remove(selections.keySet().iterator().next());
                }
            }
            return result;
        }
    }
    private static final ThreadLocal<Memo> ACTIVE_MEMO = new ThreadLocal<>();
    private static final ThreadLocal<java.util.function.BooleanSupplier> MEMO_VALID = new ThreadLocal<>();
    /** Check the current worker scope before starting another phase or hybrid candidate. */
    static void checkCurrent() {
        BooleanSupplier valid = MEMO_VALID.get();
        if (valid != null && !valid.getAsBoolean()) throw new CancellationException();
    }

    private static TptOptimizerBridge.Outcome optimizeCurrent(TptOptimizerBridge.Request request) {
        BooleanSupplier valid = MEMO_VALID.get();
        return valid == null ? TptOptimizerBridge.optimize(request) : TptOptimizerBridge.optimize(request, () -> !valid.getAsBoolean());
    }

    private static final class MemoKey {
	private final String boss;
	private final String method;
	private final Tier tier;
	private final Profile profile;
	private final Map<Integer,Integer> holdings;
	private final boolean carriedObserved;
	private final boolean historical;
	private final boolean stale;
	private final AccountContext context;
	private final Map<Integer,String> names;
	private final OwnedGearStats.Focus focus;
	private final SlayerTask task;
	private final AttackType attackType;
	private final CombatAssumptions assumptions;
	private final String phaseTarget;
	private final Map<Slot,SlotLock> locks;
	private final Set<String> spells;
	public MemoKey(String boss, String method, Tier tier, Profile profile, Map<Integer,Integer> holdings, boolean carriedObserved, boolean historical, boolean stale, AccountContext context, Map<Integer,String> names, OwnedGearStats.Focus focus, SlayerTask task, AttackType attackType, CombatAssumptions assumptions, String phaseTarget, Map<Slot,SlotLock> locks, Set<String> spells) {
		this.boss = boss;
		this.method = method;
		this.tier = tier;
		this.profile = profile;
		this.holdings = holdings;
		this.carriedObserved = carriedObserved;
		this.historical = historical;
		this.stale = stale;
		this.context = context;
		this.names = names;
		this.focus = focus;
		this.task = task;
		this.attackType = attackType;
		this.assumptions = assumptions;
		this.phaseTarget = phaseTarget;
		this.locks = locks;
		this.spells = spells;
	}
	public String boss() { return boss; }
	public String method() { return method; }
	public Tier tier() { return tier; }
	public Profile profile() { return profile; }
	public Map<Integer,Integer> holdings() { return holdings; }
	public boolean carriedObserved() { return carriedObserved; }
	public boolean historical() { return historical; }
	public boolean stale() { return stale; }
	public AccountContext context() { return context; }
	public Map<Integer,String> names() { return names; }
	public OwnedGearStats.Focus focus() { return focus; }
	public SlayerTask task() { return task; }
	public AttackType attackType() { return attackType; }
	public CombatAssumptions assumptions() { return assumptions; }
	public String phaseTarget() { return phaseTarget; }
	public Map<Slot,SlotLock> locks() { return locks; }
	public Set<String> spells() { return spells; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof MemoKey)) return false;
		MemoKey o = (MemoKey) other;
		return java.util.Objects.equals(boss, o.boss) && java.util.Objects.equals(method, o.method) && java.util.Objects.equals(tier, o.tier) && java.util.Objects.equals(profile, o.profile) && java.util.Objects.equals(holdings, o.holdings) && carriedObserved == o.carriedObserved && historical == o.historical && stale == o.stale && java.util.Objects.equals(context, o.context) && java.util.Objects.equals(names, o.names) && java.util.Objects.equals(focus, o.focus) && java.util.Objects.equals(task, o.task) && java.util.Objects.equals(attackType, o.attackType) && java.util.Objects.equals(assumptions, o.assumptions) && java.util.Objects.equals(phaseTarget, o.phaseTarget) && java.util.Objects.equals(locks, o.locks) && java.util.Objects.equals(spells, o.spells);
	}
	@Override public int hashCode() { return java.util.Objects.hash(boss, method, tier, profile, holdings, carriedObserved, historical, stale, context, names, focus, task, attackType, assumptions, phaseTarget, locks, spells); }
	@Override public String toString() { return "MemoKey[" + "boss=" + boss + ", " + "method=" + method + ", " + "tier=" + tier + ", " + "profile=" + profile + ", " + "holdings=" + holdings + ", " + "carriedObserved=" + carriedObserved + ", " + "historical=" + historical + ", " + "stale=" + stale + ", " + "context=" + context + ", " + "names=" + names + ", " + "focus=" + focus + ", " + "task=" + task + ", " + "attackType=" + attackType + ", " + "assumptions=" + assumptions + ", " + "phaseTarget=" + phaseTarget + ", " + "locks=" + locks + ", " + "spells=" + spells + "]"; }
}

    private static String evidenceLine(BankEvidence evidence) {
        return evidence == null ? "none" : evidence.population() + (evidence.bankStillOpen() ? " open" : " closed")
            + (evidence.stale() ? " stale" : "") + (evidence.historicalArchive() ? " historical" : "");
    }
    private static Selection withEvidence(Selection s, String evidence) {
        Trace t = s.trace();
        if (t == null || evidence.equals(t.evidence())) return trace(s);
        Trace updated = new Trace(t.boss(),t.method(),t.tier(),t.outfitterStyle(),t.combatClass(),t.target(),evidence,
            t.trustedHoldings(),t.excluded(),t.levelsUsed(),t.prayers(),t.boostedLevels(),t.onSlayerTask(),t.fillMode(),
            t.locks(),t.entryPoint(),t.catalogueSetup(),t.physicalSetup(),t.dps(),t.failure(),t.replay());
        Selection relabelled = new Selection(s.ok(),s.failure(),s.combatClass(),s.target(),s.worn(),s.checks(),s.summary(),
            updated,s.notes(),s.spellName(),s.damagePerSecond());
        TptOptimizerBridge.Request request = REQUESTS.get(s);
        if (request != null) REQUESTS.put(relabelled,request);
        relabelled.ammoSwitch = s.ammoSwitch;
        return trace(relabelled);
    }

    /** Audit-only sink: receives every trace. Null in production. Tests and the C05 harness install one. */
    public static volatile Consumer<Trace> auditSink;

    private static final String[] SLOT_NAMES = {"Head","Cape","Neck","Ammo","Weapon","Body","Shield","Legs","Gloves","Boots","Ring"};

    /**
     * Feral Gear Lab target per TPT boss. Bosses whose name is an exact bundled monster are mapped to themselves.
     * Multi-phase or multi-NPC encounters are pinned to ONE bundled variant (optionally per combat class): the
     * optimizer has no phase model for these, which is reported as a check on every such plan.
     */
    static final Map<String,Map<String,String>> TARGETS = targets();
    private static Map<String,Map<String,String>> targets() {
        Map<String,Map<String,String>> t = new HashMap<>();
        BiConsumerish put = (boss, any, melee, ranged, magic) -> {
            Map<String,String> m = new HashMap<>();
            if (any != null) m.put("*", any);
            if (melee != null) m.put("MELEE", melee);
            if (ranged != null) m.put("RANGED", ranged);
            if (magic != null) m.put("MAGIC", magic);
            t.put(boss, Map.copyOf(m));
        };
        put.add("Scurrius", "scurrius (solo)", null, null, null);
        put.add("Amoxliatl", "amoxliatl (post-quest)", null, null, null);
        put.add("Hueycoatl", "the hueycoatl", null, null, null);
        put.add("Grotesque Guardians", "dusk (second form)", null, "dawn", null);
        put.add("Barrows", "dharok the wretched", "karil the tainted", "ahrim the blighted", "dharok the wretched");
        put.add("Dagannoth Kings", "dagannoth rex", "dagannoth supreme", "dagannoth prime", "dagannoth rex");
        put.add("Zulrah", "zulrah (serpentine)", "zulrah (magma)", "zulrah (tanzanite)", "zulrah (serpentine)");
        put.add("Vorkath", "vorkath (post-quest)", null, null, null);
        put.add("Phantom Muspah", "phantom muspah (ranged)", null, null, null);
        put.add("Kalphite Queen", "kalphite queen (crawling)", null, null, null);
        put.add("Kree'arra", "kree'arra (normal)", null, null, null);
        put.add("Royal Titans", "branda the fire queen", null, null, null);
        put.add("Yama", "yama (normal)", null, null, null);
        put.add("Doom of Mokhaiotl", "doom of mokhaiotl (delve 1)", null, null, null);
        put.add("Maggot King", "maggot king (far)", "maggot king (nearby)", null, null);
        put.add("Mad Angel", "mad angel (post-quest)", null, null, null);
        put.add("The Leviathan", "the leviathan (post-quest)", null, null, null);
        put.add("The Whisperer", "the whisperer (post-quest)", null, null, null);
        put.add("Vardorvis", "vardorvis (post-quest)", null, null, null);
        put.add("Duke Sucellus", "duke sucellus (awake)", null, null, null);
        put.add("Abyssal Sire", "abyssal sire (phase 1)", null, null, null);
        put.add("Kraken", "kraken (kraken)", null, null, null);
        put.add("Araxxor", "araxxor (in combat)", null, null, null);
        put.add("Alchemical Hydra", "alchemical hydra (serpentine)", null, null, null);
        put.add("Eclipse Moon", "eclipse moon (regular)", null, null, null);
        put.add("Blood Moon", "blood moon", null, null, null);
        put.add("Blue Moon", "blue moon", null, null, null);
        put.add("Tormented Demons", "tormented demon (1)", null, null, null);
        put.add("Demonic Gorillas", "demonic gorilla (1)", null, null, null);
        put.add("Lizardman Shamans", "lizardman shaman (standard)", null, null, null);
        // TPT-WILD-NATIVE-S4: the bundled Wiki monster data names these by phase; the first (normal) phase is the target.
        put.add("Vet'ion", "vet'ion (normal)", null, null, null);
        put.add("Venenatis", "venenatis", null, null, null);
        put.add("Calvar'ion", "calvar'ion (normal)", null, null, null);
        return Map.copyOf(t);
    }
    @FunctionalInterface private interface BiConsumerish { void add(String boss, String any, String melee, String ranged, String magic); }
    /** Bosses fought only inside the Karuulm Slayer Dungeon (the donor's Karuulm boots rule). */
    private static final Set<String> KARUULM = Set.of("Alchemical Hydra");

    /** One worn slot as chosen by Feral Gear Lab and resolved to observed stock. */
    public static final class Pick {
	private final int itemId;
	private final String name;
	private final int quantity;
	private final int catalogueId;
	private final String catalogueName;
	private final boolean exactEntry;
	public Pick(int itemId, String name, int quantity, int catalogueId, String catalogueName, boolean exactEntry) {
		this.itemId = itemId;
		this.name = name;
		this.quantity = quantity;
		this.catalogueId = catalogueId;
		this.catalogueName = catalogueName;
		this.exactEntry = exactEntry;
	}
	public int itemId() { return itemId; }
	public String name() { return name; }
	public int quantity() { return quantity; }
	public int catalogueId() { return catalogueId; }
	public String catalogueName() { return catalogueName; }
	public boolean exactEntry() { return exactEntry; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Pick)) return false;
		Pick o = (Pick) other;
		return itemId == o.itemId && java.util.Objects.equals(name, o.name) && quantity == o.quantity && catalogueId == o.catalogueId && java.util.Objects.equals(catalogueName, o.catalogueName) && exactEntry == o.exactEntry;
	}
	@Override public int hashCode() { return java.util.Objects.hash(itemId, name, quantity, catalogueId, catalogueName, exactEntry); }
	@Override public String toString() { return "Pick[" + "itemId=" + itemId + ", " + "name=" + name + ", " + "quantity=" + quantity + ", " + "catalogueId=" + catalogueId + ", " + "catalogueName=" + catalogueName + ", " + "exactEntry=" + exactEntry + "]"; }
}

    /** Audit record for one selection (FERAL-VERIFY-001 trace items 1-4). */
    public static final class Trace {
	private final String boss;
	private final String method;
	private final Tier tier;
	private final String outfitterStyle;
	private final String combatClass;
	private final String target;
	private final String evidence;
	private final Map<Integer,Integer> trustedHoldings;
	private final Map<Integer,String> excluded;
	private final Map<String,String> levelsUsed;
	private final String prayers;
	private final Map<String,Integer> boostedLevels;
	private final boolean onSlayerTask;
	private final String fillMode;
	private final Map<String,String> locks;
	private final String entryPoint;
	private final List<String> catalogueSetup;
	private final List<String> physicalSetup;
	private final String dps;
	private final String failure;
	private final String replay;
	public Trace(String boss, String method, Tier tier, String outfitterStyle, String combatClass, String target, String evidence, Map<Integer,Integer> trustedHoldings, Map<Integer,String> excluded, Map<String,String> levelsUsed, String prayers, Map<String,Integer> boostedLevels, boolean onSlayerTask, String fillMode, Map<String,String> locks, String entryPoint, List<String> catalogueSetup, List<String> physicalSetup, String dps, String failure, String replay) {
		this.boss = boss;
		this.method = method;
		this.tier = tier;
		this.outfitterStyle = outfitterStyle;
		this.combatClass = combatClass;
		this.target = target;
		this.evidence = evidence;
		this.trustedHoldings = trustedHoldings;
		this.excluded = excluded;
		this.levelsUsed = levelsUsed;
		this.prayers = prayers;
		this.boostedLevels = boostedLevels;
		this.onSlayerTask = onSlayerTask;
		this.fillMode = fillMode;
		this.locks = locks;
		this.entryPoint = entryPoint;
		this.catalogueSetup = catalogueSetup;
		this.physicalSetup = physicalSetup;
		this.dps = dps;
		this.failure = failure;
		this.replay = replay;
	}
	public String boss() { return boss; }
	public String method() { return method; }
	public Tier tier() { return tier; }
	public String outfitterStyle() { return outfitterStyle; }
	public String combatClass() { return combatClass; }
	public String target() { return target; }
	public String evidence() { return evidence; }
	public Map<Integer,Integer> trustedHoldings() { return trustedHoldings; }
	public Map<Integer,String> excluded() { return excluded; }
	public Map<String,String> levelsUsed() { return levelsUsed; }
	public String prayers() { return prayers; }
	public Map<String,Integer> boostedLevels() { return boostedLevels; }
	public boolean onSlayerTask() { return onSlayerTask; }
	public String fillMode() { return fillMode; }
	public Map<String,String> locks() { return locks; }
	public String entryPoint() { return entryPoint; }
	public List<String> catalogueSetup() { return catalogueSetup; }
	public List<String> physicalSetup() { return physicalSetup; }
	public String dps() { return dps; }
	public String failure() { return failure; }
	public String replay() { return replay; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Trace)) return false;
		Trace o = (Trace) other;
		return java.util.Objects.equals(boss, o.boss) && java.util.Objects.equals(method, o.method) && java.util.Objects.equals(tier, o.tier) && java.util.Objects.equals(outfitterStyle, o.outfitterStyle) && java.util.Objects.equals(combatClass, o.combatClass) && java.util.Objects.equals(target, o.target) && java.util.Objects.equals(evidence, o.evidence) && java.util.Objects.equals(trustedHoldings, o.trustedHoldings) && java.util.Objects.equals(excluded, o.excluded) && java.util.Objects.equals(levelsUsed, o.levelsUsed) && java.util.Objects.equals(prayers, o.prayers) && java.util.Objects.equals(boostedLevels, o.boostedLevels) && onSlayerTask == o.onSlayerTask && java.util.Objects.equals(fillMode, o.fillMode) && java.util.Objects.equals(locks, o.locks) && java.util.Objects.equals(entryPoint, o.entryPoint) && java.util.Objects.equals(catalogueSetup, o.catalogueSetup) && java.util.Objects.equals(physicalSetup, o.physicalSetup) && java.util.Objects.equals(dps, o.dps) && java.util.Objects.equals(failure, o.failure) && java.util.Objects.equals(replay, o.replay);
	}
	@Override public int hashCode() { return java.util.Objects.hash(boss, method, tier, outfitterStyle, combatClass, target, evidence, trustedHoldings, excluded, levelsUsed, prayers, boostedLevels, onSlayerTask, fillMode, locks, entryPoint, catalogueSetup, physicalSetup, dps, failure, replay); }
	@Override public String toString() { return "Trace[" + "boss=" + boss + ", " + "method=" + method + ", " + "tier=" + tier + ", " + "outfitterStyle=" + outfitterStyle + ", " + "combatClass=" + combatClass + ", " + "target=" + target + ", " + "evidence=" + evidence + ", " + "trustedHoldings=" + trustedHoldings + ", " + "excluded=" + excluded + ", " + "levelsUsed=" + levelsUsed + ", " + "prayers=" + prayers + ", " + "boostedLevels=" + boostedLevels + ", " + "onSlayerTask=" + onSlayerTask + ", " + "fillMode=" + fillMode + ", " + "locks=" + locks + ", " + "entryPoint=" + entryPoint + ", " + "catalogueSetup=" + catalogueSetup + ", " + "physicalSetup=" + physicalSetup + ", " + "dps=" + dps + ", " + "failure=" + failure + ", " + "replay=" + replay + "]"; }

        public Trace(String boss, String method, Tier tier, String outfitterStyle, String combatClass, String target,
                     String evidence, Map<Integer,Integer> trustedHoldings, Map<Integer,String> excluded,
                     Map<String,String> levelsUsed, String prayers, Map<String,Integer> boostedLevels,
                     boolean onSlayerTask, String fillMode, Map<String,String> locks, String entryPoint, List<String> catalogueSetup,
                     List<String> physicalSetup, String dps, String failure) {
            this(boss,method,tier,outfitterStyle,combatClass,target,evidence,trustedHoldings,excluded,levelsUsed,prayers,
                boostedLevels,onSlayerTask,fillMode,locks,entryPoint,catalogueSetup,physicalSetup,dps,failure,"");
        }
    }

    /** Engine output translated to Outfitter slots. {@code notes} are informational (no verdict effect). */
    public static final class Selection {
        private EncounterAmmoSwitch ammoSwitch;
        EncounterAmmoSwitch ammoSwitch() { return ammoSwitch; }
	private final boolean ok;
	private final String failure;
	private final CombatClass combatClass;
	private final String target;
	private final List<Pick> worn;
	private final List<String> checks;
	private final String summary;
	private final Trace trace;
	private final List<String> notes;
	private final String spellName;
	private final double damagePerSecond;
	public Selection(boolean ok, String failure, CombatClass combatClass, String target, List<Pick> worn, List<String> checks, String summary, Trace trace, List<String> notes, String spellName, double damagePerSecond) {
		this.ok = ok;
		this.failure = failure;
		this.combatClass = combatClass;
		this.target = target;
		this.worn = worn;
		this.checks = checks;
		this.summary = summary;
		this.trace = trace;
		this.notes = notes;
		this.spellName = spellName;
		this.damagePerSecond = damagePerSecond;
	}
	public boolean ok() { return ok; }
	public String failure() { return failure; }
	public CombatClass combatClass() { return combatClass; }
	public String target() { return target; }
	public List<Pick> worn() { return worn; }
	public List<String> checks() { return checks; }
	public String summary() { return summary; }
	public Trace trace() { return trace; }
	public List<String> notes() { return notes; }
	public String spellName() { return spellName; }
	public double damagePerSecond() { return damagePerSecond; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Selection)) return false;
		Selection o = (Selection) other;
		return ok == o.ok && java.util.Objects.equals(failure, o.failure) && java.util.Objects.equals(combatClass, o.combatClass) && java.util.Objects.equals(target, o.target) && java.util.Objects.equals(worn, o.worn) && java.util.Objects.equals(checks, o.checks) && java.util.Objects.equals(summary, o.summary) && java.util.Objects.equals(trace, o.trace) && java.util.Objects.equals(notes, o.notes) && java.util.Objects.equals(spellName, o.spellName) && Double.compare(damagePerSecond, o.damagePerSecond) == 0;
	}
	@Override public int hashCode() { return java.util.Objects.hash(ok, failure, combatClass, target, worn, checks, summary, trace, notes, spellName, damagePerSecond); }
	@Override public String toString() { return "Selection[" + "ok=" + ok + ", " + "failure=" + failure + ", " + "combatClass=" + combatClass + ", " + "target=" + target + ", " + "worn=" + worn + ", " + "checks=" + checks + ", " + "summary=" + summary + ", " + "trace=" + trace + ", " + "notes=" + notes + ", " + "spellName=" + spellName + ", " + "damagePerSecond=" + damagePerSecond + "]"; }

        public Selection(boolean ok, String failure, CombatClass combatClass, String target, List<Pick> worn,
                         List<String> checks, String summary, Trace trace, List<String> notes, String spellName) {
            this(ok,failure,combatClass,target,worn,checks,summary,trace,notes,spellName,0);
        }
        public Selection(boolean ok, String failure, CombatClass combatClass, String target, List<Pick> worn,
                         List<String> checks, String summary, Trace trace, List<String> notes) {
            this(ok, failure, combatClass, target, worn, checks, summary, trace, notes, null);
        }
        public Selection(boolean ok, String failure, CombatClass combatClass, String target, List<Pick> worn,
                         List<String> checks, String summary, Trace trace) {
            this(ok, failure, combatClass, target, worn, checks, summary, trace, List.of());
        }
        public Pick at(int slot) { return worn == null ? null : worn.get(slot); }
    }

    public static Selection select(String boss, String method, Tier tier, Profile profile, BankEvidence evidence,
                                   AccountContext ctx, Map<Integer,String> names, OwnedGearStats.Focus focus, SlayerTask task) {
        return select(boss, method, tier, profile, evidence, ctx, names, focus, task, AttackType.ANY_MELEE);
    }

    /** TPT-PARITY-W02: as above, restricted to one attack type when a melee subtype (Stab/Slash/Crush) is selected. */
    public static Selection select(String boss, String method, Tier tier, Profile profile, BankEvidence evidence,
                                   AccountContext ctx, Map<Integer,String> names, OwnedGearStats.Focus focus, SlayerTask task,
                                   AttackType attackType) {
        return select(boss, method, tier, profile, evidence, ctx, names, focus, task, attackType, CombatAssumptions.DEFAULT);
    }

    /**
     * BIB-001 (supersedes TPT-BGS-W04's DPS only): {@code focus} BALANCED keeps the reference optimizer's own DPS result
     * and fills every slot where an item adds no DPS with the most defence against the target's attacks (its own fill
     * phase, 0% DPS margin). Any other focus is DPS: only empty armour slots are filled.
     * {@code assumptions} carries the explicit combat inputs (thrall, specials, observed prayer unlocks and diaries).
     */
    public static Selection select(String boss, String method, Tier tier, Profile profile, BankEvidence evidence,
                                   AccountContext ctx, Map<Integer,String> names, OwnedGearStats.Focus focus, SlayerTask task,
                                   AttackType attackType, CombatAssumptions assumptions) {
        return selectPhase(boss,method,tier,profile,evidence,ctx,names,focus,task,attackType,assumptions,null,Map.of(),Set.of());
    }

    /** Same equipment authority for one hybrid phase, with explicit target and mechanic/shared-slot locks. */
    static Selection selectPhase(String boss,String method,Tier tier,Profile profile,BankEvidence evidence,
                                 AccountContext ctx,Map<Integer,String> names,OwnedGearStats.Focus focus,SlayerTask task,
                                 AttackType attackType,CombatAssumptions assumptions,String phaseTarget,
                                 Map<Slot,SlotLock> phaseLocks,Set<String> phaseSpells) {
        checkCurrent();
        Memo memo = ACTIVE_MEMO.get();
        if (memo == null || evidence == null || !evidence.planningInput())
            return selectUncached(boss,method,tier,profile,evidence,ctx,names,focus,task,attackType,assumptions,phaseTarget,phaseLocks,phaseSpells);
        var key = new MemoKey(boss,method,tier,profile,evidence.combined(),evidence.carriedObserved(),evidence.historicalArchive(),
            evidence.stale(),ctx,names == null ? Map.of() : Map.copyOf(names),focus,task,attackType,assumptions,phaseTarget,
            Map.copyOf(phaseLocks),Set.copyOf(phaseSpells));
        return memo.select(key,evidenceLine(evidence),()->selectUncached(boss,method,tier,profile,evidence,ctx,names,focus,task,
            attackType,assumptions,phaseTarget,phaseLocks,phaseSpells));
    }

    private static Selection selectUncached(String boss,String method,Tier tier,Profile profile,BankEvidence evidence,
                                 AccountContext ctx,Map<Integer,String> names,OwnedGearStats.Focus focus,SlayerTask task,
                                 AttackType attackType,CombatAssumptions assumptions,String phaseTarget,
                                 Map<Slot,SlotLock> phaseLocks,Set<String> phaseSpells) {
        if (assumptions == null) assumptions = CombatAssumptions.DEFAULT;
        if (ctx == null) ctx = AccountContext.UNKNOWN;
        if (names == null) names = Map.of();
        if (task == null) task = SlayerTask.UNKNOWN;
        String style = profile.style();
        List<String> checks = new ArrayList<>();
        String evidenceLine = evidence == null ? "none" : evidence.population() + (evidence.bankStillOpen() ? " open" : " closed")
            + (evidence.stale() ? " stale" : "") + (evidence.historicalArchive() ? " historical" : "");
        if (evidence == null || !evidence.planningInput())
            return fail(boss, method, tier, style, null, null, evidenceLine, Map.of(), Map.of(), "No trusted bank snapshot", checks);
        StrategyGearLock.Assessment strategy = null;
        if (phaseTarget == null) {
            var rule = StrategyGearLock.match(boss, method);
            if (rule.isPresent()) {
                strategy = StrategyGearLock.assess(rule.get(), evidence.combined(), names);
                if (!strategy.complete())
                    return fail(boss, method, tier, style, null, null, evidenceLine, Map.of(), Map.of(),
                        "Strategy lock: missing " + strategy.missingText(), checks);
            }
        }

        // TPT-BGS-W04: an unavailable carried container is UNKNOWN, never "nothing worn". Say so on the plan.
        if (!evidence.carriedObserved())
            checks.add("Worn/inventory: not included in this plan (" + (evidence.historicalArchive()
                ? "historical bank memory only" : "not reported by the client") + "); items you are wearing or carrying may be missing");
        CombatClass cls = combatClass(style, profile);
        if (cls == null)
            return fail(boss, method, tier, style, null, null, evidenceLine, Map.of(), Map.of(),
                "Feral Gear Lab cannot determine a combat class for \"" + method + "\" (" + style + ")", checks);
        if (!Set.of("Melee","Ranged","Magic").contains(style))
            checks.add("Method: " + style + " method; Feral Gear Lab plans the worn " + cls.getDisplayName()
                + " set only, inventory switches come from the Wiki plan");
        String explicitKing = DagannothKingEngineMethods.target(boss, method);
        String target = phaseTarget != null ? phaseTarget : explicitKing != null ? explicitKing : target(boss, cls);
        if (target == null || !TptOptimizerBridge.hasMonster(target))
            return fail(boss, method, tier, style, cls, target, evidenceLine, Map.of(), Map.of(),
                "Feral Gear Lab has no target data for " + boss, checks);
        List<String> notes = new ArrayList<>();
        if (!target.equalsIgnoreCase(boss))
            notes.add("Feral Gear Lab optimised against \"" + target + "\"; other phases or NPCs of " + boss + " are not modelled");

        // Trusted stock only: every observed positive quantity, minus C04's never-usable variants and items whose
        // KNOWN wear level or quest gate is unmet (unknown requirements stay in and become checks later).
        Map<Integer,Integer> trusted = new TreeMap<>();
        Map<Integer,String> excluded = new TreeMap<>();
        for (var e : new TreeMap<>(evidence.combined()).entrySet()) {
            int id = e.getKey(), qty = e.getValue() == null ? 0 : e.getValue();
            if (id <= 0 || qty <= 0) continue;
            String name = names.get(id);
            if (name == null) {
                // No RuneLite name for this id: use the catalogue's own name for exactly this id, if it has one.
                GearItem own = TptOptimizerBridge.catalogItem(id);
                if (own != null && own.getId() == id) name = own.getName();
            }
            if (BossRegistry.wilderness(boss) && id == 33716) {
                excluded.put(id,"Blisterwood stake is reserved for vampyre methods");
                continue;
            }
            if (neverUsable(id)) { excluded.put(id, "C04 never-usable variant (LMS/PvP copy)"); continue; }
            if (gg.feral.burrow.gearlab.OwnershipRules.unusableWithoutCharges(id)) {
                excluded.put(id, "unusable state: no charges"); continue;
            }
            if (OwnedGearStats.unusableName(name) || unusableState(name)) { excluded.put(id, "unusable state: " + name); continue; }
            var req = BestBankPlanner.requirement(id, id, ctx);
            if (req.status() == BestBankPlanner.GearStatus.LEVEL_UNMET || req.status() == BestBankPlanner.GearStatus.QUEST_UNMET) {
                excluded.put(id, req.text()); continue;
            }
            if(!phaseSpells.isEmpty()) {
                GearItem own=TptOptimizerBridge.catalogItem(id);
                if(own!=null && own.getSlot()==Slot.WEAPON && TptOptimizerBridge.gameData().getSpells().stream()
                    .noneMatch(spell->phaseSpells.contains(spell.getLowerName()) && spell.castableWith(own.getCombatId()))) {
                    excluded.put(id,"Does not cast the required phase spell");continue;
                }
            }
            var ammoLock=phaseLocks.get(Slot.AMMO);
            if(cls==CombatClass.RANGED && ammoLock!=null && ammoLock.getKind()==SlotLock.Kind.ITEM) {
                GearItem own=TptOptimizerBridge.catalogItem(id);
                GearItem ammo=TptOptimizerBridge.catalogItem(ammoLock.getItemId());
                if(own!=null && own.getSlot()==Slot.WEAPON && (own.getAmmunition()==null ||
                    !own.getAmmunition().contains(ammo==null?ammoLock.getItemId():ammo.getCombatId()))) {
                    excluded.put(id,"Incompatible with the required phase ammunition");continue;
                }
            }
            trusted.put(id, qty);
        }

        var request = new TptOptimizerBridge.Request();
        request.monster = target;
        request.combatClass = cls;
        request.attack = ctx.levelOf("Attack"); request.strength = ctx.levelOf("Strength");
        request.defence = ctx.levelOf("Defence"); request.ranged = ctx.levelOf("Ranged");
        request.magic = ctx.levelOf("Magic"); request.prayer = ctx.levelOf("Prayer");
        request.hitpoints = ctx.levelOf("Hitpoints"); request.slayer = ctx.levelOf("Slayer");
        request.mining = ctx.levelOf("Mining");
        // The observed WORLD controls members gear, not a boss's F2P availability.
        request.membersItems = ctx.membersEquipmentAllowedFor(boss);
        if (!request.membersItems) notes.add(ctx.worldAccess() == gg.feral.burrow.pathfinder.SuggestionEngine.WorldAccess.FREE
            ? "Free-to-play world: members-only equipment is not usable"
            : "World type not observed: members-only equipment not assumed for this F2P boss");
        AttackType applied = cls == CombatClass.MELEE && attackType != null && attackType.meleeSubtype() ? attackType : null;
        if (applied != null) {
            request.attackTypes = EnumSet.of(gg.feral.burrow.gearlab.calc.AttackStyle.Type.valueOf(applied.name()));
            notes.add("Attack type: " + applied.label + " only (Best Gear Setup style); other melee types not searched");
        }
        Map<Integer,Long> holdings = new TreeMap<>();
        trusted.forEach((id, q) -> holdings.put(id, (long) q));
        request.holdings = holdings;
        request.onSlayerTask = BossTaskMatrix.coverage(boss, task) == BossTaskMatrix.Coverage.COVERED;
        // Fill empty worn slots with defence gear at the same DPS as the primary selection. BIB-003 (owner decision
        // 2026-11-30, no scoring weights approved): Balanced keeps the DPS selection's damage exactly and fills every slot
        // where defence against the target's own attacks costs no DPS; Defensive takes that defence in every armour slot
        // and keeps a weapon that deals damage. Neither weighs damage against defence: BalancedEstimate's equal-weight
        // trade is a methodology proposal only and is not applied (request.balancedProtection stays null).
        boolean balanced = focus == OwnedGearStats.Focus.BALANCED, defensive = focus == OwnedGearStats.Focus.DEFENSIVE;
        request.fillMode = balanced ? FillMode.BALANCED : defensive ? FillMode.DEFENSIVE : FillMode.DEFENCE_EMPTY_ARMOUR;
        if (balanced) notes.add(BALANCED_NOTE);
        if (defensive) notes.add(DEFENSIVE_NOTE);
        request.thrall = assumptions.thrall();
        request.markOfDarkness = assumptions.markOfDarkness();
        request.killSpecials = assumptions.killSpecials();
        request.prayerUnlocks = assumptions.prayerUnlocks();
        request.kandarinDiary = Boolean.TRUE.equals(assumptions.kandarinHardDiary());
        request.kourendEliteDiary = Boolean.TRUE.equals(assumptions.kourendEliteDiary());
        // TPT-BGS-W06: the player's own Best Gear Setup settings, when it is installed.
        request.reference = assumptions.bestGearSetupSettings() == null ? null
            : new gg.feral.burrow.gearlab.ReferenceSettings(assumptions.bestGearSetupSettings());
        request.karuulmDungeon = KARUULM.contains(boss);
        // Encounter protection (C04 SlotCriticality.protectedItem: mechanic items, dragonfire shields where dragonfire
        // exists, the recommended Tortugan shield) is passed to the optimizer as its own slot lock when the Wiki item
        // is held. The optimizer then plans everything else around it. Unheld protection stays a planner blocker.
        Map<Slot,SlotLock> locks = new EnumMap<>(Slot.class);
        Map<String,String> lockTrace = new TreeMap<>();
        for (int i = 0; i < 11; i++) {
            if (i == SlotCriticality.AMMO || i == SlotCriticality.WEAPON) continue;
            Item planned = profile.gear().get(i);
            if (planned == null || planned.id() <= 0 || !SlotCriticality.protectedItem(boss, i, planned)) continue;
            GearItem entry = TptOptimizerBridge.catalogItem(planned.id());
            boolean held = trusted.getOrDefault(planned.id(), 0) > 0 || (entry != null && (trusted.getOrDefault(entry.getId(), 0) > 0
                || (entry.getVariants() != null && entry.getVariants().stream().anyMatch(v -> trusted.getOrDefault(v, 0) > 0))));
            if (entry == null) { lockTrace.put(SLOT_NAMES[i], planned.name() + ": not in Feral Gear Lab catalogue, not locked");
                checks.add(SLOT_NAMES[i] + ": " + planned.name() + " is encounter protection Feral Gear Lab cannot model; confirm it is worn"); continue; }
            if (i == SlotCriticality.SHIELD && SlotCriticality.blocking(boss, i, planned)) {
                // OUTFITTER-SWEEP-02 L4 (KBD live: Unholy book worn, required anti-dragon shield "not in the final setup"):
                // any owned dragonfire protection satisfies the encounter, not only the Wiki's exact item.
                // Owner sweep 2026-11-22: also when the Wiki's anti-dragon shield IS held, lock the best trusted
                // dragonfire protection (Dragonfire shield / ward first). Wilderness kits pass a risk-filtered
                // holdings map, so a kit that may not risk the Dragonfire shield still keeps the anti-dragon shield.
                GearItem alt = ownedDragonfireShield(trusted, style);
                if (alt != null) { entry = alt; held = true; }
                else if (!held) checks.add("Shield: " + planned.name() + " is required dragonfire protection and none is in the searched bank"
                    + " (anti-dragon shield: free from Duke Horacio; or a Dragonfire shield / ward)");
            }
            if (!held) { lockTrace.put(SLOT_NAMES[i], planned.name() + ": not held, not locked"); continue; }
            locks.put(Slot.values()[i], SlotLock.item(entry.getId()));
            lockTrace.put(SLOT_NAMES[i], planned.name() + " (" + entry.getId() + ")");
        }
        if ("Shellbane gryphon".equals(boss) && !locks.containsKey(Slot.values()[1])) {
            // OUTFITTER-SWEEP-02 L5: an owned Tortugan shield is the encounter's recommended protection.
            for (var e : trusted.entrySet()) {
                GearItem g = e.getValue() > 0 ? TptOptimizerBridge.catalogItem(e.getKey()) : null;
                if (g == null || !g.getName().toLowerCase(Locale.ROOT).contains("tortugan shield")) continue;
                locks.put(Slot.values()[1], SlotLock.item(g.getId()));
                lockTrace.put(SLOT_NAMES[1], g.getName() + " (" + g.getId() + ", Shellbane protection)");
                break;
            }
        }
        if (strategy != null) strategy.locks().forEach((slot, lock) -> {
            locks.put(slot, lock);
            lockTrace.put(SLOT_NAMES[slot.ordinal()], "Strategy lock: " + lock);
        });
        phaseLocks.forEach((slot,lock)-> {
            locks.put(slot,lock);lockTrace.put(SLOT_NAMES[slot.ordinal()],"Phase constraint: "+lock);
        });
        request.phaseSpells=phaseSpells;
        request.locks = locks;
        Item plannedAmmo = profile.gear().get(3);
        int ammoFloor = BossSupplyBudget.MIN_ATTACKS;
        // The owner's policy floor is the only stock filter. The Wiki trip quantity is a packing target, never a
        // candidate filter: requiring it let a weaker weapon with a larger stack displace a stronger one that
        // meets the floor (Zulrah: 1,000 Rune knives over a Scorching bow with 250-499 arrows).
        int tripAmmo = plannedAmmo == null ? 0 : plannedAmmo.amount();
        request.ammoCount = cls == CombatClass.RANGED ? ammoFloor : 0;
        if (request.ammoCount > 0) {
            // The engine groups variants. A single worn stack must meet the floor on its own.
            var stocked = new TreeMap<>(holdings);
            stocked.entrySet().removeIf(item -> item.getValue() < ammoFloor
                && WeaponRules.consumedPerAttack(TptOptimizerBridge.catalogEntryFor(item.getKey())));
            request.holdings = stocked;
        }
        Map<String,String> levelsUsed = new TreeMap<>();
        List<String> assumed = new ArrayList<>();
        for (String s : List.of("Attack","Strength","Defence","Ranged","Magic","Prayer","Hitpoints","Slayer")) {
            Integer v = ctx.levelOf(s);
            levelsUsed.put(s, v == null ? "99 (not observed, assumed)" : String.valueOf(v));
            if (v == null) assumed.add(s);
        }
        if (!assumed.isEmpty())
            checks.add("Levels: " + String.join(", ", assumed) + " not observed; Feral Gear Lab assumed 99, so wear levels are unverified");
        if (task.state == SlayerTask.State.ACTIVE && BossTaskMatrix.coverage(boss, task) == BossTaskMatrix.Coverage.UNCONFIRMED)
            checks.add("Slayer: task coverage for " + boss + " is unconfirmed; planned as off task");

        TptOptimizerBridge.Outcome out = optimizeCurrent(request);
        if (out.result == null && request.ammoCount > 0) {
            // Keep a short kit visible for diagnosis. The planner blocks it as a recommendation.
            request.ammoCount = 0;
            request.holdings = holdings;
            out = optimizeCurrent(request);
        }
        if (out.result == null && request.karuulmDungeon && assumptions.kourendEliteDiary() == null) {
            // The optimizer requires Karuulm boots unless the elite Kourend & Kebos diary is done. Only when the diary
            // was NOT observed: same optimizer, diary assumed; the planner keeps C04's Karuulm heat check, so never READY.
            request.kourendEliteDiary = true;
            out = optimizeCurrent(request);
            if (out.result != null)
                checks.add("Boots: no Karuulm-safe boots held; Feral Gear Lab planned as if the elite Kourend & Kebos diary is done (not observed)");
        }
        if (phaseTarget == null && cls == CombatClass.MAGIC && out.result != null) {
            var initial = out.result.getLoadout();
            if (initial.getSpell() != null && !spellBudgetMet(initial, trusted)) {
                // Cheaper autocasts must be checked per owned weapon: elemental staves can
                // cover different rune deficits. A spell list based only on the first weapon
                // can hide a stronger, affordable setup on another owned staff.
                var affordable = new TreeSet<String>();
                var weapon = initial.getWeapon();
                var shield = initial.get(Slot.SHIELD);
                for (var spell : TptOptimizerBridge.gameData().getSpells()) {
                    String name = spell.getLowerName();
                    if (weapon != null && spell.castableWith(weapon.getCombatId())
                        && (phaseSpells.isEmpty() || phaseSpells.contains(name))
                        && BossSupplyBudget.coversSpell(name, weapon.getName(), shield == null ? null : shield.getName(), trusted))
                        affordable.add(name);
                }
                if (!affordable.isEmpty()) {
                    request.phaseSpells = affordable;
                    var stocked = optimizeCurrent(request);
                    if (stocked.result != null && spellBudgetMet(stocked.result.getLoadout(), trusted)) {
                        out = stocked;
                        notes.add("Spell fallback: a lower-cost setup meets the " + BossSupplyBudget.MIN_ATTACKS + "-cast stock floor.");
                    }
                }
                out = affordableMagicAlternatives(request, out, initial, trusted, phaseSpells);
                // 2) Still unmet: do not leave a rune-hungry staff labelled Best in Bank when an owned
                // powered staff (trident, sang, etc.) can fight without that rune budget. Same pattern as
                // HybridBankPlanner's Zulrah magic powered-staff alternative, applied to single-target BiB.
                if (out.result != null && out.result.getLoadout().getSpell() != null
                    && !spellBudgetMet(out.result.getLoadout(), trusted)) {
                    Map<Integer,Long> poweredHoldings = new TreeMap<>();
                    boolean removedSpellWeapon = false, hasPowered = false;
                    for (var e : holdings.entrySet()) {
                        GearItem item = TptOptimizerBridge.catalogEntryFor(e.getKey());
                        if (item != null && item.getSlot() == Slot.WEAPON) {
                            if (WeaponRules.isPoweredStaff(item)) {
                                hasPowered = true;
                                poweredHoldings.put(e.getKey(), e.getValue());
                            } else {
                                removedSpellWeapon = true;
                            }
                        } else {
                            poweredHoldings.put(e.getKey(), e.getValue());
                        }
                    }
                    if (hasPowered && removedSpellWeapon) {
                        Set<String> savedSpells = request.phaseSpells;
                        Map<Integer,Long> savedHoldings = request.holdings;
                        request.phaseSpells = Set.of();
                        request.holdings = poweredHoldings;
                        var powered = optimizeCurrent(request);
                        if (powered.result != null && spellBudgetMet(powered.result.getLoadout(), trusted)) {
                            out = powered;
                            notes.add("Powered-staff fallback: owned runes cannot cover the autocast setup; using a powered staff instead");
                        } else {
                            request.phaseSpells = savedSpells;
                            request.holdings = savedHoldings;
                        }
                    }
                }
            }
        }
        String prayerLine = out.prayers == null ? "" : out.prayers.toString();
        if (out.result == null)
            return trace(new Selection(false, out.failure, cls, target, null, checks, "Feral Gear Lab: " + out.failure,
                new Trace(boss, method, tier, style, cls.name(), target, evidenceLine, trusted, excluded, levelsUsed, prayerLine,
                    out.boostedLevels, request.onSlayerTask, request.fillMode.name(), lockTrace, TptOptimizerBridge.ENGINE, List.of(), List.of(), "", out.failure, out.replay)));
        notes.add("Combat assumptions: " + out.assumptions);
        var special = out.result.getSpecial();
        if (special != null && special.getWeapon() != null) {
            if (special.isSwitch(out.result.getLoadout()) && special.getOrdinary() != null)
                notes.add(String.format(Locale.ROOT, "Special attack (conditional): with a %s switch packed, about %.2f DPS;"
                    + " the shown %.2f DPS is the worn setup's own attacks, because the plan does not pack that switch",
                    special.getWeapon().getName(), out.result.getDps().getDps(), special.getOrdinary().getDps()));
            else
                notes.add("Special attack: the DPS includes " + special.getWeapon().getName() + " specials from the worn weapon");
        }
        if (out.result.getThrall() != null)
            checks.add("Thrall: the DPS includes a " + out.result.getThrall().getDisplayName()
                + " (assumed Arceuus spellbook and A Kingdom Divided; not observed)");

        SetupResult res = out.result;
        Loadout l = res.getLoadout();
        EncounterAmmoSwitch ammoSwitch = phaseTarget == null
            ? EncounterAmmoSwitch.select(boss, assumptions.switchLimit(boss), request, out, trusted) : null;
        if (ammoSwitch != null) {
            l = l.copy();
            l.set(Slot.AMMO, ammoSwitch.starting);
        }
        if (request.ammoCount > 0)
            notes.addAll(ammoRejections(trusted, names, ammoFloor, l.getWeapon() == null ? -1 : l.getWeapon().getId()));
        Map<Integer,Integer> remaining = new HashMap<>(trusted);
        List<Pick> worn = new ArrayList<>(11);
        List<String> catalogue = new ArrayList<>(), physical = new ArrayList<>();
        Slot[] slots = Slot.values();
        for (int i = 0; i < 11; i++) {
            GearItem gi = l.get(slots[i]);
            if (gi == null) { worn.add(null); catalogue.add(SLOT_NAMES[i] + "=-"); physical.add(SLOT_NAMES[i] + "=-"); continue; }
            Item planned = profile.gear().get(i);
            int id = resolvePhysical(gi, planned, remaining,
                request.ammoCount > 0 && WeaponRules.consumedPerAttack(gi) ? ammoFloor : 1);
            if (id <= 0) {
                // The optimizer counted an equivalent the observed stock cannot supply: never fabricate it.
                worn.add(null);
                checks.add(SLOT_NAMES[i] + ": Feral Gear Lab chose " + gi.getName() + " but no matching observed item id remained; slot left empty");
                catalogue.add(SLOT_NAMES[i] + "=" + gi.getId() + " " + gi.getName()); physical.add(SLOT_NAMES[i] + "=unresolved");
                continue;
            }
            boolean exact = id == gi.getId() || (gi.getVariants() != null && gi.getVariants().contains(id));
            if (!exact) checks.add(SLOT_NAMES[i] + ": " + nameOf(id, gi, planned, names) + " counted by Feral Gear Lab as its charged/reviewed state; confirm it is usable");
            int held = remaining.getOrDefault(id, 0);
            if (request.ammoCount > 0 && tripAmmo > ammoFloor && held < tripAmmo && WeaponRules.consumedPerAttack(gi))
                checks.add("Ammo: " + held + " " + nameOf(id, gi, planned, names) + " observed, below the Wiki trip quantity of "
                    + tripAmmo + "; meets the " + ammoFloor + " minimum");
            // Ammunition takes the Wiki trip quantity (or the whole observed stack when the plan names none).
            // TPT-AUDIT-W09: a thrown weapon (knives, darts, thrownaxes, chinchompas) is a stack; take all of it.
            int qty = i == 3 ? qtyFor(held, planned, cls == CombatClass.RANGED && WeaponRules.consumedPerAttack(gi))
                : i == 4 && (thrownWeapon(gi.getName()) || WeaponRules.consumedPerAttack(gi)) ? Math.max(1, held) : 1;
            if (held - qty > 0) remaining.put(id, held - qty); else remaining.remove(id);
            String name = nameOf(id, gi, planned, names);
            worn.add(new Pick(id, name, qty, gi.getId(), gi.getName(), exact));
            catalogue.add(SLOT_NAMES[i] + "=" + gi.getId() + " " + gi.getName());
            physical.add(SLOT_NAMES[i] + "=" + id + " " + name + (qty > 1 ? " x" + qty : ""));
        }
        if (l.getLoadedAmmo() != null)
            checks.add("Weapon: Feral Gear Lab assumes " + l.getLoadedAmmo().getName() + " loaded in " + (l.getWeapon() == null ? "the weapon" : l.getWeapon().getName()));
        if (l.getSpell() != null)
            checks.add("Spell: Feral Gear Lab assumes autocasting " + l.getSpell().getName() + "; confirm spellbook, unlock and runes");
        var shown = ammoSwitch == null ? CombatResult.shownDps(res)
            : gg.feral.burrow.gearlab.calc.DpsCalculator.calculate(l, out.combatContext());
        String dps = String.format(Locale.ROOT, "%.2f DPS, max hit %d, %s", shown.getDps(), shown.getMaxHit(),
            res.getAttackType() == null ? "" : res.getAttackType().name().toLowerCase(Locale.ROOT));
        if (ammoSwitch == null) notes.add(CombatResult.of(res, target).line());
        String summary = "Feral Gear Lab: " + cls.getDisplayName() + " vs " + target + " · " + dps;
        Selection selection = new Selection(true, null, cls, target, Collections.unmodifiableList(worn), checks, summary,
            new Trace(boss, method, tier, style, cls.name(), target, evidenceLine, trusted, excluded, levelsUsed, prayerLine,
                out.boostedLevels, request.onSlayerTask, request.fillMode.name(), lockTrace, TptOptimizerBridge.ENGINE, catalogue, physical, dps, null, out.replay),
            List.copyOf(notes), l.getSpell()==null?null:l.getSpell().getName(),shown.getDps());
        selection.ammoSwitch = ammoSwitch;
        REQUESTS.put(selection, request);
        return trace(selection);
    }

    /** Weak identity keys tie each request to the lifetime of its own selection, including equivalent selections. */
    private static final Map<Selection,TptOptimizerBridge.Request> REQUESTS =
        CacheBuilder.newBuilder().weakKeys().<Selection,TptOptimizerBridge.Request>build().asMap();

    /**
     * One compact line naming the selected weapon and the next best owned weapon under the same locks, levels, target
     * and stock floor, from one extra Feral Gear Lab run with the selected weapon removed. Call it for a final
     * selection only. Returns null when the weapon was fixed by a phase lock or the selection is not explainable.
     */
    public static String weaponChoiceLine(Selection sel) {
        Memo memo = ACTIVE_MEMO.get();
        java.util.function.BooleanSupplier guard=MEMO_VALID.get();
        TptOptimizerBridge.Request source = sel == null ? null : REQUESTS.get(sel);
        checkCurrent();
        if (memo == null || source == null) return weaponChoiceLineUncached(sel);
        long started;
        synchronized (memo) {
            if (memo.alternatives.containsKey(source)) return memo.alternatives.get(source);
            started = memo.epoch;
        }
        String line = weaponChoiceLineUncached(sel);
        synchronized (memo) {
            if (started == memo.epoch && (guard==null || guard.getAsBoolean())) {
                memo.alternatives.put(source,line);
                while (memo.alternatives.size() > Memo.LIMIT)
                    memo.alternatives.remove(memo.alternatives.keySet().iterator().next());
            }
        }
        return line;
    }
    private static String weaponChoiceLineUncached(Selection sel) {
        if (sel == null || !sel.ok() || sel.at(4) == null) return null;
        TptOptimizerBridge.Request request = REQUESTS.get(sel);
        if (request == null || (request.locks != null && request.locks.containsKey(Slot.WEAPON))) return null;
        int chosen = sel.at(4).catalogueId();
        String picked = String.format(Locale.ROOT, "Selected: %s, %.2f DPS", sel.at(4).name(), sel.damagePerSecond());
        TptOptimizerBridge.Outcome next;
        synchronized (request) {
            Map<Integer,Long> original = request.holdings;
            Map<Integer,Long> without = new TreeMap<>();
            for (var e : original.entrySet()) {
                GearItem g = TptOptimizerBridge.catalogEntryFor(e.getKey());
                if (g == null || g.getId() != chosen) without.put(e.getKey(), e.getValue());
            }
            request.holdings = without;
            try { next = optimizeCurrent(request); }
            catch (CancellationException obsolete) { throw obsolete; }
            catch (RuntimeException e) { return null; }
            finally { request.holdings = original; }
        }
        if (next == null || next.result == null || next.result.getLoadout().getWeapon() == null)
            return picked + " · no other usable owned " + sel.combatClass().getDisplayName() + " weapon";
        double other = CombatResult.shownDps(next.result).getDps();
        String name = next.result.getLoadout().getWeapon().getName();
        if (name != null && !name.isEmpty()) name = Character.toUpperCase(name.charAt(0)) + name.substring(1);
        return other > sel.damagePerSecond() + 0.005
            ? String.format(Locale.ROOT, "%s in the whole-loadout plan · %s alone would be %.2f DPS in this phase", picked, name, other)
            : String.format(Locale.ROOT, "%s · next owned: %s, %.2f DPS", picked, name, other);
    }

    private static boolean spellBudgetMet(Loadout loadout, Map<Integer,Integer> stock) {
        if (loadout.getSpell() == null) return true;
        var weapon = loadout.getWeapon();
        var shield = loadout.get(Slot.SHIELD);
        return BossSupplyBudget.coversSpell(loadout.getSpell().getLowerName(), weapon == null ? null : weapon.getName(),
            shield == null ? null : shield.getName(), stock);
    }

    /** Constrained searches by the same FGL engine; no separate equipment scorer or unowned candidates. */
    private static TptOptimizerBridge.Outcome affordableMagicAlternatives(TptOptimizerBridge.Request request,
            TptOptimizerBridge.Outcome current, Loadout initial, Map<Integer,Integer> stock, Set<String> phaseSpells) {
        var savedLocks = request.locks;
        var savedSpells = request.phaseSpells;
        var requiredWeapon = savedLocks.get(Slot.WEAPON);
        if (requiredWeapon == null && request.reference != null)
            requiredWeapon = request.reference.locks().get(Slot.WEAPON);
        TptOptimizerBridge.Outcome best = current.result != null && spellBudgetMet(current.result.getLoadout(), stock)
            ? current : null;
        var shield = initial.get(Slot.SHIELD);
        Set<Integer> searched = new HashSet<>();
        try {
            for (int id : new TreeSet<>(request.holdings.keySet())) {
                var weapon = TptOptimizerBridge.catalogEntryFor(id);
                if (weapon == null || weapon.getSlot() != Slot.WEAPON || !WeaponRules.supports(weapon, CombatClass.MAGIC)
                    || !searched.add(weapon.getId())) continue;
                if (requiredWeapon != null && (requiredWeapon.getKind() != SlotLock.Kind.ITEM
                    || TptOptimizerBridge.catalogEntryFor(requiredWeapon.getItemId()) == null
                    || TptOptimizerBridge.catalogEntryFor(requiredWeapon.getItemId()).getId() != weapon.getId())) continue;
                // Powered-staff fallback below retains its existing charge-verification contract.
                if (WeaponRules.isPoweredStaff(weapon)) continue;
                Set<String> affordable = new TreeSet<>();
                for (var spell : TptOptimizerBridge.gameData().getSpells())
                    if (spell.castableWith(weapon.getCombatId())
                        && (phaseSpells.isEmpty() || phaseSpells.contains(spell.getLowerName()))
                        && BossSupplyBudget.coversSpell(spell.getLowerName(), weapon.getName(),
                            shield == null ? null : shield.getName(), stock)) affordable.add(spell.getLowerName());
                if (affordable.isEmpty()) continue;
                var locks = new EnumMap<Slot,SlotLock>(Slot.class);
                locks.putAll(savedLocks);
                locks.put(Slot.WEAPON, SlotLock.item(weapon.getId()));
                request.locks = locks;
                request.phaseSpells = affordable;
                var candidate = optimizeCurrent(request);
                // Recheck the actual optimized offhand; never infer its rune savings from the old set.
                if (candidate.result != null && spellBudgetMet(candidate.result.getLoadout(), stock)
                    && (best == null || candidate.result.getDps().getDps() > best.result.getDps().getDps() + 1e-9)) best = candidate;
            }
        } finally {
            request.locks = savedLocks;
            request.phaseSpells = savedSpells;
        }
        return best == null ? current : best;
    }

    /**
     * Compact reasons for owned Ranged weapons the stock floor removed from the search, strongest stated first by
     * catalogue Ranged attack bonus. At most two lines: the sidebar shows these beside the selected setup.
     */
    /** OUTFITTER-SWEEP-02 L4: an owned, witnessed dragonfire shield (Ranged prefers the ward), or null. */
    static GearItem ownedDragonfireShield(Map<Integer,Integer> trusted, String style) {
        GearItem best = null; int bestRank = Integer.MAX_VALUE;
        List<String> order = "Ranged".equals(style) ? List.of("dragonfire ward", "dragonfire shield", "anti-dragon shield")
            : "Magic".equals(style) ? List.of("ancient wyvern shield", "dragonfire ward", "dragonfire shield", "anti-dragon shield")
            : List.of("dragonfire shield", "dragonfire ward", "anti-dragon shield");
        for (var e : trusted.entrySet()) {
            if (e.getValue() <= 0) continue;
            GearItem g = TptOptimizerBridge.catalogItem(e.getKey());
            if (g == null) continue;
            var it = new Item(g.getId(), g.getName(), 1);
            String n = g.getName().toLowerCase(Locale.ROOT);
            if (!SlotCriticality.witnessedDragonfireShield(it) && !n.contains("ancient wyvern shield")) continue;
            int rank = order.size();
            for (int k = 0; k < order.size(); k++) if (n.contains(order.get(k))) { rank = k; break; }
            if (rank < bestRank) { best = g; bestRank = rank; }
        }
        return best;
    }
    static List<String> ammoRejections(Map<Integer,Integer> trusted, Map<Integer,String> names, int floor, int selectedWeapon) {
        List<GearItem> ammo = new ArrayList<>();
        Map<Integer,Integer> ammoHeld = new HashMap<>();
        for (var e : trusted.entrySet()) {
            GearItem g = TptOptimizerBridge.catalogEntryFor(e.getKey());
            if (g != null && g.getSlot() == Slot.AMMO) { ammo.add(g); ammoHeld.merge(g.getCombatId(), e.getValue(), Math::max); }
        }
        Map<String,int[]> rejected = new TreeMap<>(); // line -> {ranged attack bonus}
        Set<Integer> seen = new HashSet<>();
        for (var e : trusted.entrySet()) {
            GearItem w = TptOptimizerBridge.catalogEntryFor(e.getKey());
            if (w == null || w.getSlot() != Slot.WEAPON || w.getId() == selectedWeapon || !seen.add(w.getId())
                || !WeaponRules.supports(w, CombatClass.RANGED)) continue;
            String name = nameOf(e.getKey(), w, null, names);
            if (WeaponRules.consumedPerAttack(w)) {
                if (e.getValue() < floor)
                    rejected.put("Weapon unavailable: " + name + " x" + e.getValue() + " is below the " + floor + " minimum", new int[]{w.getRangedBonus()});
                continue;
            }
            if (!TptOptimizerBridge.firesAmmoSlot(w.getId()) || w.getAmmunition() == null || w.getAmmunition().isEmpty()) continue;
            int best = 0; boolean any = false;
            for (int id : w.getAmmunition()) { Integer q = ammoHeld.get(id); if (q != null) { any = true; best = Math.max(best, q); } }
            if (best < floor)
                rejected.put("Weapon unavailable: " + name + (any ? ", largest usable ammunition stack " + best + " is below the " + floor + " minimum"
                    : ", no compatible ammunition observed"), new int[]{w.getRangedBonus()});
        }
        List<String> lines = new ArrayList<>(rejected.keySet());
        lines.sort((x, y) -> rejected.get(y)[0] - rejected.get(x)[0]);
        return lines.size() > 2 ? List.copyOf(lines.subList(0, 2)) : lines;
    }

    private static int qtyFor(int held, Item planned, boolean combatAmmo) {
        int need = planned != null && planned.amount() > 0 ? planned.amount() : held;
        if (combatAmmo) need = Math.max(need, BossSupplyBudget.MIN_ATTACKS);
        return Math.max(1, Math.min(held, need));
    }

    /** Observed id for a chosen catalogue entry: the Wiki item if it is that entry, then the entry id, then its folded ids, then reviewed equivalents. */
    private static int resolvePhysical(GearItem gi, Item planned, Map<Integer,Integer> remaining, int minimum) {
        List<Integer> order = new ArrayList<>();
        Set<Integer> entry = new LinkedHashSet<>();
        entry.add(gi.getId());
        if (gi.getVariants() != null) entry.addAll(gi.getVariants());
        if (planned != null && entry.contains(planned.id())) order.add(planned.id());
        order.addAll(entry);
        for (int id : order) if (remaining.getOrDefault(id, 0) >= minimum) return id;
        for (int id : new TreeSet<>(remaining.keySet()))
            if (remaining.get(id) >= minimum && entry.stream().anyMatch(e -> OwnershipRules.equivalent(id, e))) return id;
        return -1;
    }

    /** RuneLite's observed name, else the Wiki plan's name for the same id, else the catalogue name in sentence case. */
    private static String nameOf(int id, GearItem gi, Item planned, Map<Integer,String> names) {
        String n = names.get(id);
        if (n != null) return n;
        if (planned != null && planned.id() == id && planned.name() != null) return planned.name();
        String c = gi.getName();
        return c == null || c.isEmpty() ? "Item " + id : Character.toUpperCase(c.charAt(0)) + c.substring(1);
    }
    /** Ids the trust filter removed, with the reason (for the planner's owned-but-unusable display). */
    public static String exclusion(Selection s, int id) {
        return s == null || s.trace() == null ? null : s.trace().excluded().get(id);
    }

    /** Explicit unusable states however RuneLite spells them ("Uncharged trident", "... (broken)", "inactive"). */
    static boolean unusableState(String name) {
        if (name == null) return false;
        String n = name.toLowerCase(Locale.ROOT);
        return n.matches(".*\\b(uncharged|broken|inactive)\\b.*");
    }

    /** Same never-usable ids C04's owned-stat rules refuse (ItemVariantPolicy), except the plain berserker ring. */
    private static boolean neverUsable(int id) {
        for (int x : ItemVariantPolicy.RING_NEVER) if (x == id && id != 6737) return true;
        for (int x : ItemVariantPolicy.GLORY_NEVER) if (x == id) return true;
        return false;
    }

    /** Pure style mapping, or for Hybrid/other methods the class the Wiki plan's worn weapon is used with. */
    static CombatClass combatClass(String style, Profile profile) {
        if ("Melee".equals(style)) return CombatClass.MELEE;
        if ("Ranged".equals(style)) return CombatClass.RANGED;
        if ("Magic".equals(style)) return CombatClass.MAGIC;
        Item weapon = profile.gear().get(4);
        if (weapon == null || weapon.id() <= 0) return null;
        List<CombatClass> classes = TptOptimizerBridge.weaponClasses(weapon.id());
        return classes.size() == 1 ? classes.get(0) : null;
    }

    /** TPT-AUDIT-W09: weapons that are worn as a stack and used up. */
    static boolean thrownWeapon(String name) {
        if (name == null) return false;
        String n = name.toLowerCase(Locale.ROOT);
        return n.endsWith(" knife") || n.endsWith(" knife(p)") || n.endsWith(" knife(p+)") || n.endsWith(" knife(p++)")
            || n.endsWith(" dart") || n.contains(" dart(p") || n.contains("thrownaxe") || n.contains("chinchompa")
            || n.startsWith("toktz-xil-ul") || n.equals("holy water");
    }

    /** How Balanced is labelled wherever it is shown: a gear-bonus proxy, never a survival or supply prediction. */
    public static final String BALANCED_NOTE = "Balanced: the same damage as DPS, then the most defence against this boss's own attacks "
        + "wherever an item adds no damage. No damage is traded for defence (no scoring weights are approved). Not counted: healing, "
        + "ammunition, runes, food, potions, phase-specific protection. Not a survival or supply prediction";
    public static final String DEFENSIVE_NOTE = "Defensive: the most defence against this boss's own attacks in every armour slot, with "
        + "a weapon that still damages it; damage can be lower than DPS. Equipment bonuses only: healing, supplies, prayer drain and "
        + "survival are not modelled";

    public static String target(String boss, CombatClass cls) {
        var m = TARGETS.get(boss);
        if (m == null) return boss.toLowerCase(Locale.ROOT);
        return m.getOrDefault(cls.name(), m.get("*"));
    }

    /** Bundled monster variant for this boss and combat class, or null when the snapshot has none. */
    public static String bundledTarget(String boss, CombatClass cls) {
        if (boss == null || cls == null) return null;
        String name = target(boss, cls);
        return name != null && TptOptimizerBridge.hasMonster(name) ? name : null;
    }

    /** Every TPT Best in Bank boss and the bundled Feral Gear Lab target(s) it maps to (for the C05 report). */
    public static Map<String,String> targetTable(Collection<String> bosses) {
        Map<String,String> out = new TreeMap<>();
        for (String b : bosses) {
            Set<String> ts = new TreeSet<>();
            for (CombatClass c : CombatClass.values()) ts.add(target(b, c));
            StringBuilder sb = new StringBuilder();
            for (String t : ts) sb.append(sb.length() == 0 ? "" : " | ").append(t).append(TptOptimizerBridge.hasMonster(t) ? "" : " [MISSING]");
            out.put(b, sb.toString());
        }
        return out;
    }

    private static Selection fail(String boss, String method, Tier tier, String style, CombatClass cls, String target, String evidence,
                                  Map<Integer,Integer> trusted, Map<Integer,String> excluded, String why, List<String> checks) {
        return trace(new Selection(false, why, cls, target, null, checks, "Feral Gear Lab: " + why,
            new Trace(boss, method, tier, style, cls == null ? null : cls.name(), target, evidence, trusted, excluded, Map.of(), "",
                Map.of(), false, "", Map.of(), TptOptimizerBridge.ENGINE, List.of(), List.of(), "", why)));
    }

    private static Selection trace(Selection s) {
        Consumer<Trace> sink = auditSink;
        if (sink != null) sink.accept(s.trace());
        return s;
    }
}
