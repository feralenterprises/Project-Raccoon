package com.feralenterprises.raccoon.playtest.r02.panel.activity;

import com.feralenterprises.raccoon.playtest.r02.assembly.FrozenPackageAssets;
import com.feralenterprises.raccoon.playtest.r02.assembly.R02Composition;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures;
import com.feralenterprises.raccoon.playtest.r02.panel.home.LaneInputs;
import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed;
import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed.Course;
import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed.View;
import com.feralenterprises.raccoon.playtest.r02.shared.Lane;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteRegistration;
import com.feralenterprises.raccoon.ui.asset.ArtKey;
import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.asset.NativeSprite;
import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import com.feralenterprises.raccoon.ui.theme.TextScale;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;

/**
 * ACT-02 native rendering evidence (owner-run, private inputs; not part of {@code check}). Mounts the real R02
 * composition with a live account and a stand-in feed publishing typed {@link Course} values (evidence fixtures, never
 * shipped), renders every Ræun state at 225/263/280 px and every text scale, and audits clipping and overflow.
 * Args: Lane Inputs ZIP, extracted {@code Project-Raccoon-R02/} (its sibling {@code Raccoon-Activity-Overrides/} is the
 * installed pack, if any), evidence directory.
 */
public final class ActivityRaeunEvidence {
	private static final int[] WIDTHS = {225, 263, 280};

