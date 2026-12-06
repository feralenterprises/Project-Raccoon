package com.feralenterprises.raccoon.playtest.r02.host;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureClock;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.AccountType;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.ModeWitness;
import com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation.FiremakingEvidence;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation.InventoryEvidence;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation.InventoryOrigin;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation.SourceStamp;
import com.feralenterprises.raccoon.playtest.r02.host.PlannerQualification.Bank;
import com.feralenterprises.raccoon.playtest.r02.host.PlannerQualification.BankOrigin;
import com.feralenterprises.raccoon.playtest.r02.host.PlannerQualification.Envelope;
import com.feralenterprises.raccoon.playtest.r02.host.PlannerQualification.Inventory;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

/**
 * PF-N01-C3 red/green: default-disabled qualification at the exact accepted publication, INV-1..INV-4, bank custody
 * lineage (capture and same-account restore) and synchronous retirement. Runs {@link BankCustodyTests} first, so the
 * hosted check gates both. All witnesses are synthetic; the windows are test values, not product constants.
 */
public final class PlannerQualificationTests {
	private static final long ACCOUNT = 42;
	private static final String KEY = LiveObservation.accountKey(ACCOUNT);
	private static final String OTHER = LiveObservation.accountKey(81);
	private static final UUID RUN = new UUID(0, 7);
	private static final Instant T = Instant.parse("2026-12-06T12:00:00Z");
	private static final String MODE_SOURCE = "Game account-type varbit";
	private static final Map<Integer, Integer> FORMS = Map.of(1511, 1511, 1512, 1511, 995, 0);
	private static final PlannerQualification.Policy POLICY =
		new PlannerQualification.Policy(Duration.ofMinutes(5), Duration.ofHours(1));
	private static int passed;

	public static void main(String[] args) throws Exception {
		try { run(args); }
		catch (Throwable t) {
			// Fail the task instead of hanging it: an open store's writer thread and the EDT are not daemons.
			t.printStackTrace();
			System.exit(1);
		}
	}

	private static void run(String[] args) throws Exception {
		BankCustodyTests.main(args);
		SwingUtilities.invokeAndWait(PlannerQualificationTests::disabledByDefault);
		SwingUtilities.invokeAndWait(PlannerQualificationTests::exactAcceptedPublication);
		SwingUtilities.invokeAndWait(PlannerQualificationTests::inventoryContract);
		SwingUtilities.invokeAndWait(PlannerQualificationTests::bankCustody);
		retirementAndStaleness();
		sameAccountRestore();
		hostWiring();
		System.out.println("PlannerQualificationTests: " + passed + " passed");
	}

	// ------------------------------------------------------------------ fixtures

	/** The live frame with a synthetic intelligence projecting a verified mode and its C1 witness. */
	private static final class Rig {
		final AtomicReference<Instant> now = new AtomicReference<>(T);
		final FixtureDispatcher fixtures = new FixtureDispatcher(TestFixtures.registry(), new FixtureClock(Instant.EPOCH));
		final PlannerQualification gate = new PlannerQualification(now::get);
		final List<Envelope> envelopes = new ArrayList<>();
		final LiveFrame frame;
		int epoch = 10;
		long binding = 1;
		AccountType mode = AccountType.IRONMAN;
		Instant modeAt = T.minusSeconds(30);
		boolean witness = true;

		/** Builds the rig on the EDT (the live frame is EDT-only) from any thread. */
		static Rig make(AccountStore store) {
			if (SwingUtilities.isEventDispatchThread()) return new Rig(store);
			Rig[] made = new Rig[1];
			try { SwingUtilities.invokeAndWait(() -> made[0] = new Rig(store)); }
			catch (Exception e) { throw new AssertionError(e); }
			return made[0];
		}

		private Rig(AccountStore store) {
			frame = new LiveFrame(fixtures, () -> ++epoch, (e, d) -> { }, store);
			frame.setIntelligence(new AccountIntelligence() {
				@Override public void begin(AccountScope scope, int generation) { }
				@Override public boolean project(AccountScope scope, int generation, FixtureSnapshot.Builder b) {
					if (!witness) return true;
					b.accountType(Evidence.verified(mode, modeAt, MODE_SOURCE));
					b.modeWitness(new ModeWitness(RUN, binding, scope, mode, modeAt, MODE_SOURCE));
					return true;
				}
				@Override public void end(AccountScope scope) { }
				@Override public void close() { }
			});
			frame.setAcceptance(gate::accepted);
		}

