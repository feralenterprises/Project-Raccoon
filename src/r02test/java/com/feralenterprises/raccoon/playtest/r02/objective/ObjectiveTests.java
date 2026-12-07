package com.feralenterprises.raccoon.playtest.r02.objective;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.ArchiveRecord;
import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.SkillObservation;
import com.feralenterprises.raccoon.playtest.r02.host.AccountStore;
import com.feralenterprises.raccoon.playtest.r02.objective.Objective.State;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveProgress.LineState;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveProgress.Status;
import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;

/**
 * OBJ-001 focused engineering tests: headless, asset-free, synthetic observations only. Each scenario names the
 * directive's qualification item it covers. None of these is native acceptance.
 */
public final class ObjectiveTests {
	private static int checks, failures;
	static final Instant T0 = Instant.parse("2026-12-05T15:00:00Z");
	static final String A = "live-aaaaaaaaaaaa", B = "live-bbbbbbbbbbbb";
	static final String LIVE = "Live game client";
	static final int HOOD = 11850, CAPE = 11852, TOP = 11854, LEGS = 11856, GLOVES = 11858, BOOTS = 11860;
	static final int F_HOOD = 35039, F_CAPE = 35042, F_TOP = 35045, F_LEGS = 35048, F_GLOVES = 35051, F_BOOTS = 35054;
	static final int MARK = 11849, TREASURE = 35033, KIT = 35027;

	private static void check(String name, boolean ok) {
		checks++;
		if (!ok) { failures++; System.out.println("FAIL " + name); }
	}

	// ------------------------------------------------------------------ synthetic Central Intelligence snapshots

	static final class Snap {
		final AccountScope scope;
		final FixtureSnapshot.Builder b;
		long revision = 1;
		Snap(String account, int epoch) {
			scope = AccountScope.of(account, epoch);
			b = FixtureSnapshot.builder(scope).generation(1).revision(1).archive(Evidence.verified(true, T0, "archive"), List.of());
		}
		Snap container(Container c, ContainerState s, Instant at, String source, Map<Integer, Long> items) {
			b.container(new ContainerObservation(c, s, at, source, items));
			return this;
		}
		Snap bank(Map<Integer, Long> items) { return container(Container.BANK, ContainerState.HISTORICAL, T0, "Live game client (bank, when last opened)", items); }
		Snap savedBank(Map<Integer, Long> items) { return container(Container.BANK, ContainerState.HISTORICAL, T0.minusSeconds(86_400), AccountStore.SAVED_SOURCE, items); }
		Snap inv(Map<Integer, Long> items) { return container(Container.INVENTORY, ContainerState.CURRENT, T0.plusSeconds(60), LIVE, items); }
		Snap worn(Map<Integer, Long> items) { return container(Container.EQUIPMENT, ContainerState.CURRENT, T0.plusSeconds(60), LIVE, items); }
		Snap xp(String skill, long xp) {
			b.skill(skill, new SkillObservation(Evidence.verified(ObjectiveTemplates.levelForXp(xp), T0, LIVE), Evidence.verified(xp, T0, LIVE)));
			return this;
		}
		Snap staleXp(String skill, long xp) {
			b.skill(skill, new SkillObservation(Evidence.stale(ObjectiveTemplates.levelForXp(xp), T0, AccountStore.SAVED_SOURCE),
				Evidence.stale(xp, T0, AccountStore.SAVED_SOURCE)));
			return this;
		}
		Snap kc(String key, int n) { b.officialKc(key, Evidence.count(n, T0, "kill log")); return this; }
		Snap archive(ArchiveRecord... records) { b.archive(Evidence.verified(true, T0, "archive"), Arrays.asList(records)); return this; }
		Snap rev(long r) { b.revision(r); revision = r; return this; }
		FixtureSnapshot build() { return b.build(); }
	}

	static Map<Integer, Long> items(int... idQty) {
		Map<Integer, Long> m = new LinkedHashMap<>();
		for (int i = 0; i < idQty.length; i += 2) m.put(idQty[i], (long) idQty[i + 1]);
		return m;
	}

	static ArchiveRecord raeun(String id, Instant started, int laps, long activeSeconds, long agilityXp, long treasure) {
		String src = "Ræun activity session";
		Map<Integer, Long> loot = treasure > 0 ? Map.of(TREASURE, treasure) : Map.of();
		return new ArchiveRecord(id, "prison_of_raeun", null, "Prison of Ræun", ArchiveRecord.Kind.SKILLING, started,
			Evidence.verified(Duration.ofSeconds(activeSeconds), started, src), Evidence.unavailable(), Evidence.count(laps, started, src),
			Evidence.unavailable(), "Laps", Evidence.verified(agilityXp, started, src),
			loot.isEmpty() ? Evidence.unavailable() : Evidence.verified(loot, started, "Ræun reward chest"), Evidence.unavailable(), "",
			Map.of("Agility", agilityXp), Map.of(), Map.of(), Map.of(), Map.of(), Map.of());
	}

	static Objective graceful(String id, Instant at) { return ObjectiveTemplates.create(id, ObjectiveTemplates.GRACEFUL, Map.of(), at, Map.of()); }
	static Objective fremennik(String id, Instant at) { return ObjectiveTemplates.create(id, ObjectiveTemplates.FREMENNIK, Map.of(), at, Map.of()); }
	static Objective agility(String id, Instant at, Long base) {
		return ObjectiveTemplates.create(id, ObjectiveTemplates.SKILL_LEVEL, Map.of("skill", "agility", "level", "81"), at,
			base == null ? Map.of() : Map.of("xp:agility", base));
	}
	static final String G = "obj-0000000000000001", F = "obj-0000000000000002", X = "obj-0000000000000003", K = "obj-0000000000000004";

	static ObjectiveProgress eval(ObjectiveBook book, String id, FixtureSnapshot s, ActivityFeed.View v) {
		return ObjectiveEvaluator.evaluate(book.find(id), book.ledger(id), s, v);
	}

	static ActivityFeed.View raeunView(String account, int laps, long lapXp, List<ActivityFeed.Course.Lap> history, long treasure, long ticks) {
		ActivityFeed.Course c = new ActivityFeed.Course(laps, 0, 0, 0, 0, 0, -1, 0, 0, ticks, 0, 0, lapXp, 0, 0, false, history, List.of(), treasure);
		return new ActivityFeed.View(account, "Prison of Ræun", "Active", true, List.of(), List.of(), 0, "prison_of_raeun", c);
	}

	// ------------------------------------------------------------------ scenarios

	public static void main(String[] args) throws Exception {
		// A failure must end the run, never hang it: an exception would leave an account store's worker thread alive.
		try { scenarios(); }
		catch (Throwable t) {
			System.out.println("FAIL unexpected " + t);
			t.printStackTrace(System.out);
			System.exit(1);
		}
		System.out.println("OBJ-001 objectives: " + (checks - failures) + "/" + checks + " checks passed");
		System.exit(failures > 0 ? 1 : 0);
	}

	static void scenarios() throws Exception {
		catalog();
		xpTargets();
		concurrentObjectivesAndIndependentCompletion();
		partialAndStaleEvidence();
		bankToInventoryTransfers();
		resourceAcquisitionAndConsumption();
		cumulativeVersusSessionAndDuplicates();
		pausesAndActivityTransitions();
		accountIsolation();
		persistenceAndDamage();
		serviceLifecycle();
		regroupPauseCrossing();
		regroupPendingWritesAcrossSignout();
		regroupPendingWritesAcrossAccountSwitch();
		regroupPendingWritesAtShutdown();
		feralFilesRecordsCompatibility();
		nonRaeunObjectives();
		archiveRollbackConsumerContract();
		personalGoals();
	}

