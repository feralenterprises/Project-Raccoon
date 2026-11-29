package gg.feral.burrow.core;

import static org.junit.jupiter.api.Assertions.*;

import gg.feral.burrow.bib.SlayerTask;
import gg.feral.burrow.core.BestBankPlanner.*;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import gg.feral.burrow.gearlab.TptOptimizerBridge;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * TPT-C05 contract tests (§6 runtime authority, §7 required regression and integration list). Real item IDs only:
 * Feral Gear Lab plans from its bundled Wiki catalogue, so invented IDs are invisible to it by design.
 */
final class C05FeralGearLabAuthorityJUnitTest {
    static final AccountContext MAX = BestBankPlannerJUnitTest.MAX;
    static final int SCYTHE = 22325, DEFENDER = 12954, WHIP = 4151, BONE_MACE = 28792, INFERNAL_CAPE = 21295;
    static final int MAPLE_SB = 853, WILLOW_SB = 849, MITHRIL_ARROW = 888, ADAMANT_ARROW = 890;
    final List<FeralGearLabBestBank.Trace> traces = new ArrayList<>();

    @AfterEach void clearSink() { FeralGearLabBestBank.auditSink = null; }
    void record() { traces.clear(); FeralGearLabBestBank.auditSink = traces::add; }

    static Plan plan(String boss, String method, Tier tier, BankEvidence ev, AccountContext ctx) {
        return BestBankPlanner.plan(boss, method, tier, ev, ctx, ItemFacts.catalogDerived());
    }
    static Plan plan(String boss, String method, Tier tier, Map<Integer,Integer> own) {
        return plan(boss, method, tier, BestBankPlannerJUnitTest.bank(own), MAX);
    }
    static Map<Integer,Integer> kit(String boss, String method, Tier tier) {
        return BestBankPlannerJUnitTest.ownAll(BestBankPlannerJUnitTest.profile(boss, method, tier));
    }
    /** Physical ids from a trace line list ("Head=1234 name" / "Head=-"). */
    static List<Integer> ids(List<String> physical) {
        List<Integer> out = new ArrayList<>();
        for (String s : physical) {
            String v = s.substring(s.indexOf('=') + 1);
            out.add(v.equals("-") || v.equals("unresolved") ? null : Integer.parseInt(v.split(" ")[0]));
        }
        return out;
    }
    static List<Integer> shown(Plan p) {
        List<Integer> out = new ArrayList<>();
        for (var c : p.gear()) out.add(c.shown() == null || !c.status().physicallyOwned() && c.status() != GearStatus.LEVEL_UNMET
            && c.status() != GearStatus.QUEST_UNMET ? null : c.shown().id());
        return out;
    }
    /** Worn ids the plan actually puts on the player (owned statuses only). */
    static List<Integer> worn(Plan p) {
        List<Integer> out = new ArrayList<>();
        for (var c : p.gear()) out.add(c.shown() != null && (c.status() == GearStatus.OWNED || c.status() == GearStatus.OWNED_VARIANT
            || c.status() == GearStatus.OWNED_SUBSTITUTE || c.status() == GearStatus.LOW_STOCK
            || c.status() == GearStatus.REQUIREMENT_UNKNOWN) ? c.shown().id() : null);
        return out;
    }

    // ---------- §6 runtime authority ----------
    @Test void everyWornSlotIsTheFeralGearLabSelection() {
        String[][] keys = {{"General Graardor", null}, {"Vorkath", "Ranged crossbow"}, {"Zulrah", "Magic-only Zulrah loadout"},
            {"Scurrius", "Standard melee"}, {"Kraken", null}, {"Giant Mole", null}};
        int checked = 0;
        for (String[] k : keys) {
            String method = k[1] != null && TieredOutfitterCatalog.methods(k[0]).contains(k[1]) ? k[1] : TieredOutfitterCatalog.methods(k[0]).get(0);
            for (Tier t : Tier.values()) {
                if (TieredOutfitterCatalog.find(k[0], method, t) == null) continue;
                record();
                var p = plan(k[0], method, t, kit(k[0], method, t));
                assertEquals(1, traces.size(), "exactly one engine call per plan: " + k[0]);
                var tr = traces.get(0);
                assertEquals(TptOptimizerBridge.ENGINE, tr.entryPoint());
                assertNull(tr.failure(), tr.toString());
                List<Integer> engine = ids(tr.physicalSetup());
                List<Integer> planned = worn(p);
                for (int i = 0; i < 11; i++)
                    if (planned.get(i) != null) assertEquals(engine.get(i), planned.get(i), k[0] + " " + t + " slot " + i + " " + p.gear().get(i));
                assertTrue(p.candidateSummaries().get(p.candidateSummaries().size() - 1).startsWith("Feral Gear Lab:"), String.valueOf(p.candidateSummaries()));
                assertTrue(p.trust().contains("equipment: Feral Gear Lab"), p.trust());
                checked++;
            }
        }
        assertTrue(checked >= 10, "keys checked: " + checked);
    }

