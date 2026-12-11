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
import com.feralenterprises.raccoon.playtest.r02.shared.R02Assets;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteRegistration;
import com.feralenterprises.raccoon.ui.asset.ArtKey;
import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.asset.NativeSprite;
import com.feralenterprises.raccoon.ui.r02.living.MeshPortrait;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Component;
import java.awt.Container;
import java.awt.event.HierarchyEvent;
import java.awt.image.BufferedImage;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;

/**
 * Operation Living Gielinor Phase III: the Living Current Activity page in the real R02 composition with synthetic
 * evidence in the producers' shapes. Covers state precedence (encounter, activity, banking, idle, signed out, preview),
 * session-versus-lifetime separation, account isolation, in-place value refresh (no tree rebuild), no work while
 * hidden, the Zulrah personal goal, the session-duration format, and the client-thread-free mesh renderer.
 */
public final class LivingActivityTests {
	private static int passed, failed;
	static final Instant T0 = Instant.parse("2026-12-10T20:00:00Z");
	static final String ACCOUNT = "live-a1b2c3d4e5f6";

	public static void main(String[] args) throws Exception {
		formats();
		mesh();
		Mounted m = new Mounted();
		try {
			SwingUtilities.invokeAndWait(m::open);
			SwingUtilities.invokeAndWait(m::encounterStates);
			SwingUtilities.invokeAndWait(m::inPlaceRefresh);
			SwingUtilities.invokeAndWait(m::hiddenDoesNoWork);
			SwingUtilities.invokeAndWait(m::activityAndBanking);
			SwingUtilities.invokeAndWait(m::accountIsolation);
			SwingUtilities.invokeAndWait(m::signedOut);
			SwingUtilities.invokeAndWait(m::simulatedScope);
		} finally {
			SwingUtilities.invokeAndWait(m::close);
		}
		System.out.println("LivingActivityTests: " + passed + " passed, " + failed + " failed");
		if (failed > 0) System.exit(1);
	}

	static void formats() {
		check("session duration never truncates: 62 minutes", "1h 02m".equals(LivingModel.hours(Duration.ofMinutes(62))));
		check("session duration under an hour", LivingModel.hours(Duration.ofMinutes(9)).startsWith("9m"));
		check("long sessions keep hours", LivingModel.hours(Duration.ofHours(11).plusMinutes(5)).startsWith("11h"));
		check("Zulrah is a personal boss-goal subject", ObjectiveTemplates.PERSONAL_BOSSES.contains("Zulrah"));
	}

	/** The renderer works from detached arrays only (no client), keeps translucency, and is deterministic. */
	static void mesh() {
		float[] x = {-50, 50, 0, 0}, y = {0, 0, -100, 0}, z = {0, 0, 0, 60};
		int[] a = {0, 0, 1}, b = {1, 1, 2}, c = {2, 3, 3};
		short[] colour = {(short) 21543, (short) 6817, (short) 45};
		MeshPortrait.Mesh mesh = MeshPortrait.light(new MeshPortrait.Mesh(x, y, z, a, b, c, colour, null, null, null, new byte[] {0, (byte) 128, 0}, null), 64, 768, -50, -10, -50);
		BufferedImage one = MeshPortrait.render(mesh, new MeshPortrait.Pose(200, 15, 64, false, 0.7));
		BufferedImage two = MeshPortrait.render(mesh, new MeshPortrait.Pose(200, 15, 64, false, 0.7));
		check("mesh renders without a client", one != null && one.getWidth() > 0);
		boolean same = one != null && two != null && one.getWidth() == two.getWidth() && one.getHeight() == two.getHeight();
		for (int yy = 0; same && yy < one.getHeight(); yy++) for (int xx = 0; same && xx < one.getWidth(); xx++) same = one.getRGB(xx, yy) == two.getRGB(xx, yy);
		check("mesh render is deterministic", same);
		boolean translucent = false;
		for (int yy = 0; one != null && yy < one.getHeight(); yy++) for (int xx = 0; xx < one.getWidth(); xx++) {
			int al = one.getRGB(xx, yy) >>> 24; if (al > 0 && al < 255) translucent = true;
		}
		check("translucent faces blend", translucent);
	}

