package com.feralenterprises.raccoon.playtest.r02.panel.files;

import com.feralenterprises.raccoon.playtest.r02.assembly.FrozenPackageAssets;
import com.feralenterprises.raccoon.playtest.r02.assembly.R02Composition;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.ArchiveRecord;
import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.SkillObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveService;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveTemplates;
import com.feralenterprises.raccoon.playtest.r02.objective.PersonalGoal;
import com.feralenterprises.raccoon.ui.shell.RouteRequest;
import com.feralenterprises.raccoon.playtest.r02.panel.home.AdventurePanels;
import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed;
import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed.Course;
import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed.View;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteRegistration;
import com.feralenterprises.raccoon.ui.asset.ArtKey;
import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.asset.NativeSprite;
import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import com.feralenterprises.raccoon.ui.theme.TextScale;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;
import javax.swing.AbstractButton;
import javax.swing.SwingUtilities;

/**
 * OBJ-001 native presentation evidence for owner review (owner-run, private inputs; not part of {@code check}). Mounts
 * the real R02 composition with the real Adventure lane pages (Feral Files, Current Activity) over a synthetic live
 * account: a labelled evidence fixture, never shipped and never a claim about the owner's account. Renders the
 * Objectives tab, two objective details and Current Activity's Objectives card at 225/263/280 px and every text scale,
 * and audits clipping and overflow. Args: Lane Inputs ZIP, extracted {@code Project-Raccoon-R02/}, evidence directory.
 */
public final class ObjectiveNativeEvidence {
	private static final int[] WIDTHS = {225, 263, 280};
	static final Instant T0 = Instant.parse("2026-12-05T15:00:00Z");
	static final String ACCOUNT = "live-0e0e0e0e0e0e", LIVE = "Live game client";

	public static void main(String[] args) throws Exception {
		Path zip = Paths.get(args[0]), frozen = Paths.get(args[1]), out = Paths.get(args[2]);
		Files.createDirectories(out);
		List<RouteRegistration> pages = AdventurePanels.registrations(zip, frozen);
		FrozenPackageAssets assets = new FrozenPackageAssets(frozen);
		List<String> report = new ArrayList<>();
		int[] failures = {0};
		SwingUtilities.invokeAndWait(() -> {
			try { run(pages, assets, out, report, failures); } catch (Exception e) { throw new RuntimeException(e); }
		});
		Files.write(out.resolve("report.txt"), report);
		report.forEach(System.out::println);
		if (failures[0] > 0) System.exit(1);
	}

	static final class Feed implements ActivityFeed {
		View view;
		Runnable listener = () -> { };
		@Override public View view() { return view; }
		@Override public Runnable onChange(Runnable l) { listener = l; return () -> listener = () -> { }; }
	}

	static Map<Integer, Long> items(int... idQty) {
		Map<Integer, Long> m = new LinkedHashMap<>();
		for (int i = 0; i < idQty.length; i += 2) m.put(idQty[i], (long) idQty[i + 1]);
		return m;
	}

	static ArchiveRecord raeun(String id, Instant started, int laps, long active, long xp, long treasure) {
		String src = "Ræun activity session";
		return new ArchiveRecord(id, "prison_of_raeun", null, "Prison of Ræun", ArchiveRecord.Kind.SKILLING, started,
			Evidence.verified(Duration.ofSeconds(active), started, src), Evidence.unavailable(), Evidence.count(laps, started, src),
			Evidence.unavailable(), "Laps", Evidence.verified(xp, started, src),
			treasure > 0 ? Evidence.verified(Map.of(35033, treasure), started, "Ræun reward chest") : Evidence.unavailable(),
			Evidence.unavailable(), "", Map.of("Agility", xp), Map.of(), Map.of(), Map.of(), Map.of(), Map.of());
	}

	static FixtureSnapshot snapshot(int gen, long rev, boolean fullSet, List<ArchiveRecord> archive) {
		return snapshot(gen, rev, fullSet, archive, 1_937_740L);
	}

