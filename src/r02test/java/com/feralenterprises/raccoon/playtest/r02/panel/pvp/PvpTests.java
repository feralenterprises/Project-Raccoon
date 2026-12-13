package com.feralenterprises.raccoon.playtest.r02.panel.pvp;

import com.feralenterprises.raccoon.playtest.r02.fixture.Appearance;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureAction;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureClock;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import com.feralenterprises.raccoon.playtest.r02.fixture.Subscription;
import com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures;
import com.feralenterprises.raccoon.playtest.r02.host.AccountStore;
import com.feralenterprises.raccoon.playtest.r02.shared.Lane;
import com.feralenterprises.raccoon.playtest.r02.shared.PvpFeed;
import com.feralenterprises.raccoon.playtest.r02.shared.R02Assets;
import com.feralenterprises.raccoon.playtest.r02.shared.R02Environment;
import com.feralenterprises.raccoon.playtest.r02.shared.R02RailIcons;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteContext;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.FightOutcome;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.FightRecord;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.FightRecorder;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.FightRecorder.Protection;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.FightRecorder.Sample;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.LivePvpFeed;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.PvpFightCodec;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.PvpMode;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.PvpSnapshot;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.PvpSupplies;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.RiskPreview;
import com.feralenterprises.raccoon.ui.asset.ArtKey;
import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.asset.NativeSprite;
import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.shell.RouteRequest;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import com.feralenterprises.raccoon.ui.theme.TextScale;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.imageio.ImageIO;
import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;

/**
 * PVP-001: the PvP route end to end without RuneLite: the fight recorder and its Death Recap wording, the saved-fight
 * codec, Risk Preview, supply counting, area rules, the live feed over a real account store, and the mounted page at
 * 225 px (every text size). Pass a directory to save review renders.
 */
public final class PvpTests {
	private static int passed;
	private static final long NOW = TestFixtures.T0.toEpochMilli();

	public static void main(String[] args) throws Exception {
		Path shots = args.length > 0 ? Path.of(args[0]) : null;
		route();
		recorder();
		codec();
		risk();
		supplies();
		areas();
		feed();
		SwingUtilities.invokeAndWait(() -> { try { page(shots); } catch (Exception e) { throw new IllegalStateException(e); } });
		System.out.println("PvpTests: " + passed + " passed");
	}

	static void check(String what, boolean ok) {
		if (!ok) throw new AssertionError("FAILED: " + what);
		passed++;
		System.out.println("  ok  " + what);
	}

	// ---------------------------------------------------------------- route

	private static void route() {
		check("PvP is a rail route owned by the Combat lane", RouteId.PVP.inRail() && Lane.owning(RouteId.PVP) == Lane.COMBAT
			&& RouteId.of("pvp") == RouteId.PVP);
		check("PvP has an environment and the native skull sprite", R02Environment.of(RouteId.PVP) != null
			&& "sprite-439_0-player-killer-skull".equals(R02RailIcons.byRoute().get(RouteId.PVP))
			&& java.util.Arrays.equals(new int[] {439, 0}, R02RailIcons.sprite(R02RailIcons.byRoute().get(RouteId.PVP))));
		check("PvP registers through the Combat lane entry", PvpPanels.registration().route() == RouteId.PVP
			&& PvpPanels.registration().owner().equals(Lane.COMBAT.name()));
	}

	// ---------------------------------------------------------------- recorder

	private static Sample w(long tick, int hp, Protection p, int food, int brew, boolean contact) {
		return new Sample(tick, NOW + tick * 600, PvpMode.WILDERNESS, 23, hp, p, food, brew, 0, "Abyssal whip", contact, false, false);
	}