	static void personalGoals() throws Exception {
		Instant started = T0.minusSeconds(60), nextStarted = T0.plusSeconds(100);
		Snap fixture = new Snap(A, 1).inv(Map.of(TREASURE, 300L)).xp("agility", ObjectiveTemplates.xpForLevel(50));
		ArchiveRecord original = goalLogin("login-one", started, T0, 20, 30, Map.of("Agility", 800L), Map.of("vorkath", 10L));
		fixture.b.currentLogin(original);
		AtomicReference<FixtureSnapshot> published = new AtomicReference<>(fixture.build());
		AtomicReference<Instant> clock = new AtomicReference<>(T0);
		ObjectiveBook[] persisted = new ObjectiveBook[1];
		SwingUtilities.invokeAndWait(() -> {
			ObjectiveService svc = new ObjectiveService(null, published::get, ActivityFeed.NONE, clock::get, (e, d) -> { });
			AccountScope scope = fixture.scope;
			Map<String, String> treasure = goalParams(PersonalGoal.Metric.RAEUN_TREASURE, "", "100", PersonalGoal.Scope.PERSISTENT);
			check("G01 create personal goal", svc.create(scope, ObjectiveTemplates.PERSONAL, treasure));
			Objective goal = svc.book().objectives.get(0);
			String id = goal.id;
			check("G01 persisted ownership and baseline", svc.book().account.equals(A) && goal.state == State.ACTIVE
				&& goal.goal.initial == 30 && goal.goal.loginId.equals("login-one") && goal.requirements.get(0).target == 100);
			for (String bad : List.of("0", "-1", "NaN", "1000001")) {
				check("G02 reject " + bad, !svc.create(scope, ObjectiveTemplates.PERSONAL,
					goalParams(PersonalGoal.Metric.RAEUN_TREASURE, "", bad, PersonalGoal.Scope.PERSISTENT)));
			}
			check("G03 pre-owned and earlier login resource do not count", svc.summaries().get(0).progress == 0);
			check("G18 alongside session laps", svc.create(scope, ObjectiveTemplates.PERSONAL,
				goalParams(PersonalGoal.Metric.RAEUN_LAPS, "", "30", PersonalGoal.Scope.LOGIN_SESSION)));
			String lap = svc.book().objectives.get(1).id;
			check("boss and XP goals use separate counters",
				svc.create(scope, ObjectiveTemplates.PERSONAL, goalParams(PersonalGoal.Metric.BOSS_KILLS, "Vorkath", "2", PersonalGoal.Scope.LOGIN_SESSION))
				&& svc.create(scope, ObjectiveTemplates.PERSONAL, goalParams(PersonalGoal.Metric.XP_GAIN, "Agility", "1000", PersonalGoal.Scope.PERSISTENT)));
			String boss = svc.book().objectives.get(2).id, xp = svc.book().objectives.get(3).id;
			check("G19 start skill level from exact live XP", svc.create(scope, ObjectiveTemplates.PERSONAL,
				goalParams(PersonalGoal.Metric.SKILL_LEVEL, "Agility", "51", PersonalGoal.Scope.PERSISTENT))
				&& svc.book().objectives.get(4).goal.progress == ObjectiveTemplates.xpForLevel(50));
			String level = svc.book().objectives.get(4).id;

			clock.set(T0.plusSeconds(2));
			ArchiveRecord live = goalLogin("login-one", started, clock.get(), 21, 98, Map.of("Agility", 950L), Map.of("vorkath", 12L));
			fixture.b.currentLogin(live);
			published.set(fixture.rev(2).build());
			svc.sync();
			check("G04 exact 68 acquired and 32 remaining", svc.summaries().get(0).progress == 68 && svc.summaries().get(0).remaining == 32);
			check("G06 XP, kills and laps read their own metrics", svc.book().find(lap).goal.progress == 1 && svc.book().find(xp).goal.progress == 150
				&& svc.book().find(boss).goal.progress == 2);
			check("G10 verified session completion tied to login", svc.book().find(boss).state == State.COMPLETED
				&& svc.book().find(boss).goal.loginId.equals("login-one"));
			check("G21 Feral Files and Current Activity agree with Home", svc.board().entries.get(0).lines.get(0).have == 68
				&& svc.relevantTo(ObjectiveTemplates.RAEUN).get(0).lines.get(0).have == 68
				&& svc.homeGoal(ObjectiveTemplates.RAEUN, T0).orElseThrow().progress == 68
				&& svc.summaries().get(0).destination.paramId().equals(id));
			ObjectiveBook before = svc.book();
			published.set(fixture.rev(3).build());
			svc.sync();
			check("G05 replay across revisions is idempotent", before == svc.book());
			published.set(new Snap(A, 2).rev(4).build());
			svc.sync();
			check("G17 missing checkpoint preserves last observed progress", svc.summaries().get(0).progress == 68
				&& !svc.summaries().get(0).evidenceAvailable);

			Snap hop = new Snap(A, 3);
			hop.b.currentLogin(live);
			published.set(hop.rev(5).build());
			svc.sync();
			check("G13 same login survives scope/world transition", svc.book().find(id).goal.progress == 68 && svc.book().find(lap).state == State.ACTIVE);
			check("G09 pause", svc.setState(hop.scope, id, State.PAUSED));
			clock.set(T0.plusSeconds(10));
			hop.b.currentLogin(goalLogin("login-one", started, clock.get(), 21, 120, Map.of("Agility", 950L), Map.of("vorkath", 12L)));
			published.set(hop.rev(6).build());
			check("G09 paused progress is frozen", svc.board().entries.get(0).lines.get(0).have == 68);
			check("G09 resume establishes continuation cursor", svc.setState(hop.scope, id, State.ACTIVE) && svc.book().find(id).goal.cursor == 120);
			check("G20 edit target without changing progress", svc.editGoal(hop.scope, id, "Sunken treasure", "110")
				&& svc.book().find(id).goal.progress == 68 && svc.book().find(id).requirements.get(0).target == 110);
			clock.set(T0.plusSeconds(11));
			ArchiveRecord terminal = goalLogin("login-one", started, clock.get(), 22, 130, Map.of("Agility", 950L), Map.of("vorkath", 12L));
			persisted[0] = svc.book().endLogin(clock.get());
			check("G11 a login goal ends incomplete", persisted[0].find(lap).state == State.ENDED_INCOMPLETE);
			clock.set(nextStarted.plusSeconds(1));
			Snap again = new Snap(A, 4).archive(terminal).xp("agility", ObjectiveTemplates.xpForLevel(51));
			again.b.currentLogin(goalLogin("login-two", nextStarted, clock.get(), 0, 39, Map.of(), Map.of()));
			published.set(again.rev(7).build());
			ObjectiveBook next = persisted[0].observe(published.get(), clock.get());
			check("G07/G08/G12 terminal handoff plus next login completes with overshoot", next.find(id).state == State.COMPLETED
				&& next.find(id).goal.progress == 117 && next.ledger(id).completion != null);
			check("G11 terminal evidence counts once in historical login", next.find(lap).goal.progress == 2 && next.find(lap).state == State.ENDED_INCOMPLETE);
			check("G19 verified skill milestone completes", next.find(level).state == State.COMPLETED);
			check("G07 replay keeps stable timestamp and evidence", next.observe(published.get(), clock.get().plusSeconds(1)) == next);
			persisted[0] = next;
			svc.sync();
			check("G20 cannot edit completed goal", !svc.editGoal(again.scope, id, "Different", "200"));
			check("G20 archive completion retains its verified observation", svc.setState(again.scope, id, State.ARCHIVED)
				&& svc.verifiedCompletions(T0).stream().anyMatch(g -> g.id.equals(id) && g.progress == 117));
			check("G20 abandon retains result", svc.setState(again.scope, xp, State.ABANDONED) && svc.book().find(xp).goal.progress == 150);
			published.set(FixtureSnapshot.builder(AccountScope.signedOut(5)).revision(1).build());
			check("G14 goals hidden on signout", svc.summaries().isEmpty() && svc.board().availability == Objectives.Availability.SIGNED_OUT);
			published.set(new Snap(B, 6).build());
			check("G15 other account sees no previous goals and refuses stale action", svc.summaries().isEmpty()
				&& !svc.create(again.scope, ObjectiveTemplates.PERSONAL, treasure));
			svc.close();
		});
		Path dir = Files.createTempDirectory("goals001");
		ObjectiveBookFile.write(dir, persisted[0]);
		ObjectiveBook restored = ObjectiveBookFile.read(dir, A).book;
		check("G16 goals, cursor, terminal states and completions survive restart", restored.equals(persisted[0]));
		ArchiveRecord earlier = goalLogin("login-queued", started, T0.minusSeconds(1), 3, 10, Map.of(), Map.of());
		ArchiveRecord queued = goalLogin("login-queued", started, T0.minusMillis(100), 3, 20, Map.of(), Map.of());
		Snap fenced = new Snap(A, 1);
		fenced.b.currentLogin(earlier);
		Objective late = ObjectiveTemplates.personal(G, goalParams(PersonalGoal.Metric.RAEUN_TREASURE, "", "100",
			PersonalGoal.Scope.PERSISTENT), T0, fenced.build());
		fenced.b.currentLogin(queued);
		ObjectiveBook fencedBook = ObjectiveBook.empty(A).add(late).observe(fenced.build(), T0.plusSeconds(1));
		check("G03 delayed pre-creation observation advances the checkpoint without credit", fencedBook.find(G).goal.cursor == 20
			&& fencedBook.find(G).goal.progress == 0);

		check("G15 same file cannot be restored for another account", ObjectiveBookFile.parse(ObjectiveBookFile.serialize(restored), B) == null);
	}

	static Map<String, String> goalParams(PersonalGoal.Metric metric, String subject, String target, PersonalGoal.Scope scope) {
		return Map.of("metric", metric.name(), "subject", subject, "target", target, "scope", scope.name());
	}

	static ArchiveRecord goalLogin(String id, Instant start, Instant observed, long laps, long treasure,
			Map<String, Long> xp, Map<String, Long> kills) {
		return new ArchiveRecord(id, null, null, "Login session", ArchiveRecord.Kind.PROGRESS, start,
			Evidence.unavailable(), Evidence.verified(Duration.between(start, observed), observed, LIVE), Evidence.unavailable(),
			Evidence.unavailable(), "Kills", Evidence.unavailable(), Evidence.unavailable(), Evidence.unavailable(), null,
			xp, Map.of(), Map.of(), Map.of(), kills, Map.of()).withGoalCounters(new ArchiveRecord.GoalCounters(laps, treasure, true, observed));
	}

