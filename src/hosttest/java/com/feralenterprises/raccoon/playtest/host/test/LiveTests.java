package com.feralenterprises.raccoon.playtest.host.test;

import com.feralenterprises.raccoon.playtest.launcher.PlaytestLauncher;
import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureClock;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures;
import com.feralenterprises.raccoon.playtest.r02.host.HostLifecycle;
import com.feralenterprises.raccoon.playtest.r02.host.LiveFrame;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.host.LiveSnapshots;
import com.feralenterprises.raccoon.playtest.r02.host.ProfileGuard;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.Player;
import net.runelite.api.Skill;

/**
 * PLAY mode (owner repair, 27 Nov 2026) regressions that need no private input: what the RuneLite glue reads in each
 * launch, how a reading becomes a snapshot (live only, never demo), the scope rules when accounts change, and the
 * separate play-profile marker. Red before the repair: none of these types or behaviours existed and the glue could
 * never show a signed-in account.
 */
public final class LiveTests {
	private static final Check T = new Check("LiveTests");
	private static final Instant NOW = Instant.parse("2026-11-28T03:00:00Z");

	/** A recording client double: every call is logged by name. */
	public static final class FakeClient implements net.runelite.api.Client {
		final Supplier<GameState> state;
		public final List<String> calls = Collections.synchronizedList(new ArrayList<>());
		public long hash = -1;
		public String name;
		public final Map<Integer, ItemContainer> containers = new HashMap<>();
		public FakeClient(Supplier<GameState> state) { this.state = state; }
		@Override public GameState getGameState() { calls.add("getGameState"); return state.get(); }
		/** Appearance equipment ids (PlayerComposition): null = unreadable. */
		public int[] appearance;
		@Override public Player getLocalPlayer() {
			calls.add("getLocalPlayer");
			if (name == null && appearance == null) return null;
			int[] look = appearance;
			net.runelite.api.coords.WorldPoint tile = at;
			int anim = animation;
			return new Player() {
				public String getName() { return name; }
				public net.runelite.api.PlayerComposition getPlayerComposition() { return look == null ? null : () -> look; }
				public int getAnimation() { return anim; }
				public net.runelite.api.coords.WorldPoint getWorldLocation() { return tile; }
			};
		}
		@Override public int getRealSkillLevel(Skill s) { calls.add("getRealSkillLevel"); return s == Skill.FIREMAKING ? 60 : 1; }
		public final Map<Skill, Integer> xp = new HashMap<>();
		@Override public int getSkillExperience(Skill s) { calls.add("getSkillExperience"); return xp.getOrDefault(s, s == Skill.FIREMAKING ? 273_742 : 0); }
		/** Current Activity doubles: tile, animation, map regions and varps. */
		public net.runelite.api.coords.WorldPoint at;
		public int animation = -1;
		public final Map<Integer, Integer> varps = new HashMap<>();
		@Override public int[] getMapRegions() { calls.add("getMapRegions"); return new int[] {12850}; }
		@Override public int getVarpValue(int v) { calls.add("getVarpValue"); return varps.getOrDefault(v, 0); }
		@Override public ItemContainer getItemContainer(int id) { calls.add("getItemContainer"); return containers.get(id); }
		@Override public long getAccountHash() { calls.add("getAccountHash"); return hash; }
		/** Bank gate doubles: visible components by id, and the nine bank-tab count varbits (4171..4179). */
		public final java.util.Set<Integer> visible = new java.util.HashSet<>();
		public final Map<Integer, Integer> varbits = new HashMap<>();
		/** NATIVE-AUDIT-001 F-01: the inventory grid (149:0) slot item ids, or null when the grid is not built. */
		public int[] inventoryGrid;
		public boolean inventoryGridHidden;
		/** NATIVE-AUDIT-002: slot index whose child widget is null (unreadable), or -1. */
		public int inventoryGridNullSlot = -1;
		@Override public net.runelite.api.widgets.Widget getWidget(int id) {
			calls.add("getWidget");
			if (id == 0x0095_0000 && inventoryGrid != null) {
				int[] ids = inventoryGrid;
				boolean hidden = inventoryGridHidden;
				int nullSlot = inventoryGridNullSlot;
				return new net.runelite.api.widgets.Widget() {
					public boolean isHidden() { return hidden; }
					public net.runelite.api.widgets.Widget[] getDynamicChildren() {
						net.runelite.api.widgets.Widget[] out = new net.runelite.api.widgets.Widget[ids.length];
						for (int i = 0; i < ids.length; i++) { int item = ids[i]; if (i == nullSlot) continue; out[i] = new net.runelite.api.widgets.Widget() {
							public boolean isHidden() { return false; }
							public int getItemId() { return item; } }; }
						return out;
					}
				};
			}
			return visible.contains(id) ? () -> false : null;
		}
		@Override public int getVarbitValue(int v) { calls.add("getVarbitValue"); return varbits.getOrDefault(v, 0); }
	}

	static ItemContainer container(int id, Item... items) {
		return new ItemContainer() {
			@Override public int getId() { return id; }
			@Override public Item[] getItems() { return items; }
		};
	}

	public static void main(String[] args) throws Exception {
		Path work = Files.createTempDirectory("r02-livetests");
		snapshots();
		SwingUtilities.invokeAndWait(() -> { try { frame(); } catch (Exception e) { throw new RuntimeException(e); } });
		terminalHandoff(work);
		dispatchFence();
		failingDiagnostics(work);
		diagnosticLog();
		unwritableRunRecordStop(work);
		observe();
		glue();
		login();
		itemImages();
		describe();
		bankGate();
		bankPolling();
		wornEmpty();
		activityGlue();
		guard(work);
		watchdog();
		watchdogHardening();
		modes();
		System.exit(T.finish());
	}

	private static LiveObservation obs(String key, String name, Map<Integer, Long> inv) {
		return LiveObservation.builder(key, NOW).displayName(name).skill("FIREMAKING", 60, 273_742L).skill("Fletching", 1, 0L)
			.equipment(Collections.singletonMap(4587, 1L)).inventory(inv).build();
	}

	private static void snapshots() {
		String key = LiveObservation.accountKey(123456789L);
		T.that("key: opaque and stable", key.matches("live-[0-9a-f]{12}") && key.equals(LiveObservation.accountKey(123456789L))
			&& !key.equals(LiveObservation.accountKey(987654321L)));
		LiveObservation o = LiveObservation.builder(key, NOW).displayName("Some Name").skill("FIREMAKING", 60, 273_742L)
			.equipment(Collections.singletonMap(4587, 1L)).inventory(new LinkedHashMap<>()).bank(Collections.singletonMap(995, 1_000L), NOW.minusSeconds(600)).build();
		FixtureSnapshot s = LiveSnapshots.build(o, com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope.of(key, 3), 1, 1);
		T.that("snapshot: live skill is VERIFIED with the live source", s.skill("firemaking").level().status() == EvidenceStatus.VERIFIED
			&& s.skill("firemaking").level().value() == 60 && LiveSnapshots.SOURCE.equals(s.skill("firemaking").level().source()));
		T.that("snapshot: unread skill stays unobserved", s.skill("slayer").level().status() == EvidenceStatus.UNKNOWN);
		java.util.List<String> pinned = new ArrayList<>();
		for (Skill k : Skill.values()) pinned.add(k.name().toLowerCase(java.util.Locale.ROOT));
		T.that("skill set: AccountSkills is exactly the pinned client's Skill.values() " + pinned,
			pinned.equals(com.feralenterprises.raccoon.playtest.r02.fixture.AccountSkills.ALL));
		T.that("snapshot: a sparse skill map is never a complete skills capture",
			s.capture(LiveSnapshots.SKILLS).value() == com.feralenterprises.raccoon.playtest.r02.fixture.CaptureState.PARTIAL);
		T.that("snapshot: worn items CURRENT", s.container(Container.EQUIPMENT).state() == ContainerState.CURRENT
			&& s.container(Container.EQUIPMENT).items().equals(Collections.singletonMap(4587, 1L)));
		T.that("snapshot: observed empty inventory is a verified empty", s.container(Container.INVENTORY).verifiedEmpty());
		T.that("snapshot: bank is the last look (HISTORICAL) at its own time", s.container(Container.BANK).state() == ContainerState.HISTORICAL
			&& s.container(Container.BANK).observedAt().equals(NOW.minusSeconds(600)));
		T.that("snapshot: nothing simulated (quests, KC, captures, archive, activity unknown)",
			s.quest("Dragon Slayer II").status() == EvidenceStatus.UNKNOWN && s.officialKc("vorkath").status() == EvidenceStatus.UNKNOWN
				&& s.capture("collection-log").status() == EvidenceStatus.UNKNOWN && s.archive().isEmpty()
				&& s.archiveAvailable().status() == EvidenceStatus.UNKNOWN && s.goalProgress("bowfa").status() == EvidenceStatus.UNKNOWN
				&& s.container(Container.SEED_VAULT).state() == ContainerState.UNAVAILABLE);
		T.that("snapshot: no character name anywhere in the snapshot scope", !s.scope().toString().contains("Some Name"));
		LiveObservation noBank = obs(key, "x", new LinkedHashMap<>());
		T.that("snapshot: unopened bank stays unavailable", LiveSnapshots.build(noBank, com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope.of(key, 1), 1, 1)
			.container(Container.BANK).state() == ContainerState.UNAVAILABLE);
		T.throwsOn("snapshot: refuses another account's scope", () -> LiveSnapshots.build(o,
			com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope.of("A", 1), 1, 1), "own signed-in scope");
		T.throwsOn("snapshot: refuses a signed-out scope", () -> LiveSnapshots.build(o,
			com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope.signedOut(1), 1, 1), "own signed-in scope");
	}

	private static void frame() {
		FixtureDispatcher d = new FixtureDispatcher(TestFixtures.registry(), new FixtureClock(NOW));
		List<String> scopes = new ArrayList<>(), updates = new ArrayList<>(), events = new ArrayList<>();
		d.setOnScopeChange(s -> scopes.add(s.scope().toString()));
		d.onSnapshot(s -> updates.add(s.scope() + "#" + s.revision()));
		int[] epoch = {10};
		LiveFrame f = new LiveFrame(d, () -> ++epoch[0], (e, x) -> events.add(e + " " + x));
		// The demo is showing first, as at the login screen.
		d.bind();
		d.publish(TestFixtures.demoA(d.generation(), 1));
		String a = LiveObservation.accountKey(1L), b = LiveObservation.accountKey(2L);
		f.publish(obs(a, "Alpha Name", new LinkedHashMap<>()));
		T.that("frame: first reading opens a new live scope (replacing the demo)", scopes.size() == 2 && scopes.get(1).startsWith(a)
			&& d.current().scope().account().equals(a) && d.current().container(Container.BANK).state() == ContainerState.UNAVAILABLE);
		f.publish(obs(a, "Alpha Name", Collections.singletonMap(385, 3L)));
		T.that("frame: same account is a same-scope revision", scopes.size() == 2 && updates.equals(Collections.singletonList(f.scope() + "#2"))
			&& d.current().container(Container.INVENTORY).items().equals(Collections.singletonMap(385, 3L)));
		f.publish(obs(b, "Beta Name", new LinkedHashMap<>()));
		T.that("frame: another account always opens a fresh scope", scopes.size() == 3 && scopes.get(2).startsWith(b));
		f.reset();
		f.publish(obs(b, "Beta Name", new LinkedHashMap<>()));
		T.that("frame: after a reset (hop, relog) even the same account gets a fresh scope", scopes.size() == 4 && !scopes.get(3).equals(scopes.get(2)));
		T.that("frame: name for the sidebar only", "Beta Name".equals(f.name()));
		T.that("frame: run record never carries a character name " + events, events.size() == 3
			&& events.stream().noneMatch(e -> e.contains("Alpha") || e.contains("Beta")));
		T.that("frame: no publication refused", d.rejected() == 0);
	}