		void enable() { gate.enable(POLICY, envelopes::add); }
		/** The witness the intelligence will project for this account's frame scope (as C1 publishes it). */
		ModeWitness w(String key) {
			AccountScope current = frame.scope();
			AccountScope scope = current != null && current.account().equals(key) ? current : AccountScope.of(key, epoch + 1);
			return new ModeWitness(RUN, binding, scope, mode, modeAt, MODE_SOURCE);
		}
		Envelope last() { return envelopes.get(envelopes.size() - 1); }
	}

	private static SourceStamp stamp(Rig r, String key, long sequence, Instant at) {
		ModeWitness w = r.w(key);
		return SourceStamp.match(key, w, w, BankCapture.World.MEMBERS, BankCapture.World.MEMBERS, sequence, at, at);
	}

	/** One collector reading at {@code at}: Firemaking 50 / 101,333 XP, carried logs, optional receipt and bank. */
	private static LiveObservation reading(Rig r, String key, long sequence, Instant at, Map<Integer, Long> carried,
			InventoryOrigin origin, Map<Integer, Integer> forms, BankCapture.Accepted bank) {
		SourceStamp s = stamp(r, key, sequence, at);
		InventoryEvidence inv = origin == null ? null : new InventoryEvidence(s, origin,
			origin == InventoryOrigin.SETTLED_EMPTY ? Map.of() : carried, forms);
		LiveObservation.Builder b = LiveObservation.builder(key, at).skill("firemaking", 50, 101_333).membersWorld(true)
			.inventory(carried).firemaking(new FiremakingEvidence(s, 101_333, 50, inv));
		if (bank != null) b.bank(bank);
		return b.build();
	}

	/** A real gate capture: two stable reads on advancing ticks, with a capture-time witness observed before them. */
	private static BankCapture.Accepted capture(Rig r, Instant at, List<BankCapture.Slot> slots, AccountType capturedMode) {
		ModeWitness then = new ModeWitness(RUN, r.binding, r.w(KEY).scope(), capturedMode, at.minusSeconds(10), MODE_SOURCE);
		BankCapture.Source source = SourceStamp.match(KEY, then, then, BankCapture.World.MEMBERS, BankCapture.World.MEMBERS,
			1, at.minusSeconds(1), at.minusSeconds(1)).bankSource(formsOf(slots));
		BankCapture gate = new BankCapture();
		BankCapture.Raw raw = new BankCapture.Raw(true, true, true, false, ACCOUNT, ACCOUNT, slots, slots.size());
		gate.offer(raw, 1, at.minusSeconds(1), at.minusSeconds(1), source);
		gate.offer(raw, 2, at, at, source);
		BankCapture.Accepted a = gate.accepted();
		check(a != null && a.custody != null && a.at.equals(at), "fixture: synthetic capture accepted with custody");
		return a;
	}

	/** As the collector reads them: verified forms for the IDs actually present (unknown IDs stay absent). */
	private static Map<Integer, Integer> formsOf(List<BankCapture.Slot> slots) {
		Map<Integer, Integer> forms = new java.util.LinkedHashMap<>();
		for (BankCapture.Slot slot : slots) if (FORMS.containsKey(slot.id)) forms.put(slot.id, FORMS.get(slot.id));
		return forms;
	}

	private static final List<BankCapture.Slot> LOGS = List.of(new BankCapture.Slot(1511, 300, true), new BankCapture.Slot(995, 5, true));

	// ------------------------------------------------------------------ requirement 1