	/** Catalog: item ids checked against RuneLite gameval (master 53b7a5ec), mark costs against the wiki. */
	static void catalog() {
		Set<Integer> expected = new TreeSet<>(Arrays.asList(
			11850, 11851, 11852, 11853, 11854, 11855, 11856, 11857, 11858, 11859, 11860, 11861,
			13579, 13580, 13581, 13582, 13583, 13584, 13585, 13586, 13587, 13588, 13589, 13590,
			13591, 13592, 13593, 13594, 13595, 13596, 13597, 13598, 13599, 13600, 13601, 13602,
			13603, 13604, 13605, 13606, 13607, 13608, 13609, 13610, 13611, 13612, 13613, 13614,
			13615, 13616, 13617, 13618, 13619, 13620, 13621, 13622, 13623, 13624, 13625, 13626,
			13627, 13628, 13629, 13630, 13631, 13632, 13633, 13634, 13635, 13636, 13637, 13638,
			13667, 13668, 13669, 13670, 13671, 13672, 13673, 13674, 13675, 13676, 13677, 13678,
			21061, 21063, 21064, 21066, 21067, 21069, 21070, 21072, 21073, 21075, 21076, 21078,
			24743, 24745, 24746, 24748, 24749, 24751, 24752, 24754, 24755, 24757, 24758, 24760,
			25069, 25071, 25072, 25074, 25075, 25077, 25078, 25080, 25081, 25083, 25084, 25086,
			27444, 27446, 27447, 27449, 27450, 27452, 27453, 27455, 27456, 27458, 27459, 27461,
			30045, 30047, 30048, 30050, 30051, 30053, 30054, 30056, 30057, 30059, 30060, 30062,
			35039, 35041, 35042, 35044, 35045, 35047, 35048, 35050, 35051, 35053, 35054, 35056));
		check("every graceful recolour id (item and worn) and no placeholder", new TreeSet<>(ObjectiveTemplates.allGracefulIds()).equals(expected));
		Set<Integer> placeholders = Set.of(18208, 21062, 24744, 25070, 27445, 30046, 35040);
		check("bank placeholders never count", placeholders.stream().noneMatch(ObjectiveTemplates.allGracefulIds()::contains));
		Objective g = graceful(G, T0);
		long marks = 0;
		for (Objective.Piece p : g.requirements.get(0).pieces) marks += p.costs.get(0).amount;
		check("full set costs 260 marks (35+40+55+60+30+40)", marks == 260);
		Objective f = fremennik(F, T0);
		check("each Fremennik piece costs one kit and one grey piece of its slot", f.requirements.get(0).pieces.stream().allMatch(p ->
			p.costs.size() == 2 && p.costs.get(0).amount == 1 && Arrays.equals(p.costs.get(0).unitIds(), new int[] {KIT})
			&& p.costs.get(1).unitIds()[0] == ObjectiveTemplates.GREY[f.requirements.get(0).pieces.indexOf(p)]));
		check("a Fremennik piece counts as a graceful piece", ObjectiveTemplates.allGracefulIds().containsAll(List.of(F_HOOD, F_HOOD + 2, F_BOOTS + 2)));
		boolean refused = false;
		try { ObjectiveTemplates.create(X, ObjectiveTemplates.SKILL_LEVEL, Map.of("skill", "agility", "level", "100"), T0, Map.of()); }
		catch (IllegalArgumentException e) { refused = true; }
		check("invalid level is refused", refused);
	}

	/** XP target calculations. */
	static void xpTargets() {
		check("level 81 starts at 2,192,818 XP", ObjectiveTemplates.xpForLevel(81) == 2_192_818);
		check("level 99 starts at 13,034,431 XP", ObjectiveTemplates.xpForLevel(99) == 13_034_431);
		check("level 2 starts at 83 XP", ObjectiveTemplates.xpForLevel(2) == 83);
		check("levelForXp inverts the table", ObjectiveTemplates.levelForXp(2_192_817) == 80 && ObjectiveTemplates.levelForXp(2_192_818) == 81);
		ObjectiveBook book = ObjectiveBook.empty(A).add(agility(X, T0, 1_000_000L));
		FixtureSnapshot s = new Snap(A, 1).xp("agility", 1_154_000).build();
		ObjectiveProgress p = eval(book, X, s, null);
		check("remaining XP is the exact difference", p.lines.get(0).need - p.lines.get(0).have == 2_192_818 - 1_154_000);
		check("XP gained since creation uses the verified baseline", p.cumulative.xpSinceCreated == 154_000);
		check("in progress, not complete", p.status == Status.IN_PROGRESS);
		check("no estimate without course-time evidence", p.etaSeconds == null && p.etaReason.contains("30 min"));
		ObjectiveProgress unknownBase = eval(ObjectiveBook.empty(A).add(agility(X, T0, null)), X, s, null);
		check("unknown baseline: gain since creation is unknown, never zero", unknownBase.cumulative.xpSinceCreated == null);
		ObjectiveProgress unread = eval(book, X, new Snap(A, 1).build(), null);
		check("unread XP is unknown, never zero", unread.lines.get(0).state == LineState.UNKNOWN && unread.lines.get(0).have == null
			&& unread.status == Status.UNKNOWN);
		FixtureSnapshot done = new Snap(A, 1).xp("agility", 2_192_818).build();
		ObjectiveBook completed = book.observe(done, T0.plusSeconds(10));
		check("exactly the target XP completes it from verified evidence", completed.find(X).state == State.COMPLETED
			&& completed.ledger(X).completion.evidence.contains("2,192,818"));
	}

	/** Multiple concurrent objectives; independent objective completion. */
	static void concurrentObjectivesAndIndependentCompletion() {
		ObjectiveBook book = ObjectiveBook.empty(A).add(graceful(G, T0)).add(fremennik(F, T0)).add(agility(X, T0, 1_900_000L));
		check("three objectives held at once", book.objectives.size() == 3);
		check("a replayed create (same id) adds nothing", book.add(graceful(G, T0.plusSeconds(99))) == book);
		FixtureSnapshot s = new Snap(A, 1).bank(items(HOOD, 1, TOP, 1, LEGS, 1, GLOVES, 1, MARK, 12)).inv(items()).worn(items(BOOTS, 1, F_CAPE + 2, 1))
			.xp("agility", 1_950_000).build();
		ObjectiveProgress g = eval(book, G, s, null), f = eval(book, F, s, null), x = eval(book, X, s, null);
		check("graceful: all six slots met (Fremennik cape worn counts)", g.met == 6 && g.status == Status.VERIFIED_COMPLETE);
		check("fremennik: only the cape is met", f.met == 1 && f.status == Status.IN_PROGRESS);
		check("agility: independent of both", x.status == Status.IN_PROGRESS);
		ObjectiveBook after = book.observe(s, T0.plusSeconds(5));
		check("graceful completes on its own", after.find(G).state == State.COMPLETED && after.find(F).state == State.ACTIVE
			&& after.find(X).state == State.ACTIVE);
		check("observing again changes nothing", after.observe(s, T0.plusSeconds(6)) == after);
		FixtureSnapshot moved = new Snap(A, 1).bank(items()).inv(items()).worn(items()).xp("agility", 1_950_000).build();
		ObjectiveProgress kept = eval(after, G, moved, null);
		check("a recorded completion stays when the pieces leave observation", kept.status == Status.RECORDED_COMPLETE && kept.completedAt != null);
	}

	/** Partial ownership evidence; stale or incomplete account evidence. */
	static void partialAndStaleEvidence() {
		ObjectiveBook book = ObjectiveBook.empty(A).add(graceful(G, T0));
		FixtureSnapshot carriedOnly = new Snap(A, 1).inv(items(HOOD, 1)).worn(items(BOOTS + 1, 1)).build();
		ObjectiveProgress p = eval(book, G, carriedOnly, null);
		check("carried pieces are met", p.lines.get(0).state == LineState.MET && p.lines.get(5).state == LineState.MET);
		check("without a bank read the rest is unknown, not missing", p.lines.get(2).state == LineState.UNKNOWN && p.lines.get(2).have == null);
		check("unknown pieces add no costs", p.outstanding.isEmpty());
		check("partial evidence never completes", p.status == Status.UNKNOWN && book.observe(carriedOnly, T0) == book);

		FixtureSnapshot saved = new Snap(A, 1).savedBank(items(HOOD, 1, CAPE, 1, TOP, 1, LEGS, 1, GLOVES, 1, BOOTS, 1)).inv(items()).worn(items()).build();
		ObjectiveProgress s = eval(book, G, saved, null);
		check("saved bank: pieces met as saved", s.lines.stream().allMatch(l -> l.state == LineState.MET_SAVED));
		check("saved values say likely, never verified", s.status == Status.LIKELY_COMPLETE);
		check("saved values never record completion", book.observe(saved, T0).find(G).state == State.ACTIVE);

		ObjectiveBook xb = ObjectiveBook.empty(A).add(agility(X, T0, null));
		FixtureSnapshot stale = new Snap(A, 1).staleXp("agility", 2_300_000).build();
		check("stale XP over target is likely, not complete", eval(xb, X, stale, null).status == Status.LIKELY_COMPLETE
			&& xb.observe(stale, T0).find(X).state == State.ACTIVE);
		FixtureSnapshot nothing = new Snap(A, 1).build();
		check("no containers at all: every piece unknown", eval(book, G, nothing, null).lines.stream().allMatch(l -> l.state == LineState.UNKNOWN));
	}