	static final class Feed implements ActivityFeed {
		View view;
		final List<Runnable> listeners = new ArrayList<>();
		@Override public View view() { return view; }
		@Override public Runnable onChange(Runnable l) { listeners.add(l); return () -> listeners.remove(l); }
		void set(View v) { view = v; new ArrayList<>(listeners).forEach(Runnable::run); }
	}

	static final class Mounted {
		final Feed feed = new Feed();
		final AtomicReference<Instant> wall = new AtomicReference<>(T0);
		final AtomicBoolean visible = new AtomicBoolean(true);
		FixtureDispatcher fixtures;
		R02Composition comp;
		ObjectiveService objectives;
		AccountScope scope;
		long revision;

		void open() {
			LivingActivityPanel.showingTest = c -> visible.get();
			LivingActivityPanel.wallClock = wall::get;
			UiContext ui = new UiContext(new DefaultFontSource(), new AssetProvider() {
				@Override public BufferedImage art(ArtKey key) { return null; }
				@Override public BufferedImage nativeSprite(NativeSprite sprite, Runnable ready) { return null; }
				@Override public BufferedImage item(int id, int quantity, Runnable ready) { return null; }
				@Override public String provenance() { return "none"; }
			});
			fixtures = new FixtureDispatcher(registry(), new FixtureClock(T0));
			List<RouteRegistration> lanes = new ArrayList<>();
			lanes.add(ActivityPanels.registration(null, true));
			lanes.add(new RouteRegistration(com.feralenterprises.raccoon.playtest.r02.shared.RouteId.CHRONICLE,
				com.feralenterprises.raccoon.playtest.r02.shared.Lane.COMBAT.name(), c -> new JLabel("Chronicle")));
			comp = new R02Composition(ui, fixtures, R02Assets.none(), lanes);
			comp.setActivityFeed(feed);
			objectives = new ObjectiveService(null, fixtures::current, feed, wall::get, (e, d) -> { });
			comp.setObjectives(objectives);
			fixtures.setOnPublication(s -> objectives.sync());
			scope = AccountScope.of(ACCOUNT, 1);
			int gen = fixtures.bind();
			comp.start(FixtureSnapshot.builder(scope).generation(gen).revision(++revision).build());
			comp.navigator().navigate("activity");
			comp.shell().setSize(265, 760);
			drain();
		}

		void encounterStates() {
			LivingActivityPanel p = page();
			check("Living page mounts on the activity route", p != null);
			check("no evidence: live idle, never a preview", p.model().mode == LivingModel.Mode.IDLE);

			wall.set(T0.minus(Duration.ofMinutes(50)));
			publish(zulrah(wall.get(), 0, 400, wall.get().minusSeconds(8), false));
			check("first KC message shows the encounter", p.model().mode == LivingModel.Mode.ENCOUNTER && "Zulrah".equals(p.model().title));
			check("baseline message credits no session kill", "0".equals(stat(p, "Kills")));
			check("lifetime KC from the game message", "400".equals(stat(p, "KC")));

			Map<String, String> goal = Map.of("metric", PersonalGoal.Metric.BOSS_KILLS.name(), "subject", "Zulrah", "target", "50",
				"scope", PersonalGoal.Scope.PERSISTENT.name(), "name", "");
			check("Zulrah personal goal accepted", objectives.create(scope, ObjectiveTemplates.PERSONAL, goal));
			drain();

			wall.set(T0);
			publish(zulrah(T0, 12, 412, T0.minusSeconds(42), true));
			check("session kills distinct from lifetime", "12".equals(stat(p, "Kills")) && "412".equals(stat(p, "KC")));
			check("session duration from the login record", "1h 02m".equals(stat(p, "Logged in")));
			check("status says what the evidence is", p.model().status.startsWith("Last kill recorded"));
			check("loot and supplies from the login ledger", !p.model().loot.isEmpty() && !p.model().supplies.isEmpty());
			check("Zulrah goal reaches the page", !p.model().goals.isEmpty());

			wall.set(T0.plus(Duration.ofMinutes(12)));
			publish(zulrah(wall.get(), 12, 412, T0.minusSeconds(42), true));
			check("encounter ages out to idle after ten minutes", p.model().mode == LivingModel.Mode.IDLE);
		}

