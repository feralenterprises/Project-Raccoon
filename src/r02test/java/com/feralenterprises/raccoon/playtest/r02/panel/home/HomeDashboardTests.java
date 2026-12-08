package com.feralenterprises.raccoon.playtest.r02.panel.home;

import com.feralenterprises.raccoon.playtest.r02.assembly.FrozenPackageAssets;
import com.feralenterprises.raccoon.playtest.r02.assembly.R02Composition;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountMaintenance;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountMaintenance.Benefit;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountMaintenance.Claim;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.ArchiveRecord;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.QuestState;
import com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures;
import com.feralenterprises.raccoon.playtest.r02.objective.Objective;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveEvaluator;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveLedger;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveProgress;
import com.feralenterprises.raccoon.playtest.r02.objective.Objectives;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveService;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveTemplates;
import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed;
import com.feralenterprises.raccoon.playtest.r02.shared.Lane;
import com.feralenterprises.raccoon.playtest.r02.shared.R02Assets;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteRegistration;
import com.feralenterprises.raccoon.ui.asset.ArtKey;
import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.asset.NativeSprite;
import com.feralenterprises.raccoon.ui.component.StateNotice;
import com.feralenterprises.raccoon.ui.shell.RouteRequest;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import com.feralenterprises.raccoon.ui.theme.TextScale;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.SecondaryLoop;
import java.awt.Toolkit;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;

/** Tests the real Home route with explicitly synthetic evidence and optional private-art screenshots. */
public final class HomeDashboardTests {
	private static final String ACCOUNT = "live-aaaaaaaaaaaa";
	private static final Instant NOW = Instant.now();
	private static final String RAEUN = "prison_of_raeun";
	private static int checks;

	private HomeDashboardTests() { }

	public static void main(String[] args) throws Exception {
		HomeInputs inputs = args.length == 3 ? HomeInputs.load(Path.of(args[0])) : HomeInputs.synthetic("scurrius", 10, 359, 27, 2700);
		FrozenPackageAssets assets = args.length == 3 ? new FrozenPackageAssets(Path.of(args[1])) : null;
		Path screenshots = args.length == 3 ? Path.of(args[2]) : null;
		if (screenshots != null) Files.createDirectories(screenshots);
		model();
		SwingUtilities.invokeAndWait(() -> mounted(inputs, assets, screenshots));
		System.out.println("HOME-001: " + checks + "/" + checks + " checks passed");
	}

	private static void bankingProjection() {
		var scope = AccountScope.of(ACCOUNT, 1);
		var observed = com.feralenterprises.raccoon.playtest.r02.host.LiveObservation.builder(ACCOUNT, NOW)
			.banking(true).build();
		var opened = com.feralenterprises.raccoon.playtest.r02.host.LiveSnapshots.build(observed, scope, 1, 1);
		var closed = com.feralenterprises.raccoon.playtest.r02.host.LiveSnapshots.build(
			observed.toBuilder(NOW).banking(false).build(), scope, 1, 2);
		check(opened.activity().mode() == com.feralenterprises.raccoon.playtest.r02.fixture.ActivityObservation.Mode.BANKING
			&& closed.activity().mode() == com.feralenterprises.raccoon.playtest.r02.fixture.ActivityObservation.Mode.NONE,
			"Banking follows the live interface even without an accepted bank inventory");
	}

