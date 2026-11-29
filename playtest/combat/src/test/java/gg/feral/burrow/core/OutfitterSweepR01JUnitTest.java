package gg.feral.burrow.core;

import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * OUTFITTER-SWEEP-01 regression tests. Baseline: owner native sweep docs/qa/outfitter-sweep-2026-11-17 (playtest
 * 022d18e). Plans run through the REAL Best in Bank planner and Feral Gear Lab with synthetic banks; no private data.
 */
final class OutfitterSweepR01JUnitTest {
    static final int WHIP = 4151, RUNE_CROSSBOW = 9185, RUNITE_BOLTS = 9144, MSB = 861, RUNE_ARROW = 892,
        STAFF_OF_FIRE = 1387, FIRE = 554, AIR = 556, CHAOS = 562, DEATH = 560, SHARK = 385, PRAYER_POT = 2434;

    static AccountContext maxed() {
        Map<String,Integer> levels = new HashMap<>();
        for (String s : List.of("Attack","Strength","Defence","Ranged","Magic","Prayer","Hitpoints","Slayer","Agility","Herblore","Mining","Smithing","Crafting","Farming"))
            levels.put(s, 99);
        return new AccountContext(levels, Map.of());
    }
    static BankEvidence bank(Map<Integer,Integer> items) {
        return new BankEvidence(items, Map.of(), Map.of(), BankEvidence.Population.STABLE_READ, 1, true, false);
    }
    static Map<Integer,Integer> genericBank() {
        Map<Integer,Integer> b = new HashMap<>();
        b.put(WHIP, 1); b.put(RUNE_CROSSBOW, 1); b.put(RUNITE_BOLTS, 1000); b.put(MSB, 1); b.put(RUNE_ARROW, 1000);
        b.put(STAFF_OF_FIRE, 1); b.put(FIRE, 5000); b.put(AIR, 5000); b.put(CHAOS, 2000); b.put(DEATH, 2000);
        b.put(SHARK, 50); b.put(PRAYER_POT, 20); b.put(995, 1_000_000);
        return b;
    }

    // ------------------------------------------------------------ category 1: draft instead of a bank-aware plan

    static final String[][] DRAFT_CASES = {
        {"Brutus","RANGED"},{"Brutus","MAGIC"},{"Obor","RANGED"},{"Obor","MAGIC"},{"Bryophyta","RANGED"},{"Bryophyta","MAGIC"},
        {"Vorkath","MELEE"},{"Giant Mole","RANGED"}};

    @Test void everySweepDraftStyleNowOffersTheOwnedGearLabSearch() {
        for (var c : DRAFT_CASES) {
            var choice = StyleMethodPicker.choose(c[0], CombatStyle.valueOf(c[1]), null, Tier.RECOMMENDED);
            assertNotNull(choice, c[0] + " " + c[1]);
            assertEquals(StyleMethodPicker.Coverage.ENGINE_ONLY, choice.coverage(), c[0] + " " + c[1] + " -> " + choice);
            assertFalse(choice.hybrid());
        }
    }
    @Test void aSavedDraftIsReplacedByTheOwnedSearchOnAStyleClick() {
        var choice = StyleMethodPicker.choose("Brutus", CombatStyle.RANGED, "Ranged (free-to-play)", Tier.RECOMMENDED);
        assertEquals(StyleMethodPicker.Coverage.ENGINE_ONLY, choice.coverage(), choice.toString());
    }
    @Test void researchDraftsStaySelectableNotDeleted() {
        assertTrue(TieredOutfitterCatalog.methods("Brutus").contains("Ranged (free-to-play)"));
        assertTrue(TieredOutfitterCatalog.methods("Vorkath").stream().anyMatch(m -> m.contains("lance")));
    }
    @Test void reviewedMethodsStillCoverTheirStyle() {
        // Vorkath's reviewed crossbow plan, Zulrah's reviewed plans and Sarachnis' melee must not gain a duplicate.
        assertFalse(TieredOutfitterCatalog.methods("Vorkath").contains(EngineStyleMethods.RANGED));
        assertFalse(TieredOutfitterCatalog.methods("Sarachnis").contains(EngineStyleMethods.MELEE));
        assertFalse(EngineStyleMethods.provisionalDraft("Vorkath", "Ranged crossbow"));
        assertTrue(EngineStyleMethods.provisionalDraft("Brutus", "Ranged (free-to-play)"));
    }
    @Test void engineDraftReplacementPlansFromTheBank() {
        for (var c : DRAFT_CASES) {
            var choice = StyleMethodPicker.choose(c[0], CombatStyle.valueOf(c[1]), null, Tier.RECOMMENDED);
            var plan = BestBankPlanner.plan(c[0], choice.method(), choice.gearTier(), bank(mixedBank()), maxed(), null);
            String ctx = c[0] + " " + c[1] + " " + plan.verdict() + " blockers=" + plan.blockers();
            assertNotEquals(BestBankPlanner.Verdict.UNKNOWN, plan.verdict(), ctx);
            var weapon = plan.gear().get(4);
            assertNotNull(weapon, ctx);
            assertNotNull(weapon.shown(), ctx);
            assertTrue(mixedBank().containsKey(weapon.shown().id()), "weapon comes from the bank: " + ctx + " got " + weapon.shown());
        }
    }