		void inPlaceRefresh() {
			LivingActivityPanel p = page();
			wall.set(T0);
			publish(zulrah(T0, 12, 412, T0.minusSeconds(42), true));
			int before = p.rebuilds();
			wall.set(T0.plusSeconds(90));
			publish(zulrah(wall.get(), 13, 413, T0.plusSeconds(80), true));
			check("value refresh updates in place", "13".equals(stat(p, "Kills")) && p.rebuilds() == before);
		}

		void hiddenDoesNoWork() {
			LivingActivityPanel p = page();
			visible.set(false);
			int before = p.refreshes();
			publish(zulrah(wall.get(), 14, 414, wall.get(), true));
			publish(zulrah(wall.get(), 15, 415, wall.get(), true));
			feed.set(woodcutting(ACCOUNT, true));
			drain();
			check("hidden page does no refresh work", p.refreshes() == before && "13".equals(stat(p, "Kills")));
			check("hidden page holds no animation subscription", !p.driver().registered());
			visible.set(true);
			p.dispatchEvent(new HierarchyEvent(p, HierarchyEvent.HIERARCHY_CHANGED, p, p.getParent(), HierarchyEvent.SHOWING_CHANGED));
			check("shown again: one catch-up refresh (" + (p.refreshes() - before) + ", " + p.model().mode + ")",
				p.refreshes() - before == 1 && p.model().mode == LivingModel.Mode.ACTIVITY);
		}

		void activityAndBanking() {
			LivingActivityPanel p = page();
			check("an active engine view outranks a recent kill", p.model().mode == LivingModel.Mode.ACTIVITY && "Woodcutting".equals(p.model().title));
			feed.set(woodcutting(ACCOUNT, false));
			drain();
			check("banking: a recent kill outranks a paused view", p.model().mode == LivingModel.Mode.ENCOUNTER);
			wall.set(wall.get().plus(Duration.ofMinutes(15)));
			publish(zulrah(wall.get(), 15, 415, T0.plusSeconds(80), true));
			check("banking after the kill ages out keeps the paused activity", p.model().mode == LivingModel.Mode.ACTIVITY
				&& p.model().status.toLowerCase().contains("bank"));
		}

		void accountIsolation() {
			LivingActivityPanel p = page();
			feed.set(woodcutting("live-ffffffffffff", true));
			drain();
			check("another account's engine view is ignored", p.model().mode != LivingModel.Mode.ACTIVITY || !"Woodcutting".equals(p.model().title)
				|| p.model().status.toLowerCase().contains("bank"));
			feed.set(null);
			AccountScope other = AccountScope.of("live-0123456789ab", 3);
			int gen = fixtures.bind();
			fixtures.publish(FixtureSnapshot.builder(other).generation(gen).revision(++revision).build());
			scope = other;
			drain();
			check("account switch drops the previous login's encounter", p.model().mode == LivingModel.Mode.IDLE && stat(p, "Kills") == null);
		}

		void signedOut() {
			LivingActivityPanel p;
			int gen = fixtures.bind();
			fixtures.publish(FixtureSnapshot.builder(AccountScope.signedOut(4)).generation(gen).revision(++revision).build());
			comp.navigator().navigate("activity");
			p = page();
			check("signed-out activity route still mounts the Living page", p != null);
			if (p == null) return;
			drain();
			check("signed out shows no account values", p.model().mode == LivingModel.Mode.SIGNED_OUT && p.model().stats.isEmpty()
				&& p.model().loot.isEmpty() && p.model().goals.isEmpty());
		}

		/** A demo (non-live) account: the page labels itself simulated and never reads live encounter evidence. */
		void simulatedScope() {
			int gen = fixtures.bind();
			scope = AccountScope.of("A", 5);
			fixtures.publish(zulrah(T0, 12, 412, T0.minusSeconds(42), true).apply(
				FixtureSnapshot.builder(scope).generation(gen).revision(++revision)).build());
			comp.navigator().navigate("activity");
			LivingActivityPanel p = page();
			if (p == null) { check("demo scope mounts the Living page", false); return; }
			drain();
			check("demo scope is a labelled preview, never live (" + p.model().mode + "/" + p.model().sourceTag + ")", p.model().mode == LivingModel.Mode.PREVIEW && "Simulated".equals(p.model().sourceTag));
			check("demo scope ignores encounter evidence", !"Zulrah".equals(p.model().title));
		}