    @Test void supplyTierFallbackNeverChangesTheWornSetup() {
        // Scurrius Optimal with only the Scythe worn: the Recommended supply plan is shown, the gear is the engine's.
        var ev = new BankEvidence(Map.of(), Map.of(), Map.of(SCYTHE, 1), BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT, 1L, true, false);
        record();
        var p = plan("Scurrius", "Standard melee", Tier.OPTIMAL, ev, MAX);
        assertEquals(1, traces.size());
        assertTrue(p.fallback(), "a usable lower-tier SUPPLY plan is shown: " + p.candidateSummaries());
        assertEquals(SCYTHE, p.gear().get(4).shown().id(), "the engine's weapon stays: " + p.gear().get(4));
        assertEquals(ids(traces.get(0).physicalSetup()).get(4), p.gear().get(4).shown().id());
        assertNull(worn(p).get(6), "two-handed: no shield worn: " + p.gear().get(6));
    }

    // ---------- §7 ownership ----------
    @Test void onlyTrustedOwnedStockIsEverWornAndNothingIsOverAllocated() {
        Map<Integer,Integer> own = new HashMap<>(kit("Scurrius", "Standard melee", Tier.RECOMMENDED));
        own.put(WHIP, 1);
        var ev = BestBankPlannerJUnitTest.bank(own);
        var p = plan("Scurrius", "Standard melee", Tier.OPTIMAL, ev, MAX);
        Map<Integer,Integer> demand = new HashMap<>();
        for (var c : p.gear()) if (c.shown() != null && c.status().physicallyOwned()) demand.merge(c.shown().id(), Math.max(1, c.shown().amount()), Integer::sum);
        for (var c : p.inventory()) if (c.shown() != null && Set.of(SupplyStatus.STOCKED, SupplyStatus.LOWER_DOSE, SupplyStatus.SHORT,
            SupplyStatus.QUANTITY_UNSPECIFIED, SupplyStatus.SWITCH_OWNED, SupplyStatus.SWITCH_REQUIREMENT_UNMET).contains(c.status()))
            demand.merge(c.shown().id(), Math.max(1, c.shown().amount()), Integer::sum);
        for (var e : demand.entrySet()) assertTrue(ev.combined().getOrDefault(e.getKey(), 0) >= e.getValue(), "over-allocated " + e);
        // The Scythe (Optimal weapon) is not owned here: it must never be shown as worn.
        assertNotEquals(SCYTHE, p.gear().get(4).shown() == null ? -1 : p.gear().get(4).shown().id());
    }

    @Test void missingOrUntrustedBankNeverReachesTheEngineOrFabricatesGear() {
        record();
        assertEquals(Verdict.UNKNOWN, plan("Scurrius", "Standard melee", Tier.OPTIMAL, null, MAX).verdict());
        var single = new BankEvidence(Map.of(), Map.of(), Map.of(SCYTHE, 1), BankEvidence.Population.SINGLE_READ, 1L, true, false);
        assertEquals(Verdict.UNKNOWN, plan("Scurrius", "Standard melee", Tier.OPTIMAL, single, MAX).verdict());
        assertTrue(traces.isEmpty(), "no engine call without trusted evidence: " + traces);
        var own = kit("Scurrius", "Standard melee", Tier.OPTIMAL);
        var stale = BestBankPlannerJUnitTest.bank(own).markStale();
        assertFalse(plan("Scurrius", "Standard melee", Tier.OPTIMAL, stale, MAX).playable(), "stale is never playable");
        var archive = BankEvidence.fromHistoricalBankMemory(new PathfinderAccountArchive.BankMemory(1_000L, own, true), 2_000L);
        var hist = plan("Scurrius", "Standard melee", Tier.OPTIMAL, archive, MAX);
        assertFalse(hist.playable(), "historical memory is never KIT READY");
        assertTrue(hist.checks().stream().anyMatch(c -> c.startsWith("Historical bank memory")), String.valueOf(hist.checks()));
    }