	/**
	 * Lifecycle/terminal storage (self-audit: "HostLifecycle.stop closes store before session disposal; future finish
	 * must precede close/reset"). Every live scope must end exactly once, synchronously on the EDT, before it is cleared
	 * (hop/relog reset), replaced (account switch) or the session ends, while the account store still accepts terminal
	 * work; accepted terminal writes must survive the store closing behind a slow (latch-held) worker. Rapid
	 * A, B, A, hop, A, stop. The seam is looked up by name so this regression predates the correction.
	 */
	private static void terminalHandoff(Path work) throws Exception {
		Path dir = Files.createDirectories(work.resolve("terminal-handoff"));
		com.feralenterprises.raccoon.playtest.r02.host.AccountStore store =
			new com.feralenterprises.raccoon.playtest.r02.host.AccountStore(dir, (e, d) -> { });
		java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);
		T.that("terminal: disk worker held (slow disk)", store.submitIntelligenceWork(p -> {
			try { release.await(10, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
		}));
		List<String> failures = new ArrayList<>();
		List<com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope> ended = new ArrayList<>();
		List<String> written = Collections.synchronizedList(new ArrayList<>());
		String a = LiveObservation.accountKey(11L), b = LiveObservation.accountKey(12L);
		try {
			SwingUtilities.invokeAndWait(() -> {
				FixtureDispatcher d = new FixtureDispatcher(TestFixtures.registry(), new FixtureClock(NOW));
				int[] epoch = {40};
				LiveFrame f = new LiveFrame(d, () -> ++epoch[0], (e, x) -> { }, store);
				Method hook, end;
				try {
					hook = LiveFrame.class.getMethod("setScopeEnded", java.util.function.Consumer.class);
					end = LiveFrame.class.getMethod("end");
				} catch (NoSuchMethodException missing) {
					failures.add("LiveFrame has no terminal scope-end handoff: reset(), account switch and session end discard a live scope"
						+ " without a terminal capture (" + missing.getMessage() + ")");
					return;
				}
				java.util.function.Consumer<com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope> onEnd = s -> {
					ended.add(s);
					FixtureSnapshot cur = d.current();
					if (cur == null || !s.equals(cur.scope())) failures.add("scope " + s + " ended after it was replaced (current " + (cur == null ? null : cur.scope()) + ")");
					String tag = s.account() + "@" + s.epoch();
					if (!store.submitFinalIntelligenceWork(p -> written.add(tag))) failures.add("terminal work for " + tag + " refused");
				};
				try {
					hook.invoke(f, onEnd);
					f.publish(obs(a, "Alpha", new LinkedHashMap<>()));
					f.publish(obs(a, "Alpha", Collections.singletonMap(385, 1L)));
					if (!ended.isEmpty()) failures.add("same-scope revision ended the scope");
					f.publish(obs(b, "Beta", new LinkedHashMap<>()));
					f.publish(obs(a, "Alpha", new LinkedHashMap<>()));
					f.reset();
					f.reset();
					f.publish(obs(a, "Alpha", new LinkedHashMap<>()));
					end.invoke(f);
					end.invoke(f);
					com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope last = d.current().scope();
					f.publish(obs(b, "Beta", new LinkedHashMap<>()));
					if (!d.current().scope().equals(last) || f.scope() != null) failures.add("reading after end opened a scope");
				} catch (ReflectiveOperationException e) { failures.add("hook invocation failed: " + e); }
				List<String> order = new ArrayList<>();
				for (com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope s : ended) order.add(s.account().equals(a) ? "A" : "B");
				if (!order.equals(Arrays.asList("A", "B", "A", "A"))) failures.add("scopes ended " + order + ", want [A, B, A, A] exactly once each");
				if (ended.stream().distinct().count() != ended.size()) failures.add("a scope ended twice");
			});
			// Host stop order: terminal work is accepted before the store closes, and completes after close.
			store.close();
			T.that("terminal: closed store refuses later terminal work", !store.submitFinalIntelligenceWork(p -> { }));
		} finally { release.countDown(); }
		long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(10);
		while (written.size() < ended.size() && System.nanoTime() < deadline) Thread.sleep(10);
		if (failures.isEmpty() && written.size() != 4) failures.add("accepted terminal writes after close: " + written.size() + " of 4");
		T.that("terminal handoff regression: " + String.join("; ", failures), failures.isEmpty());
	}

	/**
	 * Promotion blocker 2 (Solis review of 111332dc): the host's real phase/reading dispatch with a held EDT across a
	 * world hop (LOGGED_IN, HOPPING, LOADING, LOGGED_IN all map to SUSPENDED), logout/relogin of the same account and
	 * relogin as another account. A reading taken before a state change must drain before that change is applied and a
	 * reading taken after it only after; no previous-phase reading may become current or land in a new scope; a hop
	 * keeps the same scope (same panels). The target is the session's phase rule (any change resets the live frame,
	 * readings at the login screen are refused) over the real LiveFrame and dispatcher.
	 */
	private static void dispatchFence() throws Exception {
		List<String> failures = new ArrayList<>();
		String a = LiveObservation.accountKey(31L), b = LiveObservation.accountKey(32L);
		String[][] cases = {
			{"hop", a, "HOPPING,LOADING,LOGGED_IN", a},
			{"relog same account", a, "LOGIN_SCREEN,LOGGED_IN", a},
			{"relog another account", a, "LOGIN_SCREEN,LOGGED_IN", b}};
		for (String[] c : cases) {
			SwingUtilities.invokeAndWait(() -> {
				FixtureDispatcher d = new FixtureDispatcher(TestFixtures.registry(), new FixtureClock(NOW));
				d.bind();
				d.publish(TestFixtures.demoA(d.generation(), 1));
				int[] epoch = {60};
				LiveFrame frame = new LiveFrame(d, () -> ++epoch[0], (e, x) -> { });
				List<Runnable> heldEdt = new ArrayList<>();
				List<String> order = new ArrayList<>();
				Map<Instant, com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope> landed = new HashMap<>();
				com.feralenterprises.raccoon.playtest.r02.host.ClientPhase[] cur = {com.feralenterprises.raccoon.playtest.r02.host.ClientPhase.SUSPENDED};
				com.feralenterprises.raccoon.playtest.r02.host.LiveDispatch dispatch = new com.feralenterprises.raccoon.playtest.r02.host.LiveDispatch(
					new com.feralenterprises.raccoon.playtest.r02.host.LiveDispatch.Target() {
						@Override public void phase(com.feralenterprises.raccoon.playtest.r02.host.ClientPhase p) {
							order.add("phase");
							if (p != cur[0]) { cur[0] = p; frame.reset(); }
						}
						@Override public void live(LiveObservation o) {
							order.add("live@" + o.observedAt().getEpochSecond());
							if (cur[0] == com.feralenterprises.raccoon.playtest.r02.host.ClientPhase.OPEN) return;
							frame.publish(o);
							landed.put(o.observedAt(), d.current().scope());
						}
					}, heldEdt::add);
				// Signed in and shown; then the EDT is held while the client keeps running.
				dispatch.gameState("LOGGED_IN");
				dispatch.live(LiveObservation.builder(a, NOW.plusSeconds(1)).build());
				for (Runnable r : new ArrayList<>(heldEdt)) r.run();
				heldEdt.clear();
				com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope before = d.current().scope();
				dispatch.live(LiveObservation.builder(a, NOW.plusSeconds(2)).build());
				for (String st : c[2].split(",")) dispatch.gameState(st);
				dispatch.live(LiveObservation.builder(c[3], NOW.plusSeconds(3)).build());
				for (Runnable r : new ArrayList<>(heldEdt)) r.run();
				String tag = c[0] + ": ";
				int pre = order.indexOf("live@" + NOW.plusSeconds(2).getEpochSecond()), post = order.indexOf("live@" + NOW.plusSeconds(3).getEpochSecond());
				int lastPhase = order.lastIndexOf("phase");
				if (pre < 0) failures.add(tag + "the reading taken before the state change was never delivered " + order);
				else if (landed.containsKey(NOW.plusSeconds(2)) && !landed.get(NOW.plusSeconds(2)).equals(before)) failures.add(tag + "the pre-change reading landed in a new scope");
				if (post < 0 || post < lastPhase) failures.add(tag + "the reading taken after the state change ran before it was applied " + order);
				com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope now = d.current().scope();
				if (!c[3].equals(now.account())) failures.add(tag + "the post-change reading is not current (" + now + ")");
				if (c[0].equals("hop") && !now.equals(before)) failures.add(tag + "a hop replaced the scope (panels rebuilt)");
				if (!c[0].equals("hop") && now.equals(before)) failures.add(tag + "relog reused the previous scope");
			});
		}
		T.that("dispatch fence regression: " + String.join("; ", failures), failures.isEmpty());
	}

	/**
	 * Promotion blocker 1 (Solis review of 111332dc): diagnostic receipts on terminal paths must not throw out of the
	 * live frame's scope end or the host's stop: a throwing intelligence end with a throwing record still runs the
	 * terminal handoff; a failing intelligence close still lets stop() unregister it, close it and close the account
	 * store (in that order) without throwing. Host fields are injected, so no private package is needed.
	 */
	private static void failingDiagnostics(Path work) throws Exception {
		List<String> failures = new ArrayList<>();
		java.util.function.BiConsumer<String, String> throwing = (e, d) -> {
			if (!e.equals("scope")) throw new java.io.UncheckedIOException(new java.io.IOException("disk full"));
		};
		SwingUtilities.invokeAndWait(() -> {
			FixtureDispatcher d = new FixtureDispatcher(TestFixtures.registry(), new FixtureClock(NOW));
			int[] epoch = {70};
			LiveFrame frame = new LiveFrame(d, () -> ++epoch[0], throwing);
			List<String> handoff = new ArrayList<>();
			frame.setIntelligence(new com.feralenterprises.raccoon.playtest.r02.host.AccountIntelligence() {
				@Override public void begin(com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope s, int g) { }
				@Override public boolean project(com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope s, int g, FixtureSnapshot.Builder bl) { return false; }
				@Override public void end(com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope s) { throw new IllegalStateException("end failed"); }
				@Override public void close() { }
			});
			frame.setScopeEnded(s -> handoff.add("ended"));
			frame.publish(LiveObservation.builder(LiveObservation.accountKey(41L), NOW).build());
			try { frame.reset(); } catch (RuntimeException e) { failures.add("scope end threw " + e.getClass().getSimpleName() + " from a failing record"); }
			if (!handoff.contains("ended")) failures.add("terminal handoff skipped after a failing intelligence end");
		});
		Properties p = new Properties();
		p.setProperty(HostLifecycle.MODE, HostLifecycle.MODE_PLAY);
		HostLifecycle h = new HostLifecycle(p, new DefaultFontSource(), null, LiveTests.class.getClassLoader(), new JPanel(), new JPanel());
		com.feralenterprises.raccoon.playtest.r02.host.AccountStore store =
			new com.feralenterprises.raccoon.playtest.r02.host.AccountStore(Files.createDirectories(work.resolve("stop-order")), (e, x) -> { });
		List<String> order = Collections.synchronizedList(new ArrayList<>());
		Object subscriber = new Object();
		inject(h, "running", true);
		inject(h, "record", com.feralenterprises.raccoon.playtest.r02.host.RunRecord.memory());
		inject(h, "accountStore", store);
		inject(h, "intelligenceEvents", subscriber);
		inject(h, "unregisterEvents", (java.util.function.Consumer<Object>) o -> order.add(o == subscriber ? "unregister" : "unregister-wrong"));
		inject(h, "intelligence", new com.feralenterprises.raccoon.playtest.r02.host.AccountIntelligence() {
			@Override public void begin(com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope s, int g) { }
			@Override public boolean project(com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope s, int g, FixtureSnapshot.Builder bl) { return false; }
			@Override public void end(com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope s) { }
			@Override public void close() {
				order.add(store.intelligenceOpen() ? "close(store open)" : "close(store closed)");
				throw new java.io.UncheckedIOException(new java.io.IOException("receipt write failed"));
			}
		});
		SwingUtilities.invokeAndWait(() -> {
			try { h.stop(); } catch (RuntimeException e) { failures.add("stop threw " + e.getClass().getSimpleName() + " from a failing intelligence close"); }
		});
		if (!order.equals(Arrays.asList("unregister", "close(store open)"))) failures.add("stop order " + order);
		if (store.intelligenceOpen()) failures.add("account store left open after a failing intelligence close");
		store.close();
		T.that("failing diagnostics regression: " + String.join("; ", failures), failures.isEmpty());
	}

	/**
	 * Review blocker 1 correction: the receipt sink used on EDT and terminal paths never blocks or throws, stays bounded
	 * while its writer is held, survives a throwing writer, and still delivers once the writer recovers.
	 */
	private static void diagnosticLog() throws Exception {
		List<String> failures = new ArrayList<>();
		java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);
		List<String> written = Collections.synchronizedList(new ArrayList<>());
		java.util.concurrent.atomic.AtomicBoolean fail = new java.util.concurrent.atomic.AtomicBoolean(true);
		com.feralenterprises.raccoon.playtest.r02.host.DiagnosticLog log = new com.feralenterprises.raccoon.playtest.r02.host.DiagnosticLog((e, d) -> {
			try { release.await(10, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException x) { Thread.currentThread().interrupt(); }
			if (fail.getAndSet(false)) throw new java.io.UncheckedIOException(new java.io.IOException("disk full"));
			written.add(e);
		}, 16);
		long[] ms = {0};
		SwingUtilities.invokeAndWait(() -> {
			long t0 = System.nanoTime();
			try { for (int i = 0; i < 1000; i++) log.accept("account-intelligence", "receipt " + i); }
			catch (RuntimeException e) { failures.add("accept threw " + e); }
			ms[0] = (System.nanoTime() - t0) / 1_000_000L;
		});
		if (ms[0] > 200) failures.add("1000 receipts with a held writer took " + ms[0] + " ms on the EDT");
		if (log.dropped() < 1000 - 17) failures.add("queue not bounded: dropped " + log.dropped());
		release.countDown();
		long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
		while (written.size() < 1 && System.nanoTime() < deadline) Thread.sleep(10);
		if (log.failed() != 1 || written.isEmpty()) failures.add("writer failure not survived (failed=" + log.failed() + " written=" + written.size() + ")");
		log.close();
		log.accept("after-close", "x");
		deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
		while (!written.contains("after-close") && System.nanoTime() < deadline) Thread.sleep(10);
		if (!written.contains("after-close")) failures.add("a terminal receipt just after close was dropped");
		T.that("diagnostic log: " + String.join("; ", failures), failures.isEmpty());
	}

	/**
	 * Residual shutdown blocker (Solis review 6106322382): a real RunRecord whose events.log cannot be written (here a
	 * directory of that name) throws UncheckedIOException from every receipt. stop() must still unregister the
	 * intelligence subscriber, close the intelligence and close the account store, in that order, and not throw.
	 * Package-independent no-session path; mounted session disposal needs the private package (native-only).
	 */
	private static void unwritableRunRecordStop(Path work) throws Exception {
		List<String> failures = new ArrayList<>();
		Path logDir = Files.createDirectories(work.resolve("unwritable-record"));
		com.feralenterprises.raccoon.playtest.r02.host.RunRecord broken = com.feralenterprises.raccoon.playtest.r02.host.RunRecord.in(logDir);
		Files.createDirectories(logDir.resolve("events.log"));
		try { broken.event("probe", "x"); failures.add("test setup: events.log was writable"); } catch (java.io.UncheckedIOException expected) { }
		Properties p = new Properties();
		p.setProperty(HostLifecycle.MODE, HostLifecycle.MODE_PLAY);
		HostLifecycle h = new HostLifecycle(p, new DefaultFontSource(), null, LiveTests.class.getClassLoader(), new JPanel(), new JPanel());
		com.feralenterprises.raccoon.playtest.r02.host.AccountStore store =
			new com.feralenterprises.raccoon.playtest.r02.host.AccountStore(Files.createDirectories(work.resolve("unwritable-store")), (e, x) -> { });
		List<String> order = Collections.synchronizedList(new ArrayList<>());
		Object subscriber = new Object();
		inject(h, "running", true);
		inject(h, "record", broken);
		inject(h, "accountStore", store);
		inject(h, "intelligenceEvents", subscriber);
		inject(h, "unregisterEvents", (java.util.function.Consumer<Object>) o -> order.add("unregister"));
		inject(h, "intelligence", new com.feralenterprises.raccoon.playtest.r02.host.AccountIntelligence() {
			@Override public void begin(com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope s, int g) { }
			@Override public boolean project(com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope s, int g, FixtureSnapshot.Builder bl) { return false; }
			@Override public void end(com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope s) { }
			@Override public void close() { order.add(store.intelligenceOpen() ? "close(store open)" : "close(store closed)"); }
		});
		SwingUtilities.invokeAndWait(() -> {
			try { h.stop(); } catch (RuntimeException e) { failures.add("stop threw " + e.getClass().getSimpleName() + " from an unwritable run record"); }
		});
		if (!order.equals(Arrays.asList("unregister", "close(store open)"))) failures.add("cleanup order " + order);
		if (store.intelligenceOpen()) failures.add("account store left open");
		store.close();
		T.that("unwritable run record stop regression: " + String.join("; ", failures), failures.isEmpty());
	}

	private static void observe() throws Exception {
		AtomicReference<GameState> st = new AtomicReference<>(GameState.LOGGED_IN);
		FakeClient c = new FakeClient(st::get);
		Class<?> pc = Class.forName("com.feralenterprises.raccoon.playtest.r02.runelite.R02PlaytestPlugin");
		Method observe = pc.getDeclaredMethod("observe", net.runelite.api.Client.class, Map.class, Instant.class, String.class, Instant.class);
		observe.setAccessible(true);
		T.that("observe: no account hash yet reads nothing", observe.invoke(null, c, null, null, null, NOW) == null);
		c.hash = 42L;
		c.name = "Player Name";
		c.containers.put(94, container(94, new Item(4587, 1), new Item(-1, 0)));
		c.containers.put(93, container(93, new Item(385, 1), new Item(385, 1), new Item(995, 250)));
		Map<Integer, Long> bank = Collections.singletonMap(995, 10_000L);
		LiveObservation o = (LiveObservation) observe.invoke(null, c, bank, NOW.minusSeconds(60), LiveObservation.accountKey(42L), NOW);
		T.that("observe: every skill read (24, Sailing included)", o.levels().size() == Skill.values().length && o.levels().get("firemaking") == 60
			&& o.xp().get("firemaking") == 273_742L && o.levels().containsKey("sailing"));
		T.that("observe: worn items without empty slots", o.equipment().equals(Collections.singletonMap(4587, 1L)));
		Map<Integer, Long> inv = new LinkedHashMap<>();
		inv.put(385, 2L); inv.put(995, 250L);
		T.that("observe: inventory stacks merged by item id", o.inventory().equals(inv));
		T.that("observe: bank of this account kept with its own time", o.bank().equals(bank) && o.bankObservedAt().equals(NOW.minusSeconds(60)));
		LiveObservation other = (LiveObservation) observe.invoke(null, c, bank, NOW.minusSeconds(60), LiveObservation.accountKey(7L), NOW);
		T.that("observe: another account's bank is never shown", other.bank() == null);
		c.containers.clear();
		LiveObservation unread = (LiveObservation) observe.invoke(null, c, null, null, null, NOW);
		T.that("observe: unread containers stay unknown, not empty", unread.equipment() == null && unread.inventory() == null);
	}

	/**
	 * Owner P0-01 round 2 (native: equipment and inventory stayed Pending while skills and the bank were observed):
	 * worn items and inventory must initialize on their own after login, whether their change events arrived while the
	 * game was still LOADING or the client's table filled in without any event; never another account's copy.
	 */
	private static void login() throws Exception {
		Class<?> pc = Class.forName("com.feralenterprises.raccoon.playtest.r02.runelite.R02PlaytestPlugin");
		java.util.function.Function<Object, LiveObservation> last = pl -> {
			try { Method m = pc.getDeclaredMethod("lastReading"); m.setAccessible(true); return (LiveObservation) m.invoke(pl); }
			catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
		};
		AtomicReference<GameState> st = new AtomicReference<>(GameState.LOADING);
		FakeClient c = new FakeClient(st::get);
		c.hash = 5L;
		Object plugin = pc.getDeclaredConstructor().newInstance();
		net.runelite.client.callback.ClientThread ct = new net.runelite.client.callback.ClientThread();
		inject(plugin, "client", c);
		inject(plugin, "clientThread", ct);
		Properties p = new Properties();
		p.setProperty(HostLifecycle.MODE, HostLifecycle.MODE_PLAY);
		inject(plugin, "host", new HostLifecycle(p, new DefaultFontSource(), null, LiveTests.class.getClassLoader(), new JPanel(), new JPanel()));
		Method changed = pc.getMethod("onItemContainerChanged", net.runelite.api.events.ItemContainerChanged.class);
		Method state = pc.getMethod("onGameStateChanged", net.runelite.api.events.GameStateChanged.class);
		Method tick = pc.getMethod("onGameTick", net.runelite.api.events.GameTick.class);

		// (a) Both events delivered while LOADING; the client's table does not have them on the LOGGED_IN tick.
		changed.invoke(plugin, new net.runelite.api.events.ItemContainerChanged(94, container(94, new Item(4151, 1))));
		changed.invoke(plugin, new net.runelite.api.events.ItemContainerChanged(93, container(93, new Item(385, 12), new Item(995, 5000))));
		T.that("login: no reading is taken while LOADING", last.apply(plugin) == null);
		st.set(GameState.LOGGED_IN);
		net.runelite.api.events.GameStateChanged in = new net.runelite.api.events.GameStateChanged();
		in.setGameState(GameState.LOGGED_IN);
		state.invoke(plugin, in);
		for (Runnable r : new ArrayList<>(ct.queue)) r.run();
		ct.queue.clear();
		LiveObservation a = last.apply(plugin);
		Map<Integer, Long> inv = new LinkedHashMap<>();
		inv.put(385, 12L); inv.put(995, 5000L);
		T.that("login (events while LOADING): worn items and inventory observed without the player changing anything",
			a != null && Collections.singletonMap(4151, 1L).equals(a.equipment()) && inv.equals(a.inventory()));

		// (b) A fresh login: nothing delivered yet; the table fills in later with no change event at all.
		net.runelite.api.events.GameStateChanged out = new net.runelite.api.events.GameStateChanged();
		out.setGameState(GameState.LOGIN_SCREEN);
		st.set(GameState.LOGIN_SCREEN);
		state.invoke(plugin, out);
		st.set(GameState.LOGGED_IN);
		state.invoke(plugin, in);
		for (Runnable r : new ArrayList<>(ct.queue)) r.run();
		ct.queue.clear();
		LiveObservation b0 = last.apply(plugin);
		T.that("login (nothing yet): the first reading leaves both unknown, never empty", b0 != null && b0.equipment() == null && b0.inventory() == null);
		c.containers.put(94, container(94));
		c.containers.put(93, container(93, new Item(1511, 27)));
		tick.invoke(plugin, new net.runelite.api.events.GameTick());
		LiveObservation b1 = last.apply(plugin);
		T.that("login (no change event): the next game tick observes them (worn verified empty, inventory read)",
			b1 != b0 && b1.equipment() != null && b1.equipment().isEmpty() && Collections.singletonMap(1511, 27L).equals(b1.inventory()));
		tick.invoke(plugin, new net.runelite.api.events.GameTick());
		tick.invoke(plugin, new net.runelite.api.events.GameTick());
		T.that("idle ticks with nothing new take no reading", last.apply(plugin) == b1);

		// (c) A container the client has created but not filled (getItems() null) is unknown, not a crash or empty.
		c.containers.clear();
		state.invoke(plugin, out);
		c.containers.put(93, container(93, (Item[]) null));
		st.set(GameState.LOGGED_IN);
		state.invoke(plugin, in);
		for (Runnable r : new ArrayList<>(ct.queue)) r.run();
		ct.queue.clear();
		LiveObservation n = last.apply(plugin);
		T.that("an unfilled container is unknown (no exception, never empty)", n != null && n.inventory() == null);

		// (d) Another account: account 5's delivered copy is never used for account 6.
		state.invoke(plugin, out);
		st.set(GameState.LOADING);
		c.containers.clear();
		changed.invoke(plugin, new net.runelite.api.events.ItemContainerChanged(93, container(93, new Item(385, 3))));
		c.hash = 6L;
		st.set(GameState.LOGGED_IN);
		state.invoke(plugin, in);
		for (Runnable r : new ArrayList<>(ct.queue)) r.run();
		ct.queue.clear();
		LiveObservation other = last.apply(plugin);
		T.that("another account never receives the previous account's delivered inventory", other != null
			&& other.accountKey().equals(LiveObservation.accountKey(6L)) && other.inventory() == null);
	}

	/**
	 * Owner P0-02 round 2 (native: clicking Materials, Gear or Settings froze input while the game kept running):
	 * RuneLite's AsyncBufferedImage.onLoaded runs its callback again, later on the client thread, for an image that has
	 * already loaded. A paint that asked for an item image with a repaint callback on every frame therefore scheduled
	 * the next full repaint itself, forever. Each image must be requested once and its callback run once, on load.
	 */
	/** Round 2 item identity: names, categories and prices come from RuneLite's ItemManager on the client thread. */
	private static void describe() throws Exception {
		Class<?> pc = Class.forName("com.feralenterprises.raccoon.playtest.r02.runelite.R02PlaytestPlugin");
		Object plugin = pc.getDeclaredConstructor().newInstance();
		net.runelite.client.game.ItemManager im = new net.runelite.client.game.ItemManager();
		im.names.put(4151, "Abyssal whip"); im.actions.put(4151, new String[] {null, "Wield", null, null, "Drop"}); im.prices.put(4151, 1_400_000L);
		im.names.put(385, "Shark"); im.actions.put(385, new String[] {"Eat", null, null, null, "Drop"}); im.prices.put(385, 900L);
		im.names.put(6570, "Fire cape"); im.actions.put(6570, new String[] {null, "Wear", null, null, "Drop"});
		inject(plugin, "itemManager", im);
		Method d = pc.getDeclaredMethod("describe", int.class);
		d.setAccessible(true);
		com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem whip = (com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem) d.invoke(plugin, 4151);
		com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem shark = (com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem) d.invoke(plugin, 385);
		com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem cape = (com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem) d.invoke(plugin, 6570);
		T.that("describe: cache name, action category and RuneLite price", "Abyssal whip".equals(whip.name()) && "Gear".equals(whip.group()) && whip.unitPrice() == 1_400_000L
			&& "Supplies".equals(shark.group()) && shark.unitPrice() == 900L);
		T.that("describe: an untradeable (price 0) item is unpriced, never 0 gp", "Fire cape".equals(cape.name()) && cape.unitPrice() == null);
		T.that("describe: an ID the cache does not know is undescribed", d.invoke(plugin, 99_999) == null);
		im.prices.put(6570, 1L);
		com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem later = (com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem) d.invoke(plugin, 6570);
		T.that("describe: a price that arrives later is used (prices are read each reading)", later.unitPrice() == 1L);
		FakeClient c = new FakeClient(() -> GameState.LOGGED_IN);
		c.hash = 9L;
		c.containers.put(94, container(94, new Item(4151, 1)));
		c.containers.put(93, container(93, new Item(385, 4)));
		Method observe = pc.getDeclaredMethod("observe", net.runelite.api.Client.class, Map.class, Instant.class, String.class, Map.class, Map.class, String.class,
			java.util.function.IntFunction.class, Map.class, boolean.class, boolean.class, Instant.class);
		observe.setAccessible(true);
		java.util.function.IntFunction<Object> f = id -> { try { return d.invoke(plugin, id); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); } };
		LiveObservation o = (LiveObservation) observe.invoke(null, c, Collections.singletonMap(6570, 1L), NOW, LiveObservation.accountKey(9L), null, null, null, f, null, false, false, NOW);
		T.that("observe: worn, inventory and bank IDs are described in the reading " + o.items().keySet(),
			o.items().keySet().containsAll(Arrays.asList(4151, 385, 6570)) && o.items().size() == 3);
	}