	private static void accountCoverage() {
		FixtureSnapshot.SlayerAssignment task = new FixtureSnapshot.SlayerAssignment(
			Evidence.verified(true, NOW, "Game"), Evidence.count(14, NOW, "Game"), Evidence.unknown(),
			Evidence.unknown(), Evidence.verified("Bloodveld", NOW, "Game"), Evidence.unknown());
		FixtureSnapshot live = FixtureSnapshot.builder(AccountScope.of(ACCOUNT, 1))
			.questPoints(Evidence.count(198, NOW, "Game")).slayer(task)
			.diary("Morytania Medium", Evidence.verified(QuestState.COMPLETE, NOW, "Game"))
			.diary("Lumbridge & Draynor Elite", Evidence.stale(QuestState.COMPLETE, NOW, "Saved")).build();
		List<HomeProgress.Row> progress = HomeProgress.rows(live, TestFixtures.registry());
		check(progress.stream().anyMatch(row -> row.title.contains("Bloodveld") && row.summary.equals("14 left")),
			"Home shows the verified Slayer assignment and remaining count");
		check(progress.stream().anyMatch(row -> row.summary.contains("198 quest points")), "Home shows verified account progress");
		check(HomeReminders.rows(live, NOW).stream().anyMatch(row -> row.title.equals("Robin's bone exchange")
			&& row.text.equals("Daily perk unlocked")), "An observed diary tier unlocks its recurring perk");
		check(HomeReminders.rows(live, NOW).stream().noneMatch(row -> row.title.equals("Explorer's ring alchemy")),
			"Saved diary evidence does not introduce a live reminder");
		check(HomeProgress.rows(FixtureSnapshot.builder(AccountScope.signedOut(2)).build(), TestFixtures.registry()).isEmpty(),
			"Signed-out Home does not project account progress");
	}

	private static void model() {
		bankingProjection();
		accountCoverage();
		List<ArchiveRecord> history = history();
		FixtureSnapshot live = advanced(1, history);
		var improvement = HomeHighlights.improvement(history, NOW);
		check(improvement != null && improvement.percent == 20 && improvement.evidence.contains("6 laps (2 sessions)"),
			"Pace compares weighted timed laps with matching traversal style");
		check(HomeHighlights.improvement(history.subList(0, 3), NOW) == null, "Insufficient samples are hidden");
		var foreignStyle = List.of(history.get(0), history.get(1),
			course("slow-1", 10, 3, 112500, ArchiveRecord.CourseTiming.Style.SLOW),
			course("slow-2", 11, 3, 112500, ArchiveRecord.CourseTiming.Style.SLOW));
		check(HomeHighlights.improvement(foreignStyle, NOW) == null, "Different traversal styles cannot qualify");
		check(HomeHighlights.improvement(List.of(history.get(0), history.get(0), history.get(2), history.get(3)), NOW) == null,
			"Duplicate saved records do not count as separate samples");

		ObjectiveProgress goal = completed(live);
		var win = HomeHighlights.win(List.of(goal), history, TestFixtures.registry(), NOW);
		check(win != null && win.id.equals(goal.objective.id), "A recorded personal goal earns the spotlight");
		check(HomeHighlights.win(List.of(goal), history, TestFixtures.registry(), NOW.plus(Duration.ofDays(3))).id.equals(win.id),
			"A routine session does not displace the week's larger win");
		check(HomeHighlights.win(List.of(goal), history, TestFixtures.registry(), NOW.plus(Duration.ofDays(6))).id.equals("recent-1"),
			"A smaller verified win can take over after the goal expires");
		check(HomeHighlights.win(List.of(goal), history, TestFixtures.registry(), NOW.plus(Duration.ofDays(7))) == null,
			"Expired wins are hidden");
		check(HomeHighlights.history(FixtureSnapshot.builder(AccountScope.signedOut(1))
			.archive(Evidence.verified(true, NOW, "Synthetic"), history).build()).isEmpty(), "Signed-out snapshots cannot publish history to Home");

		var reminders = HomeReminders.rows(live, NOW);
		check(reminders.size() == 4 && reminders.get(0).title.equals("Kingdom of Miscellania")
			&& reminders.get(0).detail.contains("120,000 coins") && reminders.get(0).detail.contains("88%"),
			"Verified Kingdom attention and values come first");
		check(reminders.stream().anyMatch(r -> r.title.equals("Battlestaves") && r.text.equals("Daily · Available · Verified")),
			"Daily benefit uses explicit current availability");
		check(reminders.stream().anyMatch(r -> r.title.equals("Tears of Guthix") && r.text.contains("Weekly · On cooldown · Estimated")),
			"Weekly cooldown preserves estimate provenance");
		check(reminders.stream().noneMatch(r -> r.title.equals("Wilderness runes")), "Locked benefits are hidden");
		var afterReset = HomeReminders.rows(live, NOW.plus(Duration.ofHours(3)));
		check(afterReset.stream().anyMatch(r -> r.title.equals("Battlestaves") && r.text.equals("Daily · Status unknown")),
			"An expired observation does not become an available claim");
		check(reminders.stream().anyMatch(r -> r.title.equals("Flax exchange") && r.text.contains("Manually confirmed")),
			"Manual confirmation has its own label");
		check(HomeReminders.rows(FixtureSnapshot.builder(live.scope())
			.diary("Varrock Easy", Evidence.stale(QuestState.COMPLETE, NOW, "Saved")).build(), NOW).isEmpty(),
			"Stale evidence cannot establish an unlocked diary benefit");
		check(HomeDashboard.progress(12, 10, " kills").equals("12 kills (target 10 met)"),
			"Counts beyond the target retain the actual count and show that the target was met");
		check(HomeDashboard.progress(12, 0, "").equals("Progress unverified")
			&& HomeDashboard.progress(-1, 10, "").equals("Progress unverified"),
			"Malformed observations cannot produce progress");
		check(HomeTips.at(NOW) != HomeTips.at(NOW.plus(Duration.ofDays(1))), "Tip rotates daily");
		check(HomeTips.at(NOW) == HomeTips.at(NOW.plus(Duration.ofDays(3))), "Tip rotation survives restart without personal state");
	}