	static List<FightRecord> deathFight() {
		List<FightRecord> out = new ArrayList<>();
		FightRecorder r = new FightRecorder(out::add);
		r.onSample(w(1, 60, Protection.NONE, 4, 4, true));
		r.onHitDealt(2, NOW, 0);
		r.onSplash(3, NOW);
		r.onHitDealt(3, NOW, 27);
		r.onHitTaken(3, NOW, 20);
		r.onSample(w(3, 40, Protection.MAGIC, 3, 4, true));
		r.onHitTaken(4, NOW, 26);
		r.onSample(new Sample(4, NOW, PvpMode.WILDERNESS, 23, 14, Protection.MAGIC, 3, 2, 0, "Abyssal whip", true, true, false));
		r.onHitTaken(5, NOW, 22);
		r.onLocalDeath(5, NOW + 3_000);
		r.onSample(new Sample(10, NOW - 7_200_000, PvpMode.LMS, null, 99, Protection.NONE, 8, 8, 0, "Dragon dagger", true, false, false));
		r.onHitDealt(11, NOW - 7_200_000, 15);
		r.endSession(NOW - 7_100_000);
		return out;
	}

	private static void recorder() {
		List<FightRecord> done = new ArrayList<>();
		FightRecorder r = new FightRecorder(done::add);
		r.onSample(w(1, 99, Protection.NONE, 10, 8, false));
		r.onHitTaken(2, NOW, 12);
		r.onLocalDeath(3, NOW);
		check("monster damage without player contact is never a fight", done.isEmpty() && !r.fightActive());

		List<FightRecord> fights = deathFight();
		FightRecord f = fights.get(0);
		check("death is detected and tagged at record time", f.outcome == FightOutcome.DEATH && f.outcomeAuto && f.mode == PvpMode.WILDERNESS
			&& f.wildernessLevel == 23 && f.endReason == FightRecord.EndReason.DIED);
		check("Death Recap is the agreed facts-only line", f.deathRecap.summary.equals(
			"14 HP → took 22 damage → died. Protect from Magic was on. 2 brew doses and 3 food left."));
		check("recap keeps an HP trace and its moments", f.deathRecap.trace.size() >= 3 && !f.deathRecap.moments.isEmpty()
			&& f.deathRecap.moments.stream().anyMatch(m -> m.kind == FightRecord.Kind.FROZEN));
		check("zero hits and splashes are counted apart", f.zeroHits == 1 && f.splashes == 1 && f.hitsLanded == 1 && f.damageDealt == 27);
		check("supplies used are counted from inventory changes", f.foodEaten == 1 && f.brewDosesUsed == 2);
		check("practice fights keep their mode", fights.get(1).mode == PvpMode.LMS && fights.get(1).mode.practice()
			&& fights.get(1).endReason == FightRecord.EndReason.LOGGED_OUT && fights.get(1).outcome == FightOutcome.UNTAGGED);
		for (FightRecord.TimelineEntry e : f.timeline)
			check("timeline never judges: " + e.text, !e.text.toLowerCase().matches(".*\\b(wrong|mistake|should|bad)\\b.*"));

		done.clear();
		FightRecorder stale = new FightRecorder(done::add);
		stale.onSample(w(1, 50, Protection.MELEE, 2, 0, true));
		stale.onHitTaken(9, NOW, 40);
		stale.onLocalDeath(9, NOW);
		check("stale reads are unknown, not guessed", done.get(0).deathRecap.summary.contains("Protection prayer unknown.")
			&& done.get(0).deathRecap.summary.contains("Supplies left unknown."));

		done.clear();
		FightRecorder win = new FightRecorder(done::add);
		win.onSample(w(1, 99, Protection.NONE, 5, 4, true));
		win.onHitDealt(2, NOW, 0);
		win.onTargetDeath(3, NOW);
		boolean stillOpen = win.fightActive();
		win.onHitDealt(4, NOW, 25);
		win.onTargetDeath(6, NOW);
		check("a target death suggests a win only after own damage", stillOpen && done.size() == 1 && done.get(0).outcome == FightOutcome.WIN);

		done.clear();
		FightRecorder quiet = new FightRecorder(done::add);
		quiet.onSample(w(1, 99, Protection.NONE, 5, 4, true));
		quiet.onSample(new Sample(2, NOW, null, null, 99, Protection.NONE, 5, 4, 0, "Abyssal whip", false, false, false));
		quiet.onSample(w(10, 99, Protection.NONE, 5, 4, true));
		for (long t = 11; t <= 10 + FightRecorder.QUIET_END_TICKS; t++) quiet.onSample(w(t, 99, Protection.NONE, 5, 4, false));
		check("leaving the area or going quiet ends untagged", done.size() == 2 && done.get(0).endReason == FightRecord.EndReason.LEFT_AREA
			&& done.get(1).endReason == FightRecord.EndReason.QUIET);
	}

