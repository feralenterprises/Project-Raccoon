package com.feralenterprises.raccoon.playtest.r02.panel.home;

import com.feralenterprises.raccoon.playtest.r02.combat.BurrowCombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.CaptureState;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.QuestState;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import gg.feral.burrow.core.AccountContext;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public final class HomeAccountConsistencyTest {
	@Test public void homeCoverageAndCombatEligibilityRespectSharedFreshness() {
		AccountScope scope = AccountScope.of("live-aaaaaaaaaaaa", 1);
		Instant now = Instant.EPOCH;
		String quest = "Dragon Slayer II";
		HomeInputs inputs = HomeInputs.synthetic("scurrius", 10, 359, 100, 10000);
		Registry registry = new Registry(List.of(), List.of());
		FixtureSnapshot current = FixtureSnapshot.builder(scope).generation(1).revision(1)
			.quest(quest, Evidence.verified(QuestState.COMPLETE, now, "game"))
			.capture("quests", Evidence.verified(CaptureState.PARTIAL, now, "game")).build();
		FixtureSnapshot saved = FixtureSnapshot.builder(scope).generation(1).revision(2)
			.quest(quest, Evidence.stale(QuestState.COMPLETE, now, "game"))
			.capture("quests", Evidence.stale(CaptureState.PARTIAL, now, "game")).build();
		FixtureSnapshot other = FixtureSnapshot.builder(AccountScope.of("live-bbbbbbbbbbbb", 2))
			.generation(2).revision(1).build();
		assertEquals("Partial", HomeModel.of(current, registry, inputs).questProgress);
		assertEquals(AccountContext.Check.MET, BurrowCombatAdvisor.accountContext(current).quest(quest));
		assertEquals("Unknown", HomeModel.of(saved, registry, inputs).questProgress);
		assertEquals(AccountContext.Check.UNKNOWN, BurrowCombatAdvisor.accountContext(saved).quest(quest));
		assertEquals("Unknown", HomeModel.of(other, registry, inputs).questProgress);
		assertEquals(AccountContext.Check.UNKNOWN, BurrowCombatAdvisor.accountContext(other).quest(quest));
	}
}