    // ------------------------------------------------------------ category 2: cross-style blockers

    static final String[][] CROSS_STYLE = {
        {"Doom of Mokhaiotl","RANGED","Magic:","Purging staff"},
        {"Hespori","MELEE","Ranged:","Iron knife"},
        {"The Nightmare","MELEE","Wrath rune","No complete usable hybrid"},
        {"Phosani's Nightmare","MELEE","Wrath rune","No complete usable hybrid"}};

    @Test void aStyleClickChoosesAStandalonePlanForThatStyle() {
        for (var c : CROSS_STYLE) {
            var style = CombatStyle.valueOf(c[1]);
            var choice = StyleMethodPicker.choose(c[0], style, null, Tier.RECOMMENDED);
            assertFalse(MethodStyles.of(c[0], choice.method()).hybrid(), c[0] + " -> " + choice);
            assertEquals(style, MethodStyles.of(c[0], choice.method()).primary(), c[0] + " -> " + choice);
        }
    }
    @Test void noOtherStyleItemBlocksTheClickedStyle() {
        for (var c : CROSS_STYLE) {
            var choice = StyleMethodPicker.choose(c[0], CombatStyle.valueOf(c[1]), null, Tier.RECOMMENDED);
            var plan = BestBankPlanner.plan(c[0], choice.method(), choice.gearTier(), bank(genericBank()), maxed(), null);
            String all = String.join(" | ", plan.blockers());
            assertFalse(all.contains(c[2]) || all.contains(c[3]), c[0] + " " + c[1] + " still blocked by another style: " + all);
        }
    }
    @Test void hybridMethodsRemainAvailableAndStillNameTheirSwitches() {
        assertTrue(TieredOutfitterCatalog.methods("Doom of Mokhaiotl").stream().anyMatch(m -> m.startsWith("Wiki")));
        assertTrue(TieredOutfitterCatalog.methods("Hespori").stream().anyMatch(m -> m.startsWith("Hybrid")));
        assertTrue(TieredOutfitterCatalog.methods("The Nightmare").stream().anyMatch(m -> m.startsWith("Hybrid")));
        // The hybrid's own plan still reports its switch requirement honestly (it is not silently passed).
        var hybrid = TieredOutfitterCatalog.methods("Doom of Mokhaiotl").stream().filter(m -> m.startsWith("Wiki")).findFirst().orElseThrow();
        var plan = BestBankPlanner.plan("Doom of Mokhaiotl", hybrid, Tier.RECOMMENDED, bank(genericBank()), maxed(), null);
        assertTrue(String.join(" | ", plan.blockers()).contains("Purging staff") || plan.verdict() != BestBankPlanner.Verdict.READY,
            plan.blockers().toString());
    }

    // ------------------------------------------------------------ category 3: Dagannoth Kings route items

    /** Live RuneLite facts can report the pet rock as a two-handed weapon; the catalog facts do not. */
    static ItemFacts liveLikeFacts() {
        return ItemFacts.catalogDerived().overlay(ItemFacts.of(Map.of(
            3695, new ItemFacts.Fact(ItemFacts.WEAPON, ItemFacts.Hands.TWO, "test: live-like pet rock"),
            805, new ItemFacts.Fact(ItemFacts.WEAPON, ItemFacts.Hands.ONE, "test: rune thrownaxe"))));
    }
    @Test void waterbirthRouteItemsNeverReserveCombatSwitchSpace() {
        var b = genericBank(); b.put(3695, 1); b.put(805, 5); b.put(12954, 1);
        for (String m : List.of("Supreme, melee", "Prime, ranged", "Rex · Melee (engine-only)")) {
            var plan = BestBankPlanner.plan("Dagannoth Kings", m, Tier.RECOMMENDED, bank(b), maxed(), liveLikeFacts());
            String all = String.join(" | ", plan.blockers());
            assertFalse(all.contains("Pet rock") || all.contains("thrownaxe") && all.contains("free inventory slot"),
                m + " still blocked by route gear switch space: " + all);
            assertTrue(plan.inventory().stream().anyMatch(c -> c != null && c.shown() != null && c.shown().id() == 3695),
                m + " still packs the pet rock for the door route");
        }
    }
    @Test void routeExclusionIsScopedToTheKings() {
        assertTrue(BestBankPlanner.routeOnlyItem("Dagannoth Kings", 3695));
        assertFalse(BestBankPlanner.routeOnlyItem("Zulrah", 805));
        assertFalse(BestBankPlanner.routeOnlyItem("Dagannoth Kings", 4151));
    }

