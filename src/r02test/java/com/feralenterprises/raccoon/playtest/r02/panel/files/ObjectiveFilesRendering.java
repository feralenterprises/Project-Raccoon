package com.feralenterprises.raccoon.playtest.r02.panel.files;

import com.feralenterprises.raccoon.playtest.r02.assembly.R02Composition;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.ArchiveRecord;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures;
import com.feralenterprises.raccoon.playtest.r02.objective.Objective;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveService;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveTemplates;
import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed;
import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed.Course;
import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed.View;
import com.feralenterprises.raccoon.playtest.r02.shared.Lane;
import com.feralenterprises.raccoon.playtest.r02.shared.R02Assets;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteRegistration;
import com.feralenterprises.raccoon.ui.asset.ArtKey;
import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.asset.NativeSprite;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import com.feralenterprises.raccoon.ui.theme.TextScale;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import com.feralenterprises.raccoon.ui.shell.RouteRequest;
import java.awt.Component;
import java.awt.image.BufferedImage;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;

/**
 * OBJ-001 public rendering regression (part of {@code check}; no private inputs): the real Feral Files page in the real
 * R02 composition over the labelled synthetic evidence account of {@link ObjectiveNativeEvidence}, with no artwork
 * (the approved art is private). Audits the Objectives list, the Agility detail (live session shown whole, counted
 * sessions, the session note), the same detail while paused, the Graceful detail and the completed list at 225/263/280
 * px for every text scale, regular and bold. Current Activity's card needs the private frozen package and stays in the
 * owner-run {@code objectiveNativeEvidence}. Synthetic rendering is not native acceptance.
 */
public final class ObjectiveFilesRendering {
	private static final int[] WIDTHS = {225, 263, 280};
	private static int checks, failures;

	public static void main(String[] args) throws Exception {
		try { SwingUtilities.invokeAndWait(ObjectiveFilesRendering::run); }
		catch (Throwable t) {
			System.out.println("FAIL unexpected " + t);
			t.printStackTrace(System.out);
			System.exit(1);
		}
		System.out.println("OBJ-001 Feral Files rendering: " + (checks - failures) + "/" + checks + " checks passed");
		System.exit(failures > 0 ? 1 : 0);
	}

