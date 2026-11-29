package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;

import com.feralenterprises.raccoon.playtest.r02.combat.BurrowCombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.QuestState;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatEvidence;
import gg.feral.burrow.core.AccountContext;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** PAR-02/PAR-03: real Pathfinder consumer, Outfitter invalidation key, and existing combat domain adapter. */
public final class SharedAccountConsistencyTest {
	private static final String QUEST = "Song of the Elves";
	private static final AccountScope A = AccountScope.of("live-aaaaaaaaaaaa", 1);
	private static final Instant T = Instant.EPOCH;

	private static FixtureSnapshot snapshot(AccountScope scope, long revision, Evidence<QuestState> quest) {
		return FixtureSnapshot.builder(scope).generation(1).revision(revision).quest(QUEST, quest).build();
	}

	@Test public void verifiedTransitionsReachBothConsumersAndInvalidatePlans() {
		FixtureSnapshot missing = snapshot(A, 1, Evidence.unknown());
		FixtureSnapshot incomplete = snapshot(A, 2, Evidence.verified(QuestState.IN_PROGRESS, T, "game"));
		FixtureSnapshot complete = snapshot(A, 3, Evidence.verified(QuestState.COMPLETE, T.plusSeconds(1), "game"));
		FixtureSnapshot stale = snapshot(A, 4, Evidence.stale(QuestState.COMPLETE, T.plusSeconds(1), "game"));
		assertEquals(PathfinderModel.QuestLabel.UNKNOWN, PathfinderModel.quest(missing, QUEST));
		assertEquals(AccountContext.Check.UNKNOWN, BurrowCombatAdvisor.accountContext(missing).quest(QUEST));
		assertEquals(PathfinderModel.QuestLabel.IN_PROGRESS, PathfinderModel.quest(incomplete, QUEST));
		assertEquals(AccountContext.Check.UNMET, BurrowCombatAdvisor.accountContext(incomplete).quest(QUEST));
		assertEquals(PathfinderModel.QuestLabel.COMPLETE, PathfinderModel.quest(complete, QUEST));
		assertEquals(AccountContext.Check.MET, BurrowCombatAdvisor.accountContext(complete).quest(QUEST));
		assertEquals(PathfinderModel.QuestLabel.UNKNOWN, PathfinderModel.quest(stale, QUEST));
		assertEquals(AccountContext.Check.UNKNOWN, BurrowCombatAdvisor.accountContext(stale).quest(QUEST));
		assertFalse(CombatEvidence.key(missing).equals(CombatEvidence.key(incomplete)));
		assertFalse(CombatEvidence.key(incomplete).equals(CombatEvidence.key(complete)));
		assertFalse(CombatEvidence.key(complete).equals(CombatEvidence.key(stale)));
		assertEquals(CombatEvidence.key(missing), CombatEvidence.key(stale));
		FixtureSnapshot repeated = snapshot(A, 5, Evidence.verified(QuestState.COMPLETE, T.plusSeconds(30), "game"));
		assertEquals(CombatEvidence.key(complete), CombatEvidence.key(repeated));
	}

	@Test public void loginEpochAndAccountArePartOfInvalidation() {
		FixtureSnapshot complete = snapshot(A, 1, Evidence.verified(QuestState.COMPLETE, T, "game"));
		FixtureSnapshot relog = snapshot(AccountScope.of(A.account(), 2), 1, Evidence.unknown());
		FixtureSnapshot other = snapshot(AccountScope.of("live-bbbbbbbbbbbb", 1), 1, Evidence.unknown());
		assertFalse(CombatEvidence.key(complete).equals(CombatEvidence.key(relog)));
		assertFalse(CombatEvidence.key(relog).equals(CombatEvidence.key(other)));
		assertFalse(CombatEvidence.key(snapshot(A, 1, Evidence.unknown())).equals(CombatEvidence.key(relog)));
		assertEquals(AccountContext.Check.UNKNOWN, BurrowCombatAdvisor.accountContext(relog).quest(QUEST));
		assertEquals(PathfinderModel.QuestLabel.UNKNOWN, PathfinderModel.quest(other, QUEST));
	}
}