	private static void disabledByDefault() {
		Rig r = Rig.make(null);
		r.frame.publish(reading(r, KEY, 1, T, Map.of(1511, 3L), InventoryOrigin.DIRECT, Map.of(1511, 1511), null));
		check(r.envelopes.isEmpty() && !r.gate.enabled(), "disabled by default: no envelope, no work");
		check(r.fixtures.current() != null && r.fixtures.current().scope().account().equals(KEY), "disabled: publication unchanged");
		r.gate.enable(POLICY, null);
		r.frame.refresh();
		check(r.envelopes.isEmpty() && !r.gate.enabled(), "a policy without a sink stays disabled");
		r.gate.enable(null, r.envelopes::add);
		r.frame.refresh();
		check(r.envelopes.isEmpty(), "a sink without a policy stays disabled (no built-in windows)");
	}

	private static void exactAcceptedPublication() {
		Rig r = Rig.make(null);
		r.enable();
		LiveObservation o = reading(r, KEY, 1, T, Map.of(1511, 3L), InventoryOrigin.DIRECT, Map.of(1511, 1511), null);
		r.frame.publish(o);
		Envelope e = r.last();
		check(r.envelopes.size() == 1 && e.snapshot == r.fixtures.current() && e.origin == o, "exact accepted snapshot object and its origin");
		check(e.qualified() && e.current(T), "qualified and current: " + e.refusals);
		check(e.source.at.equals(T) && e.source.sequence == 1 && e.xp == 101_333 && e.level == 50, "original source time, sequence and totals");
		check(e.xpFresh && e.baseLevelFresh && e.ordinaryWorldVerified && e.eligibleAccountType == AccountType.IRONMAN,
			"skill, world and mode taken from the same source read");
		check(e.witness.equals(r.fixtures.current().modeWitness().orElse(null)), "the accepted snapshot's own C1 witness");
		check(e.expiresAt.equals(T.plus(POLICY.sourceValidity)), "validity runs from the source time");
		r.now.set(T.plusSeconds(60));
		r.frame.refresh();
		Envelope again = r.last();
		check(again.snapshot == r.fixtures.current() && again.snapshot != e.snapshot && again.origin == o,
			"intelligence refresh: new accepted snapshot, same origin");
		check(again.source.at.equals(T) && again.expiresAt.equals(e.expiresAt), "republication never renews the source window");

		Rig noWitness = Rig.make(null);
		noWitness.witness = false;
		noWitness.enable();
		noWitness.frame.publish(reading(noWitness, KEY, 1, T, Map.of(), null, Map.of(), null));
		check(!noWitness.last().qualified() && noWitness.last().refusals.contains("no-mode-witness"), "no C1 witness: unqualified");

		Rig other = Rig.make(null);
		other.enable();
		LiveObservation stale = reading(other, KEY, 1, T, Map.of(), null, Map.of(), null);
		other.binding = 2;
		other.frame.publish(stale);
		check(other.last().refusals.contains("witness-mismatch"), "a stamp from another binding never matches the witness");

		Rig foreign = Rig.make(null);
		foreign.enable();
		LiveObservation late = LiveObservation.builder(KEY, T).skill("firemaking", 50, 101_333).membersWorld(true).inventory(Map.of())
			.firemaking(new FiremakingEvidence(stamp(foreign, KEY, 1, T.minusSeconds(5)), 101_333, 50, null)).build();
		foreign.frame.publish(late);
		check(foreign.last().refusals.contains("skill-not-from-source") && foreign.last().refusals.contains("world"),
			"display stamps newer than the source read are not treated as source evidence");
	}

	// ------------------------------------------------------------------ INV-1..INV-4