	// ---------------------------------------------------------------- codec

	private static void codec() throws Exception {
		List<FightRecord> fights = deathFight();
		List<FightRecord> back = PvpFightCodec.decode(PvpFightCodec.encode(fights));
		check("codec round trip keeps every fight", back.size() == 2 && PvpFightCodec.encode(back).equals(PvpFightCodec.encode(fights)));
		check("codec keeps the recap trace and moments", back.get(0).deathRecap.trace.size() == fights.get(0).deathRecap.trace.size()
			&& back.get(0).deathRecap.moments.size() == fights.get(0).deathRecap.moments.size());
		check("damaged storage is skipped, never invented", PvpFightCodec.decode("PVP1\nF\tbroken\nT\tghost\t1\tHIT_TAKEN\tTook 5").isEmpty()
			&& PvpFightCodec.decode("OTHER\nF\tx").isEmpty());
		Path dir = Files.createTempDirectory("pvp-codec");
		List<FightRecord> many = new ArrayList<>();
		FightRecord f = fights.get(0);
		for (int i = 0; i < 13; i++) many.add(new FightRecord("f" + i, f.mode, f.startedAtMs, f.endedAtMs, f.durationTicks, f.wildernessLevel,
			f.damageDealt, f.hitsLanded, f.zeroHits, f.splashes, f.damageTaken, f.hitsTaken, f.foodEaten, f.brewDosesUsed, f.otherDosesUsed,
			f.outcome, f.outcomeAuto, f.endReason, f.timeline, f.deathRecap));
		PvpFightCodec.write(dir, "live-0123456789ab", many);
		check("at most ten fights are kept on disk", PvpFightCodec.read(dir, "live-0123456789ab").size() == PvpFightCodec.MAX_FIGHTS);
		boolean refused = false;
		try { PvpFightCodec.file(dir, "../escape"); } catch (IllegalArgumentException expected) { refused = true; }
		check("only an opaque live key names a file", refused);
	}

	// ---------------------------------------------------------------- risk

	private static final Map<Integer, Long> CARRIED = Map.of(4151, 1L, 385, 10L, 11840, 1L, 12791, 1L, 11941, 1L);
	private static final Map<Integer, Long> PRICES = Map.of(4151, 1_500_000L, 385, 1_000L, 11840, 200_000L, 11941, 0L);
	private static final Map<Integer, String> NAMES = Map.of(4151, "Abyssal whip", 385, "Shark", 11840, "Dragon boots", 12791, "Rune pouch",
		11941, "Looting bag");

	static RiskPreview.Result risk(Boolean skulled, Boolean protect, PvpMode area) {
		return RiskPreview.assess(CARRIED, PRICES, NAMES, skulled, protect, area);
	}

	private static void risk() {
		RiskPreview.Result r = risk(false, true, PvpMode.WILDERNESS);
		RiskPreview.Line now = r.lines.get(0);
		check("unskulled with Protect Item keeps four and is marked current", now.current && now.scenario == RiskPreview.Scenario.PROTECTED
			&& now.kept.equals(List.of("Abyssal whip", "Dragon boots", "Shark")) && now.keptIds.equals(List.of(4151, 11840, 385)) && now.keptCounts.equals(List.of(1, 1, 2)) && now.risk == 8_000L);
		check("skulled without prayer keeps nothing", risk(true, false, PvpMode.WILDERNESS).lines.get(3).risk == 1_710_000L);
		check("unpriced items are counted, not free", r.notes.stream().anyMatch(n -> n.startsWith("2 items have no GE price")));
		check("a looting bag is called out", r.notes.stream().anyMatch(n -> n.contains("looting bag is lost")));
		check("practice areas risk nothing", risk(false, false, PvpMode.PVP_ARENA).lines.isEmpty()
			&& risk(false, false, PvpMode.PVP_ARENA).notes.get(0).equals("Nothing is at risk in PvP Arena."));
		check("unknown skull marks no scenario", risk(null, false, PvpMode.WILDERNESS).lines.stream().noneMatch(l -> l.current));
		check("unread inventory is unavailable", !RiskPreview.assess(null, PRICES, NAMES, false, false, null).available);
	}

