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
		@Override public Player getLocalPlayer() { calls.add("getLocalPlayer"); return name == null ? null : () -> name; }
		@Override public int getRealSkillLevel(Skill s) { calls.add("getRealSkillLevel"); return s == Skill.FIREMAKING ? 60 : 1; }
		@Override public int getSkillExperience(Skill s) { calls.add("getSkillExperience"); return s == Skill.FIREMAKING ? 273_742 : 0; }
		@Override public ItemContainer getItemContainer(int id) { calls.add("getItemContainer"); return containers.get(id); }
		@Override public long getAccountHash() { calls.add("getAccountHash"); return hash; }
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
		observe();
		glue();
		guard(work);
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