	/** Bank-to-inventory transfers without duplicate attribution. */
	static void bankToInventoryTransfers() {
		Holdings h = new Holdings(new Snap(A, 1).bank(items(MARK, 100)).inv(items(MARK, 100)).worn(items()).build());
		check("bank read before a withdrawal: 100 marks, not 200", h.count(MARK).quantity == 100);
		Holdings partial = new Holdings(new Snap(A, 1).bank(items(MARK, 100)).inv(items(MARK, 40)).worn(items()).build());
		check("partial withdrawal: the larger reading, never a sum", partial.count(MARK).quantity == 100);
		FixtureSnapshot open = new Snap(A, 1).container(Container.BANK, ContainerState.CURRENT, T0, "bank open", items(MARK, 60))
			.container(Container.INVENTORY, ContainerState.CURRENT, T0, LIVE, items(MARK, 40))
			.container(Container.EQUIPMENT, ContainerState.CURRENT, T0, LIVE, items()).build();
		check("bank open (read at the same moment): bank and inventory add", new Holdings(open).count(MARK).quantity == 100);
		Holdings worn = new Holdings(new Snap(A, 1).bank(items()).inv(items(HOOD, 1)).worn(items(HOOD + 1, 1)).build());
		check("carried and worn add together", worn.count(HOOD, HOOD + 1).quantity == 2);
	}

	/** Resource acquisition and consumption. */
	static void resourceAcquisitionAndConsumption() {
		ObjectiveBook book = ObjectiveBook.empty(A).add(graceful(G, T0)).add(fremennik(F, T0));
		FixtureSnapshot s = new Snap(A, 1).bank(items(HOOD, 1, CAPE, 1, MARK, 50, TREASURE, 20, KIT, 2)).inv(items()).worn(items()).build();
		ObjectiveProgress g = eval(book, G, s, null);
		ObjectiveProgress.Outstanding marks = g.outstanding.get(0);
		check("marks needed for the four missing pieces (55+60+30+40)", "marks".equals(marks.key) && marks.needed == 185);
		check("held marks and exchangeable treasure are separate", marks.held == 50 && marks.exchangeable == 20);
		check("remaining marks after exchange", marks.remaining() == 115);
		ObjectiveProgress f = eval(book, F, s, null);
		ObjectiveProgress.Outstanding kits = f.outstanding.stream().filter(o -> o.key.equals("kit")).findFirst().orElse(null);
		check("six kits needed, two held", kits != null && kits.needed == 6 && kits.held == 2 && kits.remaining() == 4);
		ObjectiveProgress.Outstanding greyTop = f.outstanding.stream().filter(o -> o.key.equals("grey-top")).findFirst().orElse(null);
		check("a missing grey top is its own requirement", greyTop != null && greyTop.held == 0 && greyTop.remaining() == 1);
		// The hood is recoloured: the kit and the grey hood are consumed, the Fremennik hood appears.
		FixtureSnapshot used = new Snap(A, 1).bank(items(F_HOOD, 1, CAPE, 1, MARK, 50, TREASURE, 20, KIT, 1)).inv(items()).worn(items()).build();
		ObjectiveProgress f2 = eval(book, F, used, null);
		ObjectiveProgress.Outstanding kits2 = f2.outstanding.stream().filter(o -> o.key.equals("kit")).findFirst().orElse(null);
		check("consumption: Fremennik hood met, one kit fewer needed and held", f2.lines.get(0).state == LineState.MET
			&& kits2.needed == 5 && kits2.held == 1);
		check("consumption: graceful still counts the hood slot (Fremennik hood)", eval(book, G, used, null).lines.get(0).state == LineState.MET);
		// Acquisition from ACT-02's archived sessions is credited once.
		FixtureSnapshot archived = new Snap(A, 1).bank(items()).inv(items()).worn(items())
			.archive(raeun("prison_of_raeun-1-0000000a", T0.plusSeconds(60), 4, 600, 9_000, 3)).build();
		ObjectiveBook credited = book.observe(archived, T0.plusSeconds(700));
		check("treasure acquired in a relevant session is credited", eval(credited, G, archived, null).cumulative.treasure == 3);
	}

	/** Cumulative versus session progress; duplicate observation rejection (repeated, restored, replayed). */
	static void cumulativeVersusSessionAndDuplicates() {
		ObjectiveBook book = ObjectiveBook.empty(A).add(agility(X, T0, 1_900_000L));
		ArchiveRecord one = raeun("prison_of_raeun-7-0000000b", T0.plusSeconds(100), 5, 900, 11_700, 2);
		FixtureSnapshot s1 = new Snap(A, 1).xp("agility", 1_911_700).archive(one).build();
		ObjectiveBook b1 = book.observe(s1, T0.plusSeconds(1000));
		check("an archived session is credited", b1.ledger(X).contributions.size() == 1 && eval(b1, X, s1, null).cumulative.laps == 5);
		check("the same snapshot again: same book", b1.observe(s1, T0.plusSeconds(1001)) == b1);
		FixtureSnapshot replay = new Snap(A, 2).xp("agility", 1_911_700).archive(one, one).build();
		check("a replayed or restored record is credited once", b1.observe(replay, T0.plusSeconds(1002)) == b1);
		ArchiveRecord before = raeun("prison_of_raeun-3-0000000c", T0.minusSeconds(3600), 9, 2000, 20_000, 5);
		check("sessions before the objective existed are never credited", b1.observe(new Snap(A, 1).archive(before, one).build(), T0) == b1);

		ActivityFeed.View live = raeunView(A, 2, 300, List.of(new ActivityFeed.Course.Lap(1, 120_000, 2340, 9, 200, 0, 1)), 1, 400);
		ObjectiveProgress p = eval(b1, X, s1, live);
		check("session progress from the live course", p.session != null && p.session.laps == 2 && p.session.agilityXp == 2640
			&& p.session.treasure == 1 && p.session.activeSeconds == 240);
		check("session progress is never added to cumulative", p.cumulative.laps == 5 && p.cumulative.agilityXp == 11_700);
		ActivityFeed.View other = raeunView(B, 2, 300, List.of(), 1, 400);
		check("another account's live course is ignored", eval(b1, X, s1, other).session == null);
		// After logout the session is archived and credited once; the next login's view starts again.
		ArchiveRecord two = raeun("prison_of_raeun-8-0000000d", T0.plusSeconds(1200), 2, 240, 2640, 1);
		FixtureSnapshot s2 = new Snap(A, 2).xp("agility", 1_914_340).archive(one, two).build();
		ObjectiveBook b2 = b1.observe(s2, T0.plusSeconds(2000));
		ObjectiveProgress q = eval(b2, X, s2, null);
		check("cumulative across sessions", q.cumulative.sessions == 2 && q.cumulative.laps == 7 && q.cumulative.agilityXp == 14_340);
		// Enough course time and laps: an estimate appears, labelled as an estimate.
		ArchiveRecord three = raeun("prison_of_raeun-9-0000000e", T0.plusSeconds(3000), 10, 1500, 23_400, 0);
		FixtureSnapshot s3 = new Snap(A, 3).xp("agility", 1_937_740).archive(one, two, three).build();
		ObjectiveProgress r = eval(b2.observe(s3, T0.plusSeconds(5000)), X, s3, null);
		long expected = (long) Math.ceil((2_192_818L - 1_937_740L) * (900.0 + 240 + 1500) / (11_700 + 2640 + 23_400));
		check("estimate from 2,640 s over 17 laps", r.etaSeconds != null && r.etaSeconds == expected && r.etaReason == null);
	}

