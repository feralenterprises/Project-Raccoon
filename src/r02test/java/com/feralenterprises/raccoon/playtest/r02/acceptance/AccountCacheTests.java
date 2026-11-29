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
		final List<String> events = new ArrayList<>();
		final AtomicInteger epoch = new AtomicInteger(10);
		final AccountStore store;
		final LiveFrame frame;
		World(Path dir) {
			store = new AccountStore(dir, (e, d) -> events.add(e + " " + d));
			frame = new LiveFrame(fx, epoch::incrementAndGet, (e, d) -> events.add(e + " " + d), store);
		}
		FixtureSnapshot publish(LiveObservation o) throws Exception {
			SwingUtilities.invokeAndWait(() -> frame.publish(o));
			return fx.current();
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
		check("first login calibrates: skills, worn items and inventory Verified, the bank Saved " + capture(s1),
			"Verified".equals(capture(s1).get("skills")) && "Verified".equals(capture(s1).get("equipment")) && "Verified".equals(capture(s1).get("inventory"))
			&& "Saved".equals(capture(s1).get("bank")) && w.events.stream().anyMatch(e -> e.contains("first login; calibrating")));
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

		// An inconsistent reading: lower XP than saved (not progression). Saved skills are not mixed in; recalibrated.
		FixtureSnapshot si = r.publish(LiveObservation.builder(a, T0.plusSeconds(3900)).skill("ATTACK", 20, 5_000L).build());
		check("lower XP than the saved record: saved skills are not shown as this account's; recalibration is recorded",
			si.skill("defence").level().status() == EvidenceStatus.UNKNOWN && r.events.stream().anyMatch(e -> e.contains("skills inconsistent")));
		check("the inconsistent reading never destroys saved containers", si.container(Container.BANK).state() == ContainerState.HISTORICAL);
		r.store.close();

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