	private static void mounted(HomeInputs inputs, FrozenPackageAssets assets, Path screenshots) {
		Set<Integer> requestedItemIcons = new java.util.HashSet<>();
		UiContext ui = new UiContext(new DefaultFontSource(), new AssetProvider() {
			@Override public BufferedImage art(ArtKey key) {
				String file = key.candidateFile();
				return assets == null || !file.matches("(PR|SIG)-\\d+_.*") ? null : assets.art(file.substring(0, file.indexOf('_')));
			}
			@Override public BufferedImage nativeSprite(NativeSprite sprite, Runnable loaded) { return null; }
			@Override public BufferedImage item(int itemId, int quantity, Runnable loaded) { return assets == null ? null : assets.item(itemId); }
			@Override public BufferedImage itemIcon(int itemId, int quantity, Runnable loaded) {
				requestedItemIcons.add(itemId);
				return item(itemId, quantity, loaded);
			}
			@Override public String provenance() { return "Synthetic HOME-001 fixture"; }
		});
		FixtureDispatcher fixtures = new FixtureDispatcher(TestFixtures.registry(), TestFixtures.clock());
		var home = HomePanels.registration(inputs);
		R02Composition comp = new R02Composition(ui, fixtures, assets == null ? R02Assets.none() : assets,
			List.of(home, new RouteRegistration(RouteId.ACTIVITY, Lane.ADVENTURE.name(), c -> new JLabel("Current Activity test receiver")),
				new RouteRegistration(RouteId.FILES, Lane.ADVENTURE.name(), c -> new JLabel("Feral Files test receiver"))));
		AtomicInteger activityReads = new AtomicInteger();
		comp.setActivityFeed(new ActivityFeed() {
			@Override public View view() {
				activityReads.incrementAndGet();
				return new View(ACCOUNT, "Prison of Ræun", "Active", true, List.of(), List.of(), 11849, RAEUN, null, 3579L, List.of());
			}
		});
		int generation = fixtures.bind();
		FixtureSnapshot signedIn = advanced(generation, history());
		var open = objective("obj-0123456789abcdef", "Reach 100 Vorkath kills", 100);
		AtomicReference<List<ObjectiveProgress>> goals = new AtomicReference<>(
			List.of(completed(signedIn), ObjectiveEvaluator.evaluate(open, ObjectiveLedger.EMPTY, signedIn, null)));
		comp.setObjectives(new Objectives() {
			@Override public Board board() { return new Board(Availability.READY, ACCOUNT, goals.get(), null); }
		});
		JFrame window = GraphicsEnvironment.isHeadless() ? null : new JFrame();
		try {
			if (window != null) {
				window.setContentPane(comp.shell());
				window.setSize(400, 900);
				window.setVisible(true);
			}
			comp.start(TestFixtures.signedOut(generation, 1));
			check(find(comp.shell(), "home-sign-in") != null && find(comp.shell(), "home-activity") == null
				&& find(comp.shell(), "home-win-link") == null, "Initial signed-out Home hides foreign evidence");
			check(find(comp.shell(), "home-tip").getToolTipText() != null, "Tip answer is available on hover");
			size(comp, 263);
			shot(comp, screenshots, "home-001-signed-out-263.png");

			generation = fixtures.bind();
			check(fixtures.publish(advanced(generation, history())), "Signed-in account publishes through the normal dispatcher");
			flushEdt();
			check(activityReads.get() == 1, "Initial signed-in Home renders once");
			if (assets == null) check(requestedItemIcons.contains(1391), "Missing frozen upkeep sprites request the native item cache");
			for (int width : new int[] {263, 300, 338}) {
				size(comp, width);
				for (String id : List.of("home-win-link", "home-activity", "home-goal", "home-tip")) {
					JComponent row = find(comp.shell(), id);
					check(row != null && row.getWidth() > 0 && row.getHeight() > 0
						&& row.getWidth() <= row.getParent().getWidth(), id + " fits total width " + width);
				}
				if (width != 300) shot(comp, screenshots, "home-001-signed-in-synthetic-" + width + ".png");
			}
			for (TextScale scale : TextScale.values()) {
				ui.setTypography(scale, true);
				size(comp, 263);
				for (String id : List.of("home-win-link", "home-activity", "home-goal", "home-tip")) {
					AdventureUi.Row row = row(comp, id);
					check(row.getHeight() >= row.heightForWidth(row.getWidth()), id + " fits at " + scale + " bold");
				}
			}
			ui.setTypography(TextScale.DEFAULT, false);
			check(row(comp, "home-activity").subtitle().contains("3,579 XP"), "Home uses the Current Activity publication");
			check(row(comp, "home-goal").subtitle().equals("68 / 100"), "Home displays verified goal progress");
			AdventureUi.Row kingdom = row(comp, "home-maintenance");
			kingdom.setOpen(true);
			var activityBefore = row(comp, "home-activity");
			var tipBefore = row(comp, "home-tip");
			tipBefore.setOpen(true);
			int readsBefore = activityReads.get();
			boolean published = true;
			for (int revision = 2; revision <= 25; revision++)
				published &= fixtures.publish(advanced(generation, history(), revision, 90000));
			check(published, "All 24 same-account readings publish while Home is open");
			flushEdt();
			check(activityReads.get() == readsBefore && kingdom.getToolTipText().contains("120,000"),
				"Live snapshot bursts do not re-read or rebuild the open dashboard");
			click(row(comp, "home-goal"));
			check(RouteId.FILES.id().equals(comp.navigator().current()), "Goal opens Feral Files");
			check(fixtures.publish(advanced(generation, history(), 26, 95000)), "Same-account reading publishes while Feral Files is open");
			flushEdt();
			check(RouteId.FILES.id().equals(comp.navigator().current()) && activityReads.get() == readsBefore,
				"An inactive dashboard does no refresh work");
			comp.shell().goBack();
			check(activityReads.get() == readsBefore + 1 && row(comp, "home-maintenance") == kingdom && kingdom.open()
				&& kingdom.getToolTipText().contains("95,000") && kingdom.getAccessibleContext().getAccessibleDescription().contains("95,000"),
				"Returning to Home reads the latest upkeep once and updates the expanded row in place");
			check(row(comp, "home-activity") == activityBefore && row(comp, "home-tip") == tipBefore && tipBefore.open(),
				"Reopening Home preserves unchanged controls");
			if (window != null) {
				comp.shell().setVisible(false);
				check(fixtures.publish(advanced(generation, history(), 27, 96000)), "Account data publishes with the sidebar hidden");
				flushEdt();
				check(activityReads.get() == readsBefore + 1, "Closing the sidebar leaves the dashboard idle");
				comp.shell().setVisible(true);
				flushEdt();
				check(activityReads.get() == readsBefore + 2 && kingdom.getToolTipText().contains("96,000"),
					"Reopening the sidebar while Home is selected refreshes it exactly once");
			}
			click(row(comp, "home-activity"));
			check(RouteId.ACTIVITY.id().equals(comp.navigator().current()), "Activity opens its native route");
			comp.shell().goBack();

			generation = fixtures.bind();
			List<ObjectiveProgress> authored = authoredGoals(generation);
			ObjectiveProgress treasure = authored.get(0);
			goals.set(List.of(ObjectiveEvaluator.evaluate(open, ObjectiveLedger.EMPTY, signedIn, null), treasure));
			check(fixtures.publish(advanced(generation, history())), "Home rebinds over an authored goal");
			check(row(comp, "home-goal").subtitle().equals("68 / 100") && treasure.objective.title.equals("Sunken treasure"),
				"Home displays the relevant authored goal's verified progress ahead of unrelated objectives");
			click(row(comp, "home-goal"));
			check(treasure.objective.id.equals(comp.navigator().currentRequest().paramId()), "Home opens the exact authored goal");
			comp.shell().goBack();
			ObjectiveProgress accomplishment = authored.get(1);
			var previousWin = HomeHighlights.win(List.of(), history(), TestFixtures.registry(), NOW);
			check(previousWin.id.equals(HomeHighlights.win(List.of(accomplishment), history(), TestFixtures.registry(), NOW).id),
				"An authored goal does not displace an existing verified session win automatically");
			check(HomeHighlights.win(List.of(accomplishment), List.of(), TestFixtures.registry(), NOW).id.equals(accomplishment.objective.id),
				"A verified authored completion is eligible for the weekly spotlight");

			generation = fixtures.bind();
			check(fixtures.publish(FixtureSnapshot.builder(AccountScope.of("live-bbbbbbbbbbbb", generation))
				.generation(generation).revision(1).build()), "Another account binds");
			check(find(comp.shell(), "home-goal") == null && find(comp.shell(), "home-win-link") == null
				&& "Waiting for activity evidence".equals(row(comp, "home-activity").subtitle()),
				"Account switching hides the previous account's goal, win and activity");
			generation = fixtures.bind();
			String banker = "live-cccccccccccc";
			var bankScope = AccountScope.of(banker, generation);
			var liveBank = com.feralenterprises.raccoon.playtest.r02.host.LiveObservation.builder(banker, NOW)
				.banking(true).build();
			check(fixtures.publish(com.feralenterprises.raccoon.playtest.r02.host.LiveSnapshots.build(
				liveBank, bankScope, generation, 1)), "Open bank interface mounts a live scope");
			check("Banking".equals(row(comp, "home-activity").subtitle()), "Home shows Banking without an activity feed");

			comp.navigator().navigate(RouteRequest.of(RouteId.FILES.id(), RouteRequest.Param.OBJECTIVE, "previous-goal"));
			JComponent previousFiles = comp.shell().currentHost().content();
			comp.accountUnavailable(StateNotice.Presence.RECONNECTING, generation + 1);
			check(RouteId.FILES.id().equals(comp.navigator().current()) && comp.navigator().currentRequest().paramId() == null
				&& !comp.navigator().canGoBack() && comp.shell().currentHost().content() instanceof StateNotice,
				"Loading retains the destination while withdrawing account content and route payloads");
			comp.accountUnavailable(StateNotice.Presence.WAITING, generation + 2);
			generation = fixtures.bind();
			check(fixtures.publish(FixtureSnapshot.builder(AccountScope.of(banker, generation))
				.generation(generation).revision(1).build())
				&& RouteId.FILES.id().equals(comp.navigator().current())
				&& comp.shell().currentHost().content() != previousFiles
				&& comp.shell().currentHost().content() instanceof JLabel,
				"The same account resumes the selected page with newly scoped content");

			comp.accountUnavailable(StateNotice.Presence.RECONNECTING, generation + 1);
			generation = fixtures.bind();
			check(fixtures.publish(FixtureSnapshot.builder(AccountScope.of(ACCOUNT, generation))
				.generation(generation).revision(1).build())
				&& RouteId.HOME.id().equals(comp.navigator().current()) && !comp.navigator().canGoBack(),
				"A different account still starts at Home with empty history");

			generation = fixtures.bind();
			check(fixtures.publish(TestFixtures.signedOut(generation, 1)), "Logout publishes a new scope");
			check(find(comp.shell(), "home-activity") == null && find(comp.shell(), "home-sign-in") != null,
				"Logout restores the reference-only page");
		} finally {
			comp.dispose();
			if (window != null) window.dispose();
		}
	}