	/** Pause, resume, archive; activity transitions. */
	static void pausesAndActivityTransitions() {
		ObjectiveBook book = ObjectiveBook.empty(A).add(agility(X, T0, 1_900_000L));
		ObjectiveBook paused = book.setState(X, State.PAUSED, T0.plusSeconds(100));
		check("pause", paused.find(X).state == State.PAUSED && paused.ledger(X).pauses.size() == 1);
		ArchiveRecord during = raeun("prison_of_raeun-10-0000000f", T0.plusSeconds(200), 3, 400, 7000, 0);
		FixtureSnapshot s = new Snap(A, 1).xp("agility", 1_907_000).archive(during).build();
		check("a paused objective is not credited", paused.observe(s, T0.plusSeconds(700)) == paused);
		ObjectiveBook resumed = paused.setState(X, State.ACTIVE, T0.plusSeconds(800));
		ObjectiveBook afterResume = resumed.observe(s, T0.plusSeconds(900));
		check("a session that started while paused is never credited later", afterResume.ledger(X).contributions.isEmpty());
		ArchiveRecord later = raeun("prison_of_raeun-11-00000010", T0.plusSeconds(1000), 2, 300, 4680, 0);
		ObjectiveBook credited = afterResume.observe(new Snap(A, 1).xp("agility", 1_911_680).archive(during, later).build(), T0.plusSeconds(1400));
		check("sessions after resuming are credited", credited.ledger(X).contributions.keySet().equals(Set.of(later.id())));
		check("complete objectives cannot be paused", ObjectiveBook.empty(A).add(agility(X, T0, null))
			.observe(new Snap(A, 1).xp("agility", 2_200_000).build(), T0).setState(X, State.PAUSED, T0).find(X).state == State.COMPLETED);
		ObjectiveBook archived = credited.setState(X, State.ARCHIVED, T0.plusSeconds(1500));
		check("archive keeps the ledger", archived.find(X).state == State.ARCHIVED && archived.ledger(X).contributions.size() == 1);
		check("archived objectives cannot be reopened", archived.setState(X, State.ACTIVE, T0) == archived);
		check("COMPLETED is never set by the player", book.setState(X, State.COMPLETED, T0) == book);

		ActivityFeed.View woodcutting = new ActivityFeed.View(A, "Woodcutting", "Active", true, List.of(), List.of(), 0);
		check("another activity contributes no session progress", eval(book, X, s, woodcutting).session == null);
		ArchiveRecord wc = new ArchiveRecord("wc-1", "woodcutting", null, T0.plusSeconds(50), Duration.ofMinutes(30), 200, "Logs",
			Evidence.verified(50_000L, T0, "record"), Map.of());
		check("another activity's session is not credited to an Agility objective",
			book.observe(new Snap(A, 1).archive(wc).build(), T0.plusSeconds(4000)) == book);
	}

	/** Account isolation. */
	static void accountIsolation() {
		ObjectiveBook a = ObjectiveBook.empty(A).add(graceful(G, T0));
		FixtureSnapshot bSnap = new Snap(B, 1).bank(items(HOOD, 1, CAPE, 1, TOP, 1, LEGS, 1, GLOVES, 1, BOOTS, 1)).inv(items()).worn(items())
			.archive(raeun("prison_of_raeun-1-00000011", T0.plusSeconds(10), 3, 300, 7000, 2)).build();
		check("another account's snapshot changes nothing", a.observe(bSnap, T0.plusSeconds(500)) == a);
		boolean refused = false;
		try { new ObjectiveBook("someone", List.of(), Map.of()); } catch (IllegalArgumentException e) { refused = true; }
		check("a book needs an opaque account key", refused);
	}

	/** Objective creation and persistence; client restart; damaged and newer files. */
	static void persistenceAndDamage() throws Exception {
		Path dir = Files.createTempDirectory("obj001");
		ObjectiveBook book = ObjectiveBook.empty(A).add(graceful(G, T0)).add(fremennik(F, T0)).add(agility(X, T0, 1_900_000L))
			.setState(F, State.PAUSED, T0.plusSeconds(5))
			.observe(new Snap(A, 1).xp("agility", 1_911_700).archive(raeun("prison_of_raeun-7-0000000b", T0.plusSeconds(100), 5, 900, 11_700, 2)).build(),
				T0.plusSeconds(1000));
		check("first write saves", ObjectiveBookFile.write(dir, book));
		check("an identical book is not rewritten", !ObjectiveBookFile.write(dir, book));
		String tricky = "50% done\tnew\nline\r%25";
		check("escaping round-trips every reserved character", ObjectiveBookFile.unescape(ObjectiveBookFile.escape(tricky)).equals(tricky)
			&& ObjectiveBookFile.escape(tricky).indexOf('\t') < 0 && ObjectiveBookFile.escape(tricky).indexOf('\n') < 0);
		ObjectiveBookFile.Loaded back = ObjectiveBookFile.read(dir, A);
		check("restart: the whole book comes back, ledger and pauses included", back.state == ObjectiveBookFile.LoadState.LOADED && back.book.equals(book));
		check("another account has its own file", ObjectiveBookFile.read(dir, B).state == ObjectiveBookFile.LoadState.NEW);
		ObjectiveBookFile.Loaded wrong;
		Files.copy(dir.resolve(A + ".objectives"), dir.resolve(B + ".objectives"));
		wrong = ObjectiveBookFile.read(dir, B);
		check("a file copied to another account is not trusted", wrong.book.objectives.isEmpty() && wrong.state != ObjectiveBookFile.LoadState.LOADED);

		ObjectiveBookFile.write(dir, book.setState(X, State.PAUSED, T0.plusSeconds(2000)));
		Path f = dir.resolve(A + ".objectives");
		String text = new String(Files.readAllBytes(f), StandardCharsets.UTF_8);
		Files.write(f, text.replace("Full Graceful", "Full Gracefull").getBytes(StandardCharsets.UTF_8));
		ObjectiveBookFile.Loaded recovered = ObjectiveBookFile.read(dir, A);
		check("a tampered file is quarantined and the backup is used", recovered.state == ObjectiveBookFile.LoadState.RECOVERED_FROM_BACKUP
			&& recovered.book.equals(book) && Files.exists(dir.resolve(A + ".objectives.corrupt-1")));
		Files.write(dir.resolve(A + ".objectives"), "raccoon-objectives/3\nanything\n".getBytes(StandardCharsets.UTF_8));
		ObjectiveBookFile.Loaded newer = ObjectiveBookFile.read(dir, A);
		check("a newer schema is left untouched and read-only", newer.state == ObjectiveBookFile.LoadState.NEWER_VERSION && !newer.writable()
			&& new String(Files.readAllBytes(dir.resolve(A + ".objectives")), StandardCharsets.UTF_8).startsWith("raccoon-objectives/3"));
	}

	/** Service: creation, logout and hop, restart, account switch, scope fences, all through the account store worker. */
	static void serviceLifecycle() throws Exception {
		Path dir = Files.createTempDirectory("obj001-service");
		List<String> receipts = new ArrayList<>();
		AtomicReference<FixtureSnapshot> current = new AtomicReference<>(new Snap(A, 1).xp("agility", 1_900_000).build());
		AtomicReference<Instant> clock = new AtomicReference<>(T0);
		AccountStore store = new AccountStore(dir, (e, d) -> receipts.add(e + " " + d));
		AtomicReference<ObjectiveService> svc = new AtomicReference<>();
		// Regroup finding 4: the worker is held, so the read cannot finish between these EDT calls (was timing-dependent).
		try (Held h = hold(store)) {
			h.holding();
			edt(() -> svc.set(new ObjectiveService(store, current::get, ActivityFeed.NONE, clock::get, (e, d) -> receipts.add(e + " " + d))));
			edt(() -> check("loading before the file is read", svc.get().board().availability == Objectives.Availability.LOADING));
			edt(() -> check("changes wait until loaded", !svc.get().create(current.get().scope(), ObjectiveTemplates.GRACEFUL, Map.of())));
		}
		settle(store);
		edt(() -> {
			ObjectiveService s = svc.get();
			check("ready after load", s.board().availability == Objectives.Availability.READY);
			check("create graceful", s.create(current.get().scope(), ObjectiveTemplates.GRACEFUL, Map.of()));
			check("create fremennik", s.create(current.get().scope(), ObjectiveTemplates.FREMENNIK, Map.of()));
			check("create level 81 agility", s.create(current.get().scope(), ObjectiveTemplates.SKILL_LEVEL, Map.of("skill", "agility", "level", "81")));
			check("verified XP is the baseline", s.book().objectives.get(2).baseline.equals(Map.of("xp:agility", 1_900_000L)));
			check("a stale scope is refused", !s.create(AccountScope.of(A, 0), ObjectiveTemplates.GRACEFUL, Map.of()));
			check("an unknown template is refused", !s.create(current.get().scope(), "nothing", Map.of()));
			check("kill count is not offered in the pilot", s.templates().stream().noneMatch(t -> t.id.equals(ObjectiveTemplates.KILL_COUNT)));
		});
		settle(store);
		check("saved beside the account record", Files.exists(dir.resolve(A + ".objectives")));
		AtomicReference<String> aId = new AtomicReference<>();
		edt(() -> aId.set(svc.get().book().objectives.get(0).id));
		// World hop / relog: same account, new epoch.
		current.set(new Snap(A, 2).xp("agility", 1_905_000).build());
		edt(() -> check("hop keeps the book", svc.get().board().entries.size() == 3));
		// Logout, then another account.
		current.set(FixtureSnapshot.builder(AccountScope.signedOut(3)).generation(1).revision(1).build());
		edt(() -> check("signed out shows nothing", svc.get().board().availability == Objectives.Availability.SIGNED_OUT));
		current.set(new Snap(B, 4).build());
		edt(() -> svc.get().board());
		settle(store);
		edt(() -> {
			check("another account starts with its own empty book", svc.get().board().entries.isEmpty());
			check("A's objectives cannot be changed from B's scope", !svc.get().setState(current.get().scope(), aId.get(), State.PAUSED));
			check("B's book is B's", svc.get().book().account.equals(B));
		});
		// Back to A in a new client (restart): same objectives, same order.
		store.flush();
		AccountStore reopened = new AccountStore(dir, (e, d) -> receipts.add(e + " " + d));
		current.set(new Snap(A, 1).xp("agility", 1_905_000).build());
		AtomicReference<ObjectiveService> again = new AtomicReference<>();
		edt(() -> { again.set(new ObjectiveService(reopened, current::get, ActivityFeed.NONE, clock::get, (e, d) -> { })); again.get().board(); });
		settle(reopened);
		edt(() -> {
			Objectives.Board board = again.get().board();
			check("restart restores all three", board.entries.size() == 3 && board.entries.get(0).objective.title.equals("Full Graceful outfit")
				&& board.entries.get(2).objective.title.equals("Level 81 Agility"));
			String id = board.entries.get(1).objective.id;
			check("pause through the service", again.get().setState(current.get().scope(), id, State.PAUSED));
		});
		settle(reopened);
		check("the pause was saved", ObjectiveBookFile.read(dir, A).book.objectives.get(1).state == State.PAUSED);
		store.close();
		reopened.close();
	}