	private static void inventoryContract() {
		Rig r = Rig.make(null);
		r.enable();
		r.frame.publish(reading(r, KEY, 1, T, Map.of(1511, 3L), InventoryOrigin.DIRECT, Map.of(1511, 1511), null));
		check(r.last().inventoryDecision == Inventory.ELIGIBLE, "INV-1 direct receipt at the container's exact time is eligible");
		check(r.last().inventory == null && !PlannerQualification.INVENTORY_ADMISSION, "INV-4: eligible inventory is still withheld");

		r.frame.publish(reading(r, KEY, 2, T.plusSeconds(1), Map.of(), InventoryOrigin.SETTLED_EMPTY, Map.of(), null));
		check(r.last().inventoryDecision == Inventory.ELIGIBLE && r.last().inventory == null, "INV-1 settled-empty eligible, withheld");

		r.frame.publish(reading(r, KEY, 3, T.plusSeconds(2), Map.of(1511, 3L), InventoryOrigin.EVENT, Map.of(1511, 1511), null));
		check(r.last().inventoryDecision == Inventory.EVENT_ORIGIN && r.last().inventory == null, "INV-2: event-carried never qualifies");

		r.frame.publish(reading(r, KEY, 4, T.plusSeconds(3), Map.of(1511, 3L, 1000, 1L), InventoryOrigin.DIRECT, Map.of(1511, 1511), null));
		check(r.last().inventoryDecision == Inventory.UNRESOLVED_FORM, "INV-3: a present ID without a verified form withholds");

		SourceStamp early = stamp(r, KEY, 5, T.plusSeconds(3));
		LiveObservation shifted = LiveObservation.builder(KEY, T.plusSeconds(4)).skill("firemaking", 50, 101_333).membersWorld(true)
			.inventory(Map.of(1511, 3L)).firemaking(new FiremakingEvidence(early, 101_333, 50,
				new InventoryEvidence(early, InventoryOrigin.DIRECT, Map.of(1511, 3L), Map.of(1511, 1511)))).build();
		r.frame.publish(shifted);
		check(r.last().inventoryDecision == Inventory.TIME_MISMATCH, "INV-1: container time must equal the receipt time exactly");

		SourceStamp at5 = stamp(r, KEY, 6, T.plusSeconds(5));
		FiremakingEvidence mismatched = new FiremakingEvidence(at5, 101_333, 50,
			new InventoryEvidence(at5, InventoryOrigin.DIRECT, Map.of(1511, 3L), Map.of(1511, 1511)));
		r.frame.publish(LiveObservation.builder(KEY, T.plusSeconds(5)).skill("firemaking", 50, 101_333).membersWorld(true)
			.inventory(Map.of(1511, 4L)).firemaking(mismatched).build());
		check(r.last().inventoryDecision == Inventory.ABSENT && r.last().refusals.contains("no-firemaking-source"),
			"producer already drops a receipt whose items differ from the shown inventory");
		check(PlannerQualification.inventory(r.fixtures.current(), mismatched, r.fixtures.current().modeWitness().orElse(null), Set.of())
			== Inventory.ITEMS_MISMATCH, "INV-1 defense in depth: container items must equal the receipt");

		r.frame.publish(reading(r, KEY, 6, T.plusSeconds(6), Map.of(1511, 3L), InventoryOrigin.DIRECT, Map.of(1511, 1511), null));
		FixtureSnapshot s = r.fixtures.current();
		FiremakingEvidence f = r.last().origin.firemaking();
		check(PlannerQualification.inventory(s, f, s.modeWitness().orElse(null), Set.of()) == Inventory.ELIGIBLE, "fixture: eligible receipt");
		ModeWitness elsewhere = new ModeWitness(RUN, 9, s.scope(), AccountType.IRONMAN, r.modeAt, MODE_SOURCE);
		check(PlannerQualification.inventory(s, f, elsewhere, Set.of()) == Inventory.WITNESS_MISMATCH, "INV-1: receipt witness must be the snapshot's");
		check(PlannerQualification.inventory(s, null, elsewhere, Set.of()) == Inventory.ABSENT, "no receipt is absent, never inferred");

		r.now.set(T.plusSeconds(10));
		BankCapture.Accepted bank = capture(r, T.plusSeconds(6), LOGS, AccountType.IRONMAN);
		r.frame.publish(reading(r, KEY, 7, T.plusSeconds(7), Map.of(1511, 3L), InventoryOrigin.DIRECT, Map.of(1511, 0), bank));
		check(r.last().inventoryDecision == Inventory.DISPUTED_FORM && r.last().bank.decision == Bank.DISPUTED_FORM,
			"INV-3: a form disputed between receipt and bank withholds both (" + r.last().inventoryDecision + ", " + r.last().bank.decision + ")");
		r.frame.publish(reading(r, KEY, 8, T.plusSeconds(8), Map.of(1511, 3L), InventoryOrigin.DIRECT, Map.of(1511, 1511), bank));
		check(r.last().inventoryDecision == Inventory.ELIGIBLE && r.last().bank.decision == Bank.ELIGIBLE && r.last().inventory == null,
			"agreeing forms: bank admitted, inventory eligible but withheld (INV-4)");
	}

