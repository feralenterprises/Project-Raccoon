package com.feralenterprises.raccoon.playtest.r02.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.EncounterDef;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.shared.DropOdds;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteContext;
import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

public class BurrowDropOddsTest {
	@Test void aggregatesZulrahSharedRollsAndIndependentTertiaries() {
		var odds = BurrowDropOdds.byKills("zulrah", null, 100).orElseThrow();
		assertEquals(8, odds.includedDrops.size());
		assertEquals("58.2% by 100 eligible KC", odds.byKc);
		var pet = BurrowDropOdds.byKills("zulrah", 12921, 100).orElseThrow();
		assertEquals("2.5% by 100 eligible KC", pet.byKc);
		assertEquals(List.of("Pet snakeling"), pet.includedDrops);
	}

	@Test void bossDropAndPetLinksUseTheSameAccountLookup() {
		var snapshot = snapshot(AccountScope.of("test", 1), Evidence.count(25, Instant.EPOCH, "official"));
		RouteContext context = context(snapshot);
		assertTrue(DropOdds.forAccount(context, "vorkath", null).orElseThrow().includedDrops.contains("Vorki"));
		assertEquals("0.8% by 25 eligible KC", DropOdds.forAccount(context, "vorkath", 21992).orElseThrow().byKc);
		assertTrue(DropOdds.forAccount(context, "vorkath", 21907).isEmpty());
		assertTrue(BurrowDropOdds.byKills("scurrius", 28801, 25).isEmpty());
	}

	@Test void verifiedZeroDiffersFromUnknownStaleManualAndLoggedOut() {
		var signedIn = AccountScope.of("test", 1);
		assertEquals("0.0% by 0 eligible KC", DropOdds.forAccount(
			context(snapshot(signedIn, Evidence.count(0, Instant.EPOCH, "official"))), "vorkath", null).orElseThrow().byKc);
		for (Evidence<Integer> count : List.of(Evidence.<Integer>unknown(), Evidence.<Integer>unavailable(),
			Evidence.stale(100, Instant.EPOCH, "saved"))) {
			assertTrue(DropOdds.forAccount(context(snapshot(signedIn, count)), "vorkath", 21992).isEmpty());
		}
		assertTrue(DropOdds.forAccount(context(snapshot(AccountScope.signedOut(2), Evidence.count(100, Instant.EPOCH, "official"))),
			"vorkath", 21992).isEmpty());
	}

	@Test void newPetRowsUseOnlyVerifiedEligibleKcAndExposeTheirOwnRate() {
		var scope = AccountScope.of("test", 1);
		var counts = FixtureSnapshot.builder(scope).officialKc("giant-mole", Evidence.count(3000, Instant.EPOCH, "official"))
			.manualKc("giant-mole", Evidence.count(9999, Instant.EPOCH, "manual")).build();
		var pet = DropOdds.forAccount(context(counts), "giant-mole", 12646).orElseThrow();
		assertEquals("63.2% by 3,000 eligible KC", pet.byKc);
		assertEquals("1/3,000", pet.eligibleRollRate);
		assertTrue(BurrowDropOdds.byKills("giant-mole", null, 3000).isEmpty());
		assertEquals("1/3,000", BurrowDropOdds.byKills("sarachnis", 23495, 1).orElseThrow().eligibleRollRate);
		assertEquals("1/3,000", BurrowDropOdds.byKills("kraken", 12655, 1).orElseThrow().eligibleRollRate);
		assertTrue(BurrowDropOdds.byKills("scurrius", 28801, 3000).isEmpty());
	}

	@Test void friendsOddsRequireCurrentGameEvidenceRatherThanHiscoresCalibration() {
		var scope = AccountScope.of("live-aaaaaaaaaaaa", 1);
		var inGame = context(snapshot(scope, Evidence.count(25, Instant.EPOCH, "Game chat count")));
		assertEquals("0.8% by 25 eligible KC", DropOdds.forPetAccount(inGame, "vorkath", 21992).orElseThrow().byKc);
		var calibrated = context(snapshot(scope, Evidence.count(25, Instant.EPOCH, "Official Hiscores (may lag live game)")));
		assertTrue(DropOdds.forPetAccount(calibrated, "vorkath", 21992).isEmpty());
		assertTrue(DropOdds.forAccount(calibrated, "vorkath", null).isPresent());
		var prior = context(snapshot(scope, Evidence.stale(25, Instant.EPOCH, "Game chat count")));
		assertTrue(DropOdds.forPetAccount(prior, "vorkath", 21992).isEmpty());
	}

	private static FixtureSnapshot snapshot(AccountScope scope, Evidence<Integer> count) {
		return FixtureSnapshot.builder(scope).officialKc("vorkath", count)
			.manualKc("vorkath", Evidence.count(100, Instant.EPOCH, "manual")).build();
	}

	private static RouteContext context(FixtureSnapshot snapshot) {
		var advisor = new CombatAdvisor() {
			@Override public boolean supports(String encounter, String style) { return false; }
			@Override public void bestInBank(FixtureSnapshot s, String e, String style, Consumer<Plan> ready) { }
			@Override public DropOdds dropOdds() { return BurrowDropOdds::byKills; }
		};
		return (RouteContext) Proxy.newProxyInstance(RouteContext.class.getClassLoader(), new Class<?>[]{RouteContext.class},
			(proxy, method, args) -> {
				switch (method.getName()) {
					case "snapshot": return snapshot;
					case "registry": return new Registry(List.of(), List.of(
						TestFixtures.registry().encounter("vorkath").orElseThrow(),
						new EncounterDef("giant-mole", "Giant Mole", "Regular", "", "giant-mole")));
					case "combatAdvisor": return advisor;
					default: throw new AssertionError(method);
				}
			});
	}
}