	private static void run() {
		java.util.Set<Integer> requestedItemIcons = new java.util.HashSet<>();
		UiContext ui = new UiContext(new DefaultFontSource(), new AssetProvider() {
			public BufferedImage art(ArtKey key) { return null; }
			public BufferedImage nativeSprite(NativeSprite sprite, Runnable onLoaded) { return null; }
			public BufferedImage item(int itemId, int quantity, Runnable onLoaded) { return null; }
			@Override public BufferedImage itemIcon(int itemId, int quantity, Runnable onLoaded) {
				requestedItemIcons.add(itemId);
				return null;
			}
			public String provenance() { return "OBJ-001 public rendering"; }
		});
		FixtureDispatcher fixtures = new FixtureDispatcher(TestFixtures.registry(), TestFixtures.clock());
		List<RouteRegistration> pages = List.of(
			new RouteRegistration(RouteId.FILES, Lane.ADVENTURE.name(), c -> new FilesPanel(c, new FilesModel.Presentation(Map.of()), null, null)),
			new RouteRegistration(RouteId.CHRONICLE, Lane.COMBAT.name(), c -> new JLabel("Chronicle")));
		R02Composition comp = new R02Composition(ui, fixtures, R02Assets.none(), pages);
		ObjectiveNativeEvidence.Feed feed = new ObjectiveNativeEvidence.Feed();
		comp.setActivityFeed(feed);
		Instant t0 = ObjectiveNativeEvidence.T0;
		AtomicReference<Instant> clock = new AtomicReference<>(t0.minusSeconds(3600));
		ObjectiveService svc = new ObjectiveService(null, fixtures::current, feed, clock::get, (e, d) -> { });
		comp.setObjectives(svc);
		int gen = fixtures.bind();
		comp.start(ObjectiveNativeEvidence.snapshot(gen, 1, false, List.of(), 1_937_740L - 35_100 - 5_205));
		AccountScope scope = fixtures.current().scope();
		check("create the three pilot objectives", svc.create(scope, ObjectiveTemplates.GRACEFUL, Map.of())
			&& svc.create(scope, ObjectiveTemplates.FREMENNIK, Map.of()) && svc.create(scope, ObjectiveTemplates.SKILL_LEVEL, Map.of("skill", "agility", "level", "81")));
		clock.set(t0.plusSeconds(7200));
		List<ArchiveRecord> archive = List.of(ObjectiveNativeEvidence.raeun("prison_of_raeun-1-0e0e0001", t0.minusSeconds(1800), 6, 900, 14_040, 4),
			ObjectiveNativeEvidence.raeun("prison_of_raeun-2-0e0e0002", t0.minusSeconds(600), 9, 1300, 21_060, 5));
		fixtures.publish(ObjectiveNativeEvidence.snapshot(gen, 2, false, archive));
		List<Course.Lap> laps = List.of(new Course.Lap(1, 121_200, 2_340, 31, 202, 15, 1), new Course.Lap(2, 118_600, 2_340, 30, 198, 14, 1));
		feed.view = new View(ObjectiveNativeEvidence.ACCOUNT, "Prison of Ræun", "Active", true, List.of(new ActivityFeed.Row("Active time", "4m 12s", "", 0, false)),
			List.of("Per hour of active course time"), 11849, "prison_of_raeun",
			new Course(2, 0, 70, 2, 9, 0, 118_600, 239_800, 2, 420, 29, 300, 525, 20, 0, true, laps, List.of(), 2));
		feed.listener.run();
		String graceful = svc.book().objectives.get(0).id, agility = svc.book().objectives.get(2).id;

		var agilityProgress = svc.board().entries.stream().filter(p -> p.objective.id.equals(agility)).findFirst().orElseThrow();
		var agilityXp = agilityProgress.lines.get(0);
		check("level meter uses absolute XP shown in the objective headline", agilityXp.have != null && agilityXp.need != null
			&& Math.abs(FilesPanel.visibleObjectiveFraction(agilityProgress) - agilityXp.have / (double) agilityXp.need) < 0.00001);
		ObjectiveNativeEvidence.size(comp, 263);
		comp.navigator().navigate("files");
		ObjectiveNativeEvidence.size(comp, 263);
		FilesPanel filesPage = (FilesPanel) ObjectiveNativeEvidence.page(comp);
		check("Ræun resolves the bundled Rogue without private pictures", filesPage.activityIcon(ObjectiveTemplates.RAEUN) != null);
		var footer = comp.shell().footnote();
		var container = footer.getParent();
		check("one pinned footer outside the scrolling Feral Files route", container != null
			&& container.getLayout() instanceof java.awt.BorderLayout
			&& java.awt.BorderLayout.SOUTH.equals(((java.awt.BorderLayout) container.getLayout()).getConstraints(footer))
			&& !SwingUtilities.isDescendingFrom(footer, comp.shell().scrollPane())
			&& footer.getY() + footer.getHeight() == container.getHeight() - container.getInsets().bottom
			&& ObjectiveNativeEvidence.named(comp.shell(), "files-footer") == null);

		// Content: the live course is labelled whole; credited archive is "Counted sessions"; the note explains both.
		ObjectiveNativeEvidence.size(comp, 263);
		comp.navigator().navigate(RouteRequest.of("files", RouteRequest.Param.OBJECTIVE, agility));
		ObjectiveNativeEvidence.size(comp, 263);
		check("typed objective navigation opens the exact Feral Files detail",
			ObjectiveNativeEvidence.page(comp) instanceof FilesPanel && ((FilesPanel) ObjectiveNativeEvidence.page(comp)).hasLocalBack());
		check("agility detail: live session labelled whole", ObjectiveNativeEvidence.named(comp.shell(), "files-line-activity-session-whole-") != null);
		check("agility detail: credited archive labelled counted sessions", ObjectiveNativeEvidence.named(comp.shell(), "files-line-counted-sessions") != null);
		back(comp);

		Map<String, Runnable> states = new LinkedHashMap<>();
		states.put("objectives", () -> { comp.navigator().navigate("files"); ObjectiveNativeEvidence.click(comp, "files-mode-objectives"); });
		states.put("agility", () -> { states.get("objectives").run(); ObjectiveNativeEvidence.open(comp, "files-objective-" + agility); });
		states.put("graceful", () -> { states.get("objectives").run(); ObjectiveNativeEvidence.open(comp, "files-objective-" + graceful); });
		states.put("agility-paused", () -> {
			if (svc.book().find(agility).state != Objective.State.PAUSED) svc.setState(fixtures.current().scope(), agility, Objective.State.PAUSED);
			states.get("agility").run();
		});
		states.put("completed", () -> {
			fixtures.publish(ObjectiveNativeEvidence.snapshot(gen, 3, true, archive));
			states.get("objectives").run();
		});
		int audited = 0;
		List<String> issues = new ArrayList<>();
		boolean pausedLabelSeen = false;
		for (Map.Entry<String, Runnable> s : states.entrySet()) {
			for (boolean bold : new boolean[] {false, true}) for (TextScale scale : TextScale.values()) for (int w : WIDTHS) {
				ui.setTypography(scale, bold);
				ObjectiveNativeEvidence.size(comp, w);
				s.getValue().run();
				ObjectiveNativeEvidence.size(comp, w);
				Component page = ObjectiveNativeEvidence.page(comp);
				List<String> found = new ArrayList<>();
				if (page == null) found.add("no page");
				else ObjectiveNativeEvidence.audit((java.awt.Container) page, found);
				if (s.getKey().equals("agility-paused") && ObjectiveNativeEvidence.named(comp.shell(), "files-line-activity-session-not-counted-") != null)
					pausedLabelSeen = true;
				audited++;
				if (!found.isEmpty()) issues.add(s.getKey() + " @" + w + " " + scale + (bold ? " bold" : "") + ": " + found);
				back(comp);
			}
		}
		ui.setTypography(TextScale.DEFAULT, false);
		check("Graceful progress requests all six exact native item sprites",
			requestedItemIcons.containsAll(List.of(11850, 11852, 11854, 11856, 11858, 11860)));
		check("paused agility detail marks the live session not counted", pausedLabelSeen);
		check("layout audit " + (audited - issues.size()) + "/" + audited + " (5 Feral Files states x 225/263/280 px x " + TextScale.values().length
			+ " scales x regular/bold)" + (issues.isEmpty() ? "" : " " + issues.subList(0, Math.min(3, issues.size()))), issues.isEmpty() && audited == 5 * 3 * 2 * TextScale.values().length);
		check("the evidence account's objectives complete independently", svc.book().objectives.get(0).state == Objective.State.COMPLETED);
	}

	private static void back(R02Composition comp) {
		Component page = ObjectiveNativeEvidence.page(comp);
		if (page instanceof FilesPanel && ((FilesPanel) page).hasLocalBack()) ((FilesPanel) page).localBack();
	}

	private static void check(String name, boolean ok) {
		checks++;
		if (!ok) failures++;
		System.out.println((ok ? "  PASS " : "  FAIL ") + name);
	}
}
