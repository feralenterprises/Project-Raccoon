package com.feralenterprises.raccoon.playtest.r02.host;

import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.AccountType;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.stream.Stream;

/** Isolated producer checks. All account, world, mode and form witnesses are synthetic. */
public final class BankCustodyTests {
	private static final long ACCOUNT = 42;
	private static final String KEY = LiveObservation.accountKey(ACCOUNT);
	private static final String OTHER = LiveObservation.accountKey(81);
	private static final UUID RUN = new UUID(0, 1);
	private static final Instant T = Instant.parse("2026-12-05T00:00:00Z");
	private static final Map<Integer, Integer> FORMS = Map.of(1511, 1511, 1512, 1511, 995, 0);
	private static final List<BankCapture.Slot> SLOTS = List.of(
		new BankCapture.Slot(1511, 4, true), new BankCapture.Slot(1512, 7, true),
		new BankCapture.Slot(995, 5, true), new BankCapture.Slot(1000, 1, true));
	private static int passed;

	public static void main(String[] args) throws Exception {
		chronology();
		persistence();
		System.out.println("BankCustodyTests: " + passed + " passed");
	}

	private static void chronology() {
		BankCapture gate = new BankCapture();
		BankCapture.Source source = source(4);
		BankCapture.Raw full = raw(SLOTS);
		check(gate.offer(full, 10, T, T, source) == BankCapture.Outcome.STABILIZING, "first source");
		check(gate.offer(full, 10, T, T, source) == BankCapture.Outcome.STABILIZING, "same tick is one source");
		gate.offer(full, 11, T.plusSeconds(1), T.plusSeconds(1), source);
		BankCapture.Accepted first = gate.accepted();
		check(first.custody != null && first.custody.tick == 11, "stable advancing source");
		check(first.custody.source.forms.equals(FORMS) && !first.custody.source.forms.containsKey(1000), "exact and unknown forms");
		gate.offer(new BankCapture.Raw(true, true, true, false, ACCOUNT, ACCOUNT, SLOTS, 5),
			12, T.plusSeconds(2), T.plusSeconds(2), source);
		check(gate.accepted() == first, "incomplete bank leaves capture untouched");
		gate.offer(raw(null), 12, T.plusSeconds(2), T.plusSeconds(2), source);
		check(gate.accepted() == first, "failed read leaves capture untouched");
		gate.closed();
		gate.offer(full, 12, T.plusSeconds(2), T.plusSeconds(2), source);
		gate.offer(full, 13, T.plusSeconds(3), T.plusSeconds(3), source);
		check(gate.accepted().custody != null && !gate.accepted().custody.capture.equals(first.custody.capture)
			&& gate.accepted().at.equals(T.plusSeconds(3)), "same-bank reopen has new lineage");

		for (int condition = 0; condition < 5; condition++) {
			BankCapture fresh = new BankCapture();
			fresh.offer(full, 10, T, T, source);
			long tick = condition == 0 ? 9 : 11;
			Instant at = condition == 1 ? T.minusSeconds(1) : T.plusSeconds(1);
			Instant checked = condition == 2 ? T : T.plusSeconds(1);
			BankCapture.Source second = condition == 3 ? source(3) : condition == 4 ? null : source;
			fresh.offer(full, tick, at, checked, second);
			check(fresh.accepted() != null && fresh.accepted().custody == null, "unqualified chronology or source " + condition);
		}

		BankCapture rebound = new BankCapture();
		rebound.offer(full, 10, T, T, source);
		rebound.offer(full, 11, T, T, source(5));
		check(rebound.accepted().custody == null, "new binding cannot borrow first witness");
		rebound.offer(full, 12, T, T, source(5));
		check(rebound.accepted().custody != null && rebound.accepted().custody.source.binding == 5, "new binding independently qualified");
		BankCapture.Raw empty = raw(List.of());
		BankCapture.Source emptySource = new BankCapture.Source(RUN, 5, BankCapture.World.FREE, AccountType.REGULAR, Map.of());
		rebound.closed();
		for (int tick = 13; tick <= 15; tick++) rebound.offer(empty, tick, T, T, emptySource);
		check(rebound.accepted().items.isEmpty() && rebound.accepted().custody.tick == 15, "empty bank requires three witnesses");
	}