	private static void supplies() {
		PvpSupplies.Counts c = PvpSupplies.count(Map.of(385, 3L, 6685, 2L, 6691, 1L, 3026, 1L, 24589, 1L, 563, 50L));
		check("food, brew doses and other doses from the catalogue ids", c.food == 4 && c.brewDoses == 9 && c.otherDoses == 3);
	}

	private static void areas() {
		check("LMS and PvP Arena are practice, apart from the Wilderness", PvpMode.classify(true, false, true, false, false) == PvpMode.LMS
			&& PvpMode.classify(false, true, false, false, false) == PvpMode.PVP_ARENA
			&& PvpMode.classify(false, false, true, true, true) == PvpMode.WILDERNESS
			&& PvpMode.classify(false, false, false, true, true) == PvpMode.PVP_WORLD
			&& PvpMode.classify(false, false, false, true, false) == null && PvpMode.classify(false, false, false, false, true) == null);
		check("Wilderness level from surface and underground rows", PvpMode.wildernessLevel(3520) == 1 && PvpMode.wildernessLevel(3680) == 21
			&& PvpMode.wildernessLevel(9920) == 1 && PvpMode.wildernessLevel(3500) == null);
	}

	// ---------------------------------------------------------------- live feed

	private static PvpFeed.Tick tick(int hp, boolean contact, Map<Integer, Long> inv) {
		return new PvpFeed.Tick(false, false, false, 1, 0, 0, 0, 3680, hp, Protection.NONE, inv, Map.of(4151, 1L), "Abyssal whip", contact,
			false, Boolean.FALSE, Boolean.TRUE);
	}

	private static void feed() throws Exception {
		Path dir = Files.createTempDirectory("pvp-store");
		List<String> notes = new ArrayList<>();
		AccountStore store = new AccountStore(dir, (e, d) -> notes.add(e + " " + d));
		long[] clock = {NOW};
		LivePvpFeed feed = new LivePvpFeed((e, d) -> notes.add(e + " " + d), () -> clock[0]);
		feed.attachStore(store);
		int[] changes = {0};
		SwingUtilities.invokeAndWait(() -> feed.onChange(() -> changes[0]++));
		String key = "live-aaaaaaaaaaaa";
		feed.login(key);
		feed.tick(tick(99, true, Map.of(385, 4L)));
		if (feed.riskDue()) feed.prices(PRICES, NAMES);
		feed.hitTaken(30);
		feed.tick(tick(69, true, Map.of(385, 3L)));
		feed.hitTaken(69);
		feed.localDeath();
		store.flush();
		SwingUtilities.invokeAndWait(() -> { });
		store.flush();
		SwingUtilities.invokeAndWait(() -> { });
		PvpSnapshot v = feed.view();
		check("the live feed publishes the death on the EDT", v.signedIn && v.fights.size() == 1 && v.fights.get(0).outcome == FightOutcome.DEATH
			&& changes[0] > 0 && v.currentArea == PvpMode.WILDERNESS && v.wildernessLevel == 21);
		check("the risk preview reaches the view", v.risk.available && v.risk.lines.size() == 4);
		check("the fight is saved in the account store's folder", Files.exists(PvpFightCodec.file(dir, key))
			&& PvpFightCodec.read(dir, key).size() == 1);
		SwingUtilities.invokeAndWait(() -> feed.retag(key, feed.view().fights.get(0).id, FightOutcome.ESCAPE));
		store.flush();
		SwingUtilities.invokeAndWait(() -> { });
		store.flush();
		check("the player's tag is saved", PvpFightCodec.read(dir, key).get(0).outcome == FightOutcome.ESCAPE
			&& !PvpFightCodec.read(dir, key).get(0).outcomeAuto);
		feed.retag("live-bbbbbbbbbbbb", feed.view().fights.get(0).id, FightOutcome.WIN);
		store.flush();
		SwingUtilities.invokeAndWait(() -> { });
		check("another account cannot retag", feed.view().fights.get(0).outcome == FightOutcome.ESCAPE);
		feed.close();

		LivePvpFeed again = new LivePvpFeed((e, d) -> notes.add(e + " " + d), () -> clock[0]);
		again.attachStore(store);
		again.login(key);
		store.flush();
		SwingUtilities.invokeAndWait(() -> { });
		check("a new run reads the saved fights back", again.view().fights.size() == 1 && again.view().fights.get(0).outcome == FightOutcome.ESCAPE);
		again.login("live-cccccccccccc");
		store.flush();
		SwingUtilities.invokeAndWait(() -> { });
		check("a different account starts empty", again.view().fights.isEmpty() && "live-cccccccccccc".equals(again.view().account));
		again.logout();
		SwingUtilities.invokeAndWait(() -> { });
		check("signing out withdraws the view", !again.view().signedIn);
		again.close();
		store.close();
	}