	static FixtureSnapshot snapshot(int gen, long rev, boolean fullSet, List<ArchiveRecord> archive, long agilityXp) {
		return snapshot(gen, rev, fullSet, archive, agilityXp, null);
	}

	static FixtureSnapshot snapshot(int gen, long rev, boolean fullSet, List<ArchiveRecord> archive, long agilityXp, ArchiveRecord login) {
		AccountScope live = AccountScope.of(ACCOUNT, 1);
		Map<Integer, Long> bank = fullSet ? items(11850, 1, 11852, 1, 11854, 1, 11856, 1, 11858, 1, 11849, 140, 35033, 14, 35027, 1)
			: items(11850, 1, 11854, 1, 11856, 1, 11849, 140, 35033, 14, 35027, 1);
		return FixtureSnapshot.builder(live).generation(gen).revision(rev).currentLogin(login)
			.container(new ContainerObservation(Container.BANK, ContainerState.HISTORICAL, T0, "Live game client (bank, when last opened)", bank))
			.container(new ContainerObservation(Container.INVENTORY, ContainerState.CURRENT, T0.plusSeconds(60), LIVE, items(1523, 1)))
			.container(new ContainerObservation(Container.EQUIPMENT, ContainerState.CURRENT, T0.plusSeconds(60), LIVE,
				fullSet ? items(11861, 1, 35044, 1) : items(35044, 1)))
			.skill("agility", new SkillObservation(Evidence.verified(ObjectiveTemplates.levelForXp(agilityXp), T0, LIVE), Evidence.verified(agilityXp, T0, LIVE)))
			.archive(Evidence.verified(true, T0, "archive"), archive).build();
	}

