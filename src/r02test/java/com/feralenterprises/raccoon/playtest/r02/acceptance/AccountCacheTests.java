package com.feralenterprises.raccoon.playtest.r02.acceptance;

import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem;
import com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures;
import com.feralenterprises.raccoon.playtest.r02.host.AccountStore;
import com.feralenterprises.raccoon.playtest.r02.host.LiveFrame;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.panel.capture.CaptureAccess;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.SwingUtilities;

/**
 * Owner round 2, account architecture ("collect once, persist, observe, compare, update incrementally"): the PLAY
 * per-account record across real LiveFrame publications. First login calibrates and saves; an unchanged reading writes
 * nothing; a change writes once; after a client restart unobserved sources show as Saved (stale, their own time), the
 * bank included, until observed again; verified empty stays distinct from unavailable; A, B and A again never mix;
 * a reading inconsistent with the saved record (lower XP) recalibrates instead of mixing; a damaged file is not trusted.
 */
public final class AccountCacheTests {
	private static int passed, failed;
	static final Instant T0 = Instant.parse("2026-11-29T10:00:00Z");

	static void check(String name, boolean ok) {
		if (ok) passed++; else failed++;
		System.out.println((ok ? "PASS " : "FAIL ") + name);
	}

	static final class World {
		final FixtureDispatcher fx = new FixtureDispatcher(TestFixtures.registry(), TestFixtures.clock());
		final List<String> events = Collections.synchronizedList(new ArrayList<>());
		final AtomicInteger epoch = new AtomicInteger(10);
		final AccountStore store;
		final LiveFrame frame;
		World(Path dir) {
			store = new AccountStore(dir, (e, d) -> events.add(e + " " + d));
			frame = new LiveFrame(fx, epoch::incrementAndGet, (e, d) -> events.add(e + " " + d), store);
		}
		/** Publishes on the EDT, then lets the asynchronous restore (background read, EDT callback) finish. */
		FixtureSnapshot publish(LiveObservation o) throws Exception {
			SwingUtilities.invokeAndWait(() -> frame.publish(o));
			settle();
			return fx.current();
		}
		/** Publishes on the EDT only (the restore may still be pending); returns the EDT time in ms. */
		long publishNow(LiveObservation o) throws Exception {
			long[] ms = {0};
			SwingUtilities.invokeAndWait(() -> { long t = System.nanoTime(); frame.publish(o); ms[0] = (System.nanoTime() - t) / 1_000_000L; });
			return ms[0];
		}
		void settle() throws Exception {
			store.flush();
			SwingUtilities.invokeAndWait(() -> { });
			store.flush();
			SwingUtilities.invokeAndWait(() -> { });
		}
	}

	static LiveObservation.Builder skills(String key, Instant at, int level, long xp) {
		LiveObservation.Builder b = LiveObservation.builder(key, at).displayName("Feralologist");
		for (String s : P0LiveTests.SKILLS) b.skill(s, s.equals("HITPOINTS") ? Math.max(10, level) : level, xp);
		return b;
	}

	static Map<String, String> capture(FixtureSnapshot s) { return CaptureAccess.states(s); }

