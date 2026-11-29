package gg.feral.burrow.core;

import gg.feral.burrow.core.PrePotPlanner.Account;
import gg.feral.burrow.core.PrePotPlanner.ActiveBoosts;
import gg.feral.burrow.core.PrePotPlanner.Effect;
import gg.feral.burrow.core.PrePotRoutine.Kind;
import gg.feral.burrow.core.PrePotRoutine.Location;
import gg.feral.burrow.core.PrePotRoutine.Routine;
import gg.feral.burrow.core.PrePotRoutine.Step;
import gg.feral.burrow.core.PrePotRoutine.Stock;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.pathfinder.SuggestionEngine.WorldAccess;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Ferox preparation order against synthetic account evidence. Not a Windows RuneLite pass. */
class PrePotFeroxRoutineJUnitTest {
    private static final int RANGING_4 = 2444;
    private static final int RANGING_2 = 171;
    private static final int RANGING_1 = 173;
    private static final int BLIGHTED_MANTA = 24589;
    private static final int BLIGHTED_RESTORE_4 = 24598;

    private static BankEvidence open(Map<Integer, Integer> bank, Map<Integer, Integer> inventory, Map<Integer, Integer> equipment) {
        return new BankEvidence(bank, inventory, equipment, BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT,
            1L, true, false);
    }

    private static Routine plan(String boss, String method, BankEvidence evidence) {
        return PrePotRoutine.plan(boss, method, Tier.RECOMMENDED, evidence, ActiveBoosts.unknown(), Account.MAIN);
    }

    @Test void chargesBelowOneAreNotATeleport() {
        assertFalse(PrePotRoutine.usableCharges(0));
        assertFalse(PrePotRoutine.usableCharges(-1));
        assertTrue(PrePotRoutine.usableCharges(1));
        assertTrue(PrePotRoutine.usableCharges(3));
        assertTrue(PrePotRoutine.usableCharges(8));
        assertFalse(PrePotRoutine.usableCharges(9));
    }

    @Test void chargedRingIsShownAndUnchargedIsNotUsable() {
        Routine charged = plan("Zulrah", "Magic-only Zulrah loadout", open(Map.of(PrePotRoutine.DUELING[8], 1), Map.of(), Map.of()));
        Step ferox = charged.step(Kind.FEROX);
        assertEquals(Stock.AVAILABLE, ferox.stock());
        assertEquals(8, ferox.charges());
        assertEquals(PrePotRoutine.DUELING[8], ferox.itemId());
        assertTrue(ferox.detail().contains("Ferox Enclave"));

        Routine partial = plan("Zulrah", "Magic-only Zulrah loadout", open(Map.of(PrePotRoutine.DUELING[3], 1), Map.of(), Map.of()));
        assertEquals(3, partial.step(Kind.FEROX).charges());
        assertEquals(PrePotRoutine.DUELING[3], partial.step(Kind.FEROX).itemId());
        assertEquals(Stock.AVAILABLE, partial.step(Kind.FEROX).stock());

        Routine lowest = plan("Zulrah", "Magic-only Zulrah loadout",
            open(Map.of(PrePotRoutine.DUELING[1], 1, PrePotRoutine.DUELING[8], 1), Map.of(), Map.of()));
        assertEquals(1, lowest.step(Kind.FEROX).charges(), "a 1-charge ring covers Ferox without breaking the full ring");

        if (PrePotRoutine.DUELING_UNCHARGED > 0) {
            Routine bare = plan("Zulrah", "Magic-only Zulrah loadout",
                open(Map.of(PrePotRoutine.DUELING_UNCHARGED, 1), Map.of(), Map.of()));
            assertEquals(Stock.NOT_USABLE, bare.step(Kind.FEROX).stock());
            assertEquals(0, bare.step(Kind.FEROX).charges());
        }
    }