	private static void run(List<RouteRegistration> pages, FrozenPackageAssets assets, Path out, List<String> report, int[] failures) throws Exception {
		UiContext ui = new UiContext(new DefaultFontSource(), new AssetProvider() {
			public BufferedImage art(ArtKey key) {
				String f = key.candidateFile();
				return f.matches("(PR|SIG)-\\d+_.*") ? assets.art(f.substring(0, f.indexOf('_'))) : null;
			}
			public BufferedImage nativeSprite(NativeSprite sprite, Runnable onLoaded) { return null; }
			public BufferedImage item(int itemId, int quantity, Runnable onLoaded) { return null; }
			public String provenance() { return "OBJ-001 native evidence"; }
		});
		FixtureDispatcher fixtures = new FixtureDispatcher(TestFixtures.registry(), TestFixtures.clock());
		R02Composition comp = new R02Composition(ui, fixtures, assets, pages);
		Feed feed = new Feed();
		comp.setActivityFeed(feed);
		AtomicReference<Instant> clock = new AtomicReference<>(T0.minusSeconds(3600));
		ObjectiveService svc = new ObjectiveService(null, fixtures::current, feed, clock::get, (e, d) -> report.add("receipt " + e + " " + d));
		comp.setObjectives(svc);
		int gen = fixtures.bind();
		// Created before the two archived sessions and this one: 35,100 + 5,205 XP observed since.
		comp.start(snapshot(gen, 1, false, List.of(), 1_937_740L - 35_100 - 5_205, goalLogin(0, clock.get())));
		AccountScope scope = fixtures.current().scope();
		check(report, failures, "create graceful", svc.create(scope, ObjectiveTemplates.GRACEFUL, Map.of()));
		check(report, failures, "create fremennik", svc.create(scope, ObjectiveTemplates.FREMENNIK, Map.of()));
		check(report, failures, "create agility 81", svc.create(scope, ObjectiveTemplates.SKILL_LEVEL, Map.of("skill", "agility", "level", "81")));
		check(report, failures, "create scoped treasure goal", svc.create(scope, ObjectiveTemplates.PERSONAL, Map.of(
			"metric", PersonalGoal.Metric.RAEUN_TREASURE.name(), "scope", PersonalGoal.Scope.PERSISTENT.name(), "target", "100")));
		String treasure = svc.book().objectives.get(3).id;
		clock.set(T0.plusSeconds(7200));
		List<ArchiveRecord> archive = List.of(raeun("prison_of_raeun-1-0e0e0001", T0.minusSeconds(1800), 6, 900, 14_040, 4),
			raeun("prison_of_raeun-2-0e0e0002", T0.minusSeconds(600), 9, 1300, 21_060, 5));
		fixtures.publish(snapshot(gen, 2, false, archive, 1_937_740L, goalLogin(68, clock.get())));
		svc.sync();
		check(report, failures, "verified synthetic treasure 68/100", svc.book().find(treasure).goal.progress == 68);
		List<Course.Lap> laps = List.of(new Course.Lap(1, 121_200, 2_340, 31, 202, 15, 1), new Course.Lap(2, 118_600, 2_340, 30, 198, 14, 1));
		feed.view = new View(ACCOUNT, "Prison of Ræun", "Active", true, List.of(new ActivityFeed.Row("Active time", "4m 12s", "", 0, false)),
			List.of("Per hour of active course time"), 11849, "prison_of_raeun",
			new Course(2, 0, 70, 2, 9, 0, 118_600, 239_800, 2, 420, 29, 300, 525, 20, 0, true, laps, List.of(), 2));
		feed.listener.run();
		String graceful = svc.book().objectives.get(0).id, agility = svc.book().objectives.get(2).id;

		size(comp, 263);
		comp.navigator().navigate("activity");
		click(comp, "activity-goal-link-" + treasure);
		check(report, failures, "Current Activity shortcut opens the goal in Feral Files", named(comp.shell(), "files-goal-edit") != null);

		Map<String, Runnable> states = new LinkedHashMap<>();
		states.put("files-objectives", () -> { comp.navigator().navigate("files"); click(comp, "files-mode-objectives"); });
		states.put("files-graceful", () -> { comp.navigator().navigate("files"); click(comp, "files-mode-objectives"); open(comp, "files-objective-" + graceful); });
		states.put("files-agility", () -> { comp.navigator().navigate("files"); click(comp, "files-mode-objectives"); open(comp, "files-objective-" + agility); });
		states.put("goals001-feral-files", () -> {
			comp.navigator().navigate("activity");
			comp.navigator().navigate(RouteRequest.of("files", RouteRequest.Param.OBJECTIVE, treasure));
			check(report, failures, "personal goal detail route", named(comp.shell(), "files-goal-edit") != null);
		});
		states.put("goals001-current-activity", () -> {
			comp.navigator().navigate("activity");
			check(report, failures, "Current Activity personal goal link", named(comp.shell(), "activity-goal-link-" + treasure) != null);
		});
		states.put("files-completed", () -> {
			fixtures.publish(snapshot(gen, 3, true, archive));
			comp.navigator().navigate("files");
			click(comp, "files-mode-objectives");
		});
		for (Map.Entry<String, Runnable> s : states.entrySet()) {
			for (int w : WIDTHS) {
				for (TextScale scale : TextScale.values()) {
					ui.setTextScale(scale);
					size(comp, w);
					s.getValue().run();
					size(comp, w);
					List<String> issues = new ArrayList<>();
					Component page = page(comp);
					if (page == null) issues.add("no page");
					else audit((java.awt.Container) page, issues);
					String line = s.getKey() + " @" + w + "px " + scale + ": " + (issues.isEmpty() ? "PASS" : "FAIL " + issues);
					if (!issues.isEmpty()) failures[0]++;
					report.add(line);
					if (scale == TextScale.DEFAULT || scale == TextScale.values()[TextScale.values().length - 1])
						shot(comp, out.resolve(s.getKey() + "-" + w + "-" + scale.name().toLowerCase() + ".png"));
					if (page instanceof FilesPanel && ((FilesPanel) page).hasLocalBack()) ((FilesPanel) page).localBack();
				}
				ui.setTextScale(TextScale.DEFAULT);
			}
		}
		report.add("objectives after completion: " + svc.book().objectives.get(0).state + ", " + svc.book().objectives.get(1).state + ", "
			+ svc.book().objectives.get(2).state);
	}

