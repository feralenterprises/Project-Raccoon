package com.feralenterprises.raccoon.playtest.r02.panel.friends;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed;
import java.util.OptionalDouble;
import java.util.OptionalLong;

/** Test-only bridge to the package-private Feral Friends read side, unchanged. */
public final class FriendsArchiveProbe {
	public static final String SQUIRREL = PetHuntEvidence.SQUIRREL;

	public static final class Saved {
		public final long recorded, rated;
		public final boolean observed;
		public final OptionalDouble chance;

		Saved(PetHuntEvidence.Progress p) {
			recorded = p.recorded;
			rated = p.rated;
			observed = p.observed;
			chance = p.chance();
		}
	}

	private FriendsArchiveProbe() { }

	public static Saved squirrel(FixtureSnapshot snapshot) { return new Saved(PetHuntEvidence.progress(snapshot, SQUIRREL)); }

	public static OptionalLong liveLaps(AccountScope scope, ActivityFeed.View live) { return PetHuntEvidence.liveLaps(scope, live); }

	/** Every Ræun method option the hunt card can ask about; Friends has none, so each must be "Unknown". */
	public static String nextRate(FixtureSnapshot snapshot, String option) { return PetHuntEvidence.nextRate(snapshot, SQUIRREL, option); }
}