	// ------------------------------------------------------------------ requirement 2

	private static void bankCustody() {
		Rig r = Rig.make(null);
		r.enable();
		BankCapture.Accepted bank = capture(r, T.minusSeconds(60), LOGS, AccountType.IRONMAN);
		r.frame.publish(reading(r, KEY, 1, T, Map.of(), InventoryOrigin.SETTLED_EMPTY, Map.of(), bank));
		PlannerQualification.BankEvidence b = r.last().bank;
		check(b.decision == Bank.ELIGIBLE && b.origin == BankOrigin.CAPTURE, "accepted capture is a bank witness: " + b.decision);
		check(b.container == r.fixtures.current().container(Container.BANK) && b.capturedAt.equals(bank.at)
			&& b.capture().equals(bank.custody.capture) && b.custody.source.binding == 1 && b.custody.source.run.equals(RUN),
			"bank keeps the exact container, capture UUID, run, binding and original time");

		r.frame.publish(LiveObservation.builder(KEY, T.plusSeconds(1)).skill("firemaking", 50, 101_333).membersWorld(true)
			.bank(Map.of(1511, 300L), T.minusSeconds(60)).firemaking(new FiremakingEvidence(stamp(r, KEY, 2, T.plusSeconds(1)), 101_333, 50, null)).build());
		check(r.last().bank.decision == Bank.DISPLAY_ONLY && !r.last().bank.admitted(), "a display-only bank is never custody");

		Rig changed = Rig.make(null);
		changed.enable();
		BankCapture.Accepted ironBank = capture(changed, T.minusSeconds(60), LOGS, AccountType.IRONMAN);
		changed.mode = AccountType.REGULAR;
		changed.frame.publish(reading(changed, KEY, 1, T, Map.of(), null, Map.of(), ironBank));
		check(changed.last().bank.decision == Bank.MODE_INELIGIBLE && changed.last().bank.custody.source.mode == AccountType.IRONMAN,
			"a later witness is never applied to an older bank");

		Rig old = Rig.make(null);
		old.enable();
		BankCapture.Accepted aged = capture(old, T.minus(Duration.ofHours(2)), LOGS, AccountType.IRONMAN);
		old.frame.publish(reading(old, KEY, 1, T, Map.of(), null, Map.of(), aged));
		check(old.last().bank.decision == Bank.TOO_OLD, "bank older than the policy window is withheld");

		Rig odd = Rig.make(null);
		odd.enable();
		BankCapture.Accepted unknown = capture(odd, T.minusSeconds(60),
			List.of(new BankCapture.Slot(1511, 300, true), new BankCapture.Slot(1000, 1, true)), AccountType.IRONMAN);
		odd.frame.publish(reading(odd, KEY, 1, T, Map.of(), null, Map.of(), unknown));
		check(odd.last().bank.decision == Bank.UNRESOLVED_FORM, "INV-3: bank with an unverified form is withheld whole");

		Rig future = Rig.make(null);
		future.enable();
		BankCapture.Accepted ahead = capture(future, T.plusSeconds(1), LOGS, AccountType.IRONMAN);
		future.frame.publish(reading(future, KEY, 1, T.plusSeconds(1), Map.of(), null, Map.of(), ahead));
		check(future.last().bank.decision == Bank.CLOCK && future.last().refusals.contains("source-in-future"),
			"evidence from the future is refused");
	}

	// ------------------------------------------------------------------ requirement 3