	// ---------------------------------------------------------------- page

	static final class FakeFeed implements PvpFeed {
		PvpSnapshot view;
		final List<Runnable> listeners = new ArrayList<>();
		String retagged;
		FakeFeed(PvpSnapshot view) { this.view = view; }
		@Override public PvpSnapshot view() { return view; }
		@Override public Runnable onChange(Runnable l) { listeners.add(l); return () -> listeners.remove(l); }
		@Override public void retag(String account, String id, FightOutcome o) { retagged = account + ":" + o; }
		void publish(PvpSnapshot next) { view = next; for (Runnable l : new ArrayList<>(listeners)) l.run(); }
	}

	static UiContext ui() {
		return new UiContext(new DefaultFontSource(), new AssetProvider() {
			@Override public BufferedImage art(ArtKey key) { return null; }
			@Override public BufferedImage nativeSprite(NativeSprite sprite, Runnable onLoaded) { return null; }
			@Override public BufferedImage item(int itemId, int quantity, Runnable onLoaded) { return null; }
			@Override public String provenance() { return "Headless PvP"; }
		});
	}

	static RouteContext context(UiContext ui, PvpFeed feed, FixtureSnapshot snapshot) {
		FixtureClock clock = new FixtureClock(Instant.ofEpochMilli(NOW));
		Registry registry = TestFixtures.registry();
		return new RouteContext() {
			@Override public RouteId route() { return RouteId.PVP; }
			@Override public UiContext ui() { return ui; }
			@Override public FixtureSnapshot snapshot() { return snapshot; }
			@Override public Registry registry() { return registry; }
			@Override public R02Assets assets() { return ICONS; }
			@Override public FixtureClock clock() { return clock; }
			@Override public Appearance appearance() { return Appearance.DEFAULTS; }
			@Override public Subscription onSnapshot(Consumer<FixtureSnapshot> listener) { return () -> { }; }
			@Override public Subscription onAppearance(Consumer<Appearance> listener) { return () -> { }; }
			@Override public void navigate(RouteId route) { }
			@Override public void navigate(RouteId route, RouteRequest.Param param, String id) { }
			@Override public void dispatch(FixtureAction action) { }
			@Override public PvpFeed pvpFeed() { return feed; }
		};
	}