    @Test void closedBankSnapshotStillPlansTheSameSetup() {
        var own = kit("General Graardor", TieredOutfitterCatalog.methods("General Graardor").get(0), Tier.RECOMMENDED);
        String method = TieredOutfitterCatalog.methods("General Graardor").get(0);
        var open = BestBankPlannerJUnitTest.bank(own);
        var closed = open.closed();
        assertFalse(closed.bankStillOpen());
        assertTrue(closed.planningInput());
        var a = plan("General Graardor", method, Tier.RECOMMENDED, open, MAX);
        var b = plan("General Graardor", method, Tier.RECOMMENDED, closed, MAX);
        assertEquals(worn(a), worn(b), "closing the bank does not change the engine's setup");
    }

    @Test void accountsAreIsolatedAToBToA() {
        Map<String,String> store = new HashMap<>();
        var archive = new PathfinderAccountArchive(store::get, store::put);
        long a = 0xA11CEL, b = 0xB0BCA7L, now = 10_000L;
        String method = "Standard melee";
        var ownA = kit("Scurrius", method, Tier.RECOMMENDED);
        Map<Integer,Integer> ownB = new HashMap<>(Map.of(SCYTHE, 1));
        var liveA = new BankEvidence(ownA, Map.of(), Map.of(), BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT, now, true, false);
        var liveB = new BankEvidence(ownB, Map.of(), Map.of(), BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT, now, true, false);
        assertTrue(archive.rememberBank(a, now + 1, liveA, true));
        assertTrue(archive.rememberBank(b, now + 1, liveB, true));
        var firstA = plan("Scurrius", method, Tier.OPTIMAL, BankEvidence.fromHistoricalBankMemory(archive.readBank(a).orElseThrow(), now + 2), MAX);
        var onB = plan("Scurrius", method, Tier.OPTIMAL, BankEvidence.fromHistoricalBankMemory(archive.readBank(b).orElseThrow(), now + 2), MAX);
        var againA = plan("Scurrius", method, Tier.OPTIMAL, BankEvidence.fromHistoricalBankMemory(archive.readBank(a).orElseThrow(), now + 2), MAX);
        assertEquals(firstA, againA, "A -> B -> A returns A's identical plan");
        assertEquals(SCYTHE, onB.gear().get(4).shown().id(), "B plans B's own weapon");
        assertTrue(worn(firstA).stream().noneMatch(id -> id != null && id == SCYTHE), "B's Scythe never appears for A");
        // The preloader's generation fence: a new account snapshot retires every prepared plan.
        try (var pre = new BestBankPreloader(List.of())) {
            long g1 = pre.observe(liveA, MAX, ItemFacts.catalogDerived());
            long g2 = pre.observe(liveB, MAX, ItemFacts.catalogDerived());
            assertTrue(g2 > g1);
            pre.clear();
            assertNull(pre.evidence());
        }
    }

    @Test void equivalentSelectionsKeepIndependentWeaponComparisonRequests() throws Exception {
        String boss = "Scurrius", method = "Standard melee";
        Tier tier = Tier.RECOMMENDED;
        var profile = BestBankPlannerJUnitTest.profile(boss, method, tier);
        var bank = BestBankPlannerJUnitTest.bank(kit(boss, method, tier));
        var first = FeralGearLabBestBank.select(boss, method, tier, profile, bank,
            MAX, Map.of(), OwnedGearStats.Focus.DPS, SlayerTask.NONE);
        var second = FeralGearLabBestBank.select(boss, method, tier, profile, bank,
            MAX, Map.of(), OwnedGearStats.Focus.DPS, SlayerTask.NONE);
        assertNotSame(first, second);
        assertEquals(first, second, "the same evidence yields equivalent selections");
        String comparison = FeralGearLabBestBank.weaponChoiceLine(first);
        assertNotNull(comparison);

        // Deterministically simulate retirement of the first selection's weak cache key.
        var field = FeralGearLabBestBank.class.getDeclaredField("REQUESTS");
        field.setAccessible(true);
        var requests = (Map<?,?>) field.get(null);
        assertNotNull(requests.remove(first));
        assertEquals(comparison, FeralGearLabBestBank.weaponChoiceLine(second));
    }