    @Test void missingStaleAndHistoricalRingsStayDistinct() {
        Routine missing = plan("Zulrah", "Magic-only Zulrah loadout", open(Map.of(385, 4), Map.of(), Map.of()));
        assertEquals(Stock.MISSING, missing.step(Kind.FEROX).stock());
        assertTrue(missing.step(Kind.FEROX).detail().toLowerCase().contains("no other ferox"));

        BankEvidence stale = open(Map.of(PrePotRoutine.DUELING[4], 1), Map.of(), Map.of()).markStale();
        assertEquals(Stock.STALE, plan("Zulrah", "Magic-only Zulrah loadout", stale).step(Kind.FEROX).stock());

        BankEvidence historical = new BankEvidence(Map.of(PrePotRoutine.DUELING[6], 1), Map.of(), Map.of(),
            BankEvidence.Population.HISTORICAL_ARCHIVE, 1_000L, false, false, 0L, false);
        assertEquals(Stock.HISTORICAL, plan("Zulrah", "Magic-only Zulrah loadout", historical).step(Kind.FEROX).stock());
        assertEquals(Stock.UNKNOWN, plan("Zulrah", "Magic-only Zulrah loadout", null).step(Kind.FEROX).stock());
    }

    @Test void mixedDosesReportContainersSeparatelyFromDosesAndDoNotDoubleCount() {
        Routine mixed = plan("Zulrah", "Ranged-only", open(
            Map.of(RANGING_4, 1), Map.of(RANGING_1, 1), Map.of()));
        Step drink = mixed.steps().stream().filter(step -> step.kind() == Kind.DRINK && step.label().toLowerCase().contains("rang")).findFirst().orElseThrow();
        assertEquals(Stock.AVAILABLE, drink.stock());
        assertEquals(2, drink.containers());
        assertEquals(5, drink.doses());
        assertEquals(1, drink.consumeDoses());
        assertTrue(drink.consumeDoses() <= drink.doses());
        assertEquals(RANGING_1, drink.itemId());

        BankEvidence overlap = new BankEvidence(Map.of(RANGING_4, 4), Map.of(), Map.of(),
            BankEvidence.Population.HISTORICAL_ARCHIVE, 1_000L, false, false, 0L, false)
            .withLiveCarried(Map.of(RANGING_4, 1), Map.of(), 2_000L);
        Step carried = plan("Zulrah", "Ranged-only", overlap).steps().stream()
            .filter(step -> step.kind() == Kind.DRINK && step.label().toLowerCase().contains("rang")).findFirst().orElseThrow();
        assertEquals(1, carried.containers(), "a closed historical bank is not added to the live inventory");
        assertEquals(4, carried.doses());
        assertEquals(1, carried.consumeDoses());

        Routine inventoryOnly = plan("Zulrah", "Ranged-only", open(Map.of(), Map.of(RANGING_2, 1), Map.of()));
        Step fromPack = inventoryOnly.steps().stream().filter(step -> step.kind() == Kind.DRINK && step.label().toLowerCase().contains("rang")).findFirst().orElseThrow();
        assertEquals(1, fromPack.containers());
        assertEquals(2, fromPack.doses());
        assertTrue(fromPack.detail().toLowerCase().contains("inventory"));

        Routine bankOnly = plan("Zulrah", "Ranged-only", open(Map.of(RANGING_4, 2), Map.of(), Map.of()));
        Step fromBank = bankOnly.steps().stream().filter(step -> step.kind() == Kind.DRINK && step.label().toLowerCase().contains("rang")).findFirst().orElseThrow();
        assertEquals(2, fromBank.containers());
        assertEquals(8, fromBank.doses());
        assertTrue(fromBank.detail().toLowerCase().contains("bank"));
        assertEquals(1, fromBank.consumeDoses());
    }