	public static void main(String[] args) throws Exception {
		Path zip = Paths.get(args[0]), frozen = Paths.get(args[1]), out = Paths.get(args[2]);
		Files.createDirectories(out);
		ActivityInputs in = ActivityInputs.load(LaneInputs.open(zip), frozen);
		FrozenPackageAssets assets = new FrozenPackageAssets(frozen);
		List<String> report = new ArrayList<>();
		report.add("overrides pack: " + in.overridesStatus());
		int[] failures = {0};
		SwingUtilities.invokeAndWait(() -> {
			try { run(in, assets, out, report, failures); } catch (Exception e) { throw new RuntimeException(e); }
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
		void set(View v) { view = v; listener.run(); }
	}

	static View view(String account, boolean active, Course c, String... rows) {
		List<ActivityFeed.Row> r = new ArrayList<>();
		for (int i = 0; i + 1 < rows.length; i += 2) r.add(new ActivityFeed.Row(rows[i], rows[i + 1], rows[i + 1].contains("est") ? "" : "", 0, false));
		return new View(account, "Prison of Ræun", active ? "Active" : "Idle", active, r, List.of("Per hour of active course time"), 11849,
			"prison_of_raeun", c);
	}

	private static void run(ActivityInputs in, FrozenPackageAssets assets, Path out, List<String> report, int[] failures) throws Exception {
		UiContext ui = new UiContext(new DefaultFontSource(), new AssetProvider() {
			public BufferedImage art(ArtKey key) {
				String f = key.candidateFile();
				return f.matches("(PR|SIG)-\\d+_.*") ? assets.art(f.substring(0, f.indexOf('_'))) : null;
			}
			public BufferedImage nativeSprite(NativeSprite sprite, Runnable onLoaded) { return null; }
			public BufferedImage item(int itemId, int quantity, Runnable onLoaded) { return null; }
			public String provenance() { return "ACT-02 native evidence"; }
		});
		FixtureDispatcher fixtures = new FixtureDispatcher(TestFixtures.registry(), TestFixtures.clock());
		List<RouteRegistration> pages = new ArrayList<>();
		pages.add(ActivityPanels.registration(in));
		pages.add(new RouteRegistration(RouteId.HOME, Lane.ADVENTURE.name(), c -> new JLabel("Home")));
		R02Composition comp = new R02Composition(ui, fixtures, assets, pages);
		Feed feed = new Feed();
		comp.setActivityFeed(feed);
		AccountScope live = AccountScope.of("live-evidence", 1);
		int gen = fixtures.bind();
		comp.start(FixtureSnapshot.builder(live).generation(gen).revision(1).build());
		comp.navigator().navigate("activity");

		String acct = live.account();
		List<Course.Lap> highLaps = List.of(
			ActivityRaeunTests.lap(1, 124_800, 2_340, 34, 210, 16, 1), ActivityRaeunTests.lap(2, 118_600, 2_340, 31, 200, 14, 1),
			ActivityRaeunTests.lap(3, 121_200, 2_170, 33, 205, 15, 0));
		List<Course.Lap> lowLaps = List.of(ActivityRaeunTests.lap(1, 226_400, 2_960, 9, 378, 352, 1), ActivityRaeunTests.lap(2, 225_100, 2_960, 8, 376, 351, 1));
		List<Course.Lap> mixed = new ArrayList<>(highLaps);
		mixed.add(ActivityRaeunTests.lap(4, 226_000, 2_960, 9, 377, 350, 1));
		Map<String, View> states = new LinkedHashMap<>();
		String[] rows = {"Active time", "10m 24s", "Agility XP", "6,850", "XP/hr", "68,420", "Level", "78 (39%)",
			"XP left", "103,091", "Next level in", "1h 30m", "Lap receipt", "1:58.20 confirmed by game chat"};
		states.put("high", view(acct, true, ActivityRaeunTests.course(3, 0, 615 + 120, 45, 2, 300, true, 12, 525, highLaps, List.of(
			new Course.Stray(3, 63589, "follows a claimed obstacle (possible chained auto-complete)"))), rows));
		states.put("low", view(acct, true, ActivityRaeunTests.course(2, 0, 754 + 200, 703 + 180, 2, 300, true, 4, 828, lowLaps, List.of()), rows));
		states.put("mixed", view(acct, true, ActivityRaeunTests.course(4, 1, 992, 395, 3, 450, false, 0, 0, mixed, List.of()), rows));
		states.put("idle", view(acct, false, ActivityRaeunTests.course(3, 0, 615, 45, 2, 300, false, 0, 0, highLaps, List.of()), rows));
		states.put("no-laps-partial", view(acct, true, ActivityRaeunTests.course(0, 1, 40, 0, 0, 0, true, 3, 285, List.of(), List.of()),
			"Active time", "42s", "Agility XP", "285", "XP/hr", "—", "Level", "78 (36%)"));
		states.put("zero-elapsed", view(acct, true, ActivityRaeunTests.course(0, 0, 0, 0, 0, 0, false, 0, 0, List.of(), List.of()),
			"Active time", "0s", "Agility XP", "0", "XP/hr", "—"));
		states.put("level-cap", view(acct, true, ActivityRaeunTests.course(3, 0, 735, 45, 2, 300, false, 0, 0, highLaps, List.of()),
			"Active time", "10m 24s", "Agility XP", "6,850", "XP/hr", "68,420", "Level", "99", "XP left", "—", "Next level in", "—"));
		states.put("unknown", null);

		for (Map.Entry<String, View> s : states.entrySet()) {
			feed.set(s.getValue());
			for (int w : WIDTHS) {
				for (TextScale scale : TextScale.values()) {
					ui.setTextScale(scale);
					size(comp, w);
					List<String> issues = new ArrayList<>();
					ActivityPanel page = find(comp.shell());
					if (page == null) {
						issues.add("no Activity page");
					} else {
						audit(page, issues);
						if (s.getValue() != null && in.override("prison_of_raeun") == null
								&& in.environment("tidal-cave").scene != null
								&& (!"tidal-cave".equals(page.model().environment) || !"wisps".equals(page.model().ambient)))
							issues.add("verified frozen cave or ambient missing");
						Component toggle = named(page, "activity-details");
						if (toggle instanceof javax.swing.AbstractButton) {
							javax.swing.AbstractButton button = (javax.swing.AbstractButton) toggle;
							button.doClick(0);
							size(comp, w);
							audit(page, issues);
							button.doClick(0);
							size(comp, w);
						}
					}
					if (w == 225 && scale == TextScale.DEFAULT && page != null)
						report.add(s.getKey() + " environment=" + page.model().environment + " coverage=" + page.model().coverage);
					String line = s.getKey() + " @" + w + "px " + scale + ": " + (issues.isEmpty() ? "PASS" : "FAIL " + issues);
					if (!issues.isEmpty()) failures[0]++;
					report.add(line);
					if (scale == TextScale.DEFAULT || s.getKey().equals("high")) shot(comp, out.resolve(s.getKey() + "-" + w + "-" + scale.name().toLowerCase() + ".png"));
				}
				ui.setTextScale(TextScale.DEFAULT);
			}
		}
		// The hero with its ambient effect painted at a fixed phase (the live client animates this on the shared clock).
		feed.set(states.get("high"));
		size(comp, 225);
		ActivityPanel page = find(comp.shell());
		Component hero = named(page, "activity-hero");
		if (hero != null) {
			BufferedImage img = new BufferedImage(hero.getWidth() * 2, hero.getHeight() * 2, BufferedImage.TYPE_INT_RGB);
			Graphics2D g = img.createGraphics();
			g.scale(2, 2);
			hero.printAll(g);
			com.feralenterprises.raccoon.ui.r02.env.Ambient.paint(g, com.feralenterprises.raccoon.ui.r02.env.Environment.Ambient.WISPS,
				new java.awt.geom.Rectangle2D.Double(0, 0, hero.getWidth(), hero.getHeight() - 1), 2.4, in.environment("tidal-cave").glint);
			g.dispose();
			ImageIO.write(img, "png", out.resolve("hero-wisps-2x.png").toFile());
		}
	}

	private static void size(R02Composition comp, int width) {
		comp.shell().setSize(width + 43, 1600);
		layoutAll(comp.shell());
		layoutAll(comp.shell());
	}

	private static void layoutAll(Container parent) {
		parent.doLayout();
		for (Component child : parent.getComponents()) if (child instanceof Container) layoutAll((Container) child);
	}

	private static ActivityPanel find(Component c) {
		if (c instanceof ActivityPanel) return (ActivityPanel) c;
		if (c instanceof Container) for (Component k : ((Container) c).getComponents()) {
			ActivityPanel p = find(k);
			if (p != null) return p;
		}
		return null;
	}

	private static Component named(Component c, String name) {
		if (c == null) return null;
		if (name.equals(c.getName()) && c.isVisible()) return c;
		if (c instanceof Container) for (Component k : ((Container) c).getComponents()) {
			Component f = named(k, name);
			if (f != null) return f;
		}
		return null;
	}

	private static void audit(Container c, List<String> issues) {
		for (Component child : c.getComponents()) {
			if (!child.isVisible()) continue;
			if (child.getX() < 0 || child.getX() + child.getWidth() > c.getWidth() + 1) issues.add(child.getName() + " overflows " + c.getName());
			if (child instanceof HeightForWidth && child.getWidth() > 0) {
				HeightForWidth h = (HeightForWidth) child;
				if (child.getHeight() + 1 < h.heightForWidth(child.getWidth())) issues.add(child.getName() + " clipped vertically");
				if (h.minimumContentWidth() > child.getWidth() + 1) issues.add(child.getName() + " narrower than its content");
			}
			if (child instanceof Container) audit((Container) child, issues);
		}
	}

	private static void shot(R02Composition comp, Path file) throws Exception {
		ActivityPanel page = find(comp.shell());
		int h = page == null ? comp.shell().getHeight() : Math.min(comp.shell().getHeight(), page.getHeight() + 60);
		BufferedImage image = new BufferedImage(comp.shell().getWidth(), Math.max(200, h), BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		try { comp.shell().printAll(g); } finally { g.dispose(); }
		ImageIO.write(image, "png", file.toFile());
	}
}