	// ------------------------------------------------------------------ Operation Regroup reproductions (PR #96 review)

	/** A record whose elapsed wall time is known (the ACT-02 live Ræun producer leaves it unavailable). */
	static ArchiveRecord raeunElapsed(String id, Instant started, long activeSeconds, long elapsedSeconds, long agilityXp) {
		String src = "Ræun activity session";
		return new ArchiveRecord(id, "prison_of_raeun", null, "Prison of Ræun", ArchiveRecord.Kind.SKILLING, started,
			Evidence.verified(Duration.ofSeconds(activeSeconds), started, src), Evidence.verified(Duration.ofSeconds(elapsedSeconds), started, src),
			Evidence.count(1, started, src), Evidence.unavailable(), "Laps", Evidence.verified(agilityXp, started, src), Evidence.unavailable(),
			Evidence.unavailable(), "", Map.of("Agility", agilityXp), Map.of(), Map.of(), Map.of(), Map.of(), Map.of());
	}

	/**
	 * Regroup finding 2: a session already running when the objective is paused must not be credited in full. The
	 * producer gives no lap split, so the rule is conservative: credit only a session whose known span lies outside every
	 * pause; nothing fractional is inferred and record ids are kept exactly.
	 */
	static void regroupPauseCrossing() {
		ObjectiveBook b = ObjectiveBook.empty(A).add(agility(X, T0, null))
			.setState(X, State.PAUSED, T0.plusSeconds(100)).setState(X, State.ACTIVE, T0.plusSeconds(200));
		ArchiveRecord spanning = raeun("spanning-pause", T0.plusSeconds(50), 3, 600, 1000, 2);
		ObjectiveBook after = b.observe(new Snap(A, 1).archive(spanning).build(), T0.plusSeconds(700));
		check("regroup probe: a session spanning the 100-200 s pause (starts 50 s, 600 s active) is not credited (was 1,000 XP)",
			after.ledger(X).contributions.isEmpty() && after.ledger(X).total("xp", "agility") == 0);
		ArchiveRecord activeCrosses = raeun("active-crosses", T0.plusSeconds(60), 1, 60, 300, 0);
		check("a session whose active time alone reaches into the pause is not credited",
			b.observe(new Snap(A, 1).archive(activeCrosses).build(), T0.plusSeconds(700)).ledger(X).contributions.isEmpty());
		ArchiveRecord before = raeunElapsed("ended-before-pause", T0.plusSeconds(10), 50, 60, 400);
		check("a session with known wall time ending before the pause is credited exactly once",
			b.observe(new Snap(A, 1).archive(before).build(), T0.plusSeconds(700)).ledger(X).contributions.keySet().equals(Set.of("ended-before-pause")));
		ArchiveRecord unknownEnd = raeun("unknown-end", T0.plusSeconds(10), 1, 50, 400, 0);
		check("a session that started before the pause with no known end is not credited after resume (end not provable)",
			b.observe(new Snap(A, 1).archive(unknownEnd).build(), T0.plusSeconds(700)).ledger(X).contributions.isEmpty());
		ArchiveRecord afterResume = raeun("after-resume", T0.plusSeconds(200), 1, 50, 400, 0);
		check("a session starting at the resume instant is credited", b.observe(new Snap(A, 1).archive(afterResume).build(), T0.plusSeconds(700))
			.ledger(X).contributions.keySet().equals(Set.of("after-resume")));
		// Regroup finding 3: the live course has no session id or start; it is shown whole and never called credited.
		ActivityFeed.View live = raeunView(A, 2, 900, List.of(), 0, 1000);
		ObjectiveProgress running = eval(b, X, new Snap(A, 1).build(), live);
		check("live session is labelled whole, not as qualified progress", running.session != null
			&& ObjectiveText.contributions(running).get(0).label.equals("Activity session (whole)") && running.cumulative.sessions == 0);
		ObjectiveBook pausedNow = b.setState(X, State.PAUSED, T0.plusSeconds(300));
		check("a paused objective marks the live session not counted", ObjectiveText.contributions(eval(pausedNow, X, new Snap(A, 1).build(), live))
			.get(0).label.equals("Activity session (not counted)"));
		ObjectiveBook fresh = ObjectiveBook.empty(A).add(agility(X, T0, null));
		ArchiveRecord ended = raeun("credited-before-pause", T0.plusSeconds(10), 1, 50, 400, 0);
		ObjectiveBook early = fresh.observe(new Snap(A, 1).archive(ended).build(), T0.plusSeconds(70));
		ObjectiveBook later = early.setState(X, State.PAUSED, T0.plusSeconds(100)).setState(X, State.ACTIVE, T0.plusSeconds(200))
			.observe(new Snap(A, 1).rev(2).archive(ended).build(), T0.plusSeconds(300));
		check("a session credited before a later pause keeps its credit, once", later.ledger(X).contributions.size() == 1
			&& later.ledger(X).total("xp", "agility") == 400);
	}

	interface Held extends AutoCloseable {
		@Override void close();
		/** Marks the start of the held section (and references the resource, as the pinned -Xlint:try requires). */
		default void holding() { }
	}