    @Test void blightedFoodIsNotTripFoodOutsideItsLocations() {
        assertTrue(PrePotRoutine.blighted(BLIGHTED_MANTA));
        assertFalse(PrePotRoutine.consumableAt(BLIGHTED_MANTA, Location.ORDINARY));
        assertTrue(PrePotRoutine.consumableAt(BLIGHTED_MANTA, Location.FEROX));
        assertTrue(PrePotRoutine.consumableAt(BLIGHTED_MANTA, Location.WILDERNESS));
        assertTrue(PrePotRoutine.consumableAt(385, Location.ORDINARY));

        Routine zulrah = plan("Zulrah", "Ranged-only", open(Map.of(BLIGHTED_MANTA, 3, BLIGHTED_RESTORE_4, 1), Map.of(), Map.of()));
        assertTrue(zulrah.steps().stream().noneMatch(step -> step.itemId() == BLIGHTED_MANTA || step.itemId() == BLIGHTED_RESTORE_4));
        assertTrue(zulrah.warnings().stream().anyMatch(warning -> warning.toLowerCase().contains("blighted") && warning.contains("Zulrah")));
        Step ranging = zulrah.steps().stream().filter(step -> step.kind() == Kind.DRINK && step.label().toLowerCase().contains("rang")).findFirst().orElseThrow();
        assertEquals(Stock.MISSING, ranging.stock());
        assertNotEquals(BLIGHTED_RESTORE_4, ranging.itemId());

        Routine wilderness = plan("Vet'ion", "Wiki · Melee", open(Map.of(BLIGHTED_MANTA, 2), Map.of(), Map.of()));
        Step kept = wilderness.steps().stream().filter(step -> step.itemId() == BLIGHTED_MANTA).findFirst().orElseThrow();
        assertEquals(Kind.CARRY, kept.kind());
        assertEquals(2, kept.containers());
        assertEquals(0, kept.consumeDoses());
        assertTrue(kept.retainedForTrip());
        assertTrue(kept.detail().contains("Wilderness"));
    }