	/**
	 * Solis review of PR #14 (blocker), through the plugin's own event handlers: a BANK event whose container is missing,
	 * unfilled or still populating must never become the reading's bank; a stable full read does; a verified empty bank
	 * is a bank (empty), not absent; relog forgets it; another account never receives it.
	 */
	private static void bankGate() throws Exception {
		Class<?> pc = Class.forName("com.feralenterprises.raccoon.playtest.r02.runelite.R02PlaytestPlugin");
		java.util.function.Function<Object, LiveObservation> last = pl -> {
			try { Method m = pc.getDeclaredMethod("lastReading"); m.setAccessible(true); return (LiveObservation) m.invoke(pl); }
			catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
		};
		AtomicReference<GameState> st = new AtomicReference<>(GameState.LOGGED_IN);
		FakeClient c = new FakeClient(st::get);
		c.hash = 5L;
		Object plugin = pc.getDeclaredConstructor().newInstance();
		net.runelite.client.game.ItemManager im = new net.runelite.client.game.ItemManager();
		for (int id : new int[] {995, 1511, 4151, 385}) im.names.put(id, "Item " + id);
		inject(plugin, "client", c);
		inject(plugin, "clientThread", new net.runelite.client.callback.ClientThread());
		inject(plugin, "itemManager", im);
		Properties p = new Properties();
		p.setProperty(HostLifecycle.MODE, HostLifecycle.MODE_PLAY);
		inject(plugin, "host", new HostLifecycle(p, new DefaultFontSource(), null, LiveTests.class.getClassLoader(), new JPanel(), new JPanel()));
		Method changed = pc.getMethod("onItemContainerChanged", net.runelite.api.events.ItemContainerChanged.class);
		Method tick = pc.getMethod("onGameTick", net.runelite.api.events.GameTick.class);
		Method state = pc.getMethod("onGameStateChanged", net.runelite.api.events.GameStateChanged.class);
		c.containers.put(93, container(93, new Item(385, 2)));
		c.containers.put(94, container(94));
		tick.invoke(plugin, new net.runelite.api.events.GameTick()); // first reading, no bank yet
		c.visible.addAll(Arrays.asList(0x000c_0001, 0x000c_000c));

		// Null container (the event delivered none and the client has none).
		changed.invoke(plugin, new net.runelite.api.events.ItemContainerChanged(95, null));
		T.that("bank gate: a null bank container never becomes a bank (not even an empty one)", last.apply(plugin).bank() == null);
		// Unfilled container.
		c.containers.put(95, container(95, (Item[]) null));
		changed.invoke(plugin, new net.runelite.api.events.ItemContainerChanged(95, c.containers.get(95)));
		tick.invoke(plugin, new net.runelite.api.events.GameTick());
		T.that("bank gate: an unfilled bank container (items not received) is not a bank", last.apply(plugin).bank() == null);
		// Still populating: 2 slots while the tab counts say 920.
		c.containers.put(95, container(95, new Item(995, 1_000_000), new Item(1511, 85)));
		c.varbits.put(4171, 900); c.varbits.put(4172, 20);
		changed.invoke(plugin, new net.runelite.api.events.ItemContainerChanged(95, c.containers.get(95)));
		tick.invoke(plugin, new net.runelite.api.events.GameTick());
		T.that("bank gate: a partially populated bank (2 of 920 slots) is not a bank", last.apply(plugin).bank() == null);
		// Fully populated and stable.
		c.varbits.clear(); c.varbits.put(4171, 2);
		changed.invoke(plugin, new net.runelite.api.events.ItemContainerChanged(95, c.containers.get(95)));
		T.that("bank gate: one full read is not yet accepted (stability witness)", last.apply(plugin).bank() == null);
		tick.invoke(plugin, new net.runelite.api.events.GameTick());
		LiveObservation ok = last.apply(plugin);
		Map<Integer, Long> expect = new LinkedHashMap<>();
		expect.put(995, 1_000_000L); expect.put(1511, 85L);
		T.that("bank gate: the stable full read on the next tick is the bank, with exact quantities and its descriptions",
			ok.bank() != null && ok.bank().equals(expect) && ok.items().containsKey(1511));
		int before995 = im.lookups.getOrDefault(995, 0), before1511 = im.lookups.getOrDefault(1511, 0);
		Method stat = pc.getMethod("onStatChanged", net.runelite.api.events.StatChanged.class);
		for (int i = 0; i < 10; i++) stat.invoke(plugin, new net.runelite.api.events.StatChanged(Skill.ATTACK));
		T.that("bank: ten XP drops look up no bank item again (definitions and prices were made once, on acceptance)",
			im.lookups.getOrDefault(995, 0) == before995 && im.lookups.getOrDefault(1511, 0) == before1511 && expect.equals(last.apply(plugin).bank())
			&& last.apply(plugin).items().containsKey(1511));
		// A later partial event (Bank Tags rebuild, populating again) keeps the accepted bank.
		c.containers.put(95, container(95, new Item(995, 1)));
		c.varbits.put(4171, 2);
		changed.invoke(plugin, new net.runelite.api.events.ItemContainerChanged(95, c.containers.get(95)));
		tick.invoke(plugin, new net.runelite.api.events.GameTick());
		T.that("bank gate: a populating read after acceptance keeps the previous bank", expect.equals(last.apply(plugin).bank()));
		// PIN open: rejected.
		c.visible.add(0x00d5_0000);
		c.containers.put(95, container(95));
		c.varbits.clear();
		for (int i = 0; i < 4; i++) { changed.invoke(plugin, new net.runelite.api.events.ItemContainerChanged(95, c.containers.get(95))); tick.invoke(plugin, new net.runelite.api.events.GameTick()); }
		T.that("bank gate: nothing is read while the bank PIN is open", expect.equals(last.apply(plugin).bank()));
		c.visible.remove(0x00d5_0000);
		// Legitimately empty bank: three identical reads.
		changed.invoke(plugin, new net.runelite.api.events.ItemContainerChanged(95, c.containers.get(95)));
		tick.invoke(plugin, new net.runelite.api.events.GameTick());
		T.that("bank gate: an empty bank needs the longer witness", expect.equals(last.apply(plugin).bank()));
		tick.invoke(plugin, new net.runelite.api.events.GameTick());
		LiveObservation empty = last.apply(plugin);
		T.that("bank gate: a verified empty bank is a bank with no items (distinct from absent)", empty.bank() != null && empty.bank().isEmpty());
		// Relog, then another account: nothing carries over.
		net.runelite.api.events.GameStateChanged out = new net.runelite.api.events.GameStateChanged();
		out.setGameState(GameState.LOGIN_SCREEN);
		st.set(GameState.LOGIN_SCREEN);
		state.invoke(plugin, out);
		c.hash = 6L;
		st.set(GameState.LOGGED_IN);
		c.visible.clear();
		tick.invoke(plugin, new net.runelite.api.events.GameTick());
		LiveObservation other = last.apply(plugin);
		T.that("bank gate: after relog the other account's reading carries no bank", other != null && other.accountKey().equals(LiveObservation.accountKey(6L)) && other.bank() == null);
	}