	private static List<ObjectiveProgress> authoredGoals(int generation) {
		AccountScope scope = AccountScope.of(ACCOUNT, generation);
		Instant created = NOW.minusSeconds(90);
		AtomicReference<FixtureSnapshot> snapshot = new AtomicReference<>(goalSnapshot(scope, 1, 0, created));
		AtomicReference<Instant> clock = new AtomicReference<>(created);
		ObjectiveService svc = new ObjectiveService(null, snapshot::get, ActivityFeed.NONE, clock::get, (event, detail) -> { });
		try {
			Map<String, String> params = Map.of("metric", "RAEUN_TREASURE", "scope", "PERSISTENT", "target", "100");
			check(svc.create(scope, ObjectiveTemplates.PERSONAL, params), "Can create a goal through the native service");
			clock.set(NOW.minusSeconds(60));
			snapshot.set(goalSnapshot(scope, 2, 68, clock.get()));
			ObjectiveProgress active = svc.board().entries.get(0);
			clock.set(NOW.minusSeconds(1));
			snapshot.set(goalSnapshot(scope, 3, 107, clock.get()));
			ObjectiveProgress complete = svc.board().entries.get(0);
			return List.of(active, complete);
		} finally {
			svc.close();
		}
	}

	private static FixtureSnapshot goalSnapshot(AccountScope scope, int revision, long treasure, Instant at) {
		ArchiveRecord login = new ArchiveRecord("home-goal-login", null, null, "Login session", ArchiveRecord.Kind.PROGRESS,
			NOW.minusSeconds(100), Evidence.unavailable(), Evidence.unavailable(), Evidence.unavailable(), Evidence.unavailable(),
			"Kills", Evidence.unavailable(), Evidence.unavailable(), Evidence.unavailable(), null)
			.withGoalCounters(new ArchiveRecord.GoalCounters(4, treasure, true, at));
		return FixtureSnapshot.builder(scope).revision(revision).currentLogin(login).build();
	}

