package gg.feral.burrow.core;

import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.Consumer;

/** Small bounded, single-thread, low-priority planner. NEVER calls RuneLite APIs.
 * One supported profile every 250ms; stops preloading whenever Outfitter is visible.
 * A selected loadout is computed on demand ahead of background preparation.
 * Each snapshot has a generation fence; previous-account responses cannot publish.
 *
 * <p>Build 19: each prepared entry carries a complete {@link BestBankPlanner.Plan} computed from a
 * coherent {@link BankEvidence}, the observed {@link AccountContext} and {@link ItemFacts}. A new
 * snapshot, context change, stale mark or clear increments the generation and drops the cache. */
public final class BestBankPreloader implements AutoCloseable {
    public static final class Key {
	private final String boss;
	private final String method;
	private final Tier tier;
	public Key(String boss, String method, Tier tier) {
		this.boss = boss;
		this.method = method;
		this.tier = tier;
	}
	public String boss() { return boss; }
	public String method() { return method; }
	public Tier tier() { return tier; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Key)) return false;
		Key o = (Key) other;
		return java.util.Objects.equals(boss, o.boss) && java.util.Objects.equals(method, o.method) && java.util.Objects.equals(tier, o.tier);
	}
	@Override public int hashCode() { return java.util.Objects.hash(boss, method, tier); }
	@Override public String toString() { return "Key[" + "boss=" + boss + ", " + "method=" + method + ", " + "tier=" + tier + "]"; }
}
    public static final class Prepared {
	private final Key key;
	private final long generation;
	private final List<BestBankMatches.Match> matches;
	private final Map<Integer,Integer> positiveOwned;
	private final TierAwareBankResolver.Result tierResult;
	private final BestBankPlanner.Plan plan;
	private final List<BestBankDiagnosis.Finding> diagnosis;
	public Key key() { return key; }
	public long generation() { return generation; }
	public List<BestBankMatches.Match> matches() { return matches; }
	public Map<Integer,Integer> positiveOwned() { return positiveOwned; }
	public TierAwareBankResolver.Result tierResult() { return tierResult; }
	public BestBankPlanner.Plan plan() { return plan; }
	public List<BestBankDiagnosis.Finding> diagnosis() { return diagnosis; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Prepared)) return false;
		Prepared o = (Prepared) other;
		return java.util.Objects.equals(key, o.key) && generation == o.generation && java.util.Objects.equals(matches, o.matches) && java.util.Objects.equals(positiveOwned, o.positiveOwned) && java.util.Objects.equals(tierResult, o.tierResult) && java.util.Objects.equals(plan, o.plan) && java.util.Objects.equals(diagnosis, o.diagnosis);
	}
	@Override public int hashCode() { return java.util.Objects.hash(key, generation, matches, positiveOwned, tierResult, plan, diagnosis); }
	@Override public String toString() { return "Prepared[" + "key=" + key + ", " + "generation=" + generation + ", " + "matches=" + matches + ", " + "positiveOwned=" + positiveOwned + ", " + "tierResult=" + tierResult + ", " + "plan=" + plan + ", " + "diagnosis=" + diagnosis + "]"; }

        public Prepared(Key key, long generation, List<BestBankMatches.Match> matches, Map<Integer,Integer> positiveOwned, TierAwareBankResolver.Result tierResult, BestBankPlanner.Plan plan, List<BestBankDiagnosis.Finding> diagnosis) { diagnosis=diagnosis==null?List.of():List.copyOf(diagnosis);
		this.key = key;
		this.generation = generation;
		this.matches = matches;
		this.positiveOwned = positiveOwned;
		this.tierResult = tierResult;
		this.plan = plan;
		this.diagnosis = diagnosis;
	}
        public Prepared(Key key,long generation,List<BestBankMatches.Match> matches,
                        Map<Integer,Integer> positiveOwned,TierAwareBankResolver.Result tierResult,BestBankPlanner.Plan plan) {
            this(key,generation,matches,positiveOwned,tierResult,plan,List.of());
        }
        public Prepared(Key key,long generation,List<BestBankMatches.Match> matches,
                        Map<Integer,Integer> positiveOwned,TierAwareBankResolver.Result tierResult) {
            this(key,generation,matches,positiveOwned,tierResult,null);
        }
    }
    private final ScheduledExecutorService worker;
    private final List<Key> all;
    private final ConcurrentMap<Key,Prepared> cache=new ConcurrentHashMap<>();
    private final ConcurrentMap<Key,Long> failedProfiles=new ConcurrentHashMap<>();
    public int failedProfileCount() {
        long current=generation.get();
        return (int)failedProfiles.values().stream().filter(stamp->stamp==current).count();
    }
    private final FeralGearLabBestBank.Memo gearMemo=new FeralGearLabBestBank.Memo();
    public long gearCacheHits() { return gearMemo.hits(); }
    public long gearComputations() { return gearMemo.misses(); }
    private final AtomicLong generation=new AtomicLong();
    /**
     * TPT-BGS-W04: changes ONLY when the observed evidence itself changes (a new snapshot, close, stale mark, live
     * carried refresh, clear). Selection inputs (attack type, focus, Slayer task, levels, combat assumptions) bump
     * {@link #generation()} so async plans are fenced, but they are not ownership changes and must not revoke an open
     * bank layout. Use this for Bank Tags lifecycle decisions; use {@link #generation()} for plan freshness.
     */
    private final AtomicLong evidenceGeneration=new AtomicLong();
    /** TPT-BGS-W04: explicit combat inputs shared with the reference. A change re-plans the same evidence. */
    /** TPT-WILD-NATIVE-S3: the Wilderness lift or its capture model changed: re-plan the same evidence. */
    public synchronized long invalidatePlans() {
        if(closed)return generation.get();
        generation.incrementAndGet();cache.clear();cursor=0;
        return generation.get();
    }
    private volatile CombatAssumptions assumptions=CombatAssumptions.DEFAULT;
    public CombatAssumptions assumptions() { return assumptions; }
    public synchronized long setAssumptions(CombatAssumptions next) {
        if(closed || next==null || next.equals(assumptions))return generation.get();
        assumptions=next;
        if(!active)return generation.get();
        generation.incrementAndGet();cache.clear();cursor=0;
        return generation.get();
    }
    public long evidenceGeneration() { return evidenceGeneration.get(); }
    private final AtomicInteger computations=new AtomicInteger();
    private volatile BankEvidence evidence;
    private volatile Map<Integer,String> observedNames=Map.of();
    /** CP-7: RuneLite equipment stats for observed IDs only, and the owner's fill focus. */
    private volatile Map<Integer,OwnedGearStats.Stats> observedStats=Map.of();
    private volatile OwnedGearStats.Focus focus=OwnedGearStats.Focus.DPS;
    /** Step 2: live Slayer task. Cleared with the account; UNKNOWN never grants an on-task bonus. */
    private volatile gg.feral.burrow.bib.SlayerTask slayerTask=gg.feral.burrow.bib.SlayerTask.UNKNOWN;
    public gg.feral.burrow.bib.SlayerTask slayerTask() { return slayerTask; }
    /** Step 2: a changed task re-plans the same evidence. Kill-count changes on the same task do not. */
    public synchronized long updateSlayerTask(gg.feral.burrow.bib.SlayerTask next) {
        if(closed || next==null || next.identity("").equals(slayerTask.identity("")))return generation.get();
        slayerTask=next;
        if(!active)return generation.get();
        generation.incrementAndGet();cache.clear();cursor=0;
        return generation.get();
    }
    public synchronized long observe(BankEvidence observed, AccountContext ctx, ItemFacts itemFacts, Map<Integer,String> names,
                                     Map<Integer,OwnedGearStats.Stats> stats) {
        observedStats=stats==null?Map.of():Map.copyOf(stats);
        return observe(observed,ctx,itemFacts,names);
    }
    public OwnedGearStats.Focus focus() { return focus; }
    /** TPT-PARITY-W02: selected attack type (Best Gear Setup's five buttons). A change re-plans like a mode change. */
    private volatile AttackType attackType=AttackType.ANY_MELEE;
    public AttackType attackType() { return attackType; }
    public synchronized long setAttackType(AttackType next) {
        if(closed || next==null || next==attackType)return generation.get();
        attackType=next;
        if(!active)return generation.get();
        generation.incrementAndGet();cache.clear();cursor=0;
        return generation.get();
    }
    /** CP-7: changing what "best" means re-plans the same evidence.
     *  BIB-001: DPS or Balanced; anything else is normalised to DPS. */
    public synchronized long setFocus(OwnedGearStats.Focus next) {
        if(next!=null)next=OwnedGearStats.Focus.mode(next.name());
        if(closed || next==null || next==focus)return generation.get();
        focus=next;
        if(!active)return generation.get();
        generation.incrementAndGet();cache.clear();cursor=0;
        return generation.get();
    }
    /** R05: same as {@link #observe(BankEvidence,AccountContext,ItemFacts)} plus client item names for diagnosis only. */
    public synchronized long observe(BankEvidence observed, AccountContext ctx, ItemFacts itemFacts, Map<Integer,String> names) {
        observedNames=names==null?Map.of():Map.copyOf(names);
        return observe(observed,ctx,itemFacts);
    }
    private volatile AccountContext context=AccountContext.UNKNOWN;
    private volatile ItemFacts facts=ItemFacts.catalogDerived();
    private volatile boolean active;
    private volatile boolean outfitterVisible;
    private volatile boolean closed;
    private int cursor;
    public BestBankPreloader(List<Key> profileKeys) {
        this(profileKeys, Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t=new Thread(r,"TrashPanda-Bank-Preload");
            t.setDaemon(true);t.setPriority(Thread.MIN_PRIORITY);return t;
        }));
    }

    BestBankPreloader(List<Key> profileKeys, ScheduledExecutorService worker) {
        all = List.copyOf(profileKeys);
        this.worker = worker;
        worker.scheduleWithFixedDelay(this::prepareOne,250,250,TimeUnit.MILLISECONDS);
    }
    public static List<Key> knownProfiles() {
        var out=new ArrayList<Key>();
        for(var boss:BurrowModel.availableBosses()) {
            if(!BossRegistry.bestBankAllowed(boss))continue; // Build 20: never preload Wilderness plans
            for(var method:TieredOutfitterCatalog.methods(boss))
                for(var tier:Tier.values())
                    if(TieredOutfitterCatalog.find(boss,method,tier)!=null &&
                       !StyleMethodPicker.isProvisional(boss,method,tier))
                        out.add(new Key(boss,method,tier));
        }
        return List.copyOf(out);
    }
    /** Legacy intake (single-read fixture evidence). */
    public synchronized long observe(Map<Integer,Integer> positivelyOwned) {
        return observe(positivelyOwned.isEmpty()?null:BankEvidence.fixture(positivelyOwned),context,facts);
    }
    /** Publish immutable client-thread evidence without retaining account names. */
    public synchronized long observe(BankEvidence observed, AccountContext ctx, ItemFacts itemFacts) {
        if(closed)return generation.get();
        generation.incrementAndGet();
        evidenceGeneration.incrementAndGet();
        evidence=observed;
        if(ctx!=null)context=ctx;
        if(itemFacts!=null)facts=itemFacts;
        // BQA-901 BF-04: a coherent read of an EMPTY bank (inventory/worn only) is valid evidence.
        // Only "no observation" (null) keeps the planner inactive; the legacy Map intake still maps {} to null.
        cache.clear();cursor=0;active=observed!=null && observed.planningInput();
        return generation.get();
    }
    /** Levels/quests changed: recompute plans for the same evidence. Returns new generation. */
    public synchronized long updateContext(AccountContext ctx) {
        if(closed || ctx==null || ctx.equals(context))return generation.get();
        context=ctx;
        if(!active)return generation.get();
        generation.incrementAndGet();cache.clear();cursor=0;
        return generation.get();
    }
    /** Current-login pouch resource change: re-plan, without granting or extending bank withdrawal evidence. */
    public synchronized long updateRunePouch(RunePouchEvidence pouch) {
        return updateContext(new AccountContext(context.realLevels(),context.questStates(),pouch,context.spellbook(),context.worldAccess(),context.verifiedGiantAccess()));
    }
    /** Inventory/worn changed after bank close: keep evidence but label it stale. */
    public synchronized long markStale() {
        BankEvidence current=evidence;
        if(closed || current==null || current.stale())return generation.get();
        return observe(current.markStale(),context,facts);
    }
    /**
     * CP-1: inventory/worn changed while the bank is closed and the client gave a complete live read of both.
     * Re-plans on as-of-close bank + live carried gear. Names for newly carried IDs are merged (diagnosis/variants).
     */
    public synchronized long refreshCarried(Map<Integer,Integer> liveInventory, Map<Integer,Integer> liveEquipment,
                                            long now, Map<Integer,String> newNames) {
        return refreshCarried(liveInventory,liveEquipment,now,newNames,Map.of());
    }
    public synchronized long refreshCarried(Map<Integer,Integer> liveInventory, Map<Integer,Integer> liveEquipment,
                                            long now, Map<Integer,String> newNames, Map<Integer,OwnedGearStats.Stats> newStats) {
        BankEvidence current=evidence;
        if(closed || current==null || current.bankStillOpen())return generation.get();
        if(current.inventory().equals(liveInventory) && current.equipment().equals(liveEquipment) && !current.stale())
            return generation.get();
        Map<Integer,String> merged=new HashMap<>(observedNames);
        if(newNames!=null) newNames.forEach(merged::putIfAbsent);
        observedNames=Map.copyOf(merged);
        Map<Integer,OwnedGearStats.Stats> mergedStats=new HashMap<>(observedStats);
        if(newStats!=null) newStats.forEach(mergedStats::putIfAbsent);
        observedStats=Map.copyOf(mergedStats);
        return observe(current.withLiveCarried(liveInventory,liveEquipment,now),context,facts);
    }
    public synchronized long markBankClosed() {
        BankEvidence current=evidence;
        if(closed || current==null || !current.bankStillOpen())return generation.get();
        // Retire live withdrawal authority immediately. Recheck already prepared kits on the worker,
        // reusing the same FGL selections; do not pay the 250 ms general-roster delay for each one.
        List<Key> prepared = all.stream().filter(cache::containsKey).collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList));
        long next = observe(current.closed(),context,facts);
        worker.execute(() -> {
            for (Key key : prepared) {
                if (closed || generation.get()!=next) return;
                computeSafely(key);
            }
        });
        return next;
    }
    public synchronized void clear() {
        requests.incrementAndGet();
        pendingRequest = null;
        gearMemo.clear();
        assumptions=assumptions.withGearSwapPreferences(Map.of()); // retire the previous account's ranking choices
        context=new AccountContext(context.realLevels(),context.questStates(),RunePouchEvidence.UNKNOWN,context.spellbook(),context.worldAccess()); // pouch observations never survive account/login retirement
        generation.incrementAndGet();evidenceGeneration.incrementAndGet();active=false;evidence=null;observedNames=Map.of();observedStats=Map.of();cache.clear();cursor=0;
        slayerTask=gg.feral.burrow.bib.SlayerTask.UNKNOWN;
    }
    /** Same-account bank mutation: retract ownership immediately, retain only input-keyed combat work. */
    public synchronized void retireEvidence() {
        generation.incrementAndGet();evidenceGeneration.incrementAndGet();
        active=false;evidence=null;observedNames=Map.of();observedStats=Map.of();cache.clear();cursor=0;
    }
    public BankEvidence evidence() { return evidence; }
    public AccountContext context() { return context; }
    public void pauseForOutfitter(boolean visible) {outfitterVisible=visible;}
    public boolean pausedForOutfitter() {return outfitterVisible;}
    public int preparedCount() {return cache.size();}
    public int profileCount() {return all.size();}
    public int computations() {return computations.get();}
    public long generation() {return generation.get();}
    public boolean isClosed() {return closed;}
    public Optional<Prepared> cached(Key key) {
        if(key==null || !BossRegistry.bestBankAllowed(key.boss()))return Optional.empty();
        Prepared p=cache.get(key);
        return p==null || p.generation()!=generation.get()?Optional.empty():Optional.of(p);
    }
    /**
     * TPT-BGS-W05: build the owner diagnostic for this key on the planner worker (never the client thread or EDT),
     * from the SAME evidence, context, names, task, attack type and combat assumptions the visible plan used.
     */
    public void diagnose(Key key, BestBankDiagnostics.ReferenceOwned reference, BestBankDiagnostics.LiveCarried live,
                         java.util.function.IntUnaryOperator canonical, String build, Consumer<String> done) {
        if(closed || key==null)return;
        BankEvidence ev=evidence; AccountContext ctx=context; Map<Integer,String> names=observedNames;
        var task=slayerTask; var type=attackType; var combat=assumptions;
        worker.execute(()-> {
            String text;
            try {
                text=BestBankDiagnostics.report(key.boss(),key.method(),key.tier(),ev,ctx,names,task,type,combat,
                    reference,live,canonical==null?java.util.function.IntUnaryOperator.identity():canonical,build);
            } catch(RuntimeException e) {
                text="TRASHPANDA BEST IN BANK DIAGNOSTIC FAILED: "+e;
            }
            done.accept(text);
        });
    }
    /** On-demand priority task, without blocking the Swing EDT. Only the newest pending request is retained. */
    public void request(Key key, Consumer<Prepared> ready) {
        long mine;
        Prepared hit;
        synchronized (this) {
            if (closed || !active || key == null || !BossRegistry.bestBankAllowed(key.boss())) return;
            mine = requests.incrementAndGet();
            hit = cached(key).orElse(null);
            pendingRequest = null;
            if (hit == null) {
                long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(REQUEST_BUDGET_MS);
                pendingRequest = () -> prepareRequested(key, ready, mine, deadline);
                if (!requestWorkerScheduled) {
                    requestWorkerScheduled = true;
                    worker.execute(this::runPendingRequest);
                }
            }
        }
        if (hit != null && !closed && mine == requests.get() && hit.generation() == generation.get()) ready.accept(hit);
    }

    private void runPendingRequest() {
        Runnable next;
        synchronized (this) {
            next = pendingRequest;
            pendingRequest = null;
        }
        try {
            if (next != null) next.run();
        } finally {
            synchronized (this) {
                if (pendingRequest == null) requestWorkerScheduled = false;
                else worker.execute(this::runPendingRequest);
            }
        }
    }

    private void prepareRequested(Key key, Consumer<Prepared> ready, long mine, long deadline) {
        // Retry a moving bank within the original request budget. A newer selection or scope retirement stops retries.
        for (int attempt = 0; !closed && active && mine == requests.get(); attempt++) {
            Prepared result = computeSafely(key, mine);
            if (result != null && !closed && mine == requests.get() && result.generation() == generation.get()) {
                ready.accept(result);
                return;
            }
            long pause = Math.min(500L, 50L << Math.min(attempt, 4));
            for (long slept = 0; slept < pause; slept += 25) {
                if (closed || mine != requests.get() || System.nanoTime() > deadline) return;
                try { Thread.sleep(25); }
                catch (InterruptedException stopped) { Thread.currentThread().interrupt(); return; }
            }
            if (System.nanoTime() > deadline) return;
        }
    }

    private final AtomicLong requests = new AtomicLong();
    // Guarded by this. One drain task is queued or running and one selection can wait behind it.
    private Runnable pendingRequest;
    private boolean requestWorkerScheduled;

    /** Wall-clock budget for one on-demand request under changing evidence. */
    static final long REQUEST_BUDGET_MS=20_000;
    private void prepareOne() {
        if(closed || !active || outfitterVisible)return;
        // There is at most one background profile per 250ms. No loops over all boss gear.
        Key key;
        synchronized(this) {if(cursor>=all.size())return;key=all.get(cursor++);}
        if(cached(key).isPresent())return;
        computeSafely(key);
    }
    private Prepared computeSafely(Key key) {
        return computeSafely(key, requests.get());
    }

    private Prepared computeSafely(Key key, long request) {
        long started=generation.get();
        try { return compute(key, request); }
        catch (CancellationException obsolete) { return null; }
        catch(RuntimeException failed) {
            // ScheduledExecutor cancels all future ticks if a scheduled task escapes with an exception.
            // Retract only this profile; never turn a solver error into owned gear or readiness.
            synchronized(this) {
                if(!currentPlan(started, request) || evidence==null)return null;
                try {
                    var unknown=BestBankPlanner.unknown(key.boss(),key.method(),key.tier());
                    var plan=new BestBankPlanner.Plan(unknown.boss(),unknown.method(),unknown.selectedTier(),unknown.shownTier(),
                        BestBankPlanner.Verdict.UNKNOWN,unknown.gear(),unknown.inventory(),List.of(),
                        List.of("Planner error: this profile could not be prepared; other boss checks continue"),List.of(),
                        unknown.usedSlots(),unknown.freeSlots(),List.of(),evidence.trustLine(),null,List.of());
                    var result=new Prepared(key,started,List.of(),Map.of(),null,plan);
                    failedProfiles.put(key,started);cache.put(key,result);
                    return result;
                } catch(RuntimeException unavailable) { return null; }
            }
        }
    }
    private boolean currentPlan(long stamp, long request) {
        return !closed && active && stamp == generation.get() && request == requests.get();
    }

    private Prepared compute(Key key, long request) {
        long stamp;
        BankEvidence observed;
        AccountContext ctx;
        ItemFacts itemFacts;
        Map<Integer,String> names;
        Map<Integer,OwnedGearStats.Stats> stats;
        OwnedGearStats.Focus selectedFocus;
        gg.feral.burrow.bib.SlayerTask task;
        AttackType type;
        CombatAssumptions combat;
        synchronized (this) {
            if(closed || !active || request != requests.get() || !BossRegistry.bestBankAllowed(key.boss()))return null;
            Prepared existing=cache.get(key);
            if(existing!=null && existing.generation()==generation.get())return existing;
            stamp=generation.get(); observed=evidence; ctx=context; itemFacts=facts; names=observedNames;
            stats=observedStats; selectedFocus=focus; task=slayerTask; type=attackType; combat=assumptions;
        }
        if(observed==null || !observed.planningInput())return null;
        var selected=TieredOutfitterCatalog.find(key.boss(),key.method(),key.tier());
        if(selected==null)return null;
        Map<Integer,Integer> combined=observed.combined();
        computations.incrementAndGet();
        List<BestBankMatches.Match> matches=BestBankMatches.gear(selected.profile(),combined,names);
        if(!currentPlan(stamp, request))return null;
        // TPT-C05: the C04 tier-aware slot resolver is no longer consulted. The plan's equipment comes from
        // Feral Gear Lab; the UI's fallback outline (used only when no plan exists) reads exact Wiki matches.
        TierAwareBankResolver.Result tierResult=null;
        BestBankPlanner.Plan plan=gearMemo.use(() -> currentPlan(stamp, request) && evidence==observed,
            () -> BestBankPlanner.plan(key.boss(),key.method(),key.tier(),observed,ctx,itemFacts,names,stats,selectedFocus,task,type,combat));
        if(!currentPlan(stamp, request))return null;
        var diagnosis=BestBankDiagnosis.diagnose(plan,combined,names);
        Prepared ready=new Prepared(key,stamp,matches,combined,tierResult,plan,diagnosis);
        synchronized (this) {
            // The old check-then-putIfAbsent raced clear(): a retired result could occupy the key
            // permanently and keep a later generation's valid result out of the live cache.
            if(!currentPlan(stamp, request) || evidence!=observed)return null;
            cache.put(key,ready);
            return ready;
        }
    }
    /** R09: an item that would improve a prepared Best-in-Bank plan. Evidence-gated, never ownership. */
    public static final class Upgrade {
	private final int itemId;
	private final String itemName;
	private final String slot;
	private final Kind kind;
	private final List<String> bosses;
	public int itemId() { return itemId; }
	public String itemName() { return itemName; }
	public String slot() { return slot; }
	public Kind kind() { return kind; }
	public List<String> bosses() { return bosses; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Upgrade)) return false;
		Upgrade o = (Upgrade) other;
		return itemId == o.itemId && java.util.Objects.equals(itemName, o.itemName) && java.util.Objects.equals(slot, o.slot) && java.util.Objects.equals(kind, o.kind) && java.util.Objects.equals(bosses, o.bosses);
	}
	@Override public int hashCode() { return java.util.Objects.hash(itemId, itemName, slot, kind, bosses); }
	@Override public String toString() { return "Upgrade[" + "itemId=" + itemId + ", " + "itemName=" + itemName + ", " + "slot=" + slot + ", " + "kind=" + kind + ", " + "bosses=" + bosses + "]"; }

        public enum Kind { MISSING, LOWER_TIER_IN_USE }
        public Upgrade(int itemId, String itemName, String slot, Kind kind, List<String> bosses) { bosses=List.copyOf(bosses);
		this.itemId = itemId;
		this.itemName = itemName;
		this.slot = slot;
		this.kind = kind;
		this.bosses = bosses;
	}
    }
    /** Provenance comes from the scan, never from its age alone. */
    public enum UpgradeEvidence { CURRENT, HISTORICAL, STALE_HISTORICAL, STALE, NONE }
    public UpgradeEvidence upgradeEvidence() {
        BankEvidence ev=evidence;
        if(ev==null || !ev.planningInput()) return UpgradeEvidence.NONE;
        if(ev.historicalArchive() || !ev.bankStillOpen())
            return ev.stale()?UpgradeEvidence.STALE_HISTORICAL:UpgradeEvidence.HISTORICAL;
        return ev.stale()?UpgradeEvidence.STALE:UpgradeEvidence.CURRENT;
    }
    private static final String[] UPGRADE_SLOT={"Head","Cape","Neck","Ammo","Weapon","Body","Shield","Legs","Gloves","Boots","Ring"};
    /**
     * R09: target gear the current, non-stale bank read did NOT show (MISSING) or that is covered only by a lower-tier
     * substitute (LOWER_TIER_IN_USE), across the plans prepared for THIS generation. Ranked by how many bosses want it.
     * Empty when the evidence is missing or stale: the caller must say "unknown", not "no upgrades".
     */
    public List<Upgrade> upgradeOpportunities(int max) {
        // Fresh historical scans can suggest *possible* upgrades; the Home panel
        // explicitly labels them as-of-scan, never currently missing stock.
        var provenance=upgradeEvidence();
        if(provenance!=UpgradeEvidence.CURRENT && provenance!=UpgradeEvidence.HISTORICAL) return List.of();
        long g=generation.get();
        BankEvidence ev=evidence;
        Map<Integer,Integer> held=ev==null?Map.of():ev.combined();
        Map<Integer,Upgrade> by=new LinkedHashMap<>();
        Map<Integer,Set<String>> bosses=new HashMap<>();
        List<Prepared> ps=new ArrayList<>(cache.values());
        ps.sort(Comparator.comparing((Prepared p)->p.key().boss()).thenComparing(p->p.key().method()).thenComparing(p->p.key().tier()));
        for(Prepared p:ps) {
            if(p.generation()!=g || p.plan()==null) continue;
            var gear=p.plan().gear();
            for(int i=0;i<gear.size() && i<UPGRADE_SLOT.length;i++) {
                var c=gear.get(i);
                if(c.planned()==null || c.planned().id()<=0) continue;
                // TPT-C05: Feral Gear Lab may wear something else in a slot whose Wiki item IS held; a held item is
                // never an upgrade (R09: "owned target items are never upgrades").
                if(held.getOrDefault(c.planned().id(),0)>0) continue;
                Upgrade.Kind k=c.status()==BestBankPlanner.GearStatus.NOT_OBSERVED||c.status()==BestBankPlanner.GearStatus.OPTIONAL_MISSING?Upgrade.Kind.MISSING
                    :c.status()==BestBankPlanner.GearStatus.OWNED_SUBSTITUTE?Upgrade.Kind.LOWER_TIER_IN_USE:null;
                if(k==null) continue;
                int id=c.planned().id();
                bosses.computeIfAbsent(id,x->new TreeSet<>()).add(p.key().boss());
                Upgrade prior=by.get(id);
                // LOWER_TIER_IN_USE wins over MISSING only if every plan had a substitute; keep MISSING if any plan lacks it entirely.
                Upgrade.Kind kind=prior==null?k:(prior.kind()==Upgrade.Kind.MISSING||k==Upgrade.Kind.MISSING?Upgrade.Kind.MISSING:k);
                by.put(id,new Upgrade(id,c.planned().name(),UPGRADE_SLOT[i],kind,List.copyOf(bosses.get(id))));
            }
        }
        List<Upgrade> out=new ArrayList<>(by.values());
        out.sort(Comparator.comparingInt((Upgrade u)->-u.bosses().size()).thenComparing(Upgrade::itemName));
        return out.size()>max?List.copyOf(out.subList(0,max)):List.copyOf(out);
    }
    /** Plans prepared for {@code boss} in the CURRENT generation (for the Outfitter style check). */
    public List<BestBankPlanner.Plan> preparedFor(String boss) {
        long g=generation.get();
        List<BestBankPlanner.Plan> out=new ArrayList<>();
        for(Prepared p:cache.values())
            if(p.generation()==g && p.plan()!=null && p.key().boss().equals(boss))out.add(p.plan());
        return out;
    }
    /** Best prepared verdict per boss for the CURRENT generation only (Pathfinder input). */
    public Map<String,String> bestHeadlineByBoss() {
        long g=generation.get();
        Map<String,BestBankPlanner.Plan> best=new HashMap<>();
        for(Prepared p:cache.values()) {
            if(p.generation()!=g || p.plan()==null)continue;
            var cur=best.get(p.key().boss());
            if(cur==null || BestBankPlanner.rank(p.plan().verdict())>BestBankPlanner.rank(cur.verdict())) best.put(p.key().boss(),p.plan());
        }
        Map<String,String> out=new HashMap<>();
        best.forEach((boss,plan)->out.put(boss,plan.headline()+" ("+plan.method()+")"));
        return out;
    }
    @Override public synchronized void close() {closed=true;clear();worker.shutdownNow();}
}
