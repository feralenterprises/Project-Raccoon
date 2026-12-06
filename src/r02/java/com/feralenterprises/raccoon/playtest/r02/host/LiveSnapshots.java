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

	/** A complete bank witnessed by the client in this session, with historical ownership semantics. */
	public static boolean bankCapturedThisSession(ContainerObservation bank) {
		return bank.state() == ContainerState.HISTORICAL && BANK_SOURCE.equals(bank.source());
	}

	public static FixtureSnapshot build(LiveObservation o, AccountScope scope, int generation, long revision) {
		return build(o, null, scope, generation, revision);
	}

	/**
	 * As above, with what this account last verified ({@code saved}, may be null): a source this reading did not
	 * observe is shown from the saved record as stale ("Saved", with its own time), never as current and never empty;
	 * saved skills are used only while consistent with this reading (XP never decreases).
	 */
	public static FixtureSnapshot build(LiveObservation o, AccountStore.Saved saved, AccountScope scope, int generation, long revision) {
		return build(o, saved, scope, generation, revision, null);
	}

	/** Optional preparation seam. A refused projection is discarded in its entirety, never partially published.
	 * Existing callers use the unchanged base-only overload; activation is a separate gated change. */
	public static FixtureSnapshot build(LiveObservation o, AccountStore.Saved saved, AccountScope scope, int generation,
			long revision, java.util.function.BiPredicate<FixtureSnapshot.Builder, Integer> projection) {
		return build(o, saved, scope, generation, revision, projection, b -> { });
	}

	static FixtureSnapshot build(LiveObservation o, AccountStore.Saved saved, AccountScope scope, int generation,
			long revision, java.util.function.BiPredicate<FixtureSnapshot.Builder, Integer> projection,
			java.util.function.Consumer<FixtureSnapshot.Builder> history) {
		if (!scope.signedIn() || !scope.account().equals(o.accountKey()))
			throw new IllegalArgumentException("a live snapshot needs the observation's own signed-in scope");
		FixtureSnapshot.Builder b = FixtureSnapshot.builder(scope).generation(generation).revision(revision);
		if (o.membersWorld() != null) b.membersWorld(Evidence.verified(o.membersWorld(), o.observedAt(), "Game client world type"));
		int known = 0, missing = 0;
		boolean useSaved = saved != null && AccountStore.skillsConsistent(saved, o);
		// Only the pinned client's exact skill set counts. A skill absent from the reading (a sparse map) or not yet sent
		// (level 0) is missing and stays unknown, never 0; a name outside the set is ignored, never counted.
		for (String skill : AccountSkills.ALL) {
			Integer level = o.levels().get(skill);
			if (level == null || level < 1) {
				missing++;
				Integer was = useSaved ? saved.levels.get(skill) : null;
				if (was != null && saved.skillsAt != null) {
					Long sx = saved.xp.get(skill);
					b.skill(skill, new SkillObservation(Evidence.stale(was, saved.skillsAt, AccountStore.SAVED_SOURCE),
						sx == null ? Evidence.unavailable() : Evidence.stale(sx, saved.skillsAt, AccountStore.SAVED_SOURCE)));
				}
				continue;
			}
			known++;
			Long xp = o.xp().get(skill);
			b.skill(skill, new SkillObservation(Evidence.verified(level, o.observedAt(), SOURCE),
				xp == null || xp < 0 ? Evidence.unavailable() : Evidence.verified(xp, o.observedAt(), SOURCE)));
		}
		// Account Capture: what this live reading actually observed (owner P0-01). Sources this candidate has no game
		// adapter for are unavailable, never pending (pending would promise an automatic observation that cannot come).
		b.capture(SKILLS, known == 0 ? (useSaved && saved.skillsComplete() ? Evidence.stale(CaptureState.VERIFIED, saved.skillsAt, AccountStore.SAVED_SOURCE) : Evidence.unknown())
			: Evidence.verified(missing == 0 ? CaptureState.VERIFIED : CaptureState.PARTIAL, o.observedAt(), SOURCE));
		// Pathfinder goals: quest states the client reported for its whole quest list, and diary tiers it reports complete.
		// Only these readings become evidence; an unread list stays unknown and an incomplete diary tier is never claimed.
		if (o.quests() != null) {
			for (Map.Entry<String, String> q : o.quests().entrySet()) {
				com.feralenterprises.raccoon.playtest.r02.fixture.QuestState st = "FINISHED".equals(q.getValue())
					? com.feralenterprises.raccoon.playtest.r02.fixture.QuestState.COMPLETE
					: "IN_PROGRESS".equals(q.getValue()) ? com.feralenterprises.raccoon.playtest.r02.fixture.QuestState.IN_PROGRESS
					: com.feralenterprises.raccoon.playtest.r02.fixture.QuestState.NOT_STARTED;
				b.quest(q.getKey(), Evidence.verified(st, o.questsAt(), SOURCE));
			}
			b.questCoverage(Evidence.verified(com.feralenterprises.raccoon.playtest.r02.fixture.Coverage.COMPLETE, o.questsAt(), SOURCE));
		}
		if (o.questPoints() != null) b.questPoints(Evidence.verified(o.questPoints(), o.observedAt(), SOURCE));
		if (o.diariesComplete() != null) for (String tier : o.diariesComplete())
			b.diary(tier, Evidence.verified(com.feralenterprises.raccoon.playtest.r02.fixture.QuestState.COMPLETE, o.observedAt(), SOURCE));
		Map<Integer, Long> savedWorn = saved == null ? null : saved.worn, savedInv = saved == null ? null : saved.inventory;
		b.capture(EQUIPMENT, o.equipment() != null ? Evidence.verified(CaptureState.VERIFIED, o.observedAt(), SOURCE)
			: savedWorn != null ? Evidence.stale(CaptureState.VERIFIED, saved.wornAt, AccountStore.SAVED_SOURCE) : Evidence.unknown());
		b.capture(INVENTORY, o.inventory() != null ? Evidence.verified(CaptureState.VERIFIED, o.observedAt(), SOURCE)
			: savedInv != null ? Evidence.stale(CaptureState.VERIFIED, saved.inventoryAt, AccountStore.SAVED_SOURCE) : Evidence.unknown());
		for (String unsupported : NO_ADAPTER) b.capture(unsupported, Evidence.unavailable());
		// Readings present in this observation override "no adapter" for their source only.
		if (o.quests() != null) b.capture("quests", Evidence.verified(CaptureState.VERIFIED, o.questsAt(), SOURCE));
		if (o.diariesComplete() != null) b.capture("diaries", Evidence.verified(CaptureState.PARTIAL, o.observedAt(), SOURCE));
		if (o.equipment() != null) b.container(container(Container.EQUIPMENT, ContainerState.CURRENT, o.observedAt(), SOURCE, o.equipment()));
		else if (savedWorn != null) b.container(container(Container.EQUIPMENT, ContainerState.HISTORICAL, saved.wornAt, AccountStore.SAVED_SOURCE, savedWorn));
		if (o.inventory() != null) b.container(container(Container.INVENTORY, ContainerState.CURRENT, o.observedAt(), SOURCE, o.inventory()));
		else if (savedInv != null) b.container(container(Container.INVENTORY, ContainerState.HISTORICAL, saved.inventoryAt, AccountStore.SAVED_SOURCE, savedInv));
		// The bank is only readable while it is open: a later frame shows it as the last complete look, never as current.
		// Not opened yet this session: the last saved look, as stale (its own time), until the bank is opened again.
		if (o.bank() != null) b.container(container(Container.BANK, ContainerState.HISTORICAL, o.bankObservedAt(), BANK_SOURCE, o.bank()));
		else if (saved != null && saved.bank != null) b.container(container(Container.BANK, ContainerState.HISTORICAL, saved.bankAt, AccountStore.SAVED_SOURCE, saved.bank));
		if (saved != null) saved.items.forEach((id, d) -> { if (!o.items().containsKey(id)) b.observedItem(id, d); });
		o.items().forEach(b::observedItem);
		if (projection != null && !projection.test(b, generation))
			return build(o, saved, scope, generation, revision, null, history);
		history.accept(b);
		return b.build();
	}

	private static ContainerObservation container(Container c, ContainerState st, java.time.Instant at, String src, Map<Integer, Long> items) {
		Map<Integer, Long> positive = new LinkedHashMap<>();
		items.forEach((id, n) -> { if (id != null && id > 0 && n != null && n > 0) positive.merge(id, n, Long::sum); });
		return new ContainerObservation(c, st, at, src, positive);
	}
}