	private static void flushEdt() {
		SecondaryLoop loop = Toolkit.getDefaultToolkit().getSystemEventQueue().createSecondaryLoop();
		SwingUtilities.invokeLater(loop::exit);
		if (!loop.enter()) throw new AssertionError("Unable to drain pending Swing refresh");
	}

	private static FixtureSnapshot advanced(int generation, List<ArchiveRecord> history) {
		return advanced(generation, history, 1, 120000);
	}

	private static FixtureSnapshot advanced(int generation, List<ArchiveRecord> history, int revision, long coffer) {
		Instant expiry = NOW.plus(Duration.ofHours(2));
		AccountMaintenance maintenance = new AccountMaintenance(Map.of(
			Benefit.BATTLESTAVES, new Claim(AccountMaintenance.Confidence.VERIFIED, AccountMaintenance.Status.AVAILABLE,
				NOW, expiry, null, "Synthetic Zaff observation."),
			Benefit.FLAX, new Claim(AccountMaintenance.Confidence.MANUALLY_CONFIRMED, AccountMaintenance.Status.CLAIMED,
				NOW, expiry, expiry, "Synthetic player confirmation."),
			Benefit.TEARS_OF_GUTHIX, new Claim(AccountMaintenance.Confidence.ESTIMATED, AccountMaintenance.Status.COOLDOWN,
				NOW, expiry, expiry, "Synthetic last-play estimate.")),
			Evidence.quantity(coffer, NOW, "Synthetic"), Evidence.count(88, NOW, "Synthetic"), Evidence.verified(true, NOW, "Synthetic"));
		Evidence<QuestState> complete = Evidence.verified(QuestState.COMPLETE, NOW, "Synthetic");
		return FixtureSnapshot.builder(AccountScope.of(ACCOUNT, generation)).generation(generation).revision(revision)
			.quest("Throne of Miscellania", complete).quest("Tears of Guthix", complete)
			.diary("Varrock Easy", complete).diary("Kandarin Hard", complete)
			.diary("Wilderness Easy", Evidence.verified(QuestState.NOT_STARTED, NOW, "Synthetic"))
			.officialKc("vorkath", Evidence.count(68, NOW, "Synthetic"))
			.archive(Evidence.verified(true, NOW, "Synthetic"), history).maintenance(maintenance).build();
	}