    // ---------- §7 selection inputs ----------
    @Test void bossAndMethodSwitchingChangesTheEngineTarget() {
        record();
        plan("General Graardor", TieredOutfitterCatalog.methods("General Graardor").get(0), Tier.RECOMMENDED,
            kit("General Graardor", TieredOutfitterCatalog.methods("General Graardor").get(0), Tier.RECOMMENDED));
        plan("Vorkath", "Ranged crossbow", Tier.RECOMMENDED, kit("Vorkath", "Ranged crossbow", Tier.RECOMMENDED));
        plan("Dagannoth Kings", "Prime, ranged", Tier.ENTRY, kit("Dagannoth Kings", "Prime, ranged", Tier.ENTRY));
        plan("Dagannoth Kings", "Supreme, melee", Tier.ENTRY, kit("Dagannoth Kings", "Supreme, melee", Tier.ENTRY));
        assertEquals(List.of("general graardor", "vorkath (post-quest)", "dagannoth prime", "dagannoth supreme"),
            traces.stream().map(FeralGearLabBestBank.Trace::target).collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList)));
    }

    @Test void meleeRangedMagicSwitchingSelectsTheMatchingCombatClass() {
        record();
        Map<String,String> want = new LinkedHashMap<>();
        for (String m : TieredOutfitterCatalog.methods("Giant Mole")) {
            String style = TieredOutfitterCatalog.style("Giant Mole", m);
            if (!Set.of("Melee", "Ranged", "Magic").contains(style)) continue;
            var tierOpt = Arrays.stream(Tier.values()).filter(t -> TieredOutfitterCatalog.find("Giant Mole", m, t) != null).findFirst();
            if (tierOpt.isEmpty()) continue;
            Tier tier = tierOpt.get();
            plan("Giant Mole", m, tier, kit("Giant Mole", m, tier));
            want.put(m, style.toUpperCase(Locale.ROOT));
        }
        assertTrue(new HashSet<>(want.values()).containsAll(Set.of("MELEE", "RANGED", "MAGIC")), String.valueOf(want));
        assertEquals(new ArrayList<>(want.values()), traces.stream().map(FeralGearLabBestBank.Trace::combatClass).collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList)));
    }

    // ---------- §7 slot rules ----------
    @Test void twoHandedWeaponsNeverShareTheSetupWithAShield() {
        Map<Integer,Integer> own = new HashMap<>(kit("Scurrius", "Standard melee", Tier.RECOMMENDED));
        own.put(SCYTHE, 1); own.put(DEFENDER, 1); own.put(WHIP, 1);
        for (Tier t : Tier.values()) {
            var p = plan("Scurrius", "Standard melee", t, own);
            var w = p.gear().get(4).shown();
            var entry = w == null ? null : TptOptimizerBridge.catalogItem(w.id());
            if (entry != null && entry.isTwoHanded()) assertNull(p.gear().get(6).shown() != null && p.gear().get(6).status().physicallyOwned() ? p.gear().get(6) : null,
                "2H " + w + " with shield " + p.gear().get(6));
            assertTrue(p.blockers().stream().noneMatch(b -> b.contains("two-handed and cannot be worn")), String.valueOf(p.blockers()));
        }
    }

    @Test void ammunitionIsCompatibleStockedAndAllocatedOnce() {
        Map<Integer,Integer> own = new HashMap<>(Map.of(MAPLE_SB, 1, ADAMANT_ARROW, 1, WILLOW_SB, 1, MITHRIL_ARROW, 250, 1133, 1, 1097, 1, 1063, 1));
        var p = plan("Brutus", "Ranged (free-to-play)", Tier.RECOMMENDED, own);
        assertEquals(MAPLE_SB, p.gear().get(4).shown().id());
        assertEquals(MITHRIL_ARROW, p.gear().get(3).shown().id(), "the trip-sized stack, not 1 adamant arrow");
        assertTrue(p.blockers().stream().noneMatch(b -> b.startsWith("CORE")), String.valueOf(p.blockers()));
        assertEquals(250, p.gear().get(3).shown().amount());
        own.put(MITHRIL_ARROW, 249);
        own.put(ADAMANT_ARROW, 40);
        var shortStock = plan("Brutus", "Ranged (free-to-play)", Tier.RECOMMENDED, own);
        assertEquals(Verdict.NOT_READY, shortStock.verdict());
        assertTrue(shortStock.blockers().stream().anyMatch(b -> b.contains("250 minimum ammunition")));
        var none = plan("Brutus", "Ranged (free-to-play)", Tier.RECOMMENDED, Map.of(WILLOW_SB, 1, ADAMANT_ARROW, 44));
        assertEquals(Verdict.NOT_READY, none.verdict(), "a willow bow cannot fire adamant arrows");
        assertTrue(none.blockers().stream().anyMatch(b -> b.startsWith("CORE")), String.valueOf(none.blockers()));
    }

    @Test void stockedLowerSpellWinsWhenTheHigherSpellCannotMakeTheCastBudget() {
        var p = plan("Brutus", "Magic (free-to-play)", Tier.RECOMMENDED, Map.of(1387, 1, 556, 1000, 558, 250));
        assertTrue(p.options().stream().anyMatch(line -> line.contains("Spell fallback")), p.options().toString());
        assertTrue(p.inventory().stream().anyMatch(cell -> cell.shown() != null
            && cell.shown().id() == 558 && cell.shown().amount() == 250));
        assertTrue(p.blockers().stream().noneMatch(line -> line.contains("casts covered")), p.blockers().toString());
    }

    @Test void skillAndQuestRequirementsAreEnforced() {
        var wiki = BestBankPlannerJUnitTest.profile("Brutus", "Standard free-to-play", Tier.RECOMMENDED);
        var low = new AccountContext(Map.of("Defence", 30, "Attack", 60, "Strength", 60), Map.of());
        var p = plan("Brutus", "Standard free-to-play", Tier.RECOMMENDED, BestBankPlannerJUnitTest.bank(BestBankPlannerJUnitTest.ownAll(wiki)), low);
        assertEquals(GearStatus.LEVEL_UNMET, p.gear().get(0).status(), "Rune full helm (40 Defence) is shown as unwearable");
        for (var c : p.gear()) if (c.shown() != null && c.status().physicallyOwned() && c.status() != GearStatus.LEVEL_UNMET)
            assertNotEquals(wiki.gear().get(0).id(), c.shown().id(), "never worn: " + c);
        assertNotEquals(Verdict.READY, p.verdict());
        var unknown = plan("Brutus", "Standard free-to-play", Tier.RECOMMENDED, BestBankPlannerJUnitTest.bank(BestBankPlannerJUnitTest.ownAll(wiki)), AccountContext.UNKNOWN);
        assertTrue(unknown.checks().stream().anyMatch(c -> c.startsWith("Levels:")), String.valueOf(unknown.checks()));
        assertEquals(Verdict.VERIFY, unknown.verdict());
    }

    @Test void unusableStatesAreNeverWorn() {
        // Uncharged trident: excluded by RuneLite name, and by the catalogue's own name when no name was observed.
        for (Map<Integer,String> names : List.of(Map.of(11908, "Uncharged trident"), Map.<Integer,String>of())) {
            var p = BestBankPlanner.plan("Kraken", "Wiki · Magic", Tier.OPTIMAL, BestBankPlannerJUnitTest.bank(Map.of(11908, 1, 28585, 1)), MAX,
                ItemFacts.catalogDerived(), names, Map.of(), OwnedGearStats.Focus.MATCH, SlayerTask.UNKNOWN);
            assertEquals(28585, p.gear().get(4).shown().id(), "warped sceptre, never the uncharged trident: " + names);
        }
    }

    @Test void mandatoryEncounterProtectionIsLockedOrBlocks() {
        var rec = BestBankPlannerJUnitTest.profile("Vorkath", "Ranged crossbow", Tier.RECOMMENDED);
        Item shield = rec.gear().get(6);
        var p = plan("Vorkath", "Ranged crossbow", Tier.RECOMMENDED, kit("Vorkath", "Ranged crossbow", Tier.RECOMMENDED));
        assertEquals(shield.id(), p.gear().get(6).shown().id(), "owned dragonfire protection is kept by an optimizer lock");
        var own = kit("Vorkath", "Ranged crossbow", Tier.RECOMMENDED);
        for (Tier t : Tier.values()) { var s = TieredOutfitterCatalog.find("Vorkath", "Ranged crossbow", t);
            if (s != null && s.profile().gear().get(6) != null) own.remove(s.profile().gear().get(6).id()); }
        var bare = plan("Vorkath", "Ranged crossbow", Tier.RECOMMENDED, own);
        assertEquals(Verdict.NOT_READY, bare.verdict());
        assertTrue(bare.blockers().stream().anyMatch(b -> b.startsWith("CORE Shield")), String.valueOf(bare.blockers()));
        // Recommended protection (Tortugan shield) is not traded for a stronger cape.
        String boss = "Shellbane gryphon", method = "Wiki · Melee";
        Map<Integer,Integer> g = new HashMap<>(kit(boss, method, Tier.ENTRY));
        g.put(INFERNAL_CAPE, 1);
        int tortugan = BestBankPlannerJUnitTest.profile(boss, method, Tier.ENTRY).gear().get(1).id();
        assertEquals(tortugan, plan(boss, method, Tier.ENTRY, g).gear().get(1).shown().id());
    }

    @Test void identicalInputsGiveIdenticalPlans() {
        String[] bosses = {"Vorkath", "Zulrah", "General Graardor", "Alchemical Hydra"};
        for (String b : bosses) {
            String m = TieredOutfitterCatalog.methods(b).get(0);
            var own = kit(b, m, Tier.RECOMMENDED);
            assertEquals(plan(b, m, Tier.RECOMMENDED, own), plan(b, m, Tier.RECOMMENDED, own), b);
        }
    }

    @Test void wikiRecommendedLayoutIsUntouched() {
        var before = BestBankPlannerJUnitTest.profile("Vorkath", "Ranged crossbow", Tier.RECOMMENDED).toString();
        plan("Vorkath", "Ranged crossbow", Tier.RECOMMENDED, Map.of(WHIP, 1));
        plan("Vorkath", "Ranged crossbow", Tier.RECOMMENDED, kit("Vorkath", "Ranged crossbow", Tier.OPTIMAL));
        assertEquals(before, BestBankPlannerJUnitTest.profile("Vorkath", "Ranged crossbow", Tier.RECOMMENDED).toString());
        var m = new BurrowModel(); m.chooseBoss("Vorkath");
        assertNotNull(m.profile(), "Wiki mode reads the catalogue profile directly");
    }

    @Test void inventoryRecommendationsArePreserved() {
        String m = "Standard melee";
        var own = kit("Scurrius", m, Tier.RECOMMENDED);
        var p = plan("Scurrius", m, Tier.RECOMMENDED, own);
        var wiki = BestBankPlannerJUnitTest.profile("Scurrius", m, Tier.RECOMMENDED);
        assertEquals(28, p.inventory().size());
        assertEquals(28, p.usedSlots() + p.freeSlots());
        for (int i = 0; i < 28; i++) {
            var c = p.inventory().get(i);
            assertEquals(wiki.inventory().get(i), c.planned(), "inventory positions follow the Wiki plan, slot " + i);
            if (c.planned() != null && c.planned().id() > 0 && c.planned().amount() > 0)
                assertTrue(Set.of(SupplyStatus.STOCKED, SupplyStatus.SWITCH_OWNED, SupplyStatus.EMPTY, SupplyStatus.QUANTITY_UNSPECIFIED).contains(c.status()), i + " " + c);
        }
    }

    @Test void heldWikiItemsAreNeverListedAsUpgrades() throws Exception {
        var key = new BestBankPreloader.Key("Scurrius", "Standard melee", Tier.OPTIMAL);
        var own = kit("Scurrius", "Standard melee", Tier.OPTIMAL);
        try (var pre = new BestBankPreloader(List.of(key))) {
            pre.observe(BestBankPlannerJUnitTest.bank(own), MAX, ItemFacts.catalogDerived(), Map.of());
            var got = new CompletableFuture<BestBankPreloader.Prepared>();
            pre.request(key, got::complete);
            assertNotNull(got.get(30, TimeUnit.SECONDS).plan());
            assertNull(got.get().tierResult(), "the C04 tier resolver is not run");
            for (var u : pre.upgradeOpportunities(20)) assertEquals(0, own.getOrDefault(u.itemId(), 0), "held item listed: " + u);
        }
    }

    @Test void everyBestInBankBossMapsToABundledTarget() {
        Set<String> bosses = new TreeSet<>();
        for (var k : BestBankPreloader.knownProfiles()) bosses.add(k.boss());
        var table = FeralGearLabBestBank.targetTable(bosses);
        assertEquals(bosses.size(), table.size());
        table.forEach((b, t) -> assertFalse(t.contains("[MISSING]"), b + " -> " + t));
    }
}