	private static void persistence() throws Exception {
		Path dir = Files.createTempDirectory("bank-custody-test-");
		try {
			BankCapture gate = new BankCapture();
			gate.offer(raw(SLOTS), 1, T, T, source(4));
			gate.offer(raw(SLOTS), 2, T, T, source(4));
			BankCapture.Accepted accepted = gate.accepted();
			LiveObservation observation = LiveObservation.builder(KEY, T).bank(accepted).build();
			check(observation.toBuilder(T.plusSeconds(2)).build().bankCapture() == accepted, "publication does not renew source");
			AccountStore store = new AccountStore(dir, (category, message) -> {});
			try {
				store.loadNowForTest(KEY);
				store.update(KEY, observation);
				store.update(KEY, LiveObservation.builder(KEY, T.plusSeconds(5)).build());
				store.flush();
				check(store.cached(KEY).bankCustody(T).capture.equals(accepted.custody.capture), "failed read preserves custody");
				check(store.cached(KEY).bankCustody(T.minusSeconds(1)) == null, "future restore refused");
			} finally {
				store.close();
			}

			Path record = dir.resolve(KEY + ".properties");
			Files.copy(record, dir.resolve(OTHER + ".properties"));
			Properties saved = new Properties();
			try (Reader reader = Files.newBufferedReader(record)) { saved.load(reader); }
			AccountStore reopened = new AccountStore(dir, (category, message) -> {});
			try {
				AccountStore.Saved own = reopened.loadNowForTest(KEY);
				check(own.bank.equals(accepted.items) && own.bankAt.equals(T), "same account and original time");
				BankCapture.Custody custody = own.bankCustody(T);
				check(custody.capture.equals(accepted.custody.capture) && custody.source.run.equals(RUN)
					&& custody.source.binding == 4 && custody.tick == 2, "persisted account/run/binding/tick identity");
				check(custody.source.mode == AccountType.IRONMAN && custody.source.world == BankCapture.World.MEMBERS
					&& custody.source.forms.equals(FORMS), "capture context and forms survive restart");
				AccountStore.Saved copied = reopened.loadNowForTest(OTHER);
				check(copied.bankCustody(T) == null && copied.bank.equals(accepted.items), "rebound record stays display-only");
				BankCapture older = new BankCapture();
				older.offer(raw(SLOTS), 3, T.minusSeconds(1), T, source(4));
				older.offer(raw(SLOTS), 4, T.minusSeconds(1), T, source(4));
				reopened.update(KEY, LiveObservation.builder(KEY, T).bank(older.accepted()).build());
				check(reopened.cached(KEY).bankAt.equals(T) && reopened.cached(KEY).bankCustody(T).capture.equals(custody.capture),
					"rollback capture cannot replace saved source");
			} finally {
				reopened.close();
			}
			String context = (String) saved.remove("bank.custody");
			write(record, saved);
			assertDisplayOnly(dir, "legacy bank");
			saved.setProperty("bank.custody", context);
			saved.setProperty("bank", "1511:999");
			write(record, saved);
			assertDisplayOnly(dir, "altered bank quantities");
		} finally {
			try (Stream<Path> paths = Files.walk(dir)) {
				for (Path path : (Iterable<Path>) paths.sorted(Comparator.reverseOrder())::iterator) Files.delete(path);
			}
		}
	}

	private static void assertDisplayOnly(Path dir, String reason) {
		AccountStore store = new AccountStore(dir, (category, message) -> {});
		try {
			AccountStore.Saved saved = store.loadNowForTest(KEY);
			check(saved.bank != null && saved.bankCustody(T) == null, reason);
		} finally {
			store.close();
		}
	}

	private static BankCapture.Source source(long binding) {
		return new BankCapture.Source(RUN, binding, BankCapture.World.MEMBERS, AccountType.IRONMAN, FORMS);
	}

	private static BankCapture.Raw raw(List<BankCapture.Slot> slots) {
		return new BankCapture.Raw(true, true, true, false, ACCOUNT, ACCOUNT, slots, slots == null ? 0 : slots.size());
	}

	private static void write(Path record, Properties properties) throws Exception {
		try (Writer writer = Files.newBufferedWriter(record)) { properties.store(writer, null); }
	}

	private static void check(boolean condition, String label) {
		if (!condition) throw new AssertionError(label);
		passed++;
	}
}