    @Test void feroxPoolComesBeforeDrinksAndDepartureIsLast() {
        for (String[] boss : new String[][]{
            {"Zulrah", "Magic-only Zulrah loadout"},
            {"Vorkath", "Ranged crossbow"},
            {"Yama", "Wiki · Melee"},
            {"Vet'ion", "Wiki · Melee"},
            {"Venenatis", "Wiki · Melee"}
        }) {
            Routine routine = plan(boss[0], boss[1], open(Map.of(PrePotRoutine.DUELING[2], 1, RANGING_4, 1), Map.of(), Map.of()));
            List<Kind> kinds = routine.steps().stream().map(Step::kind).collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList));
            assertEquals(Kind.FEROX, kinds.get(0), boss[0]);
            assertEquals(Kind.RESTORE, kinds.get(1), boss[0]);
            assertEquals(Kind.DEPART, kinds.get(kinds.size() - 1), boss[0]);
            assertEquals(Stock.INSTRUCTION, routine.step(Kind.RESTORE).stock(), boss[0]);
            assertTrue(routine.step(Kind.RESTORE).detail().contains("does not use the pool"), boss[0]);
            int restore = kinds.indexOf(Kind.RESTORE);
            int depart = kinds.lastIndexOf(Kind.DEPART);
            int lastDrink = -1;
            int firstCarry = Integer.MAX_VALUE;
            for (int i = 0; i < kinds.size(); i++) {
                if (kinds.get(i) == Kind.DRINK) lastDrink = i;
                if (kinds.get(i) == Kind.CARRY && i < firstCarry) firstCarry = i;
            }
            if (lastDrink >= 0) assertTrue(restore < lastDrink, boss[0]);
            if (lastDrink >= 0 && firstCarry < Integer.MAX_VALUE) assertTrue(lastDrink < firstCarry, boss[0]);
            assertTrue(depart > restore, boss[0]);
            for (Step step : routine.steps()) {
                if (step.doses() > 0) assertTrue(step.consumeDoses() <= step.doses(), step.detail());
                if (!step.retainedForTrip() && step.kind() == Kind.CARRY) assertEquals(0, step.consumeDoses());
            }
        }
    }

    @Test void bossChangeReplacesThePlanAndUnknownRoutesStayUnknown() {
        Routine zulrah = plan("Zulrah", "Magic-only Zulrah loadout", open(Map.of(), Map.of(), Map.of()));
        Routine vorkath = plan("Vorkath", "Ranged crossbow", open(Map.of(), Map.of(), Map.of()));
        assertTrue(zulrah.steps().stream().anyMatch(step -> step.kind() == Kind.DRINK && step.label().toLowerCase().contains("magic")));
        assertTrue(vorkath.steps().stream().anyMatch(step -> step.label().toLowerCase().contains("antifire") || step.label().toLowerCase().contains("dragon")));
        assertFalse(vorkath.steps().stream().anyMatch(step -> step.kind() == Kind.DRINK && step.label().toLowerCase().contains("magic")));
        Step zulrahDepart = zulrah.step(Kind.DEPART);
        assertTrue(zulrahDepart.routeVerified(), zulrahDepart.detail());
        assertTrue(zulrahDepart.label().toLowerCase().contains("zul-andra") || zulrahDepart.detail().toLowerCase().contains("zul-andra"));
        Step vorkathDepart = vorkath.step(Kind.DEPART);
        assertTrue(vorkathDepart.routeVerified());
        assertTrue(vorkathDepart.detail().contains("Dragon Slayer II (unverified)"));
        Routine yama = plan("Yama", "Wiki · Melee", open(Map.of(), Map.of(), Map.of()));
        assertTrue(yama.step(Kind.DEPART).detail().contains("A Kingdom Divided (unverified)"));
        Routine mole = plan("Giant Mole", "Magic · engine-only", null);
        assertFalse(mole.step(Kind.DEPART).routeVerified());
    }

    @Test void zulrahRoutesDoNotDependOnScrollBeingListedInTheLoadout() {
        AccountContext ready = new AccountContext(Map.of("Agility", 76),
            Map.of("Regicide", "FINISHED", "Fairytale II - Cure a Queen", "FINISHED"));
        for (Account account : List.of(Account.MAIN, Account.IRONMAN)) {
            var routine = PrePotRoutine.plan("Zulrah", "Ranged-only", Tier.RECOMMENDED,
                open(Map.of(12938, 5), Map.of(), Map.of(772, 1)), null, account, ready, WorldAccess.MEMBERS);
            var travel = routine.steps().stream().filter(step -> step.kind() == Kind.DEPART).collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList));
            assertEquals(List.of("Zul-andra teleport", "Fairy ring BJS", "Charter to Port Tyras"),
                travel.stream().map(Step::label).collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList)));
            assertEquals(Stock.AVAILABLE, travel.get(0).stock());
            assertEquals(5, travel.get(0).containers());
            assertTrue(travel.get(0).detail().contains("board the boat"));
            assertTrue(travel.get(1).detail().contains("Staff carried"));
            assertTrue(travel.get(1).detail().contains("76 Agility"));
            var house = routine.steps().stream().filter(step -> step.label().startsWith("House pool")).findFirst().orElseThrow();
            assertEquals(account == Account.IRONMAN, house.detail().contains("your house"));
        }
    }

    @Test void travelDistinguishesUnknownStockAndUnverifiedOrBlockedRequirements() {
        var unknown = plan("Zulrah", "Ranged-only", null);
        assertEquals(Stock.UNKNOWN, unknown.step(Kind.DEPART).stock());
        assertTrue(unknown.step(Kind.DEPART).detail().contains("Regicide (unverified)"));
        var partial = open(Map.of(385, 2), Map.of(), Map.of()).withCarriedObserved(false);
        assertEquals(Stock.UNKNOWN, plan("Zulrah", "Ranged-only", partial).step(Kind.DEPART).stock());
        var missing = plan("Zulrah", "Ranged-only", open(Map.of(), Map.of(), Map.of()));
        assertEquals(Stock.MISSING, missing.step(Kind.DEPART).stock());
        var context = new AccountContext(Map.of("Agility", 70),
            Map.of("Regicide", "IN_PROGRESS", "Fairytale II - Cure a Queen", "IN_PROGRESS"));
        var blocked = PrePotRoutine.plan("Zulrah", "Ranged-only", Tier.RECOMMENDED,
            open(Map.of(), Map.of(12938, 1), Map.of()), null, Account.IRONMAN, context, WorldAccess.MEMBERS);
        assertEquals(Stock.AVAILABLE, blocked.step(Kind.DEPART).stock(), "item ownership is independent of access");
        assertTrue(blocked.step(Kind.DEPART).detail().contains("Regicide unfinished"));
        assertTrue(blocked.steps().stream().anyMatch(step -> step.detail().contains("Verify fairy ring access")
            && step.detail().contains("Base 70")));
        var free = PrePotRoutine.plan("Zulrah", "Ranged-only", Tier.RECOMMENDED,
            open(Map.of(12938, 1), Map.of(), Map.of(PrePotRoutine.DUELING[3], 1)), null, Account.MAIN, context, WorldAccess.FREE);
        assertEquals("Members routes", free.step(Kind.DEPART).label());
        assertFalse(free.steps().stream().anyMatch(step -> step.kind() == Kind.FEROX));
    }

    @Test void restockUsesMethodDoseAndFoodTargetsAndSeparatesCarriedStock() {
        var routine = plan("Zulrah", "Ranged-only", open(Map.of(2434, 1, 141, 1, 385, 6), Map.of(143, 1, 385, 2), Map.of()));
        var prayer = routine.steps().stream().filter(step -> step.label().equals("Prayer potion")).findFirst().orElseThrow();
        assertEquals(8, prayer.restock().target());
        assertEquals(7, prayer.doses());
        assertEquals(1, prayer.restock().carried());
        assertTrue(prayer.restock().stockComplete());
        var food = routine.steps().stream().filter(step -> step.label().equals("Shark")).findFirst().orElseThrow();
        assertEquals(12, food.restock().target());
        assertEquals(8, food.containers());
        assertEquals(2, food.restock().carried());
        var unknown = plan("Zulrah", "Ranged-only", null).steps().stream()
            .filter(step -> step.label().equals("Shark")).findFirst().orElseThrow();
        assertFalse(unknown.restock().stockComplete());
        assertFalse(unknown.restock().carriedKnown());
    }

    @Test void twoAccountsDoNotShareStock() {
        BankEvidence main = open(Map.of(RANGING_4, 1), Map.of(), Map.of());
        BankEvidence other = open(Map.of(3040, 1), Map.of(), Map.of());
        Step mainDrink = plan("Zulrah", "Ranged-only", main).steps().stream()
            .filter(step -> step.kind() == Kind.DRINK && step.label().toLowerCase().contains("rang")).findFirst().orElseThrow();
        Step otherDrink = plan("Zulrah", "Ranged-only", other).steps().stream()
            .filter(step -> step.kind() == Kind.DRINK && step.label().toLowerCase().contains("rang")).findFirst().orElseThrow();
        assertEquals(Stock.AVAILABLE, mainDrink.stock());
        assertEquals(Stock.MISSING, otherDrink.stock());
        assertNotEquals(mainDrink.itemId(), other.bank().keySet().iterator().next());
    }

    @Test void cohortIsTheExistingReverseFive() {
        List<String> roster = BossRegistry.selectableIds().stream().sorted(String.CASE_INSENSITIVE_ORDER).collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList));
        assertEquals(60, roster.size());
        assertEquals(List.of("Venenatis", "Vet'ion", "Vorkath", "Yama", "Zulrah"), roster.subList(55, 60));
    }

    @Test void anActiveBoostDoesNotSkipTheDrinkThatFollowsThePool() {
        Routine boosted = PrePotRoutine.plan("Zulrah", "Ranged-only", Tier.RECOMMENDED,
            open(Map.of(RANGING_4, 1), Map.of(), Map.of()),
            ActiveBoosts.timed(Map.of(Effect.RANGED, 120)), Account.MAIN);
        Step drink = boosted.steps().stream().filter(step -> step.kind() == Kind.DRINK && step.label().toLowerCase().contains("rang")).findFirst().orElseThrow();
        assertEquals(Stock.AVAILABLE, drink.stock());
        assertEquals(1, drink.consumeDoses());
        assertTrue(boosted.step(Kind.RESTORE).order() < drink.order());
        assertTrue(boosted.warnings().stream().anyMatch(warning -> warning.contains("after the pool")));
    }

}