	private static ArchiveRecord goalLogin(long treasure, Instant at) {
		return new ArchiveRecord("synthetic-goals-login", null, null, "Login session", ArchiveRecord.Kind.PROGRESS,
			T0.minusSeconds(7200), Evidence.unavailable(), Evidence.unavailable(), Evidence.unavailable(),
			Evidence.unavailable(), "Kills", Evidence.unavailable(), Evidence.unavailable(), Evidence.unavailable(), null)
			.withGoalCounters(new ArchiveRecord.GoalCounters(0, treasure, true, at));
	}

	private static void check(List<String> report, int[] failures, String what, boolean ok) {
		report.add((ok ? "ok " : "FAIL ") + what);
		if (!ok) failures[0]++;
	}

	static Component page(R02Composition comp) {
		Component f = named(comp.shell(), "files");
		return f != null && f.isShowing() || f != null && visibleChain(f) ? f : named(comp.shell(), "activity");
	}

	private static boolean visibleChain(Component c) {
		for (Component k = c; k != null; k = k.getParent()) if (!k.isVisible()) return false;
		return true;
	}

	static void click(R02Composition comp, String name) {
		Component c = named(comp.shell(), name);
		if (c instanceof AbstractButton) ((AbstractButton) c).doClick(0);
	}

	static void open(R02Composition comp, String name) {
		Component c = named(comp.shell(), name);
		if (c == null) return;
		MouseEvent e = new MouseEvent(c, MouseEvent.MOUSE_CLICKED, 0, 0, 5, 5, 1, false);
		for (MouseListener l : c.getMouseListeners()) l.mouseClicked(e);
	}

	static void size(R02Composition comp, int width) {
		comp.shell().setSize(width + 43, 2400);
		layoutAll(comp.shell());
		layoutAll(comp.shell());
	}

	private static void layoutAll(java.awt.Container parent) {
		parent.doLayout();
		for (Component child : parent.getComponents()) if (child instanceof java.awt.Container) layoutAll((java.awt.Container) child);
	}

	static Component named(Component c, String name) {
		if (c == null) return null;
		if (name.equals(c.getName()) && visibleChain(c)) return c;
		if (c instanceof java.awt.Container) for (Component k : ((java.awt.Container) c).getComponents()) {
			Component f = named(k, name);
			if (f != null) return f;
		}
		return null;
	}

	static void audit(java.awt.Container c, List<String> issues) {
		for (Component child : c.getComponents()) {
			if (!child.isVisible()) continue;
			if (child.getX() < 0 || child.getX() + child.getWidth() > c.getWidth() + 1) issues.add(child.getName() + " overflows " + c.getName());
			if (child instanceof HeightForWidth && child.getWidth() > 0) {
				HeightForWidth h = (HeightForWidth) child;
				if (child.getHeight() + 1 < h.heightForWidth(child.getWidth())) issues.add(child.getName() + " clipped vertically");
				if (h.minimumContentWidth() > child.getWidth() + 1) issues.add(child.getName() + " narrower than its content");
			}
			if (child instanceof java.awt.Container) audit((java.awt.Container) child, issues);
		}
	}

	static void shot(R02Composition comp, Path file) throws Exception {
		Component page = page(comp);
		int h = page == null ? comp.shell().getHeight() : Math.min(comp.shell().getHeight(), page.getHeight() + 60);
		BufferedImage image = new BufferedImage(comp.shell().getWidth(), Math.max(200, h), BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		try { comp.shell().printAll(g); } finally { g.dispose(); }
		ImageIO.write(image, "png", file.toFile());
	}
}
