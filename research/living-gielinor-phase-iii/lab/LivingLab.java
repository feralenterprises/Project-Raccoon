package com.feralenterprises.raccoon.playtest.r02.panel.activity.living;

import com.feralenterprises.raccoon.playtest.r02.assembly.R02Composition;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.ArchiveRecord;
import com.feralenterprises.raccoon.playtest.r02.fixture.EncounterDef;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureClock;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.ItemDef;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveService;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveTemplates;
import com.feralenterprises.raccoon.playtest.r02.objective.PersonalGoal;
import com.feralenterprises.raccoon.playtest.r02.panel.activity.ActivityPanels;
import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.shared.DropOdds;
import com.feralenterprises.raccoon.playtest.r02.shared.R02Assets;
import com.feralenterprises.raccoon.playtest.r02.shared.R02RailIcons;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteRegistration;
import com.feralenterprises.raccoon.ui.asset.ArtKey;
import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.asset.NativeSprite;
import com.feralenterprises.raccoon.ui.r02.R02Look;
import com.feralenterprises.raccoon.ui.r02.R02Skin;
import com.feralenterprises.raccoon.ui.r02.art.ArtCache;
import com.feralenterprises.raccoon.ui.r02.art.ArtIndex;
import com.feralenterprises.raccoon.ui.r02.env.AmbientClock;
import com.feralenterprises.raccoon.ui.r02.env.EnvironmentCatalog;
import com.feralenterprises.raccoon.ui.r02.env.RouteBackdrops;
import com.feralenterprises.raccoon.ui.r02.type.R02Type;
import com.feralenterprises.raccoon.ui.shell.RaccoonShell;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import com.feralenterprises.raccoon.ui.theme.Skin;
import com.feralenterprises.raccoon.ui.theme.TextScale;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import javax.imageio.ImageIO;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;

/**
 * Operation Living Gielinor Phase III lab (development only; never packaged). Mounts the real R02 composition, shell
 * and Living Current Activity page at 265 logical px with a live scope, then publishes LAB FIXTURE evidence in the
 * exact shapes TPT's producers publish (session-recorder login record, official KC message, Burrow engine views) and
 * drives the real objective service and the real Burrow drop-odds model. No game cache is available here, so every
 * cache-backed image takes its honest fallback. Usage: LivingLab shots|frames OUT_DIR.
 */
public final class LivingLab {
	static final Instant T0 = Instant.parse("2026-12-10T20:00:00Z");
	static final String ACCOUNT = "live-a1b2c3d4e5f6";
	static final AtomicReference<Instant> WALL = new AtomicReference<>(T0);
	static final int ZULRAH_SCALES = 12934, MAGIC_LOGS = 1513, BATTLESTAFF = 1391, DRAGON_BONES = 536, RUNITE_ORE = 451, COCONUT = 5974;
	static final int SHARK = 385, ANTI_VENOM = 12913, PRAYER_POTION = 2434, RANGING_POTION = 2444, ZUL_ANDRA_TELEPORT = 12938;

	/** Genuine assets exported from a local client cache (-Dlab.assets=DIR), or null for the no-client fallback. */
	final LivingLabAssets assets = System.getProperty("lab.assets") == null ? null : new LivingLabAssets(Path.of(System.getProperty("lab.assets")));
	JFrame frame;
	R02Composition comp;
	RaccoonShell shell;
	UiContext ui;
	AmbientClock clock;
	FixtureDispatcher fixtures;
	final Feed feed = new Feed();
	ObjectiveService objectives;
	AccountScope scope;
	long revision;

	/** Stand-in for Burrow's engine feed: publishes typed views on the EDT exactly as BurrowActivityFeed does. */
	static final class Feed implements ActivityFeed {
		View view;
		final List<Runnable> listeners = new ArrayList<>();
		@Override public View view() { return view; }
		@Override public Runnable onChange(Runnable l) { listeners.add(l); return () -> listeners.remove(l); }
		void set(View v) { view = v; new ArrayList<>(listeners).forEach(Runnable::run); }
	}

	static Registry registry() {
		List<EncounterDef> encounters = new ArrayList<>(Arrays.asList(
			new EncounterDef("zulrah", "Zulrah", "Regular", "Hard", "zulrah"),
			new EncounterDef("vorkath", "Vorkath", "Regular", "Elite", "vorkath"),
			new EncounterDef("scurrius", "Scurrius", "Regular", "Easy", "scurrius"),
			new EncounterDef("sarachnis", "Sarachnis", "Regular", "Medium", "sarachnis")));
		return new Registry(List.of(new ItemDef(995, "Coins", true, "Other")), encounters);
	}