	private static void retirementAndStaleness() throws Exception {
		Rig r = Rig.make(null);
		SwingUtilities.invokeAndWait(() -> {
			r.enable();
			r.frame.publish(reading(r, KEY, 1, T, Map.of(), null, Map.of(), null));
		});
		Envelope first = r.last();
		check(first.current(T), "fixture: current before retirement");
		r.now.set(T.plusSeconds(2));
		r.gate.retire(); // the test thread stands in for the client thread
		check(!first.current(T.plusSeconds(2)), "retirement is synchronous on any thread: earlier envelope no longer current");
		SwingUtilities.invokeAndWait(() -> r.frame.publish(reading(r, KEY, 2, T.plusSeconds(1), Map.of(), null, Map.of(), null)));
		check(r.last().refusals.contains("source-before-retirement"), "a reading taken before retirement and delivered after is refused");
		r.now.set(T.plusSeconds(4));
		SwingUtilities.invokeAndWait(() -> r.frame.publish(reading(r, KEY, 3, T.plusSeconds(3), Map.of(), null, Map.of(), null)));
		check(r.last().qualified(), "recovery needs a genuinely newer source read: " + r.last().refusals);

		SwingUtilities.invokeAndWait(() -> {
			FixtureSnapshot older = first.snapshot;
			r.gate.accepted(older, first.origin, null);
		});
		check(r.last().refusals.contains("out-of-order"), "a delayed older publication is refused");

		SwingUtilities.invokeAndWait(() -> r.frame.publish(reading(r, KEY, 2, T.plusSeconds(4), Map.of(), null, Map.of(), null)));
		check(r.last().refusals.contains("sequence-regressed"), "a regressed source sequence for the same binding is refused");

		Envelope before = r.last();
		r.now.set(T.plusSeconds(1));
		SwingUtilities.invokeAndWait(() -> r.frame.publish(reading(r, KEY, 9, T, Map.of(), null, Map.of(), null)));
		check(r.last().refusals.contains("clock-regressed") && !before.current(T.plusSeconds(4)), "clock regression retires");

		r.now.set(T.plusSeconds(20));
		r.binding = 2; // C1 renews the binding on every account change
		SwingUtilities.invokeAndWait(() -> r.frame.publish(reading(r, OTHER, 1, T.plusSeconds(19), Map.of(), null, Map.of(), null)));
		check(r.last().refusals.contains("account-replaced"), "account replacement retires and refuses the first reading");
		SwingUtilities.invokeAndWait(() -> r.frame.publish(reading(r, OTHER, 2, T.plusSeconds(20), Map.of(), null, Map.of(), null)));
		check(r.last().refusals.contains("source-before-retirement"), "a reading no newer than the replacement retirement stays refused");
		r.now.set(T.plusSeconds(21));
		SwingUtilities.invokeAndWait(() -> r.frame.publish(reading(r, OTHER, 3, T.plusSeconds(21), Map.of(), null, Map.of(), null)));
		check(r.last().qualified() && r.last().snapshot.scope().account().equals(OTHER),
			"the new account qualifies on its own newer evidence: " + r.last().refusals);

		r.now.set(T.plusSeconds(21).plus(POLICY.sourceValidity));
		check(!r.last().current(r.now.get()), "envelope expires at source time + window, not publication time");
		SwingUtilities.invokeAndWait(() -> r.frame.refresh());
		check(r.last().refusals.contains("expired"), "republishing an expired source never renews it");

		SwingUtilities.invokeAndWait(() -> {
			r.gate.enable(POLICY, e -> { throw new IllegalStateException("consumer failure"); });
			r.frame.publish(reading(r, OTHER, 4, r.now.get(), Map.of(), null, Map.of(), null));
		});
		check(r.fixtures.current().revision() > 0, "a failing consumer never affects the publication");
	}