	/** Item sprites asked for by id; a synthetic sprite stands in for the game cache's. */
	static final List<Integer> ICON_REQUESTS = new ArrayList<>();
	static final R02Assets ICONS = new R02Assets() {
		@Override public BufferedImage art(String artId) { return null; }
		@Override public BufferedImage item(int itemId) {
			ICON_REQUESTS.add(itemId);
			if (itemId != 4151 && itemId != 11840 && itemId != 385) return null;
			BufferedImage b = new BufferedImage(36, 32, BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = b.createGraphics();
			g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
			if (itemId == 4151) { // whip: a coiled lash
				g.setColor(new java.awt.Color(0x1a0d0d)); g.setStroke(new java.awt.BasicStroke(4f)); g.drawArc(7, 6, 20, 20, 30, 260);
				g.setColor(new java.awt.Color(0x9a2a24)); g.setStroke(new java.awt.BasicStroke(2.4f)); g.drawArc(7, 6, 20, 20, 30, 260);
				g.setColor(new java.awt.Color(0x5b5f66)); g.fillRect(24, 4, 4, 9);
			} else if (itemId == 11840) { // boots: two red boots
				for (int dx : new int[] { 3, 16 }) {
					java.awt.geom.Path2D boot = new java.awt.geom.Path2D.Float();
					boot.moveTo(dx + 4, 6); boot.lineTo(dx + 11, 6); boot.lineTo(dx + 11, 20); boot.lineTo(dx + 16, 23);
					boot.lineTo(dx + 16, 27); boot.lineTo(dx + 2, 27); boot.closePath();
					g.setColor(new java.awt.Color(0x8f1a12)); g.fill(boot);
					g.setColor(new java.awt.Color(0x2a0806)); g.setStroke(new java.awt.BasicStroke(1.2f)); g.draw(boot);
				}
			} else { // shark: a grey fish
				g.setColor(new java.awt.Color(0x7d8a92)); g.fillOval(5, 11, 22, 11);
				g.fillPolygon(new int[] { 25, 33, 33 }, new int[] { 16, 9, 24 }, 3);
				g.fillPolygon(new int[] { 13, 18, 20 }, new int[] { 12, 5, 12 }, 3);
				g.setColor(new java.awt.Color(0xc9d2d6)); g.fillOval(8, 17, 14, 4);
				g.setColor(new java.awt.Color(0x1b2125)); g.fillOval(9, 14, 2, 2);
			}
			g.dispose();
			return b;
		}
		@Override public BufferedImage skillIcon(String skill) { return null; }
		@Override public BufferedImage portrait(String encounterKey) { return null; }
	};

	static PvpSnapshot sample() {
		return new PvpSnapshot(true, "live-aaaaaaaaaaaa", PvpMode.WILDERNESS, 23, false, risk(false, true, PvpMode.WILDERNESS), deathFight(), "");
	}

	static void layout(Component c, int width) {
		int h = c instanceof HeightForWidth ? ((HeightForWidth) c).heightForWidth(width) : c.getPreferredSize().height;
		c.setSize(width, h);
		if (c instanceof Container) {
			((Container) c).doLayout();
			for (Component k : ((Container) c).getComponents()) layout(k, k.getWidth() > 0 ? k.getWidth() : width);
		}
	}

	static void size(PvpPanel p, int width) {
		for (int i = 0; i < 3; i++) layout(p, width);
	}

	private static void page(Path shots) throws Exception {
		UiContext ui = ui();
		FakeFeed feed = new FakeFeed(sample());
		PvpPanel p = new PvpPanel(context(ui, feed, TestFixtures.demoA(1, 1)));
		size(p, 225);
		check("hero shows the area and the character's own state", accessible(p, "pvp-hero").startsWith("Wilderness · level 23, PvP, Not skulled · Protect Item on"));
		check("Risk Preview board names the current scenario", accessible(p, "pvp-scenarios").contains("Now: Not skulled, Protect Item"));
		check("Last Encounter shows the detected death", accessible(p, "pvp-outcome").startsWith("Death · detected"));
		check("facts count hits, zeros and splashes apart", accessible(p, "pvp-facts").contains("Your hits of 0: 1")
			&& accessible(p, "pvp-facts").contains("Splashes: 1 (Seen on your target)"));
		check("the Death Recap summary and HP chart are shown", text(p, "pvp-recap-summary").startsWith("14 HP → took 22 damage → died.")
			&& named(p, "pvp-hp-chart") != null);
		check("privacy note is present", named(p, "pvp-privacy") != null);
		ICON_REQUESTS.clear();
		shot(p, null, "warm");
		paintOnce(p);
		check("kept items are in-game icons asked for by item id", ICON_REQUESTS.containsAll(List.of(4151, 11840, 385))
			&& accessible(p, "pvp-risk-keeps").equals("You keep right now: Abyssal whip, Dragon boots, Shark ×2"));
		shot(p, shots, "01-pvp-death-recap.png");
		((AbstractButton) named(p, "pvp-tag-escape")).doClick(0);
		check("tag pills send the player's own outcome", "live-aaaaaaaaaaaa:ESCAPE".equals(feed.retagged));
		click(named(p, "pvp-fight-" + feed.view.fights.get(1).id));
		size(p, 225);
		check("an earlier fight opens from Recent fights", accessible(p, "pvp-outcome").startsWith("Not tagged yet")
			&& named(p, "pvp-hp-chart") == null && named(p, "pvp-earlier") != null);
		click(named(p, "pvp-timeline-toggle"));
		size(p, 225);
		check("the fight timeline expands", named(p, "pvp-timeline") != null);
		shot(p, shots, "02-pvp-practice-timeline.png");
		feed.publish(new PvpSnapshot(true, "live-aaaaaaaaaaaa", PvpMode.LMS, null, true, risk(false, false, PvpMode.LMS), List.of(), ""));
		size(p, 225);
		check("in LMS nothing is at risk and recording shows", text(p, "pvp-risk-practice").equals("Nothing is at risk in Last Man Standing.")
			&& named(p, "pvp-recording") != null && named(p, "pvp-no-fight") != null);
		shot(p, shots, "03-pvp-lms-recording.png");
		feed.publish(PvpSnapshot.SIGNED_OUT);
		size(p, 225);
		check("signed out explains itself", named(p, "pvp-signed-out-text") != null);
		feed.publish(sample());
		String all = allText(p).toLowerCase();
		for (String banned : new String[] {"opponent's", "their prayer", "they were frozen", "should have", "wrong prayer", "mistake"})
			check("nothing describes another player or prescribes a click: " + banned, !all.contains(banned));
		for (TextScale scale : TextScale.values()) {
			ui.setTextScale(scale);
			for (int width : new int[] {225, 200}) {
				size(p, width);
				List<String> issues = new ArrayList<>();
				audit(p, issues);
				check(scale + " text at " + width + " px: nothing wider than the page " + issues, issues.isEmpty());
			}
		}
		ui.setTextScale(TextScale.LARGE);
		size(p, 225);
		shot(p, shots, "04-pvp-large-text.png");
		ui.setTextScale(TextScale.DEFAULT);
		p.dispose();
		check("disposing releases the feed listener", feed.listeners.isEmpty());
	}

	private static void audit(Container c, List<String> issues) {
		for (Component k : c.getComponents()) {
			if (k.getX() < 0 || k.getX() + k.getWidth() > c.getWidth() + 1) issues.add(k.getName() + " overflows " + c.getName());
			if (k instanceof Container) audit((Container) k, issues);
		}
	}

	private static void click(Component c) {
		for (java.awt.event.MouseListener l : c.getMouseListeners())
			l.mouseClicked(new java.awt.event.MouseEvent(c, java.awt.event.MouseEvent.MOUSE_CLICKED, 0, 0, 2, 2, 1, false));
	}

	static Component named(Container root, String name) {
		for (Component c : root.getComponents()) {
			if (name.equals(c.getName())) return c;
			if (c instanceof Container) { Component hit = named((Container) c, name); if (hit != null) return hit; }
		}
		return null;
	}

	private static String accessible(Container root, String name) {
		Component c = named(root, name);
		if (c == null) throw new AssertionError("missing " + name);
		return c.getAccessibleContext().getAccessibleName();
	}

	private static String text(Container root, String name) {
		Component c = named(root, name);
		if (!(c instanceof PvpUi.Line)) throw new AssertionError("missing line " + name);
		return ((PvpUi.Line) c).text;
	}

	private static String allText(Container root) {
		StringBuilder b = new StringBuilder();
		for (Component c : root.getComponents()) {
			if (c instanceof JComponent && c.getAccessibleContext() != null && c.getAccessibleContext().getAccessibleName() != null)
				b.append(c.getAccessibleContext().getAccessibleName()).append('\n');
			if (c instanceof Container) b.append(allText((Container) c));
		}
		return b.toString();
	}

	private static void paintOnce(PvpPanel p) {
		BufferedImage img = new BufferedImage(Math.max(1, p.getWidth()), Math.max(1, p.getHeight()), BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		p.paint(g);
		g.dispose();
	}

	private static void shot(PvpPanel p, Path dir, String name) throws Exception {
		if (dir == null) return;
		Files.createDirectories(dir);
		int w = p.getWidth(), h = p.getHeight(), s = 2;
		BufferedImage img = new BufferedImage(w * s, h * s + 16 * s, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.scale(s, s);
		g.setColor(new java.awt.Color(0x2a251c));
		g.fillRect(0, 0, w, h + 16);
		g.translate(0, 8);
		p.paint(g);
		g.dispose();
		ImageIO.write(img, "png", dir.resolve(name).toFile());
	}
}
