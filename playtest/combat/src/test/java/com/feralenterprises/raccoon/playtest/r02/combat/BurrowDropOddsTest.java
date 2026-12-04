package com.feralenterprises.raccoon.playtest.r02.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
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
					case "registry": return TestFixtures.registry();
					case "combatAdvisor": return advisor;
					default: throw new AssertionError(method);
				}
			});
	}
}