		void close() {
			comp.dispose();
			LivingActivityPanel.showingTest = Component::isShowing;
		}

		void publish(java.util.function.UnaryOperator<FixtureSnapshot.Builder> evidence) {
			FixtureSnapshot.Builder b = FixtureSnapshot.builder(scope).generation(fixtures.generation()).revision(++revision);
			fixtures.publish(evidence.apply(b).build());
			drain();
		}

		/** Runs the coalesced refreshes queued on the EDT (we are on it). */
		void drain() {
			LivingActivityPanel p = page();
			if (p != null && visible.get()) p.refresh();
		}

		LivingActivityPanel page() { return find(comp.shell(), LivingActivityPanel.class); }
	}

	static String stat(LivingActivityPanel p, String label) {
		for (LivingModel.Stat s : p.model().stats) if (s.label.equals(label)) return s.value;
		return null;
	}

	static Registry registry() {
		return new Registry(List.of(new ItemDef(995, "Coins", true, "Other")), List.of(
			new EncounterDef("zulrah", "Zulrah", "Regular", "Hard", "zulrah"),
			new EncounterDef("vorkath", "Vorkath", "Regular", "Elite", "vorkath")));
	}

	static java.util.function.UnaryOperator<FixtureSnapshot.Builder> zulrah(Instant now, long kills, int kc, Instant lastKill, boolean loot) {
		return b -> {
			Instant started = T0.minus(Duration.ofMinutes(62));
			Map<Integer, Long> lootMap = new LinkedHashMap<>(), used = new LinkedHashMap<>();
			Map<Integer, String> names = new LinkedHashMap<>();
			if (loot) { lootMap.put(12934, 2_460L); lootMap.put(1513, 165L); used.put(385, 16L); used.put(12913, 3L); }
			names.put(12934, "Zulrah's scales"); names.put(1513, "Magic logs"); names.put(385, "Shark"); names.put(12913, "Anti-venom+(4)");
			String src = "Raccoon session ledger";
			Map<String, Instant> times = new LinkedHashMap<>();
			if (kills > 0) times.put("kill:zulrah", lastKill);
			ArchiveRecord login = new ArchiveRecord("login-test-1", null, kills > 0 ? "zulrah" : null, "Zulrah", ArchiveRecord.Kind.COMBAT, started,
				Evidence.unavailable(), Evidence.verified(Duration.between(started, now), now, src),
				kills > 0 ? Evidence.count((int) kills, now, "Game chat count increments") : Evidence.unavailable(), Evidence.unavailable(), "Kills",
				Evidence.unavailable(), lootMap.isEmpty() ? Evidence.unavailable() : Evidence.verified(lootMap, now, src),
				used.isEmpty() ? Evidence.unavailable() : Evidence.verified(used, now, src),
				null, Map.of(), loot ? Map.of("zulrah", kills) : Map.of(), loot ? Map.of("NPC / Zulrah", lootMap) : Map.of(), names,
				kills > 0 ? Map.of("zulrah", kills) : Map.of(), Map.of())
				.withGoalCounters(new ArchiveRecord.GoalCounters(0, 0, false, now, times));
			b.currentLogin(login);
			b.officialKc("zulrah", Evidence.count(kc, lastKill, "Game chat count"));
			return b;
		};
	}

	static ActivityFeed.View woodcutting(String account, boolean active) {
		List<ActivityFeed.Row> rows = List.of(new ActivityFeed.Row("Logs", "214", "", 0, false), new ActivityFeed.Row("Active time", "31m 04s", "", 0, false));
		return new ActivityFeed.View(account, "Woodcutting", active ? "Active" : "Banking · clock paused", active, rows,
			List.of("Rates use active time only."), 1515, "woodcutting", null, 37_450L, List.of());
	}

	static <T> T find(Component c, Class<T> type) {
		if (type.isInstance(c)) return type.cast(c);
		if (c instanceof Container) for (Component k : ((Container) c).getComponents()) { T t = find(k, type); if (t != null) return t; }
		return null;
	}

	static void check(String name, boolean ok) {
		if (ok) passed++; else failed++;
		System.out.println((ok ? "PASS " : "FAIL ") + name);
	}
}