    // ------------------------------------------------------------ OUTFITTER-SWEEP-02: F2P equipment for F2P bosses

    static final int RUNE_SCIMITAR = 1333, RUNE_KITESHIELD = 1201, TRIDENT_SEAS = 11907, DRAGON_DEFENDER = 12954;

    static Map<Integer,Integer> mixedBank() {
        var b = genericBank(); b.put(RUNE_SCIMITAR, 1); b.put(RUNE_KITESHIELD, 1); b.put(TRIDENT_SEAS, 1); b.put(DRAGON_DEFENDER, 1);
        b.put(853, 1); b.put(890, 1000); // maple shortbow + adamant arrows (F2P)
        return b;
    }
    /** Members-only items in the test bank (wiki-gamedata "members": true). */
    static boolean members(int id) { return Set.of(WHIP, RUNE_CROSSBOW, MSB, TRIDENT_SEAS, DRAGON_DEFENDER).contains(id); }
    @Test void freeToPlayBossesSearchOnlyFreeToPlayEquipment() {
        for (String boss : BossRegistry.FREE_TO_PLAY) for (var style : CombatStyle.values()) {
            var choice = StyleMethodPicker.choose(boss, style, null, Tier.RECOMMENDED);
            if (choice == null || !choice.hasGear()) continue;
            var plan = BestBankPlanner.plan(boss, choice.method(), choice.gearTier(), bank(mixedBank()), maxed(), null);
            String ctx = boss + " " + style + " " + choice.method() + " -> ";
            for (var cell : plan.gear()) if (cell != null && cell.shown() != null)
                assertFalse(members(cell.shown().id()), ctx + "members item " + cell.shown().name());
        }
    }
    @Test void membersBossesKeepMembersEquipment() {
        var choice = StyleMethodPicker.choose("Sarachnis", CombatStyle.MELEE, null, Tier.RECOMMENDED);
        var plan = BestBankPlanner.plan("Sarachnis", choice.method(), choice.gearTier(), bank(mixedBank()), maxed(), null);
        assertEquals(WHIP, plan.gear().get(4).shown().id(), "members boss still uses the whip: " + plan.gear().get(4).shown());
        assertFalse(BossRegistry.freeToPlay("Scurrius"), "Scurrius is members-only (dossier 3B)");
    }
    @Test void brutusMeleePicksTheRuneScimitarOverTheWhip() {
        var choice = StyleMethodPicker.choose("Brutus", CombatStyle.MELEE, null, Tier.RECOMMENDED);
        var plan = BestBankPlanner.plan("Brutus", choice.method(), choice.gearTier(), bank(mixedBank()), maxed(), null);
        assertEquals(RUNE_SCIMITAR, plan.gear().get(4).shown().id(), choice.method() + " weapon " + plan.gear().get(4).shown());
    }

    @Test void freeToPlayBossDoesNotRestrictOwnedMembersGearOnAMembersWorld() {
        var members = maxed().withWorldAccess(gg.feral.burrow.pathfinder.SuggestionEngine.WorldAccess.MEMBERS);
        var free = maxed().withWorldAccess(gg.feral.burrow.pathfinder.SuggestionEngine.WorldAccess.FREE);
        var unknown = maxed();
        assertTrue(members.membersEquipmentAllowedFor("Brutus"));
        assertTrue(members.membersEquipmentAllowedFor("Obor"));
        assertTrue(members.membersEquipmentAllowedFor("Bryophyta"));
        assertFalse(free.membersEquipmentAllowedFor("Brutus"));
        assertFalse(free.membersEquipmentAllowedFor("Scurrius"));
        assertFalse(unknown.membersEquipmentAllowedFor("Brutus"));
        // An unobserved world must not silently permit members gear because a boss
        // arrived via a differently-cased name or alias rather than its canonical ID.
        assertTrue(BossRegistry.freeToPlay("obor"));
        assertTrue(BossRegistry.freeToPlay("BRYOPHYTA"));
        assertFalse(BossRegistry.freeToPlay("Scurrius"));
        assertFalse(unknown.membersEquipmentAllowedFor("obor"));
        assertFalse(unknown.membersEquipmentAllowedFor("BRYOPHYTA"));
        assertTrue(members.membersEquipmentAllowedFor("obor"));
        assertFalse(free.membersEquipmentAllowedFor("obor"));

        var choice = StyleMethodPicker.choose("Brutus", CombatStyle.MELEE, null, Tier.RECOMMENDED);
        var onMembers = BestBankPlanner.plan("Brutus", choice.method(), choice.gearTier(),
            bank(mixedBank()), members, null);
        assertEquals(WHIP, onMembers.gear().get(4).shown().id(),
            "Brutus on a members world should choose owned Abyssal whip rather than an F2P-only scimitar");

        var onFree = BestBankPlanner.plan("Brutus", choice.method(), choice.gearTier(),
            bank(mixedBank()), free, null);
        assertEquals(RUNE_SCIMITAR, onFree.gear().get(4).shown().id(),
            "Actual F2P world must not plan the members-only whip");
    }