	public static void main(String[] args) throws Exception {
		Path dir = Files.createTempDirectory("r02-accounts");
		String a = LiveObservation.accountKey(1111L), b = LiveObservation.accountKey(2222L);

		// First login: calibrate from what is observed, and save it.
		World w = new World(dir);
		FixtureSnapshot s1 = w.publish(skills(a, T0, 80, 2_000_000L).equipment(P0LiveTests.items(4151, 1)).inventory(P0LiveTests.items(385, 12))
			.bank(P0LiveTests.items(995, 5_000_000, 1511, 85), T0).item(1511, new ObservedItem("Logs", null, 50L)).build());
		w.store.flush();
		Path file = dir.resolve(a + ".properties");
		String saved = Files.exists(file) ? new String(Files.readAllBytes(file), StandardCharsets.UTF_8) : "";
		check("first login calibrates: skills, worn items and inventory Verified, the bank Captured " + capture(s1),
			"Verified".equals(capture(s1).get("skills")) && "Verified".equals(capture(s1).get("equipment")) && "Verified".equals(capture(s1).get("inventory"))
			&& "Captured".equals(capture(s1).get("bank")) && w.events.stream().anyMatch(e -> e.contains("first login; calibrating")));
		check("the observations are saved once, under the opaque key only (no name, no prices)", w.store.writes() == 1 && saved.contains("skill.attack=80,2000000")
			&& saved.contains("bank=995\\:5000000,1511\\:85") && saved.contains("item.1511=|Logs") && !saved.contains("Feralologist") && !saved.contains("50L"));

		// Unchanged readings write nothing; a change writes once.
		for (int i = 1; i <= 5; i++) w.publish(skills(a, T0.plusSeconds(i), 80, 2_000_000L).equipment(P0LiveTests.items(4151, 1)).inventory(P0LiveTests.items(385, 12))
			.bank(P0LiveTests.items(995, 5_000_000, 1511, 85), T0).build());
		w.store.flush();
		check("five unchanged readings write nothing (" + w.store.writes() + " writes)", w.store.writes() == 1);
		w.publish(skills(a, T0.plusSeconds(10), 80, 2_000_000L).equipment(P0LiveTests.items(4151, 1)).inventory(P0LiveTests.items(385, 11)).bank(P0LiveTests.items(995, 5_000_000, 1511, 85), T0).build());
		w.publish(skills(a, T0.plusSeconds(20), 80, 2_000_000L).equipment(Collections.<Integer, Long>emptyMap()).inventory(P0LiveTests.items(385, 11)).bank(P0LiveTests.items(995, 5_000_000, 1511, 85), T0).build());
		w.store.flush();
		check("each real change (an eaten shark, unequipping everything) writes once (" + w.store.writes() + " writes)", w.store.writes() == 3);
		w.store.close();

		// Client restart, returning login: the first reading has skills only (containers not read yet, bank not opened).
		World r = new World(dir);
		FixtureSnapshot s2 = r.publish(skills(a, T0.plusSeconds(3600), 80, 2_000_000L).build());
		check("returning login: unobserved sources come from the saved record as Saved, never Pending or empty " + capture(s2),
			"Verified".equals(capture(s2).get("skills")) && "Saved".equals(capture(s2).get("equipment")) && "Saved".equals(capture(s2).get("inventory"))
			&& "Saved".equals(capture(s2).get("bank")));
		check("returning login: the saved bank is shown at its own time, with saved item names, until the bank is opened",
			s2.container(Container.BANK).state() == ContainerState.HISTORICAL && s2.container(Container.BANK).observedAt().equals(T0)
			&& s2.container(Container.BANK).items().get(1511) == 85L && "Logs".equals(s2.observedItem(1511).name()) && s2.observedItem(1511).unitPrice() == null);
		check("returning login: saved worn items stay a verified empty (not unavailable), saved inventory keeps its last count",
			s2.container(Container.EQUIPMENT).state() == ContainerState.HISTORICAL && s2.container(Container.EQUIPMENT).items().isEmpty()
			&& s2.container(Container.INVENTORY).items().get(385) == 11L);
		FixtureSnapshot s3 = r.publish(skills(a, T0.plusSeconds(3601), 80, 2_000_000L).equipment(P0LiveTests.items(6570, 1)).inventory(P0LiveTests.items(385, 11)).build());
		check("once observed again, worn items and inventory are current; the bank stays Saved until opened " + capture(s3),
			"Verified".equals(capture(s3).get("equipment")) && s3.container(Container.EQUIPMENT).state() == ContainerState.CURRENT && "Saved".equals(capture(s3).get("bank")));
		r.store.flush();
		check("returning login writes only what changed: the re-verified skills' time (an hour later) and the new cape (" + r.store.writes() + " writes)",
			r.store.writes() == 2);

		// Another account, then A again: completely isolated.
		FixtureSnapshot sb = r.publish(skills(b, T0.plusSeconds(3700), 40, 40_000L).build());
		check("account B never sees A's saved observations " + capture(sb), "Pending".equals(capture(sb).get("equipment")) && "Pending".equals(capture(sb).get("bank"))
			&& sb.container(Container.BANK).state() == ContainerState.UNAVAILABLE && !sb.scope().account().equals(a));
		r.frame.reset(); // logout, world hop or reconnect
		FixtureSnapshot sa = r.publish(skills(a, T0.plusSeconds(3800), 80, 2_000_000L).build());
		r.store.flush();
		check("back to A after logout/hop: A's record again, in a fresh scope " + capture(sa), "Saved".equals(capture(sa).get("bank"))
			&& sa.container(Container.EQUIPMENT).items().containsKey(6570) && !sa.scope().equals(s3.scope()));
		check("B is saved in its own file; A's file never holds B's values", Files.exists(dir.resolve(b + ".properties"))
			&& !new String(Files.readAllBytes(file), StandardCharsets.UTF_8).contains("40000"));

		// An inconsistent reading: lower XP than saved (not progression). A transient one is held, never persisted.
		int w0 = r.store.writes();
		FixtureSnapshot si = r.publish(LiveObservation.builder(a, T0.plusSeconds(3900)).skill("ATTACK", 20, 5_000L).build());
		check("lower XP than the saved record: saved skills are not shown as this account's and nothing is saved",
			si.skill("defence").level().status() == EvidenceStatus.UNKNOWN && r.events.stream().anyMatch(e -> e.contains("inconsistent with the saved record"))
			&& r.store.writes() == w0 && new String(Files.readAllBytes(file), StandardCharsets.UTF_8).contains("skill.attack=80,2000000"));
		check("the inconsistent reading never destroys saved containers", si.container(Container.BANK).state() == ContainerState.HISTORICAL);
		FixtureSnapshot back = r.publish(skills(a, T0.plusSeconds(3910), 80, 2_000_000L).build());
		check("a consistent reading afterwards still has the saved record", back.container(Container.BANK).state() == ContainerState.HISTORICAL && r.store.writes() == w0);
		for (int i = 0; i < 2; i++) r.publish(skills(a, T0.plusSeconds(3920 + i), 30, 20_000L).build());
		check("two complete lower readings are still held (" + (r.store.writes() - w0) + " writes)", r.store.writes() == w0);
		r.publish(skills(a, T0.plusSeconds(3930), 30, 20_000L).build());
		check("a third consecutive complete lower reading recalibrates the saved skills", new String(Files.readAllBytes(file), StandardCharsets.UTF_8).contains("skill.attack=30,20000")
			&& r.events.stream().anyMatch(e -> e.contains("recalibrating skills")));
		r.store.close();

		// Slow disk: the EDT never waits for it; observed values show at once; the record merges later, observed wins.
		Path dir2 = Files.createTempDirectory("r02-accounts-slow");
		World seed = new World(dir2);
		seed.publish(skills(a, T0, 80, 2_000_000L).equipment(P0LiveTests.items(4151, 1)).inventory(P0LiveTests.items(385, 12)).bank(P0LiveTests.items(995, 7), T0).build());
		seed.store.flush();
		seed.store.close();
		java.lang.reflect.Field delay = AccountStore.class.getDeclaredField("readDelayMs");
		delay.setAccessible(true);
		delay.setLong(null, 800L);
		try {
			World slow = new World(dir2);
			long ms = slow.publishNow(skills(a, T0.plusSeconds(60), 80, 2_000_000L).inventory(P0LiveTests.items(385, 3)).build());
			FixtureSnapshot early = slow.fx.current();
			check("slow disk: publishing does not wait for the record (" + ms + " ms on the EDT)", ms < 200);
			check("slow disk: the first snapshot shows what was observed (inventory 3) and nothing saved yet",
				early.container(Container.INVENTORY).items().get(385) == 3L && early.container(Container.BANK).state() == ContainerState.UNAVAILABLE);
			slow.settle();
			FixtureSnapshot late = slow.fx.current();
			check("slow disk: the record arrives as a later revision: saved bank and worn items, observed inventory kept (3, not the older 12)",
				late.revision() > early.revision() && late.container(Container.BANK).state() == ContainerState.HISTORICAL
				&& late.container(Container.EQUIPMENT).items().containsKey(4151) && late.container(Container.INVENTORY).items().get(385) == 3L);
			slow.store.flush();
			check("slow disk: the merged record keeps the newly observed inventory", new String(Files.readAllBytes(dir2.resolve(a + ".properties")), StandardCharsets.UTF_8).contains("inventory=385\\:3"));
			// Account switch while A's record is still loading: the late restore is discarded.
			World sw = new World(dir2);
			sw.publishNow(skills(a, T0.plusSeconds(120), 80, 2_000_000L).build());
			sw.publishNow(skills(b, T0.plusSeconds(121), 40, 40_000L).build());
			sw.settle();
			FixtureSnapshot cur = sw.fx.current();
			check("account switch during a slow load: B is shown, A's late record never appears in B's scope",
				cur.scope().account().equals(b) && cur.container(Container.BANK).state() == ContainerState.UNAVAILABLE
				&& sw.events.stream().anyMatch(e -> e.contains("restore discarded")));
			sw.store.close();
			// The account file exists, but a late callback must not repopulate a signed-out binding.
			World logout = new World(dir2);
			SwingUtilities.invokeAndWait(() -> {
				logout.fx.restrictToLiveAccounts(a::equals);
				logout.fx.publishUnavailable(logout.epoch.incrementAndGet());
			});
			check("cached account remains unavailable on a signed-out launch", !logout.fx.current().scope().signedIn()
				&& logout.fx.current().container(Container.BANK).state() == ContainerState.UNAVAILABLE);
			logout.publishNow(skills(a, T0.plusSeconds(125), 80, 2_000_000L).build());
			SwingUtilities.invokeAndWait(() -> {
				logout.frame.reset();
				logout.fx.publishUnavailable(logout.epoch.incrementAndGet());
			});
			logout.settle();
			check("logout fences a late disk callback and leaves the bank file intact",
				!logout.fx.current().scope().signedIn() && logout.fx.current().container(Container.BANK).state() == ContainerState.UNAVAILABLE
				&& logout.events.stream().anyMatch(e -> e.contains("restore discarded")) && Files.isRegularFile(dir2.resolve(a + ".properties")));
			logout.store.close();
			World restarted = new World(dir2);
			FixtureSnapshot restored = restarted.publish(skills(a, T0.plusSeconds(130), 80, 2_000_000L).build());
			check("restart after logout restores only the authenticating account's bank at its original source time",
				restored.scope().account().equals(a) && restored.container(Container.BANK).state() == ContainerState.HISTORICAL
				&& T0.equals(restored.container(Container.BANK).observedAt()) && restored.container(Container.BANK).items().get(995) == 7L);
			restarted.store.close();
			// Same account A, B, then A again while A's first read is still pending: restored to the current A scope.
			World aba = new World(dir2);
			aba.publishNow(skills(a, T0.plusSeconds(200), 80, 2_000_000L).build());
			aba.publishNow(skills(b, T0.plusSeconds(201), 40, 40_000L).build());
			aba.publishNow(skills(a, T0.plusSeconds(202), 80, 2_000_000L).build());
			FixtureSnapshot aNow = aba.fx.current();
			aba.settle();
			FixtureSnapshot aLater = aba.fx.current();
			check("A, B, A while A's first read is pending: the current A scope is restored (saved bank shown)",
				aLater.scope().equals(aNow.scope()) && aLater.revision() > aNow.revision() && aLater.container(Container.BANK).state() == ContainerState.HISTORICAL);
			aba.store.close();
			// Slow read, then close on the EDT before it finishes: no exception, and the held reading is not lost.
			List<Throwable> edtErrors = Collections.synchronizedList(new ArrayList<>());
			SwingUtilities.invokeAndWait(() -> Thread.currentThread().setUncaughtExceptionHandler((th, e) -> edtErrors.add(e)));
			World sc = new World(dir2);
			sc.publishNow(skills(a, T0.plusSeconds(300), 80, 2_000_000L).inventory(P0LiveTests.items(385, 1, 2434, 4)).build());
			long[] scMs = {0};
			SwingUtilities.invokeAndWait(() -> { long t0 = System.nanoTime(); sc.store.close(); scMs[0] = (System.nanoTime() - t0) / 1_000_000L; });
			String after = "";
			for (int i = 0; i < 100 && !after.contains("inventory=2434"); i++) {
				Thread.sleep(50);
				after = new String(Files.readAllBytes(dir2.resolve(a + ".properties")), StandardCharsets.UTF_8);
			}
			for (int i = 0; i < 4; i++) SwingUtilities.invokeAndWait(() -> { });
			check("slow read then close: close returns at once (" + scMs[0] + " ms), the late completion is fenced (no EDT error " + edtErrors + ")",
				scMs[0] < 50 && edtErrors.isEmpty());
			check("slow read then close: the held reading is merged with the saved record and written (observed inventory, saved bank kept)",
				after.contains("inventory=2434\\:4,385\\:1") || after.contains("inventory=385\\:1,2434\\:4") ? after.contains("bank=") : false);
			// Closing never waits on the EDT, even with a slow read queued.
			World cl = new World(dir2);
			cl.publishNow(skills(LiveObservation.accountKey(4444L), T0, 50, 100_000L).build());
			long[] closeMs = {0};
			SwingUtilities.invokeAndWait(() -> { long t = System.nanoTime(); cl.store.close(); closeMs[0] = (System.nanoTime() - t) / 1_000_000L; });
			check("closing the store on the EDT returns at once (" + closeMs[0] + " ms) with a slow read queued", closeMs[0] < 50);
		} finally {
			delay.setLong(null, 0L);
		}

		// A populated bank on every XP drop: the per-reading EDT cost stays small (no disk, no full rebuild of history).
		Path dir3 = Files.createTempDirectory("r02-accounts-920");
		World big = new World(dir3);
		Map<Integer, Long> bank920 = new java.util.LinkedHashMap<>();
		for (int i = 0; i < 920; i++) bank920.put(2000 + i * 3, (long) (i + 1));
		LiveObservation.Builder bb = skills(a, T0, 80, 2_000_000L).equipment(P0LiveTests.items(4151, 1)).inventory(P0LiveTests.items(385, 12)).bank(bank920, T0);
		for (int id : bank920.keySet()) bb.item(id, new ObservedItem("Item name " + id, null, 100L));
		big.publish(bb.build());
		long worst = 0, total = 0;
		int w920 = big.store.writes();
		for (int i = 1; i <= 50; i++) {
			LiveObservation.Builder x = skills(a, T0.plusSeconds(i), 80, 2_000_000L + i).equipment(P0LiveTests.items(4151, 1)).inventory(P0LiveTests.items(385, 12)).bank(bank920, T0);
			for (int id : bank920.keySet()) x.item(id, new ObservedItem("Item name " + id, null, 100L));
			long ms = big.publishNow(x.build());
			worst = Math.max(worst, ms); total += ms;
		}
		big.settle();
		check("50 XP-drop readings with a 920-item bank: EDT per reading avg " + (total / 50) + " ms, worst " + worst + " ms (bound 100)", worst < 100);
		check("50 XP drops over 50 seconds are written at most once (XP-only progress coalesced; " + (big.store.writes() - w920) + " writes)",
			big.store.writes() - w920 <= 1);
		big.store.close();
		boolean latest = false;
		for (int i = 0; i < 100 && !latest; i++) { latest = new String(Files.readAllBytes(dir3.resolve(a + ".properties")), StandardCharsets.UTF_8).contains(",2000050"); if (!latest) Thread.sleep(50); }
		check("the latest XP is written when the store closes", latest);

		// A damaged record is neither trusted nor deleted.
		Path bad = dir.resolve(LiveObservation.accountKey(3333L) + ".properties");
		Files.write(bad, "format=1\nbank=995:abc\nbank.at=2026-01-01T00:00:00Z\n".getBytes(StandardCharsets.UTF_8));
		World d = new World(dir);
		FixtureSnapshot sd = d.publish(skills(LiveObservation.accountKey(3333L), T0, 50, 100_000L).build());
		check("a damaged record calibrates from live observations and is kept on disk", "Pending".equals(capture(sd).get("bank")) && Files.exists(bad)
			&& d.events.stream().anyMatch(e -> e.contains("unreadable")));
		d.store.close();

		System.out.println("AccountCacheTests: " + passed + " passed, " + failed + " failed");
		System.exit(failed == 0 ? 0 : 1);
	}
}