	/** Holds the account store's single worker until closed (deterministic boundary, no timing assumption). */
	static Held hold(AccountStore store) throws Exception {
		java.util.concurrent.CountDownLatch entered = new java.util.concurrent.CountDownLatch(1), release = new java.util.concurrent.CountDownLatch(1);
		check("held the store worker", store.submitIntelligenceWork(d -> {
			entered.countDown();
			try { release.await(20, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
		}));
		if (!entered.await(20, java.util.concurrent.TimeUnit.SECONDS)) throw new IllegalStateException("worker not held");
		return release::countDown;
	}

	static ObjectiveService ready(AccountStore store, AtomicReference<FixtureSnapshot> current) throws Exception {
		AtomicReference<ObjectiveService> svc = new AtomicReference<>();
		edt(() -> { svc.set(new ObjectiveService(store, current::get, ActivityFeed.NONE, () -> T0, (e, d) -> { })); svc.get().sync(); });
		settle(store);
		edt(() -> check("service ready", svc.get().availability() == Objectives.Availability.READY));
		return svc.get();
	}

	/** Regroup finding 1 (auditor's exact probe): two accepted creates while a write is pending, then sign out. */
	static void regroupPendingWritesAcrossSignout() throws Exception {
		Path dir = Files.createTempDirectory("obj001-signout");
		AccountStore store = new AccountStore(dir, (e, d) -> { });
		AtomicReference<FixtureSnapshot> current = new AtomicReference<>(new Snap(A, 1).build());
		ObjectiveService s = ready(store, current);
		try (Held h = hold(store)) {
			h.holding();
			edt(() -> {
				check("both creates accepted while the worker is held", s.create(current.get().scope(), ObjectiveTemplates.GRACEFUL, Map.of())
					&& s.create(current.get().scope(), ObjectiveTemplates.FREMENNIK, Map.of()) && s.book().objectives.size() == 2);
				current.set(FixtureSnapshot.builder(AccountScope.signedOut(2)).generation(1).revision(1).build());
				s.sync();
			});
		}
		settle(store);
		check("regroup probe: after signout both accepted objectives are on disk (was 1 of 2)", ObjectiveBookFile.read(dir, A).book.objectives.size() == 2);
		store.close();
	}

	/** A -> B -> A with pending writes and several updates on each side; each account keeps exactly its own book. */
	static void regroupPendingWritesAcrossAccountSwitch() throws Exception {
		Path dir = Files.createTempDirectory("obj001-switch");
		AccountStore store = new AccountStore(dir, (e, d) -> { });
		AtomicReference<FixtureSnapshot> current = new AtomicReference<>(new Snap(A, 1).build());
		ObjectiveService s = ready(store, current);
		try (Held h = hold(store)) {
			h.holding();
			edt(() -> {
				s.create(current.get().scope(), ObjectiveTemplates.GRACEFUL, Map.of());
				s.create(current.get().scope(), ObjectiveTemplates.FREMENNIK, Map.of());
				s.setState(current.get().scope(), s.book().objectives.get(0).id, State.PAUSED);
				current.set(new Snap(B, 2).build());
				s.sync();
			});
		}
		settle(store);
		edt(() -> {
			check("B loads its own empty book", s.availability() == Objectives.Availability.READY && s.book().account.equals(B) && s.book().objectives.isEmpty());
			check("create in B", s.create(current.get().scope(), ObjectiveTemplates.GRACEFUL, Map.of()));
		});
		try (Held h = hold(store)) {
			h.holding();
			edt(() -> {
				s.create(current.get().scope(), ObjectiveTemplates.FREMENNIK, Map.of());
				current.set(new Snap(A, 3).build());
				s.sync();
			});
		}
		settle(store);
		edt(() -> check("back to A: both objectives and the pause, nothing of B's", s.book().account.equals(A) && s.book().objectives.size() == 2
			&& s.book().objectives.get(0).state == State.PAUSED));
		check("A's file holds A's latest book", ObjectiveBookFile.read(dir, A).book.objectives.size() == 2
			&& ObjectiveBookFile.read(dir, A).book.objectives.get(0).state == State.PAUSED);
		check("B's file holds both of B's objectives (the second was pending at the switch)", ObjectiveBookFile.read(dir, B).book.objectives.size() == 2);
		store.close();
	}

	/** Host shutdown order (HostLifecycle): service closed, then the store, while earlier writes are still queued. */
	static void regroupPendingWritesAtShutdown() throws Exception {
		Path dir = Files.createTempDirectory("obj001-shutdown");
		AccountStore store = new AccountStore(dir, (e, d) -> { });
		AtomicReference<FixtureSnapshot> current = new AtomicReference<>(new Snap(A, 1).xp("agility", 1_900_000).build());
		ObjectiveService s = ready(store, current);
		try (Held h = hold(store)) {
			h.holding();
			edt(() -> {
				s.create(current.get().scope(), ObjectiveTemplates.GRACEFUL, Map.of());
				s.create(current.get().scope(), ObjectiveTemplates.FREMENNIK, Map.of());
				s.create(current.get().scope(), ObjectiveTemplates.SKILL_LEVEL, Map.of("skill", "agility", "level", "81"));
				s.close();
				check("a closed service accepts no further change", !s.create(current.get().scope(), ObjectiveTemplates.GRACEFUL, Map.of())
					&& s.board().availability == Objectives.Availability.SIGNED_OUT);
				store.close(); // never waits; accepted terminal work still completes
			});
		}
		int found = 0;
		for (int i = 0; i < 200 && found != 3; i++) {
			Thread.sleep(50);
			try { found = ObjectiveBookFile.read(dir, A).book.objectives.size(); } catch (Exception notYet) { found = -1; }
		}
		check("shutdown with three pending creates: all three on disk", found == 3);
		AccountStore reopened = new AccountStore(dir, (e, d) -> { });
		ObjectiveService again = ready(reopened, current);
		edt(() -> check("restart after shutdown restores all three in order", again.book() != null && again.book().objectives.size() == 3
			&& again.book().objectives.get(2).title.equals("Level 81 Agility")));
		if (found != 3) { reopened.close(); return; }
		// Restart and replay: an already credited record is never credited twice.
		ArchiveRecord lap = raeun("prison_of_raeun-21-00000021", T0.plusSeconds(10), 2, 300, 4000, 0);
		current.set(new Snap(A, 2).xp("agility", 1_904_000).archive(lap).build());
		edt(() -> again.sync());
		settle(reopened);
		AccountStore third = new AccountStore(dir, (e, d) -> { });
		AtomicReference<FixtureSnapshot> replay = new AtomicReference<>(new Snap(A, 3).xp("agility", 1_904_000).archive(lap, lap).build());
		ObjectiveService once = ready(third, replay);
		edt(() -> {
			Objective agility = once.book().objectives.get(2);
			check("after two restarts and a replayed archive the session is credited once",
				once.book().ledger(agility.id).contributions.size() == 1 && once.book().ledger(agility.id).total("xp", "agility") == 4000);
		});
		reopened.close();
		third.close();
	}

	/** Backward compatibility with existing Feral Files records: read-only use, legacy shapes, unknown values. */
	static void feralFilesRecordsCompatibility() {
		ArchiveRecord legacy = new ArchiveRecord("legacy-1", "prison_of_raeun", null, T0.plusSeconds(30), Duration.ofMinutes(5), 2, "Laps",
			Evidence.unknown(), Map.of());
		ArchiveRecord noCount = new ArchiveRecord("prison_of_raeun-12-00000012", "prison_of_raeun", null, "Prison of Ræun",
			ArchiveRecord.Kind.SKILLING, T0.plusSeconds(40), Evidence.unavailable(), Evidence.unavailable(), Evidence.unavailable(),
			Evidence.unavailable(), "Laps", Evidence.unavailable(), Evidence.unavailable(), Evidence.unavailable(), null);
		List<ArchiveRecord> records = List.of(legacy, noCount);
		FixtureSnapshot s = new Snap(A, 1).archive(legacy, noCount).build();
		ObjectiveBook book = ObjectiveBook.empty(A).add(agility(X, T0, null)).observe(s, T0.plusSeconds(100));
		ObjectiveLedger l = book.ledger(X);
		check("legacy record shape is credited with its own values", l.contributions.get("legacy-1").laps == 2);
		check("a record without laps or time stays unknown (-1), never zero", l.contributions.get(noCount.id()).laps == -1
			&& l.contributions.get(noCount.id()).activeSeconds == -1 && !l.complete("laps"));
		check("objectives never change the archive", s.archive().equals(records));
		ObjectiveProgress p = eval(book, X, s, null);
		check("a credited session without active time blocks the estimate", p.etaSeconds == null);
	}

	/** Synthetic non-Ræun objectives through the same contract, no core change. */
	static void nonRaeunObjectives() {
		Objective kc = ObjectiveTemplates.create(K, ObjectiveTemplates.KILL_COUNT, Map.of("key", "vorkath", "label", "Vorkath", "target", "50"),
			T0, Map.of("kc:vorkath", 12L));
		ObjectiveBook book = ObjectiveBook.empty(A).add(kc).add(ObjectiveTemplates.create(X, ObjectiveTemplates.SKILL_LEVEL,
			Map.of("skill", "firemaking", "level", "75"), T0, Map.of()));
		FixtureSnapshot s = new Snap(A, 1).kc("vorkath", 31).xp("firemaking", 1_000_000).build();
		ObjectiveProgress k = eval(book, K, s, null);
		check("boss KC objective: progress from official KC", k.lines.get(0).have == 31 && k.lines.get(0).need == 50 && k.status == Status.IN_PROGRESS);
		check("boss KC objective: no Ræun relevance, no estimate", !kc.relevantTo("prison_of_raeun") && k.etaSeconds == null);
		ObjectiveProgress fm = eval(book, X, s, null);
		check("firemaking 75: same XP contract", fm.lines.get(0).need == ObjectiveTemplates.xpForLevel(75) && fm.status == Status.IN_PROGRESS
			&& fm.etaReason.contains("this skill"));
		ObjectiveBook done = book.observe(new Snap(A, 1).kc("vorkath", 50).xp("firemaking", 1_210_421).build(), T0.plusSeconds(10));
		check("both complete independently from verified evidence", done.find(K).state == State.COMPLETED && done.find(X).state == State.COMPLETED);
		check("an unread KC is unknown, never zero", eval(book, K, new Snap(A, 1).build(), null).lines.get(0).have == null);
	}

	// ------------------------------------------------------------------ helpers

	interface Body { void run() throws Exception; }

	static void edt(Body body) throws Exception {
		AtomicReference<Throwable> failure = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> { try { body.run(); } catch (Throwable t) { failure.set(t); } });
		if (failure.get() != null) throw new IllegalStateException(failure.get());
	}

	/** Lets queued store work and its EDT completions run (several rounds: a load may queue a save). */
	static void settle(AccountStore store) throws Exception {
		for (int i = 0; i < 4; i++) { store.flush(); edt(() -> { }); }
	}

	static Map<String, String> params(String... kv) {
		Map<String, String> m = new HashMap<>();
		for (int i = 0; i < kv.length; i += 2) m.put(kv[i], kv[i + 1]);
		return m;
	}

	// ------------------------------------------------------------------ ACT-02 schema 3 rollback archive (PR #99)

	/**
	 * A course record as ACT-02's SessionRecorder projects it: the producer's stable {@code prison_of_raeun-<n>-<hex8>}
	 * id, typed per-skill XP, and elapsed wall time only when the archive kept it (candidate writes keep it in the
	 * checksummed companion; the previous writer has none, so {@code elapsedSeconds < 0}).
	 */
	static ArchiveRecord course(String id, Instant started, long activeSeconds, long elapsedSeconds, long agilityXp) {
		String src = "Ræun activity session";
		return new ArchiveRecord(id, "prison_of_raeun", null, "Prison of Ræun", ArchiveRecord.Kind.SKILLING, started,
			Evidence.verified(Duration.ofSeconds(activeSeconds), started, src),
			elapsedSeconds < 0 ? Evidence.unavailable() : Evidence.verified(Duration.ofSeconds(elapsedSeconds), started, src),
			Evidence.count(3, started, src), Evidence.unavailable(), "Laps", Evidence.verified(agilityXp, started, src),
			Evidence.unavailable(), Evidence.unavailable(), "", Map.of("agility", agilityXp), Map.of(), Map.of(), Map.of(), Map.of(), Map.of());
	}

	/** The login aggregate SessionRecorder archives beside its courses: no activity key, whole-login typed XP. */
	static ArchiveRecord loginAggregate(String id, Instant started, Instant ended, long agilityXp) {
		String src = "Raccoon session ledger";
		return new ArchiveRecord(id, null, null, "Login session", ArchiveRecord.Kind.SKILLING, started, Evidence.unavailable(),
			Evidence.verified(Duration.between(started, ended), ended, src), Evidence.unavailable(), Evidence.unavailable(), "Verified kills",
			Evidence.verified(agilityXp, ended, src), Evidence.unavailable(), Evidence.unavailable(), null,
			Map.of("agility", agilityXp), Map.of(), Map.of(), Map.of(), Map.of(), Map.of("Prison of Ræun", 600L));
	}

	static Instant m(int minutes) { return T0.plusSeconds(60L * minutes); }

	/**
	 * PR #96 / PR #99 consumer contract after archive rollback: the rollback writer appends sessions (no elapsed time),
	 * may replay an existing course id, restarts the per-client course counter, and keeps the candidate's elapsed time.
	 * Course XP is a distinct power of two times ten, so a missed or repeated credit changes the total. The executed
	 * cross-version run (real previous reader in a separate JVM) is recorded in the PR #96 compatibility receipt.
	 */
	static void archiveRollbackConsumerContract() throws Exception {
		String c1 = "prison_of_raeun-1-3fa85f64", c2 = "prison_of_raeun-2-9b2c11d0", c3 = "prison_of_raeun-1-7d1e0a42";
		String c4 = "prison_of_raeun-3-0c4a7b19", c6 = "prison_of_raeun-4-61f0e2aa", c7 = "prison_of_raeun-5-a83d55c1";
		String c10 = "prison_of_raeun-1-5be9d6f3", c11 = "prison_of_raeun-2-e4407c2d", c12 = "prison_of_raeun-3-19aa0b7e";
		String c13 = "prison_of_raeun-1-d2b6f084", b2 = "prison_of_raeun-2-b0b0b0b0";
		ArchiveRecord r1 = course(c1, m(2), 600, 700, 10), r2 = course(c2, m(15), 300, 360, 20);
		ArchiveRecord login1 = loginAggregate("4b0e7a52-0d6e-4f7a-9c1f-1f3c1a2b3c01", m(1), m(30), 35);
		List<ArchiveRecord> history = new ArrayList<>(List.of(r2, r1, login1));
		ObjectiveBook a = ObjectiveBook.empty(A).add(agility(X, T0, null));
		a = a.observe(new Snap(A, 1).archive(history.toArray(new ArchiveRecord[0])).build(), m(31));
		check("rollback: candidate history credits both courses", a.ledger(X).contributions.keySet().equals(Set.of(c1, c2)));

		// Rollback appends: a new course whose per-client counter restarted, an identical replay of c1 without its
		// elapsed time, and a conflicting replay of c2. Newest first, as the producer projects it.
		history.addAll(0, List.of(course(c3, m(40), 400, -1, 40), loginAggregate("4b0e7a52-0d6e-4f7a-9c1f-1f3c1a2b3c02", m(32), m(45), 45),
			course(c1, m(2), 600, -1, 10), course(c2, m(15), 999, -1, 200), loginAggregate("4b0e7a52-0d6e-4f7a-9c1f-1f3c1a2b3c03", m(33), m(45), 215)));
		FixtureSnapshot extended = new Snap(A, 1).archive(history.toArray(new ArchiveRecord[0])).build();
		ObjectiveBook beforeAppend = a;
		a = a.observe(extended, m(46));
		check("rollback: same counter, different hex is a distinct session", a.ledger(X).credited(c3) && a.ledger(X).contributions.size() == 3);
		check("rollback: replayed ids keep their first credit", a.ledger(X).contributions.get(c2).xp.equals(Map.of("agility", 20L))
			&& a.ledger(X).contributions.get(c1).equals(beforeAppend.ledger(X).contributions.get(c1)));
		check("rollback: eligible XP credited exactly once (70)", a.ledger(X).total("xp", "agility") == 70);
		check("rollback: re-observing the extended history is a no-op", a.observe(extended, m(47)) == a);
		ObjectiveBook fresh = ObjectiveBook.empty(A).add(agility(X, T0, null)).observe(extended, m(46));
		check("rollback: a book first seeing replays credits each id once", fresh.ledger(X).contributions.keySet().equals(Set.of(c1, c2, c3)));

		// Pause 1 (60..90): the rollback writer archives a login spanning it. Without elapsed time, a course that
		// began before the pause is not credited; one inside it is not; one after the resume is.
		a = a.setState(X, State.PAUSED, m(60)).setState(X, State.ACTIVE, m(90));
		history.addAll(0, List.of(course(c4, m(50), 120, -1, 80), course(c6, m(70), 120, -1, 160), course(c7, m(92), 300, -1, 320),
			loginAggregate("4b0e7a52-0d6e-4f7a-9c1f-1f3c1a2b3c04", m(48), m(100), 565)));
		a = a.observe(new Snap(A, 1).archive(history.toArray(new ArchiveRecord[0])).build(), m(100));
		check("rollback: pause 1 credits only the course after the resume", a.ledger(X).contributions.keySet().equals(Set.of(c1, c2, c3, c7))
			&& a.ledger(X).total("xp", "agility") == 390);

		// Pause 2 (110..115) inside a candidate-written login whose courses keep elapsed time; then a rollback append.
		a = a.setState(X, State.PAUSED, m(110)).setState(X, State.ACTIVE, m(115));
		history.addAll(0, List.of(course(c10, m(102), 240, 360, 640), course(c11, m(105), 300, 900, 1280), course(c12, m(116), 600, 700, 2560),
			loginAggregate("4b0e7a52-0d6e-4f7a-9c1f-1f3c1a2b3c05", m(101), m(130), 4485)));
		history.addAll(0, List.of(course(c13, m(131), 200, -1, 5120), loginAggregate("4b0e7a52-0d6e-4f7a-9c1f-1f3c1a2b3c06", m(131), m(135), 5125)));
		FixtureSnapshot last = new Snap(A, 1).archive(history.toArray(new ArchiveRecord[0])).build();
		ObjectiveBook lostElapsed = a.observe(new Snap(A, 1).archive(history.stream().map(r -> c10.equals(r.id())
			? course(c10, m(102), 240, -1, 640) : r).toArray(ArchiveRecord[]::new)).build(), m(140));
		a = a.observe(last, m(140));
		check("rollback: kept elapsed time admits a course that ended before pause 2", a.ledger(X).credited(c10) && !a.ledger(X).credited(c11));
		check("rollback: if elapsed time were lost the same course is withheld, never split", !lostElapsed.ledger(X).credited(c10)
			&& lostElapsed.ledger(X).total("xp", "agility") == 8070);
		check("rollback: final credit is exact (8,710)", a.ledger(X).contributions.keySet().equals(Set.of(c1, c2, c3, c7, c10, c12, c13))
			&& a.ledger(X).total("xp", "agility") == 8710);
		final ObjectiveBook finalA = a;
		check("rollback: login aggregates carry Agility XP and are never credited", history.stream().filter(r -> r.activityKey() == null)
			.allMatch(r -> r.xpBySkill().get("agility") > 0 && !finalA.ledger(X).credited(r.id())));
		check("rollback: cumulative Agility XP is the credited course total", eval(a, X, last, null).cumulative.agilityXp == 8710);

		// Account isolation with a course id that repeats across accounts, A -> B -> A and restart.
		ObjectiveBook b = ObjectiveBook.empty(B).add(agility(X, T0, null));
		FixtureSnapshot bSnap = new Snap(B, 2).archive(course(b2, m(35), 300, -1, 3000), course(c1, m(3), 300, 400, 1000),
			loginAggregate("5c1f8b63-1e7f-4a8b-8d20-2a4d2b3c4d01", m(1), m(45), 4005)).build();
		b = b.observe(bSnap, m(46));
		check("rollback: B credits its own course even when its id matches A's", b.ledger(X).contributions.keySet().equals(Set.of(c1, b2))
			&& b.ledger(X).total("xp", "agility") == 4000);
		check("rollback: A->B->A credits nothing across accounts", a.observe(bSnap, m(150)) == a && b.observe(last, m(150)) == b
			&& a.observe(last, m(151)) == a);
		Path dir = Files.createTempDirectory("obj001-rollback");
		try {
			ObjectiveBookFile.write(dir, a);
			ObjectiveBookFile.write(dir, b);
			ObjectiveBook ra = ObjectiveBookFile.read(dir, A).book, rb = ObjectiveBookFile.read(dir, B).book;
			check("rollback: both books restore exactly after restart", ra.equals(a) && rb.equals(b));
			check("rollback: reopened books credit nothing new", ra.observe(last, m(160)) == ra && rb.observe(bSnap, m(160)) == rb);
		} finally {
			try (var files = Files.walk(dir)) {
				for (Path f : files.sorted(java.util.Comparator.reverseOrder()).toArray(Path[]::new)) Files.deleteIfExists(f);
			}
		}
	}

}