	private static void sameAccountRestore() throws Exception {
		Path dir = Files.createTempDirectory("pf-n01-c3-restore");
		try {
			AccountStore first = new AccountStore(dir, (e, d) -> { });
			Rig r1 = Rig.make(first);
			r1.modeAt = T.minusSeconds(200);
			BankCapture.Accepted[] bank = new BankCapture.Accepted[1];
			SwingUtilities.invokeAndWait(() -> {
				r1.enable();
				bank[0] = capture(r1, T.minusSeconds(120), LOGS, AccountType.IRONMAN);
				r1.frame.publish(reading(r1, KEY, 1, T.minusSeconds(100), Map.of(), null, Map.of(), bank[0]));
			});
			// Let the first session's record load complete on the EDT so the held capture is merged and written
			// through the normal update path; close() itself never waits for its writer.
			first.flush();
			SwingUtilities.invokeAndWait(() -> { });
			first.flush();
			check(first.cached(KEY) != null && first.cached(KEY).bank != null, "the first session persisted its accepted capture");
			first.close();

			AccountStore second = new AccountStore(dir, (e, d) -> { });
			Rig r2 = Rig.make(second);
			r2.modeAt = T.minusSeconds(5);
			r2.binding = 3;
			SwingUtilities.invokeAndWait(() -> {
				r2.enable();
				r2.frame.publish(reading(r2, KEY, 1, T, Map.of(), null, Map.of(), null));
			});
			long deadline = System.nanoTime() + 10_000_000_000L;
			while (System.nanoTime() < deadline && r2.envelopes.stream().noneMatch(e -> e.bank.origin == BankOrigin.RESTORE)) {
				Thread.sleep(10);
				SwingUtilities.invokeAndWait(() -> { });
			}
			Envelope restored = r2.envelopes.stream().filter(e -> e.bank.origin == BankOrigin.RESTORE).findFirst().orElse(null);
			check(restored != null && restored.bank.decision == Bank.ELIGIBLE, "same-account restore is a bank witness "
				+ r2.envelopes.stream().map(e -> e.bank.origin + "/" + e.bank.decision + e.refusals).collect(java.util.stream.Collectors.toList()));
			check(restored.bank.capture().equals(bank[0].custody.capture) && restored.bank.capturedAt.equals(bank[0].at)
				&& restored.bank.custody.source.binding == 1
				&& restored.bank.custody.source.modeObservedAt.equals(bank[0].custody.source.modeObservedAt)
				&& !restored.bank.custody.source.modeObservedAt.equals(r2.modeAt),
				"restore keeps the original capture, time, binding and capture-time mode observation");
			check(restored.snapshot.container(Container.BANK) == restored.bank.container, "restore uses the accepted snapshot's own bank");
			check(restored.witness.binding() == 3, "the current witness is reported, never written into the old bank");
			second.flush();
			second.close();
		} finally {
			try (Stream<Path> paths = Files.walk(dir)) {
				for (Path p : (Iterable<Path>) paths.sorted(Comparator.reverseOrder())::iterator) Files.deleteIfExists(p);
			}
		}
	}

	private static void hostWiring() throws Exception {
		HostLifecycle h = new HostLifecycle(new Properties(), new DefaultFontSource(), null,
			PlannerQualificationTests.class.getClassLoader(), new JPanel(), new JPanel());
		Rig r = Rig.make(null);
		SwingUtilities.invokeAndWait(() -> {
			r.frame.setAcceptance(h.plannerAcceptance());
			r.frame.publish(reading(r, KEY, 1, T, Map.of(), null, Map.of(), null));
		});
		check(r.envelopes.isEmpty(), "host: planner qualification is disabled by default");
		List<Envelope> got = new ArrayList<>();
		SwingUtilities.invokeAndWait(() -> {
			h.setPlannerQualification(POLICY, got::add);
			r.frame.publish(reading(r, KEY, 2, Instant.now(), Map.of(), null, Map.of(), null));
		});
		check(got.size() == 1 && got.get(0).qualified() && got.get(0).current(Instant.now()), "host: enabled sink receives the accepted publication");
		for (String raw : List.of("HOPPING", "LOADING", "LOGIN_SCREEN", "CONNECTION_LOST")) {
			Envelope e = got.get(got.size() - 1);
			h.gameState(raw); // client thread in production: synchronous retirement before the EDT dispatch
			check(!e.current(Instant.now()), "host: raw " + raw + " retires synchronously");
			Thread.sleep(2);
			SwingUtilities.invokeAndWait(() -> r.frame.publish(reading(r, KEY, 1 + got.size() + 1, Instant.now(), Map.of(), null, Map.of(), null)));
			check(got.get(got.size() - 1).qualified(), "host: a newer source read after " + raw + " qualifies again");
		}
		SwingUtilities.invokeAndWait(() -> h.setPlannerQualification(null, null));
		int before = got.size();
		SwingUtilities.invokeAndWait(() -> r.frame.publish(reading(r, KEY, 99, Instant.now(), Map.of(), null, Map.of(), null)));
		check(got.size() == before, "host: disabling stops delivery");
	}

	private static void check(boolean condition, String label) {
		if (!condition) throw new AssertionError(label);
		passed++;
	}
}