    @Test void membersOnlyBossCannotClaimAccessOnAnObservedF2pWorld() {
        var blocked = new ArrayList<String>();
        var checks = new ArrayList<String>();
        EncounterAccess.review("Scurrius", "Melee", maxed()
            .withWorldAccess(gg.feral.burrow.pathfinder.SuggestionEngine.WorldAccess.FREE),
            gg.feral.burrow.bib.SlayerTask.UNKNOWN, blocked, checks);
        assertTrue(blocked.stream().anyMatch(b -> b.contains("requires a members world")), blocked.toString());
    }

    static final int SWORDFISH = 373, TROUT = 333, LOBSTER = 379, KARAMBWAN = 3144, SERP_UNCHARGED = 12929, SERP_CHARGED = 12931;

    static boolean packedMembersSupply(BestBankPlanner.SupplyCell cell) {
        if (cell == null || cell.shown() == null) return false;
        var status = cell.status();
        boolean packed = status == BestBankPlanner.SupplyStatus.STOCKED || status == BestBankPlanner.SupplyStatus.LOWER_DOSE
            || status == BestBankPlanner.SupplyStatus.SWITCH_OWNED || status == BestBankPlanner.SupplyStatus.SHORT;
        return packed && Set.of(SHARK, PRAYER_POT, KARAMBWAN).contains(cell.shown().id());
    }

    /** OUTFITTER-SIM-01: F2P bosses keep Feral Gear Lab's equipment filter and also refuse members food and potions. */
    @Test void freeToPlayBossesDoNotPackMembersSupplies() {
        var supplies = mixedBank();
        supplies.put(SWORDFISH, 40); supplies.put(TROUT, 40); supplies.put(LOBSTER, 40);
        for (String boss : BossRegistry.FREE_TO_PLAY) for (var style : CombatStyle.values()) {
            var choice = StyleMethodPicker.choose(boss, style, null, Tier.RECOMMENDED);
            if (choice == null || !choice.hasGear()) continue;
            var plan = BestBankPlanner.plan(boss, choice.method(), choice.gearTier(), bank(supplies), maxed(), null);
            for (var cell : plan.inventory())
                assertFalse(packedMembersSupply(cell), boss + " " + style + " packed " + cell);
            assertTrue(plan.inventory().stream().anyMatch(c -> c.shown() != null && Set.of(SWORDFISH, TROUT, LOBSTER).contains(c.shown().id())),
                boss + " " + style + " should pack owned F2P food");
        }
    }

    @Test void membersBossStillPacksShark() {
        var choice = StyleMethodPicker.choose("Scurrius", CombatStyle.MELEE, null, Tier.RECOMMENDED);
        var plan = BestBankPlanner.plan("Scurrius", choice.method(), choice.gearTier(), bank(genericBank()), maxed(), null);
        assertTrue(plan.inventory().stream().anyMatch(c -> c.shown() != null && c.shown().id() == SHARK),
            "a members boss is not put on the F2P supply filter: " + plan.inventory());
    }

    /** OUTFITTER-SIM-01: id 12929 is the uncharged helm. The catalogue folds it, so the name filter never sees it. */
    @Test void unchargedSerpentineHelmIsNotWorn() {
        var own = mixedBank();
        own.put(SERP_UNCHARGED, 1);
        own.put(1163, 1); // rune full helm, wearable without charges
        var choice = StyleMethodPicker.choose("Sarachnis", CombatStyle.MELEE, null, Tier.RECOMMENDED);
        var plan = BestBankPlanner.plan("Sarachnis", choice.method(), choice.gearTier(), bank(own), maxed(), null);
        var head = plan.gear().get(0);
        assertTrue(head.shown() == null || head.shown().id() != SERP_UNCHARGED, String.valueOf(head));
        var charged = new HashMap<>(mixedBank());
        charged.put(SERP_CHARGED, 1);
        var withCharge = BestBankPlanner.plan("Sarachnis", choice.method(), choice.gearTier(), bank(charged), maxed(), null);
        assertEquals(SERP_CHARGED, withCharge.gear().get(0).shown().id(), String.valueOf(withCharge.gear().get(0)));
    }
}