	void open(int width, int height) throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			clock = new AmbientClock();
			R02Skin skin = new R02Skin(new ArtCache(ArtIndex.parse("{\"schema\":\"raccoon-art-index/1\",\"entries\":[]}"), name -> null, Runnable::run, 1, true),
				new R02Type(), EnvironmentCatalog.parse("{\"outfitter_by_boss\":{},\"activity_by_state\":{}}"),
				RouteBackdrops.parse("{\"$schema\":\"raccoon-route-backgrounds/1\",\"routes\":{}}"), clock, name -> {
					int[] sp = R02RailIcons.sprite(name);
					return sp == null || assets == null ? null : assets.sprite(sp[0], sp[1]);
				});
			ui = new UiContext(new DefaultFontSource(), new AssetProvider() {
				public BufferedImage art(ArtKey key) { return null; }
				public BufferedImage nativeSprite(NativeSprite sprite, Runnable onLoaded) { return null; }
				public BufferedImage item(int itemId, int quantity, Runnable onLoaded) { return null; }
				public String provenance() { return "LAB: no game client"; }
			});
			ui.setSkin(Skin.THEMED);
			R02Look look = new R02Look(skin, R02RailIcons.byDestination());
			ui.setLook(assets == null ? look : LivingRail.look(look));
			fixtures = new FixtureDispatcher(registry(), new FixtureClock(T0));
			List<RouteRegistration> lanes = new ArrayList<>();
			// lab.living=false: the stock shell with a static page on the activity route (the stock Current Activity page
			// needs the private review inputs, which are not available here), i.e. the shell's own cost.
			if ("false".equals(System.getProperty("lab.living")))
				lanes.add(new RouteRegistration(com.feralenterprises.raccoon.playtest.r02.shared.RouteId.ACTIVITY,
					com.feralenterprises.raccoon.playtest.r02.shared.Lane.ADVENTURE.name(), c -> new javax.swing.JLabel("Current Activity")));
			else lanes.add(ActivityPanels.registration(null, true));
			lanes.add(new RouteRegistration(com.feralenterprises.raccoon.playtest.r02.shared.RouteId.CHRONICLE,
				com.feralenterprises.raccoon.playtest.r02.shared.Lane.COMBAT.name(), c -> new javax.swing.JLabel("Chronicle")));
			LivingLabItems items = assets == null ? null : new LivingLabItems(assets);
			R02Assets labAssets = items == null ? R02Assets.none() : new R02Assets() {
				@Override public BufferedImage art(String artId) { return null; }
				@Override public BufferedImage item(int itemId) { return items.icon(itemId); }
				@Override public BufferedImage skillIcon(String skill) { return null; }
				@Override public BufferedImage portrait(String encounterKey) { return null; }
			};
			comp = new R02Composition(ui, fixtures, labAssets, lanes);
			comp.setActivityFeed(feed);
			if (assets != null) comp.setEncounterArt(assets);
			comp.setCombatAdvisor(new CombatAdvisor() {
				@Override public boolean supports(String encounter, String style) { return false; }
				@Override public void bestInBank(FixtureSnapshot s, String encounter, String style, Consumer<Plan> ready) { }
				@Override public DropOdds dropOdds() { return com.feralenterprises.raccoon.playtest.r02.combat.LabDropOdds.MODEL; }
			});
			LivingActivityPanel.wallClock = WALL::get;
			objectives = new ObjectiveService(null, fixtures::current, feed, WALL::get, (e, d) -> { });
			comp.setObjectives(objectives);
			fixtures.setOnPublication(s -> objectives.sync());
			shell = comp.shell();
			shell.setContentWidth(width - 38);
			shell.setFootnote("LAB FIXTURE · synthetic evidence", false);
			frame = new JFrame("Living Gielinor lab");
			frame.setUndecorated(true);
			frame.setContentPane(shell);
			frame.setSize(width, height);
			frame.setVisible(true);
			scope = AccountScope.of(ACCOUNT, 1);
			int gen = fixtures.bind();
			comp.start(FixtureSnapshot.builder(scope).generation(gen).revision(++revision).build());
			comp.navigator().navigate("activity");
		});
		settle();
	}

	/** Publishes a new revision of the live scope (what the host does on every observation batch). */
	void publish(java.util.function.UnaryOperator<FixtureSnapshot.Builder> evidence) throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			FixtureSnapshot.Builder b = FixtureSnapshot.builder(scope).generation(fixtures.generation()).revision(++revision);
			fixtures.publish(evidence.apply(b).build());
		});
		settle();
	}

	void signOut() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			feed.set(null);
			scope = AccountScope.signedOut(2);
			int gen = fixtures.bind();
			fixtures.publish(FixtureSnapshot.builder(scope).generation(gen).revision(++revision).build());
			comp.navigator().navigate("activity");
		});
		settle();
	}

	// ------------------------------------------------------------------ fixtures in the producers' shapes

	/** The session recorder's live login record: verified kill increments, loot by source, supply ledger, kill time. */
	static ArchiveRecord zulrahLogin(Instant started, Instant observed, long kills, Instant lastKill, boolean loot) {
		Map<Integer, Long> lootMap = new LinkedHashMap<>();
		Map<Integer, Long> used = new LinkedHashMap<>();
		Map<Integer, String> names = new LinkedHashMap<>();
		if (loot) {
			lootMap.put(ZULRAH_SCALES, 2_460L); lootMap.put(MAGIC_LOGS, 165L); lootMap.put(BATTLESTAFF, 30L);
			lootMap.put(DRAGON_BONES, 24L); lootMap.put(COCONUT, 20L); lootMap.put(RUNITE_ORE, 6L);
			used.put(SHARK, 16L); used.put(ZUL_ANDRA_TELEPORT, 12L); used.put(PRAYER_POTION, 6L); used.put(RANGING_POTION, 4L); used.put(ANTI_VENOM, 3L);
		}
		names.put(ZULRAH_SCALES, "Zulrah's scales"); names.put(MAGIC_LOGS, "Magic logs"); names.put(BATTLESTAFF, "Battlestaff");
		names.put(DRAGON_BONES, "Dragon bones"); names.put(COCONUT, "Coconut"); names.put(RUNITE_ORE, "Runite ore");
		names.put(SHARK, "Shark"); names.put(ZUL_ANDRA_TELEPORT, "Zul-andra teleport"); names.put(PRAYER_POTION, "Prayer potion(4)");
		names.put(RANGING_POTION, "Ranging potion(4)"); names.put(ANTI_VENOM, "Anti-venom+(4)");
		String src = "Raccoon session ledger";
		Map<String, Long> bossKills = kills > 0 ? Map.of("zulrah", kills) : Map.of();
		Map<String, Instant> times = new LinkedHashMap<>();
		if (kills > 0) times.put("kill:zulrah", lastKill);
		return new ArchiveRecord("login-lab-1", null, kills > 0 ? "zulrah" : null, "Zulrah", ArchiveRecord.Kind.COMBAT, started,
			Evidence.unavailable(), Evidence.verified(Duration.between(started, observed), observed, src),
			kills > 0 ? Evidence.count((int) kills, observed, "Game chat count increments") : Evidence.unavailable(), Evidence.unavailable(), "Kills",
			Evidence.unavailable(), lootMap.isEmpty() ? Evidence.unavailable() : Evidence.verified(lootMap, observed, src),
			used.isEmpty() ? Evidence.unavailable() : Evidence.verified(used, observed, src),
			null, Map.of(), loot ? Map.of("zulrah", kills) : Map.of(), loot ? Map.of("NPC / Zulrah", lootMap) : Map.of(), names, bossKills, Map.of())
			.withGoalCounters(new ArchiveRecord.GoalCounters(0, 0, false, observed, times));
	}

	static FixtureSnapshot.Builder zulrahEvidence(FixtureSnapshot.Builder b, Instant now, long kills, int kc, Instant lastKill, boolean loot) {
		Instant started = T0.minus(Duration.ofMinutes(62));
		b.currentLogin(zulrahLogin(started, now, kills, lastKill, loot));
		b.officialKc("zulrah", Evidence.count(kc, lastKill, "Game chat count"));
		// Collection log evidence as account observation publishes it (two of the eight rares obtained).
		b.collectionItemStatus(12922, Evidence.verified(true, T0.minus(Duration.ofDays(9)), "Collection log"));
		b.collectionItemStatus(12927, Evidence.verified(true, T0.minus(Duration.ofDays(9)), "Collection log"));
		for (int id : new int[] {12932, 6571, 13200, 13201, 12936, 12921})
			b.collectionItemStatus(id, Evidence.verified(false, T0.minus(Duration.ofDays(9)), "Collection log"));
		return b;
	}

	static ActivityFeed.View woodcutting(boolean active) {
		List<ActivityFeed.Row> rows = new ArrayList<>();
		rows.add(new ActivityFeed.Row("Logs", "214", "", 0, false));
		rows.add(new ActivityFeed.Row("Logs/hr", "412", "est.", 0, false));
		rows.add(new ActivityFeed.Row("Woodcutting XP", "37,450", "", 0, false));
		rows.add(new ActivityFeed.Row("XP/hr", "72,100", "est.", 0, false));
		rows.add(new ActivityFeed.Row("Active time", "31m 04s", "", 0, false));
		rows.add(new ActivityFeed.Row("Level", "82 (41%)", "", 0, false));
		rows.add(new ActivityFeed.Row("Next level in", "1h 12m", "est.", 0, true));
		return new ActivityFeed.View(ACCOUNT, "Woodcutting", active ? "Active" : "Banking · clock paused", active, rows,
			List.of(active ? "Rates use active time only." : "Bank trip: active time and rates are paused."), 1515, "woodcutting", null, 37_450L,
			List.of(new ActivityFeed.Row("Yew logs", "214", "", 1515, false), new ActivityFeed.Row("Bird nest", "1", "", 5073, false)));
	}

	// ------------------------------------------------------------------ the functional sequence

	/** States 01-02 only (the encounter the performance runs measure). */
	void toEncounter() throws Exception {
		WALL.set(T0.minus(Duration.ofMinutes(50)));
		publish(b -> zulrahEvidence(b, WALL.get(), 0, 400, WALL.get().minusSeconds(8), false));
		createZulrahGoal();
		WALL.set(T0);
		publish(b -> zulrahEvidence(b, T0, 12, 412, T0.minusSeconds(42), true));
	}

	void createZulrahGoal() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			Map<String, String> p = Map.of("metric", PersonalGoal.Metric.BOSS_KILLS.name(), "subject", "Zulrah", "target", "50",
				"scope", PersonalGoal.Scope.PERSISTENT.name(), "name", "");
			if (!objectives.create(scope, ObjectiveTemplates.PERSONAL, p)) throw new IllegalStateException("Zulrah goal refused by the objective service");
		});
		settle();
	}

	/** Steps through the states; {@code at} receives each state's name once it is on screen. */
	void sequence(StateSink at) throws Exception {
		// The login starts; the first kill-count message is the baseline (no session credit yet).
		WALL.set(T0.minus(Duration.ofMinutes(50)));
		publish(b -> zulrahEvidence(b, WALL.get(), 0, 400, WALL.get().minusSeconds(8), false));
		at.state("01-zulrah-first-message");
		createZulrahGoal();
		// Twelve verified kills later.
		WALL.set(T0);
		publish(b -> zulrahEvidence(b, T0, 12, 412, T0.minusSeconds(42), true));
		at.state("02-zulrah-encounter");
		// Twelve minutes without new evidence: the encounter ages out; the login summary remains.
		WALL.set(T0.plus(Duration.ofMinutes(12)));
		publish(b -> zulrahEvidence(b, WALL.get(), 12, 412, T0.minusSeconds(42), true));
		at.state("03-idle-after-zulrah");
		// The live engine recognises woodcutting, then a bank trip pauses it.
		SwingUtilities.invokeAndWait(() -> feed.set(woodcutting(true)));
		settle();
		at.state("04-woodcutting-active");
		SwingUtilities.invokeAndWait(() -> feed.set(woodcutting(false)));
		settle();
		at.state("05-woodcutting-banking");
		signOut();
		at.state("06-logged-out");
	}

	interface StateSink { void state(String name) throws Exception; }

	// ------------------------------------------------------------------ capture

	/** Lets the worker compose and the EDT settle. */
	void settle() throws Exception {
		for (int i = 0; i < 40; i++) {
			BufferedImage scratch = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
			SwingUtilities.invokeAndWait(() -> { shell.validate(); Graphics2D g = scratch.createGraphics(); g.setClip(0, 0, 1, 1); shell.paint(g); g.dispose(); });
			Thread.sleep(25);
			LivingActivityPanel p = page();
			boolean[] ready = {p == null};
			if (p != null) SwingUtilities.invokeAndWait(() -> ready[0] = p.driver().base() != null);
			if (p != null && ready[0]) SwingUtilities.invokeAndWait(() -> ready[0] = assets == null || p.genuineScene() || p.model().mode == null);
			if (ready[0] && i > 2) break;
		}
		SwingUtilities.invokeAndWait(() -> { });
	}

	LivingActivityPanel page() { return find(shell, LivingActivityPanel.class); }

	static <T> T find(Component c, Class<T> type) {
		if (type.isInstance(c)) return type.cast(c);
		if (c instanceof Container) for (Component k : ((Container) c).getComponents()) { T t = find(k, type); if (t != null) return t; }
		return null;
	}

	BufferedImage capture(double scale) throws Exception {
		BufferedImage[] out = new BufferedImage[1];
		// first paint at this scale composes the scene at device resolution; wait for it, then capture
		for (int pass = 0; pass < 2; pass++) {
			SwingUtilities.invokeAndWait(() -> {
				int w = shell.getWidth(), h = shell.getHeight();
				BufferedImage img = new BufferedImage((int) Math.round(w * scale), (int) Math.round(h * scale), BufferedImage.TYPE_INT_RGB);
				Graphics2D g = img.createGraphics();
				g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
				g.scale(scale, scale);
				shell.paint(g);
				g.dispose();
				out[0] = img;
			});
			if (pass == 0) { Thread.sleep(400); SwingUtilities.invokeAndWait(() -> { }); }
		}
		return out[0];
	}

	/** One frame as painted now (no settle). */
	BufferedImage capture1() throws Exception {
		BufferedImage[] out = new BufferedImage[1];
		SwingUtilities.invokeAndWait(() -> {
			BufferedImage img = new BufferedImage(shell.getWidth(), shell.getHeight(), BufferedImage.TYPE_INT_RGB);
			Graphics2D g = img.createGraphics();
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			shell.paint(g);
			g.dispose();
			out[0] = img;
		});
		return out[0];
	}

	void resize(int width, int height) throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			shell.setContentWidth(width - 38);
			frame.setSize(width, height);
			frame.validate();
		});
		settle();
	}

	// ------------------------------------------------------------------ main

	public static void main(String[] args) throws Exception {
		String mode = args[0];
		Path out = Path.of(args[1]);
		Files.createDirectories(out);
		LivingLab lab = new LivingLab();
		int height = Integer.getInteger("lab.height", 760);
		lab.open(265, height);
		if (mode.equals("shots")) {
			List<String> report = new ArrayList<>();
			lab.sequence(name -> {
				ImageIO.write(lab.capture(1), "png", out.resolve(name + ".png").toFile());
				LivingActivityPanel p = lab.page();
				String line = name + ": mode=" + (p == null ? "none" : p.model().mode) + " title=" + (p == null ? "" : p.model().title)
					+ " status=" + (p == null ? "" : p.model().status) + " rebuilds=" + (p == null ? 0 : p.rebuilds());
				report.add(line);
				System.out.println(line);
				if (name.equals("02-zulrah-encounter")) {
					ImageIO.write(lab.capture(2), "png", out.resolve(name + "@2x.png").toFile());
					for (int w : new int[] {225, 300, 350}) {
						lab.resize(w, height);
						ImageIO.write(lab.capture(1), "png", out.resolve(name + "-w" + w + ".png").toFile());
					}
					lab.resize(265, height);
					for (TextScale t : TextScale.values()) {
						SwingUtilities.invokeAndWait(() -> lab.ui.setTextScale(t));
						lab.settle();
						ImageIO.write(lab.capture(1), "png", out.resolve(name + "-text-" + t.name().toLowerCase() + ".png").toFile());
					}
					SwingUtilities.invokeAndWait(() -> lab.ui.setTextScale(TextScale.values()[1]));
					lab.settle();
					lab.resize(265, 1180);
					ImageIO.write(lab.capture(1), "png", out.resolve(name + "-fullpage.png").toFile());
					lab.resize(265, height);
				}
			});
			Files.write(out.resolve("states.txt"), report);
		}
		if (mode.equals("frames")) {
			// Real-time capture of the animated Zulrah page (12 fps scenery), then the transition sequence.
			lab.toEncounter();
			for (int i = 0; i < 96; i++) {
				long t = System.nanoTime();
				ImageIO.write(lab.capture1(), "png", out.resolve(String.format("f%04d.png", i)).toFile());
				long left = 83_333_333L - (System.nanoTime() - t);
				if (left > 0) Thread.sleep(left / 1_000_000L);
			}
		}
		SwingUtilities.invokeAndWait(() -> { lab.comp.dispose(); lab.frame.dispose(); });
		System.exit(0);
	}
}