	private static Objective objective(String id, String title, long target) {
		Instant created = NOW.minus(Duration.ofDays(4));
		return new Objective(id, "synthetic", title, created, Objective.State.ACTIVE, created,
			List.of(Objective.Requirement.count("vorkath", "Vorkath kills", target)), Set.of(), Map.of());
	}

	private static ObjectiveProgress completed(FixtureSnapshot snapshot) {
		Instant at = NOW.minus(Duration.ofDays(2));
		Objective goal = objective("obj-0011223344556677", "Reach 50 Vorkath kills", 50).withState(Objective.State.COMPLETED, at);
		return ObjectiveEvaluator.evaluate(goal, new ObjectiveLedger(Map.of(), List.of(),
			new ObjectiveLedger.Completion(at, "Synthetic verified KC")), snapshot, null);
	}

	private static List<ArchiveRecord> history() {
		var fast = ArchiveRecord.CourseTiming.Style.FAST;
		return List.of(course("recent-1", 0, 3, 90000, fast), course("recent-2", 1, 3, 90000, fast),
			course("earlier-1", 8, 3, 112500, fast), course("earlier-2", 10, 3, 112500, fast));
	}

	private static ArchiveRecord course(String id, int days, int laps, long millis, ArchiveRecord.CourseTiming.Style style) {
		Instant start = NOW.minus(Duration.ofDays(days)).minusSeconds(1);
		return new ArchiveRecord(id, RAEUN, null, "Prison of Ræun", ArchiveRecord.Kind.SKILLING, start,
			Evidence.unavailable(), Evidence.unavailable(), Evidence.count(laps, start, "Synthetic"),
			Evidence.unavailable(), "Laps", Evidence.unavailable(), Evidence.unavailable(), Evidence.unavailable(),
			null, Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), List.of(), new ArchiveRecord.CourseTiming(style, laps, millis));
	}

	private static void size(R02Composition comp, int width) {
		comp.shell().bindSidebarWidth(Integer.toString(width), saved -> true);
		comp.shell().setSize(width, 680);
		layout(comp.shell());
		layout(comp.shell());
		check(comp.shell().columnX() == 38, "Icon rail remains 38 px");
	}

	private static void layout(Container c) {
		c.doLayout();
		for (Component child : c.getComponents()) if (child instanceof Container) layout((Container) child);
	}

	private static JComponent find(Component c, String id) {
		if (id.equals(c.getName()) && c instanceof JComponent) return (JComponent) c;
		if (c instanceof Container) for (Component child : ((Container) c).getComponents()) {
			JComponent found = find(child, id);
			if (found != null) return found;
		}
		return null;
	}

	private static AdventureUi.Row row(R02Composition comp, String id) {
		return (AdventureUi.Row) find(comp.shell(), id);
	}

	private static void click(JComponent row) {
		row.dispatchEvent(new MouseEvent(row, MouseEvent.MOUSE_CLICKED, 0, 0, 5, 5, 1, false));
	}

	private static void shot(R02Composition comp, Path dir, String name) {
		if (dir == null) return;
		BufferedImage image = new BufferedImage(comp.shell().getWidth(), comp.shell().getHeight(), BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		try {
			comp.shell().printAll(g);
			ImageIO.write(image, "png", dir.resolve(name).toFile());
		} catch (IOException e) {
			throw new AssertionError(e);
		} finally {
			g.dispose();
		}
	}

	private static void check(boolean condition, String description) {
		if (!condition) throw new AssertionError(description);
		checks++;
	}
}