	/**
	 * Solis follow-up at 8852d6f: a bank opening whose first read was rejected (not ready) or that delivered no BANK
	 * event must still be witnessed by bounded per-tick reads while it stays open; once accepted, idle ticks republish
	 * nothing; closing and reopening with unchanged contents refreshes the bank's time.
	 */
	private static void bankPolling() throws Exception {
		Class<?> pc = Class.forName("com.feralenterprises.raccoon.playtest.r02.runelite.R02PlaytestPlugin");
		java.util.function.Function<Object, LiveObservation> last = pl -> {
			try { Method m = pc.getDeclaredMethod("lastReading"); m.setAccessible(true); return (LiveObservation) m.invoke(pl); }
			catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
		};
		FakeClient c = new FakeClient(() -> GameState.LOGGED_IN);
		c.hash = 5L;
		Object plugin = pc.getDeclaredConstructor().newInstance();
		net.runelite.client.game.ItemManager im = new net.runelite.client.game.ItemManager();
		im.names.put(995, "Coins"); im.names.put(1511, "Logs");
		inject(plugin, "client", c);
		inject(plugin, "clientThread", new net.runelite.client.callback.ClientThread());
		inject(plugin, "itemManager", im);
		Properties p = new Properties();
		p.setProperty(HostLifecycle.MODE, HostLifecycle.MODE_PLAY);
		inject(plugin, "host", new HostLifecycle(p, new DefaultFontSource(), null, LiveTests.class.getClassLoader(), new JPanel(), new JPanel()));
		Method changed = pc.getMethod("onItemContainerChanged", net.runelite.api.events.ItemContainerChanged.class);
		Method tick = pc.getMethod("onGameTick", net.runelite.api.events.GameTick.class);
		Runnable t = () -> { try { tick.invoke(plugin, new net.runelite.api.events.GameTick()); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); } };
		c.containers.put(93, container(93));
		c.containers.put(94, container(94));
		t.run();
		// (a) The first BANK event arrives while the item widget is not ready yet; no further BANK event follows.
		c.visible.add(0x000c_0001);
		c.containers.put(95, container(95, new Item(995, 7), new Item(1511, 3)));
		c.varbits.put(4171, 2);
		changed.invoke(plugin, new net.runelite.api.events.ItemContainerChanged(95, c.containers.get(95)));
		T.that("bank polling: the first event, rejected (widget not ready), is no bank", last.apply(plugin).bank() == null);
		c.visible.add(0x000c_000c);
		t.run();
		T.that("bank polling: one later tick is not yet a witness", last.apply(plugin).bank() == null);
		t.run();
		LiveObservation a = last.apply(plugin);
		T.that("bank polling: per-tick reads while open witness it without another BANK event", a.bank() != null && a.bank().get(995) == 7L);
		for (int i = 0; i < 5; i++) t.run();
		T.that("bank polling: idle ticks after acceptance republish nothing", last.apply(plugin) == a);
		// (b) Closed, then reopened with the same contents (no event): a new witness, a newer bank time.
		c.visible.clear();
		t.run();
		Thread.sleep(5);
		c.visible.addAll(Arrays.asList(0x000c_0001, 0x000c_000c));
		t.run();
		T.that("bank polling: a reopen is not accepted on its first tick", last.apply(plugin).bankObservedAt().equals(a.bankObservedAt()));
		t.run();
		LiveObservation r = last.apply(plugin);
		T.that("bank polling: a witnessed reopen refreshes the bank's time even with unchanged contents", r.bank().equals(a.bank()) && r.bankObservedAt().isAfter(a.bankObservedAt()));
		// (c) Opened with no event at all (the container is already there).
		Object p2 = pc.getDeclaredConstructor().newInstance();
		inject(p2, "client", c);
		inject(p2, "clientThread", new net.runelite.client.callback.ClientThread());
		inject(p2, "itemManager", im);
		inject(p2, "host", new HostLifecycle(p, new DefaultFontSource(), null, LiveTests.class.getClassLoader(), new JPanel(), new JPanel()));
		for (int i = 0; i < 3; i++) tick.invoke(p2, new net.runelite.api.events.GameTick());
		T.that("bank polling: an opening without any BANK event is witnessed by per-tick reads", last.apply(p2) != null && last.apply(p2).bank() != null);
	}

	/**
	 * Owner native at 06c7155: with nothing worn, Equipment stayed Pending (the server sends no worn container). After
	 * the login sync and a few stable ticks, a missing worn container with an appearance showing no equipped item is a
	 * verified empty; earlier, or with an equipped item in the appearance, it stays unknown.
	 */
	/**
	 * R02 Current Activity: in PLAY the glue passes Burrow's engine (here the recording double of that name) game
	 * messages only, XP gains from the game's own totals (first total a baseline), the inventory, and per tick the bank,
	 * tile, animation and exactly the vars the engine names; another account rebinds; the login screen unbinds. REVIEW
	 * passes nothing.
	 */
	private static void activityGlue() throws Exception {
		List<String> calls = com.feralenterprises.raccoon.playtest.r02.combat.BurrowActivityFeed.CALLS;
		Class<?> pc = Class.forName("com.feralenterprises.raccoon.playtest.r02.runelite.R02PlaytestPlugin");
		for (String mode : new String[] {null, HostLifecycle.MODE_PLAY}) {
			calls.clear();
			AtomicReference<GameState> st = new AtomicReference<>(GameState.LOGGED_IN);
			FakeClient c = new FakeClient(st::get);
			c.hash = 5L;
			c.name = "Feralologist";
			c.at = new net.runelite.api.coords.WorldPoint(3200, 3201, 0);
			c.animation = 879;
			c.varbits.put(4171, 7);
			c.varps.put(300, 9);
			c.xp.put(Skill.WOODCUTTING, 1000);
			c.xp.put(Skill.AGILITY, -1);
			c.containers.put(93, container(93, new Item(1521, 2)));
			Object plugin = pc.getDeclaredConstructor().newInstance();
			inject(plugin, "client", c);
			inject(plugin, "clientThread", new net.runelite.client.callback.ClientThread());
			inject(plugin, "itemManager", new net.runelite.client.game.ItemManager());
			Properties p = new Properties();
			if (mode != null) p.setProperty(HostLifecycle.MODE, mode);
			HostLifecycle h = new HostLifecycle(p, new DefaultFontSource(), null, LiveTests.class.getClassLoader(), new JPanel(), new JPanel());
			inject(plugin, "host", h);
			Method tick = pc.getMethod("onGameTick", net.runelite.api.events.GameTick.class);
			Method chat = pc.getMethod("onChatMessage", net.runelite.api.events.ChatMessage.class);
			Method stat = pc.getMethod("onStatChanged", net.runelite.api.events.StatChanged.class);
			tick.invoke(plugin, new net.runelite.api.events.GameTick());
			chat.invoke(plugin, new net.runelite.api.events.ChatMessage(() -> 41, net.runelite.api.ChatMessageType.SPAM, "You get some oak logs."));
			chat.invoke(plugin, new net.runelite.api.events.ChatMessage(() -> 42, net.runelite.api.ChatMessageType.PUBLICCHAT, "someone typed this"));
			stat.invoke(plugin, new net.runelite.api.events.StatChanged(Skill.WOODCUTTING));
			c.xp.put(Skill.WOODCUTTING, 1037);
			stat.invoke(plugin, new net.runelite.api.events.StatChanged(Skill.WOODCUTTING));
			if (mode == null) {
				T.that("activity glue REVIEW: nothing is passed to Current Activity " + calls, calls.isEmpty());
				continue;
			}
			c.xp.put(Skill.AGILITY, 80_508_790);
			stat.invoke(plugin, new net.runelite.api.events.StatChanged(Skill.AGILITY));
			c.xp.put(Skill.AGILITY, 0);
			stat.invoke(plugin, new net.runelite.api.events.StatChanged(Skill.AGILITY));
			c.xp.put(Skill.AGILITY, 80_508_793);
			stat.invoke(plugin, new net.runelite.api.events.StatChanged(Skill.AGILITY));
			T.that("activity glue PLAY: initial skill totals and transient rollbacks cannot replay account XP",
				calls.stream().filter(x -> x.startsWith("xp Agility")).collect(java.util.stream.Collectors.toList())
					.equals(List.of("xp Agility +3 =80508793")));
			List<String> got = new ArrayList<>(calls);
			T.that("activity glue PLAY: bound to the signed-in account by its opaque key " + got, got.size() > 0 && got.get(0).equals("login " + LiveObservation.accountKey(5L)));
			T.that("activity glue PLAY: the carried inventory at binding " + got, got.contains("inventory {1521=2}"));
			T.that("activity glue PLAY: tick with bank, tile, animation and exactly the engine's vars " + got,
				got.stream().anyMatch(x -> x.startsWith("tick bank=false at=3200,3201,0 anim=879 vars=") && x.contains("=7") && x.contains("=9")));
			T.that("activity glue PLAY: game messages only (public chat ignored) " + got, got.contains("chat You get some oak logs.") && got.stream().noneMatch(x -> x.contains("someone typed")));
			T.that("activity glue PLAY: XP is a gain from the game's own total; an unchanged total is not a gain " + got,
				got.contains("xp Woodcutting +37 =1037") && got.stream().filter(x -> x.startsWith("xp Woodcutting")).count() == 1);
			calls.clear();
			c.hash = 6L;
			tick.invoke(plugin, new net.runelite.api.events.GameTick());
			T.that("activity glue PLAY: another account rebinds before anything else is passed " + calls, calls.size() > 0 && calls.get(0).equals("login " + LiveObservation.accountKey(6L)));
			calls.clear();
			st.set(GameState.LOGIN_SCREEN);
			net.runelite.api.events.GameStateChanged ev = new net.runelite.api.events.GameStateChanged();
			ev.setGameState(GameState.LOGIN_SCREEN);
			pc.getMethod("onGameStateChanged", net.runelite.api.events.GameStateChanged.class).invoke(plugin, ev);
			chat.invoke(plugin, new net.runelite.api.events.ChatMessage(() -> 43, net.runelite.api.ChatMessageType.GAMEMESSAGE, "late"));
			T.that("activity glue PLAY: the login screen unbinds; nothing is passed afterwards " + calls, calls.equals(Collections.singletonList("logout")));
		}
	}

	private static void wornEmpty() throws Exception {
		Class<?> pc = Class.forName("com.feralenterprises.raccoon.playtest.r02.runelite.R02PlaytestPlugin");
		java.util.function.Function<Object, LiveObservation> last = pl -> {
			try { Method m = pc.getDeclaredMethod("lastReading"); m.setAccessible(true); return (LiveObservation) m.invoke(pl); }
			catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
		};
		java.util.function.Supplier<Object> make = () -> {
			try { return pc.getDeclaredConstructor().newInstance(); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
		};
		Properties p = new Properties();
		p.setProperty(HostLifecycle.MODE, HostLifecycle.MODE_PLAY);
		Method tick = pc.getMethod("onGameTick", net.runelite.api.events.GameTick.class);
		int[] kitsOnly = {0, 0, 0, 0, 256 + 18, 0, 256 + 26, 256 + 36, 256 + 0, 256 + 33, 256 + 42, 256 + 10};
		int[] wearingWhip = kitsOnly.clone();
		wearingWhip[3] = 2048 + 4151;
		for (int variant = 0; variant < 3; variant++) {
			FakeClient c = new FakeClient(() -> GameState.LOGGED_IN);
			c.hash = 5L;
			c.containers.put(93, container(93, new Item(385, 3)));
			c.appearance = variant == 1 ? wearingWhip : variant == 2 ? null : kitsOnly;
			Object plugin = make.get();
			inject(plugin, "client", c);
			inject(plugin, "clientThread", new net.runelite.client.callback.ClientThread());
			inject(plugin, "itemManager", new net.runelite.client.game.ItemManager());
			inject(plugin, "host", new HostLifecycle(p, new DefaultFontSource(), null, LiveTests.class.getClassLoader(), new JPanel(), new JPanel()));
			for (int i = 0; i < 3; i++) tick.invoke(plugin, new net.runelite.api.events.GameTick());
			if (variant == 0) T.that("nothing worn: unknown until the login sync has settled", last.apply(plugin).equipment() == null);
			for (int i = 0; i < 10; i++) tick.invoke(plugin, new net.runelite.api.events.GameTick());
			LiveObservation o = last.apply(plugin);
			if (variant == 0) T.that("nothing worn: after the settle ticks, verified empty (appearance shows no equipped item)", o.equipment() != null && o.equipment().isEmpty());
			if (variant == 1) T.that("worn container missing but the appearance shows an equipped item: still unknown, never empty", o.equipment() == null);
			if (variant == 2) T.that("appearance unreadable: still unknown, never empty", o.equipment() == null);
			if (variant == 0) {
				c.containers.put(94, container(94, new Item(4151, 1)));
				pc.getMethod("onItemContainerChanged", net.runelite.api.events.ItemContainerChanged.class)
					.invoke(plugin, new net.runelite.api.events.ItemContainerChanged(94, c.containers.get(94)));
				T.that("then equipping an item is read from the real container", Collections.singletonMap(4151, 1L).equals(last.apply(plugin).equipment()));
			}
		}
		FakeClient c = new FakeClient(() -> GameState.LOGGED_IN);
		c.hash = 5L;
		c.appearance = kitsOnly;
		Object plugin = make.get();
		inject(plugin, "client", c);
		inject(plugin, "clientThread", new net.runelite.client.callback.ClientThread());
		inject(plugin, "itemManager", new net.runelite.client.game.ItemManager());
		inject(plugin, "host", new HostLifecycle(p, new DefaultFontSource(), null, LiveTests.class.getClassLoader(), new JPanel(), new JPanel()));
		for (int i = 0; i < 12; i++) tick.invoke(plugin, new net.runelite.api.events.GameTick());
		T.that("nothing worn but the inventory has not arrived either (login sync not done): still unknown", last.apply(plugin).equipment() == null);
		emptyLogin();
	}

	/**
	 * NATIVE-AUDIT-001 F-01, owner native at 8a14db6 (run-20261201-232409): a login with nothing worn and nothing carried
	 * receives neither container, so Raccoon reported both unknown for 30+ minutes; a populated login received both in
	 * 256 ms. After the settle ticks, a missing inventory whose shown 28-slot grid holds no item is verified empty, which
	 * then lets the existing appearance rule settle worn items. Hidden, unbuilt or occupied grids stay unknown.
	 */
	private static void emptyLogin() throws Exception {
		Class<?> pc = Class.forName("com.feralenterprises.raccoon.playtest.r02.runelite.R02PlaytestPlugin");
		java.util.function.Function<Object, LiveObservation> last = pl -> {
			try { Method m = pc.getDeclaredMethod("lastReading"); m.setAccessible(true); return (LiveObservation) m.invoke(pl); }
			catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
		};
		Properties p = new Properties();
		p.setProperty(HostLifecycle.MODE, HostLifecycle.MODE_PLAY);
		Method tick = pc.getMethod("onGameTick", net.runelite.api.events.GameTick.class);
		int[] kitsOnly = {0, 0, 0, 0, 256 + 18, 0, 256 + 26, 256 + 36, 256 + 0, 256 + 33, 256 + 42, 256 + 10};
		int[] emptyGrid = new int[28];
		java.util.Arrays.fill(emptyGrid, 6512);
		int[] minusOnes = new int[28];
		java.util.Arrays.fill(minusOnes, -1);
		int[] oneShark = emptyGrid.clone();
		oneShark[0] = 385;
		// variant: 0 empty grid (6512), 1 empty grid (-1), 2 grid hidden, 3 grid not built, 4 grid shows an item, 5 27 slots
		for (int variant = 0; variant < 6; variant++) {
			FakeClient c = new FakeClient(() -> GameState.LOGGED_IN);
			c.hash = 5L;
			c.appearance = kitsOnly;
			c.inventoryGrid = variant == 1 ? minusOnes : variant == 3 ? null : variant == 4 ? oneShark : variant == 5 ? java.util.Arrays.copyOf(emptyGrid, 27) : emptyGrid;
			c.inventoryGridHidden = variant == 2;
			Object plugin = pc.getDeclaredConstructor().newInstance();
			inject(plugin, "client", c);
			inject(plugin, "clientThread", new net.runelite.client.callback.ClientThread());
			inject(plugin, "itemManager", new net.runelite.client.game.ItemManager());
			inject(plugin, "host", new HostLifecycle(p, new DefaultFontSource(), null, LiveTests.class.getClassLoader(), new JPanel(), new JPanel()));
			for (int i = 0; i < 3; i++) tick.invoke(plugin, new net.runelite.api.events.GameTick());
			LiveObservation early = last.apply(plugin);
			T.that("empty login v" + variant + ": unknown before the settle ticks", early.inventory() == null && early.equipment() == null);
			for (int i = 0; i < 10; i++) tick.invoke(plugin, new net.runelite.api.events.GameTick());
			LiveObservation o = last.apply(plugin);
			if (variant <= 1) {
				T.that("empty login v" + variant + ": inventory verified empty from the shown empty grid", o.inventory() != null && o.inventory().isEmpty());
				T.that("empty login v" + variant + ": worn then verified empty from the appearance", o.equipment() != null && o.equipment().isEmpty());
			} else {
				T.that("empty login v" + variant + ": no positive grid evidence: inventory still unknown, never empty", o.inventory() == null);
				T.that("empty login v" + variant + ": worn stays unknown without an inventory", o.equipment() == null);
			}
			if (variant == 0) {
				c.containers.put(93, container(93, new Item(385, 1)));
				pc.getMethod("onItemContainerChanged", net.runelite.api.events.ItemContainerChanged.class)
					.invoke(plugin, new net.runelite.api.events.ItemContainerChanged(93, c.containers.get(93)));
				T.that("empty login: a withdrawal is then read from the real container", Collections.singletonMap(385, 1L).equals(last.apply(plugin).inventory()));
			}
		}
		emptyLoginHardening();
	}

	/**
	 * NATIVE-AUDIT-002 F-01 (Solis review): an empty inventory never proves empty equipment on its own; worn items keep
	 * their own evidence (the container, else the appearance). Unreadable grids stay unknown; a relog never inherits a
	 * settled-empty reading.
	 */
	private static void emptyLoginHardening() throws Exception {
		Class<?> pc = Class.forName("com.feralenterprises.raccoon.playtest.r02.runelite.R02PlaytestPlugin");
		java.util.function.Function<Object, LiveObservation> last = pl -> {
			try { Method m = pc.getDeclaredMethod("lastReading"); m.setAccessible(true); return (LiveObservation) m.invoke(pl); }
			catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
		};
		Properties p = new Properties();
		p.setProperty(HostLifecycle.MODE, HostLifecycle.MODE_PLAY);
		Method tick = pc.getMethod("onGameTick", net.runelite.api.events.GameTick.class);
		Method state = pc.getMethod("onGameStateChanged", net.runelite.api.events.GameStateChanged.class);
		int[] kitsOnly = {0, 0, 0, 0, 256 + 18, 0, 256 + 26, 256 + 36, 256 + 0, 256 + 33, 256 + 42, 256 + 10};
		int[] wearingWhip = kitsOnly.clone();
		wearingWhip[3] = 2048 + 4151;
		int[] emptyGrid = new int[28];
		java.util.Arrays.fill(emptyGrid, 6512);
		java.util.function.Supplier<Object[]> fresh = () -> {
			try {
				AtomicReference<GameState> st = new AtomicReference<>(GameState.LOGGED_IN);
				FakeClient c = new FakeClient(st::get);
				c.hash = 5L;
				Object plugin = pc.getDeclaredConstructor().newInstance();
				inject(plugin, "client", c);
				inject(plugin, "clientThread", new net.runelite.client.callback.ClientThread());
				inject(plugin, "itemManager", new net.runelite.client.game.ItemManager());
				inject(plugin, "host", new HostLifecycle(p, new DefaultFontSource(), null, LiveTests.class.getClassLoader(), new JPanel(), new JPanel()));
				return new Object[] {c, plugin, st};
			} catch (Exception e) { throw new IllegalStateException(e); }
		};
		// Worn gear, empty inventory: worn from its own container; the inventory settles empty from the grid.
		Object[] a = fresh.get();
		FakeClient c = (FakeClient) a[0];
		c.appearance = wearingWhip;
		c.containers.put(94, container(94, new Item(4151, 1)));
		c.inventoryGrid = emptyGrid;
		for (int i = 0; i < 13; i++) tick.invoke(a[1], new net.runelite.api.events.GameTick());
		LiveObservation o = last.apply(a[1]);
		T.that("worn gear + empty inventory: worn read from its container", Collections.singletonMap(4151, 1L).equals(o.equipment()));
		T.that("worn gear + empty inventory: inventory verified empty", o.inventory() != null && o.inventory().isEmpty());
		// Worn container missing but the appearance shows a weapon: the empty grid settles the inventory only.
		a = fresh.get();
		c = (FakeClient) a[0];
		c.appearance = wearingWhip;
		c.inventoryGrid = emptyGrid;
		for (int i = 0; i < 13; i++) tick.invoke(a[1], new net.runelite.api.events.GameTick());
		o = last.apply(a[1]);
		T.that("empty grid never proves empty equipment: appearance shows a weapon, worn stays unknown", o.equipment() == null);
		T.that("... while the inventory is verified empty", o.inventory() != null && o.inventory().isEmpty());
		// Appearance unreadable with an empty grid: inventory empty, worn unknown.
		a = fresh.get();
		c = (FakeClient) a[0];
		c.appearance = null;
		c.name = "Feralologist";
		c.inventoryGrid = emptyGrid;
		for (int i = 0; i < 13; i++) tick.invoke(a[1], new net.runelite.api.events.GameTick());
		o = last.apply(a[1]);
		T.that("appearance unreadable + empty grid: worn unknown", o.equipment() == null);
		// A grid with an unreadable (null) slot: unknown.
		a = fresh.get();
		c = (FakeClient) a[0];
		c.appearance = kitsOnly;
		c.inventoryGrid = emptyGrid;
		c.inventoryGridNullSlot = 5;
		for (int i = 0; i < 13; i++) tick.invoke(a[1], new net.runelite.api.events.GameTick());
		o = last.apply(a[1]);
		T.that("grid with an unreadable slot: inventory and worn stay unknown", o.inventory() == null && o.equipment() == null);
		// Relog: settled empty, log out, log back in populated: the new login never shows the old empty reading.
		a = fresh.get();
		c = (FakeClient) a[0];
		@SuppressWarnings("unchecked") AtomicReference<GameState> st = (AtomicReference<GameState>) a[2];
		c.appearance = kitsOnly;
		c.inventoryGrid = emptyGrid;
		for (int i = 0; i < 13; i++) tick.invoke(a[1], new net.runelite.api.events.GameTick());
		T.that("relog: first login settled empty", last.apply(a[1]).inventory() != null && last.apply(a[1]).inventory().isEmpty());
		st.set(GameState.LOGIN_SCREEN);
		net.runelite.api.events.GameStateChanged out = new net.runelite.api.events.GameStateChanged();
		out.setGameState(GameState.LOGIN_SCREEN);
		state.invoke(a[1], out);
		st.set(GameState.LOGGED_IN);
		c.inventoryGrid = null; // the grid is rebuilt after login
		for (int i = 0; i < 3; i++) tick.invoke(a[1], new net.runelite.api.events.GameTick());
		o = last.apply(a[1]);
		T.that("relog: the earlier empty reading is not inherited before the new login settles", o == null || o.inventory() == null);
		c.containers.put(93, container(93, new Item(385, 2)));
		c.inventoryGrid = emptyGrid.clone();
		c.inventoryGrid[0] = 385;
		for (int i = 0; i < 13; i++) tick.invoke(a[1], new net.runelite.api.events.GameTick());
		T.that("relog: the populated login is read from its container", Collections.singletonMap(385, 2L).equals(last.apply(a[1]).inventory()));
		// Workstream A (PR #59's account guard): a different account on the same client, without a login screen, never
		// inherits the earlier account's settled-empty inventory before its own settle ticks.
		a = fresh.get();
		c = (FakeClient) a[0];
		c.appearance = kitsOnly;
		c.inventoryGrid = emptyGrid;
		for (int i = 0; i < 13; i++) tick.invoke(a[1], new net.runelite.api.events.GameTick());
		T.that("account switch: first account settled empty", last.apply(a[1]).inventory() != null && last.apply(a[1]).inventory().isEmpty());
		c.hash = 6L;
		for (int i = 0; i < 3; i++) tick.invoke(a[1], new net.runelite.api.events.GameTick());
		Method read = pc.getDeclaredMethod("readLive");
		read.setAccessible(true);
		read.invoke(a[1]); // any new reading (an event would trigger the same read)
		LiveObservation sw = last.apply(a[1]);
		T.that("account switch: the new reading is the new account's", sw != null && sw.accountKey().equals(LiveObservation.accountKey(6L)));
		T.that("account switch: no inherited empty inventory before the new account settles", sw.inventory() == null);
		for (int i = 0; i < 13; i++) tick.invoke(a[1], new net.runelite.api.events.GameTick());
		T.that("account switch: the new account then settles from its own grid", last.apply(a[1]).inventory() != null && last.apply(a[1]).inventory().isEmpty()
			&& last.apply(a[1]).accountKey().equals(LiveObservation.accountKey(6L)));
		// The native evidence line: counts only.
		Method summary = pc.getDeclaredMethod("inventoryGridSummary", net.runelite.api.Client.class);
		summary.setAccessible(true);
		c.inventoryGrid = emptyGrid;
		c.inventoryGridNullSlot = -1;
		String g = (String) summary.invoke(null, c);
		T.that("grid summary records counts only " + g, g.equals("shown=true slots=28 blank6512=28 minus1=0 item=0"));
		c.inventoryGrid = emptyGrid.clone();
		c.inventoryGrid[3] = 4151;
		g = (String) summary.invoke(null, c);
		T.that("grid summary never records an item id " + g, !g.contains("4151") && g.contains("item=1"));
	}

	private static void itemImages() throws Exception {
		Class<?> na = Class.forName("com.feralenterprises.raccoon.playtest.r02.runelite.NativeAssets");
		java.lang.reflect.Constructor<?> k = na.getDeclaredConstructor(net.runelite.client.game.SpriteManager.class, net.runelite.client.game.ItemManager.class);
		k.setAccessible(true);
		net.runelite.client.game.ItemManager im = new net.runelite.client.game.ItemManager();
		List<Runnable> clientThread = new ArrayList<>();
		im.clientThread = clientThread::add;
		com.feralenterprises.raccoon.ui.asset.AssetProvider assets = (com.feralenterprises.raccoon.ui.asset.AssetProvider) k.newInstance(new net.runelite.client.game.SpriteManager(), im);
		Method byName = na.getDeclaredMethod("byName", String.class, Runnable.class);
		byName.setAccessible(true);
		int[] repaints = {0};
		Runnable repaint = () -> repaints[0]++;
		for (int frame = 0; frame < 50; frame++) { assets.item(4151, 1, repaint); byName.invoke(assets, "item-4151-abyssal-whip", repaint); }
		net.runelite.client.util.AsyncBufferedImage img = im.images.get("4151:1:false");
		T.that("item image: requested from ItemManager once for 100 paints, one load listener (" + im.imageCalls + " calls, " + (img == null ? -1 : img.waiting()) + " listeners)",
			im.imageCalls == 1 && img != null && img.waiting() == 1);
		img.loaded();
		for (Runnable r : new ArrayList<>(clientThread)) r.run();
		clientThread.clear();
		T.that("item image: its waiting repaint runs once when it loads (" + repaints[0] + ")", repaints[0] == 1);
		for (int frame = 0; frame < 100; frame++) { assets.item(4151, 1, repaint); byName.invoke(assets, "item-4151-abyssal-whip", repaint); }
		T.that("item image: paints after it loaded schedule nothing (no repaint loop: " + clientThread.size() + " queued, " + repaints[0] + " repaints)",
			clientThread.isEmpty() && repaints[0] == 1);
		java.awt.image.BufferedImage annotated = assets.item(995, 250_000, repaint);
		java.awt.image.BufferedImage plain = new com.feralenterprises.raccoon.playtest.r02.host.HostAssets(
			com.feralenterprises.raccoon.playtest.r02.shared.R02Assets.none(), assets).itemIcon(995, 250_000, repaint);
		T.that("bank item image keeps the stack variant and omits the embedded quantity",
			plain != annotated && plain == im.images.get("995:250000:false") && annotated == im.images.get("995:250000:true"));
		T.that("plain stack image uses a distinct cached entry across repeated paints",
			plain == assets.itemIcon(995, 250_000, repaint) && im.images.get("995:250000:false").waiting() == 1);
		for (int i = 0; i < 6000; i++) assets.item(10_000 + i, 1, null);
		Method count = na.getDeclaredMethod("itemImageCount");
		count.setAccessible(true);
		T.that("item image: the per-image table stays bounded (" + count.invoke(assets) + ")", (Integer) count.invoke(assets) <= 4096);
	}

	/** P0-02 round 2: a blocked EDT is recorded with its own code frames (native evidence for any remaining freeze). */
	private static void watchdog() throws Exception {
		List<String[]> events = Collections.synchronizedList(new ArrayList<>());
		Path logDir = Files.createTempDirectory("r02-watchdog");
		com.feralenterprises.raccoon.playtest.r02.host.RunRecord hostLog = com.feralenterprises.raccoon.playtest.r02.host.RunRecord.in(logDir);
		hostLog.event("start", "watchdog regression");
		Method watchdogRecord = hostLog.getClass().getDeclaredMethod("watchdogRecord");
		watchdogRecord.setAccessible(true);
		com.feralenterprises.raccoon.playtest.r02.host.RunRecord log =
			(com.feralenterprises.raccoon.playtest.r02.host.RunRecord) watchdogRecord.invoke(hostLog);
		java.util.concurrent.CountDownLatch inFlight = new java.util.concurrent.CountDownLatch(1);
		java.util.concurrent.CountDownLatch summary = new java.util.concurrent.CountDownLatch(1);
		java.util.concurrent.CompletableFuture<Void> releaseSummary = new java.util.concurrent.CompletableFuture<>();
		java.util.concurrent.CountDownLatch summaryWritten = new java.util.concurrent.CountDownLatch(1);
		com.feralenterprises.raccoon.playtest.r02.host.EdtWatchdog w = new com.feralenterprises.raccoon.playtest.r02.host.EdtWatchdog((e, d) -> {
			events.add(new String[] {e, d});
			if (e.equals("edt-stall-summary")) {
				summary.countDown();
				releaseSummary.join();
			}
			log.event(e, d);
			if (e.equals("edt-stall-summary")) summaryWritten.countDown();
			if (e.equals("edt-stall-in-progress") && d.contains("blockEdtUntilReleased")) inFlight.countDown();
		});
		w.start();
		Thread.sleep(300);
		SwingUtilities.invokeAndWait(LiveTests::blockTheEdtForTheWatchdog);
		Thread.sleep(400);
		// A persistent freeze must leave useful evidence before the EDT is released.
		java.util.concurrent.CountDownLatch entered = new java.util.concurrent.CountDownLatch(1);
		java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);
		SwingUtilities.invokeLater(() -> blockEdtUntilReleased(entered, release));
		try {
			T.that("watchdog: persistent block entered", entered.await(5, java.util.concurrent.TimeUnit.SECONDS));
			T.that("watchdog: records a stall before EDT recovery", inFlight.await(5, java.util.concurrent.TimeUnit.SECONDS)
				&& release.getCount() == 1 && Files.readString(logDir.resolve("watchdog-events.log")).contains("edt-stall-in-progress")
				&& !Files.readString(logDir.resolve("events.log")).contains("edt-stall"));
		} finally { release.countDown(); }
		SwingUtilities.invokeAndWait(() -> { });
		Thread.sleep(400);
		java.util.concurrent.CountDownLatch stopped = new java.util.concurrent.CountDownLatch(1);
		SwingUtilities.invokeLater(() -> { w.stop(); stopped.countDown(); });
		try {
			T.that("watchdog: a blocked summary writer cannot block EDT stop",
				summary.await(5, java.util.concurrent.TimeUnit.SECONDS) && stopped.await(2, java.util.concurrent.TimeUnit.SECONDS));
		} finally { releaseSummary.complete(null); }
		T.that("watchdog: a summary is recorded at stop", summaryWritten.await(5, java.util.concurrent.TimeUnit.SECONDS));
		String stall = events.stream().filter(e -> e[0].equals("edt-stall")).map(e -> e[1]).findFirst().orElse("");
		T.that("watchdog: a 1,000 ms EDT block is recorded with its length and the blocking frame (" + stall + ")",
			w.stalls() >= 1 && w.worstMs() >= 600 && stall.contains("blockTheEdtForTheWatchdog"));
	}

	/**
	 * PAR-01.01 hardening (self-audit): (1) a freeze that begins as the watchdog starts (mount runs on the EDT) must
	 * still be sampled: the very first probe cannot be acknowledged, so the EDT must be known without it; (2) a failing
	 * run-record sink must not end the watchdog: later stalls are still measured and reported.
	 */
	private static void watchdogHardening() throws Exception {
		List<String> failures = new ArrayList<>();
		// (1) First-probe freeze: started on the EDT, which then blocks before any probe runs.
		List<String[]> first = Collections.synchronizedList(new ArrayList<>());
		java.util.concurrent.CountDownLatch reported = new java.util.concurrent.CountDownLatch(1);
		com.feralenterprises.raccoon.playtest.r02.host.EdtWatchdog w1 = new com.feralenterprises.raccoon.playtest.r02.host.EdtWatchdog((e, d) -> {
			first.add(new String[] {e, d});
			if (e.equals("edt-stall-in-progress")) reported.countDown();
		});
		java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);
		SwingUtilities.invokeLater(() -> { w1.start(); blockEdtUntilReleased(new java.util.concurrent.CountDownLatch(1), release); });
		try {
			if (!reported.await(5, java.util.concurrent.TimeUnit.SECONDS)) failures.add("no in-flight report for a freeze at start");
			String detail = first.stream().filter(e -> e[0].equals("edt-stall-in-progress")).map(e -> e[1]).findFirst().orElse("");
			if (detail.contains("samples=0") || !detail.contains("blockEdtUntilReleased")) failures.add("first-probe freeze not sampled (" + detail + ")");
		} finally { release.countDown(); }
		SwingUtilities.invokeAndWait(() -> { });
		w1.stop();

		// (2) The sink throws on its first report; the watchdog keeps measuring.
		java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();
		List<String> later = Collections.synchronizedList(new ArrayList<>());
		com.feralenterprises.raccoon.playtest.r02.host.EdtWatchdog w2 = new com.feralenterprises.raccoon.playtest.r02.host.EdtWatchdog((e, d) -> {
			if (calls.getAndIncrement() == 0) throw new java.io.UncheckedIOException(new java.io.IOException("disk full"));
			later.add(e);
		});
		w2.start();
		Thread.sleep(300);
		SwingUtilities.invokeAndWait(LiveTests::blockTheEdtForTheWatchdog);
		Thread.sleep(400);
		SwingUtilities.invokeAndWait(LiveTests::blockTheEdtForTheWatchdog);
		Thread.sleep(400);
		w2.stop();
		if (w2.stalls() < 2) failures.add("watchdog stopped after a failing report: stalls=" + w2.stalls());
		if (!later.contains("edt-stall")) failures.add("no stall reported after the sink recovered " + later);
		T.that("watchdog hardening regression: " + String.join("; ", failures), failures.isEmpty());
	}

	private static void blockEdtUntilReleased(java.util.concurrent.CountDownLatch entered, java.util.concurrent.CountDownLatch release) {
		entered.countDown();
		try { release.await(10, java.util.concurrent.TimeUnit.SECONDS); }
		catch (InterruptedException e) { Thread.currentThread().interrupt(); }
	}

	private static void blockTheEdtForTheWatchdog() {
		// 1,000 ms: the watchdog measures from its probe (every 100 ms), so a loaded runner may see up to a period less.
		long end = System.nanoTime() + 1_000_000_000L;
		while (System.nanoTime() < end) Thread.onSpinWait();
	}

	/**
	 * Owner report (PLAY, signed in): the separate simulated-data controls tab stayed available. PLAY adds only the
	 * Raccoon panel; the isolated REVIEW launch keeps both tabs. Uses a throwaway home (no package: mounting is not
	 * needed to see which tabs the plugin adds).
	 */
	private static void modes() throws Exception {
		Path home = Files.createTempDirectory("r02-modes");
		String oldHome = System.getProperty("user.home");
		System.setProperty("user.home", home.toString());
		System.setProperty(ProfileGuard.PROFILE_PROPERTY, home.toString());
		System.setProperty(HostLifecycle.RUN, "run-modes");
		System.clearProperty(HostLifecycle.PACKAGE);
		Class<?> pc = Class.forName("com.feralenterprises.raccoon.playtest.r02.runelite.R02PlaytestPlugin");
		Method startUp = pc.getDeclaredMethod("startUp"), shutDown = pc.getDeclaredMethod("shutDown");
		startUp.setAccessible(true); shutDown.setAccessible(true);
		try {
			for (String mode : new String[] {HostLifecycle.MODE_PLAY, null}) {
				if (mode == null) {
					System.clearProperty(HostLifecycle.MODE);
					Files.write(home.resolve(ProfileGuard.MARKER), ProfileGuard.MARKER_CONTENT.getBytes(StandardCharsets.UTF_8));
				} else System.setProperty(HostLifecycle.MODE, mode);
				Object plugin = pc.getDeclaredConstructor().newInstance();
				net.runelite.client.ui.ClientToolbar tb = new net.runelite.client.ui.ClientToolbar();
				inject(plugin, "clientToolbar", tb);
				inject(plugin, "client", new FakeClient(() -> GameState.LOGIN_SCREEN));
				inject(plugin, "clientThread", new net.runelite.client.callback.ClientThread());
				inject(plugin, "itemManager", new net.runelite.client.game.ItemManager());
				inject(plugin, "spriteManager", new net.runelite.client.game.SpriteManager());
				SwingUtilities.invokeAndWait(() -> { try { startUp.invoke(plugin); } catch (ReflectiveOperationException e) { throw new RuntimeException(e); } });
				List<String> tips = new ArrayList<>();
				for (net.runelite.client.ui.NavigationButton b : tb.buttons) tips.add(b.getTooltip());
				if (mode != null) T.that("PLAY: only the Raccoon panel is added; no simulated-data controls tab " + tips,
					tips.equals(Collections.singletonList("Raccoon R02 playtest")));
				else T.that("REVIEW: the isolated review keeps both tabs " + tips, tips.equals(Arrays.asList("Raccoon R02 playtest", "R02 playtest controls")));
				SwingUtilities.invokeAndWait(() -> { try { shutDown.invoke(plugin); } catch (ReflectiveOperationException e) { throw new RuntimeException(e); } });
				T.that((mode != null ? "PLAY" : "REVIEW") + ": shutDown removes every tab it added", tb.buttons.isEmpty());
			}
		} finally {
			System.clearProperty(HostLifecycle.MODE);
			System.clearProperty(ProfileGuard.PROFILE_PROPERTY);
			System.setProperty("user.home", oldHome);
		}
	}

	/** The glue: REVIEW never reads account state; PLAY reads only while LOGGED_IN. */
	private static void glue() throws Exception {
		Class<?> pc = Class.forName("com.feralenterprises.raccoon.playtest.r02.runelite.R02PlaytestPlugin");
		for (String mode : new String[] {null, HostLifecycle.MODE_PLAY}) {
			AtomicReference<GameState> st = new AtomicReference<>(GameState.LOGGED_IN);
			FakeClient c = new FakeClient(st::get);
			c.hash = 5L;
			Object plugin = pc.getDeclaredConstructor().newInstance();
			net.runelite.client.callback.ClientThread ct = new net.runelite.client.callback.ClientThread();
			inject(plugin, "client", c);
			inject(plugin, "clientThread", ct);
			Properties p = new Properties();
			if (mode != null) p.setProperty(HostLifecycle.MODE, mode);
			HostLifecycle h = new HostLifecycle(p, new DefaultFontSource(), null, LiveTests.class.getClassLoader(), new JPanel(), new JPanel());
			inject(plugin, "host", h);
			net.runelite.api.events.GameStateChanged ev = new net.runelite.api.events.GameStateChanged();
			ev.setGameState(GameState.LOGGED_IN);
			pc.getMethod("onGameStateChanged", net.runelite.api.events.GameStateChanged.class).invoke(plugin, ev);
			for (Runnable r : new ArrayList<>(ct.queue)) r.run();
			pc.getMethod("onStatChanged", net.runelite.api.events.StatChanged.class).invoke(plugin, new net.runelite.api.events.StatChanged(Skill.ATTACK));
			pc.getMethod("onItemContainerChanged", net.runelite.api.events.ItemContainerChanged.class)
				.invoke(plugin, new net.runelite.api.events.ItemContainerChanged(95, container(95, new Item(995, 5))));
			List<String> calls = new ArrayList<>(c.calls);
			calls.removeIf("getGameState"::equals);
			if (mode == null) {
				T.that("glue REVIEW: no account state is read while signed in " + calls, calls.isEmpty() && !h.play());
			} else {
				T.that("glue PLAY: reads the signed-in account " + new java.util.TreeSet<>(calls), h.play() && calls.containsAll(Arrays.asList(
					"getAccountHash", "getLocalPlayer", "getRealSkillLevel", "getSkillExperience", "getItemContainer")));
				c.calls.clear();
				st.set(GameState.LOGIN_SCREEN);
				pc.getMethod("onStatChanged", net.runelite.api.events.StatChanged.class).invoke(plugin, new net.runelite.api.events.StatChanged(Skill.ATTACK));
				List<String> after = new ArrayList<>(c.calls);
				after.removeIf("getGameState"::equals);
				T.that("glue PLAY: nothing read once back at the login screen " + after, after.isEmpty());
			}
		}
	}

	private static void guard(Path work) throws Exception {
		// PLAY (owner decision, 28 Nov 2026): the owner's own home and its .runelite, as with Burrow's developer client.
		Path own = Files.createDirectories(work.resolve("owner-home"));
		Path rl = own.resolve(".runelite");
		T.that("guard PLAY: your own home and its .runelite are accepted", ProfileGuard.checkOwn(own.toString(), rl, own.toString()).equals(own.toAbsolutePath().normalize()));
		T.throwsOn("guard PLAY: a home other than the one the launcher named is refused", () -> ProfileGuard.checkOwn(own.toString(), rl, work.toString()), "named");
		T.throwsOn("guard PLAY: a RuneLite folder outside that home is refused", () -> ProfileGuard.checkOwn(own.toString(), work.resolve(".runelite"), own.toString()), ".runelite");
		T.throwsOn("guard PLAY: not started by the launcher is refused", () -> ProfileGuard.checkOwn(own.toString(), rl, null), "unset");
		Path review = Files.createDirectories(work.resolve("review-profile"));
		Files.write(review.resolve(ProfileGuard.MARKER), ProfileGuard.MARKER_CONTENT.getBytes(StandardCharsets.UTF_8));
		T.throwsOn("guard PLAY: a Raccoon review profile is never a PLAY home", () -> ProfileGuard.checkOwn(review.toString(), review.resolve(".runelite"), review.toString()), "review profile");
		T.that("guard REVIEW: the isolated review profile still requires its marker", ProfileGuard.check(review.toString(), review.resolve(".runelite"), review.toString(), false)
			.equals(review.toAbsolutePath().normalize()));
		T.throwsOn("guard REVIEW: your own home is refused by the no-login review", () -> ProfileGuard.check(own.toString(), rl, own.toString(), false), "marker");
		T.that("guard PLAY: host record beside the launcher's, outside .runelite", ProfileGuard.playRunDir(own, "run-1").equals(own.resolve(".raccoon-r02-playtest/play-runs/run-1"))
			&& !ProfileGuard.playRunDir(own, "run-1").startsWith(rl));
	}

	private static void inject(Object target, String field, Object value) throws Exception {
		Field f = target.getClass().getDeclaredField(field);
		f.setAccessible(true);
		f.set(target, value);
	}
}
