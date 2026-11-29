package com.feralenterprises.raccoon.playtest.r02.host;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountSkills;
import com.feralenterprises.raccoon.playtest.r02.fixture.CaptureState;
import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.SkillObservation;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * PLAY mode: turns one {@link LiveObservation} into the frame's snapshot. Only what the game client reported is filled
 * in; everything else (quests, diaries, KC, captures, collection, archive, activity, goal progress) stays UNKNOWN or
 * UNAVAILABLE, exactly as the snapshot contract defines for "not observed". Nothing from the demo package is ever
 * mixed in, so a live page can never show a simulated value as the player's own.
 */
public final class LiveSnapshots {
	/** Provenance shown next to live values. */
	public static final String SOURCE = "Live game client";
	public static final String BANK_SOURCE = "Live game client (bank, when last opened)";

	/** Account Capture source ids the live reading observes (the lane's frozen ten; "bank" comes from the container). */
	public static final String SKILLS = "skills", EQUIPMENT = "equipment", INVENTORY = "inventory";
	/** Capture sources with no game adapter in this candidate: explicitly unavailable in a live scope. */
	public static final java.util.List<String> NO_ADAPTER = java.util.Collections.unmodifiableList(java.util.Arrays.asList(
		"mode", "slayer", "collection", "quests", "diaries", "kills"));

	private LiveSnapshots() { }

	public static FixtureSnapshot build(LiveObservation o, AccountScope scope, int generation, long revision) {
		if (!scope.signedIn() || !scope.account().equals(o.accountKey()))
			throw new IllegalArgumentException("a live snapshot needs the observation's own signed-in scope");
		FixtureSnapshot.Builder b = FixtureSnapshot.builder(scope).generation(generation).revision(revision);
		int known = 0, missing = 0;
		// Only the pinned client's exact skill set counts. A skill absent from the reading (a sparse map) or not yet sent
		// (level 0) is missing and stays unknown, never 0; a name outside the set is ignored, never counted.
		for (String skill : AccountSkills.ALL) {
			Integer level = o.levels().get(skill);
			if (level == null || level < 1) { missing++; continue; }
			known++;
			Long xp = o.xp().get(skill);
			b.skill(skill, new SkillObservation(Evidence.verified(level, o.observedAt(), SOURCE),
				xp == null || xp < 0 ? Evidence.unavailable() : Evidence.verified(xp, o.observedAt(), SOURCE)));
		}
		// Account Capture: what this live reading actually observed (owner P0-01). Sources this candidate has no game
		// adapter for are unavailable, never pending (pending would promise an automatic observation that cannot come).
		b.capture(SKILLS, known == 0 ? Evidence.unknown() : Evidence.verified(missing == 0 ? CaptureState.VERIFIED : CaptureState.PARTIAL, o.observedAt(), SOURCE));
		b.capture(EQUIPMENT, o.equipment() == null ? Evidence.unknown() : Evidence.verified(CaptureState.VERIFIED, o.observedAt(), SOURCE));
		b.capture(INVENTORY, o.inventory() == null ? Evidence.unknown() : Evidence.verified(CaptureState.VERIFIED, o.observedAt(), SOURCE));
		for (String unsupported : NO_ADAPTER) b.capture(unsupported, Evidence.unavailable());
		if (o.equipment() != null) b.container(container(Container.EQUIPMENT, ContainerState.CURRENT, o.observedAt(), SOURCE, o.equipment()));
		if (o.inventory() != null) b.container(container(Container.INVENTORY, ContainerState.CURRENT, o.observedAt(), SOURCE, o.inventory()));
		// The bank is only readable while it is open: a later frame shows it as the last complete look, never as current.
		if (o.bank() != null) b.container(container(Container.BANK, ContainerState.HISTORICAL, o.bankObservedAt(), BANK_SOURCE, o.bank()));
		return b.build();
	}

	private static ContainerObservation container(Container c, ContainerState st, java.time.Instant at, String src, Map<Integer, Long> items) {
		Map<Integer, Long> positive = new LinkedHashMap<>();
		items.forEach((id, n) -> { if (id != null && id > 0 && n != null && n > 0) positive.merge(id, n, Long::sum); });
		return new ContainerObservation(c, st, at, src, positive);
	}
}
