package com.feralenterprises.raccoon.playtest.r02.host;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.AccountType;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.ModeWitness;
import com.feralenterprises.raccoon.playtest.r02.host.BankCapture.World;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation.FiremakingEvidence;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation.InventoryEvidence;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation.InventoryOrigin;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation.SourceStamp;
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
		collectorEvidence();
		collectorBank();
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
			BankCapture.Source qualified = new BankCapture.Source(RUN, 4, World.MEMBERS, AccountType.IRONMAN, FORMS, T.minusSeconds(5), KEY);
			gate.offer(raw(SLOTS), 1, T, T, qualified);
			gate.offer(raw(SLOTS), 2, T, T, qualified);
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
				check(T.minusSeconds(5).equals(custody.source.modeObservedAt), "restart keeps the capture's original mode time");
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
			String v1 = "1" + context.substring(1, context.lastIndexOf('|'));
			saved.setProperty("bank.custody", v1);
			write(record, saved);
			AccountStore legacy = new AccountStore(dir, (category, message) -> {});
			try {
				BankCapture.Custody old = legacy.loadNowForTest(KEY).bankCustody(T);
				check(old != null && old.source.modeObservedAt == null, "v1 does not recover mode from a later witness");
			} finally {
				legacy.close();
			}
			saved.setProperty("bank.custody", context.substring(0, context.lastIndexOf('|') + 1) + T.plusSeconds(1));
			write(record, saved);
			assertDisplayOnly(dir, "future mode evidence stays display-only");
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

	private static void collectorEvidence() {
		ModeWitness current = mode(RUN, 4, KEY, AccountType.IRONMAN);
		SourceStamp read = stamp(current, current, 2, T.plusSeconds(1));
		check(read != null && read.mode == current && read.at.equals(T.plusSeconds(1)), "matching witness preserves source");
		check(stamp(null, current, 1, T) == null && stamp(current, null, 1, T) == null, "absent witness or raw sign-out");
		check(stamp(current, mode(new UUID(0, 2), 4, KEY, AccountType.IRONMAN), 1, T) == null, "replacement run during read");
		ModeWitness rebound = mode(RUN, 5, KEY, AccountType.IRONMAN);
		check(stamp(current, rebound, 1, T) == null, "raw hop changes binding during read");
		ModeWitness other = mode(RUN, 5, OTHER, AccountType.IRONMAN);
		check(stamp(other, other, 1, T) == null && stamp(current, other, 1, T) == null, "wrong account or account switch");
		ModeWitness changed = mode(RUN, 4, KEY, AccountType.REGULAR);
		check(stamp(current, changed, 1, T) == null, "mode changed during read");
		ModeWitness refreshed = new ModeWitness(RUN, 4, current.scope(), current.mode(), T, current.source());
		check(stamp(current, refreshed, 1, T) == null, "fresh mode row cannot stand for initial row");
		check(SourceStamp.match(KEY, current, current, World.MEMBERS, World.FREE, 1, T, T) == null
			&& SourceStamp.match(KEY, current, current, null, null, 1, T, T) == null, "mixed or unsupported worlds");
		check(SourceStamp.match(KEY, current, current, World.MEMBERS, World.MEMBERS, 1, T.plusSeconds(1), T) == null
			&& stamp(current, current, 1, T.minusSeconds(6)) == null, "descending clock or future mode row");
		InventoryEvidence event = new InventoryEvidence(stamp(current, current, 1, T), InventoryOrigin.EVENT,
			Map.of(1511, 4L, 1000, 1L), Map.of(1511, 1511));
		FiremakingEvidence carried = new FiremakingEvidence(read, 83, 2, event);
		check(carried.inventory == event && event.belongsTo(read, event.items) && event.source.at.equals(T)
			&& event.source.sequence == 1 && !event.forms.containsKey(1000), "event keeps time, sequence and partial forms");
		check(!event.belongsTo(read, null) && !event.belongsTo(read, Map.of(1511, 4L)), "missing or different container cannot borrow event");
		ModeWitness returned = mode(RUN, 6, KEY, AccountType.IRONMAN);
		SourceStamp afterReturn = stamp(returned, returned, 3, T.plusSeconds(2));
		check(!event.belongsTo(afterReturn, event.items) && new FiremakingEvidence(afterReturn, 83, 2, event).inventory == null,
			"A–B–A or a hop cannot reuse inventory");
		SourceStamp afterModeChange = stamp(changed, changed, 3, T.plusSeconds(2));
		check(!event.belongsTo(afterModeChange, event.items), "inventory from previous mode is retired");
		InventoryEvidence direct = new InventoryEvidence(read, InventoryOrigin.DIRECT, Map.of(), Map.of());
		InventoryEvidence settled = new InventoryEvidence(read, InventoryOrigin.SETTLED_EMPTY, Map.of(), Map.of());
		check(direct.origin != settled.origin && direct.belongsTo(read, Map.of()) && settled.belongsTo(read, Map.of()),
			"direct empty and proven settled-empty are distinct");
		check(new FiremakingEvidence(read, 83, 2, null).inventory == null, "failed inventory stays unknown");
		LiveObservation observation = LiveObservation.builder(KEY, read.at).skill("firemaking", 2, 83)
			.inventory(event.items).firemaking(carried).build();
		check(observation.firemaking() == carried && observation.toBuilder(T.plusSeconds(20)).build().firemaking() == carried,
			"copying a publication cannot refresh either evidence timestamp");
		check(observation.toBuilder(read.at).inventory(Map.of()).build().firemaking() == null
			&& observation.toBuilder(read.at).skill("firemaking", 2, 84).build().firemaking() == null,
			"display payload cannot borrow mismatched original inventory or XP");
		check(LiveObservation.builder(OTHER, read.at).skill("firemaking", 2, 83).inventory(event.items)
			.firemaking(carried).build().firemaking() == null, "foreign observation drops the attachment");
		check(Integer.valueOf(1511).equals(BankCapture.firemakingForm(1511, 1511, -1, 1512, -1))
			&& Integer.valueOf(1511).equals(BankCapture.firemakingForm(1512, 1512, 799, 1511, -1))
			&& Integer.valueOf(0).equals(BankCapture.firemakingForm(995, 995, -1, -1, -1)), "positive exact cache classifications");
		check(BankCapture.firemakingForm(1512, 1511, 799, 1511, -1) == null
			&& BankCapture.firemakingForm(1511, 1511, -1, -1, 14401) == null
			&& BankCapture.firemakingForm(1512, 1512, 799, -1, -1) == null, "missing, placeholder or canonicalized forms stay unknown");
	}

	private static void collectorBank() {
		BankCapture gate = new BankCapture();
		BankCapture.Raw bank = raw(SLOTS);
		gate.offer(bank, 1, T, T, null);
		gate.offer(bank, 2, T, T, null);
		BankCapture.Accepted display = gate.accepted();
		check(display != null && display.custody == null, "no witness: unqualified bank remains visible");
		ModeWitness mode = mode(RUN, 4, KEY, AccountType.IRONMAN);
		BankCapture.Source source = stamp(mode, mode, 1, T).bankSource(FORMS);
		BankCapture foreign = new BankCapture();
		BankCapture.Raw otherBank = new BankCapture.Raw(true, true, true, false, 81, 81, SLOTS, SLOTS.size());
		foreign.offer(otherBank, 1, T, T, source);
		foreign.offer(otherBank, 2, T, T, source);
		check(foreign.accepted() != null && foreign.accepted().custody == null,
			"the inner bank read must belong to the witness account");
		gate.offer(bank, 3, T, T, source);
		check(gate.accepted() == display && gate.awaitingWitness(), "later witness starts new qualification");
		gate.retireSource();
		gate.offer(bank, 4, T.plusSeconds(1), T.plusSeconds(1), source);
		check(gate.accepted() == display, "raw transition prevents borrowing prior stability reads");
		gate.offer(bank, 5, T.plusSeconds(3), T.plusSeconds(3), source);
		BankCapture.Accepted accepted = gate.accepted();
		check(accepted != display && accepted.custody != null && accepted.at.equals(T.plusSeconds(3))
			&& accepted.custody.source.modeObservedAt.equals(mode.observedAt()), "new stable capture has its own custody and time");
		check(LiveObservation.builder(KEY, T.plusSeconds(5)).bank(accepted).build().bankCapture() == accepted,
			"exact accepted bank reaches the observation");
		ModeWitness regular = mode(RUN, 4, KEY, AccountType.REGULAR);
		gate.offer(bank, 6, T.plusSeconds(4), T.plusSeconds(4), stamp(regular, regular, 4, T.plusSeconds(4)).bankSource(FORMS));
		check(gate.accepted() == accepted && accepted.custody.source.mode == AccountType.IRONMAN,
			"one new mode witness cannot relabel the older bank");
		gate.reset();
		check(gate.accepted() == null, "sign-out clears current capture");
	}

	private static ModeWitness mode(UUID run, long binding, String key, AccountType type) {
		return new ModeWitness(run, binding, AccountScope.of(key, (int) binding), type, T.minusSeconds(5), "ACCOUNT_TYPE");
	}

	private static SourceStamp stamp(ModeWitness before, ModeWitness after, long sequence, Instant at) {
		return SourceStamp.match(KEY, before, after, World.MEMBERS, World.MEMBERS, sequence, at, at);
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
