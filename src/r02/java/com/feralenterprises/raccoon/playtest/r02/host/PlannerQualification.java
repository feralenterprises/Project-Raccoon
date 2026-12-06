package com.feralenterprises.raccoon.playtest.r02.host;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.AccountType;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.ModeWitness;
import com.feralenterprises.raccoon.playtest.r02.fixture.SkillObservation;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation.FiremakingEvidence;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation.InventoryEvidence;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation.InventoryOrigin;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import javax.swing.SwingUtilities;

/**
 * PF-N01-C3: default-disabled planner qualification at the exact publication the dispatcher accepted.
 *
 * <p>Disabled until a {@link Policy} and a {@link Sink} are both set. While disabled it does no work: it starts no
 * planner, calls no adapter and needs no shipping wiring. When enabled, every accepted live publication yields one
 * reason-coded {@link Envelope}. The envelope carries the identical accepted snapshot object, the originating
 * {@link LiveObservation}, the collector's original source stamp (C1 mode witness, world, sequence, time) and the bank
 * custody lineage. Republications never renew source times. Validity derives from the original source instant, never
 * from the publication.
 *
 * <p>Retirement ({@link #retire}) is synchronous and safe on any thread. The host calls it on the client thread at every
 * raw non-LOGGED_IN state (hop, loading, sign-out, connection loss) and at stop, before any queued delivery can run.
 * Every envelope issued before it stops being {@linkplain Envelope#current current}. A publication whose source was read
 * no later than the retirement is refused, and recovery needs a genuinely newer source read. Account replacement and
 * clock regression retire in the same way.
 *
 * <p>Inventory follows coordinator contract INV-1..INV-4 (queue {@code 987adce}). The INV-1/INV-3 predicate is computed
 * and reported, but carried inventory is never admitted ({@link #INVENTORY_ADMISSION}) until Feral PF-L11 accepts the
 * mapping and C3-INV is separately cleared. No numeric windows are pinned by the PF-N01 contracts, so none are built in.
 * The caller's {@link Policy} supplies them, and nothing qualifies without one.
 */
public final class PlannerQualification {
	/** INV-4: carried inventory is withheld until PF-L11 accepts INV-1 and C3-INV is cleared. */
	static final boolean INVENTORY_ADMISSION = false;
	static final String FIREMAKING = "firemaking";

	/** EDT: receives one envelope per accepted live publication while enabled. */
	public interface Sink { void qualified(Envelope envelope); }

	/** Windows the caller must choose; there is deliberately no default. */
	public static final class Policy {
		public final Duration sourceValidity;
		public final Duration bankMaxAge;

		public Policy(Duration sourceValidity, Duration bankMaxAge) {
			this.sourceValidity = Objects.requireNonNull(sourceValidity);
			this.bankMaxAge = Objects.requireNonNull(bankMaxAge);
			if (sourceValidity.isNegative() || sourceValidity.isZero() || bankMaxAge.isNegative() || bankMaxAge.isZero())
				throw new IllegalArgumentException("planner windows must be positive");
		}
	}

	/** INV-1/INV-3 outcome for carried inventory. Only ELIGIBLE could ever be admitted (and is not, under INV-4). */
	public enum Inventory { ELIGIBLE, ABSENT, EVENT_ORIGIN, NOT_CURRENT, TIME_MISMATCH, ITEMS_MISMATCH, WITNESS_MISMATCH,
		UNRESOLVED_FORM, DISPUTED_FORM }

	public enum BankOrigin { CAPTURE, RESTORE }

	/** Bank custody outcome. Only ELIGIBLE is a planner bank witness. */
	public enum Bank { ELIGIBLE, ABSENT, DISPLAY_ONLY, CONTAINER_MISMATCH, FOREIGN, MODE_INELIGIBLE, CLOCK, TOO_OLD,
		UNRESOLVED_FORM, DISPUTED_FORM }

	/** The bank exactly as published, with the producer custody it came from (null when there is none). */
	public static final class BankEvidence {
		public final Bank decision;
		public final BankOrigin origin;
		/** The accepted snapshot's own BANK container object, or null. */
		public final ContainerObservation container;
		public final BankCapture.Custody custody;
		/** The original capture time, never a publication or restore time. */
		public final Instant capturedAt;

		BankEvidence(Bank decision, BankOrigin origin, ContainerObservation container, BankCapture.Custody custody, Instant capturedAt) {
			this.decision = decision;
			this.origin = origin;
			this.container = container;
			this.custody = custody;
			this.capturedAt = capturedAt;
		}

		public boolean admitted() { return decision == Bank.ELIGIBLE; }
		public UUID capture() { return custody == null ? null : custody.capture; }
	}

	/** One reason-coded qualification of one accepted publication. Immutable. */
	public final class Envelope {
		public final FixtureSnapshot snapshot;
		public final LiveObservation origin;
		public final Instant evaluatedAt;
		public final Instant expiresAt;
		public final long epoch;
		/** Empty when qualified. */
		public final List<String> refusals;
		public final ModeWitness witness;
		public final LiveObservation.SourceStamp source;
		public final long xp;
		public final int level;
		public final boolean ordinaryWorldVerified;
		public final AccountType eligibleAccountType;
		public final boolean xpFresh;
		public final boolean baseLevelFresh;
		public final Inventory inventoryDecision;
		/** Always null under INV-4. When admitted later, only the accepted snapshot's own INVENTORY object. */
		public final ContainerObservation inventory;
		public final BankEvidence bank;

		Envelope(FixtureSnapshot snapshot, LiveObservation origin, Instant evaluatedAt, Instant expiresAt, long epoch,
				List<String> refusals, ModeWitness witness, FiremakingEvidence f, boolean world, boolean xpFresh,
				boolean levelFresh, Inventory inventoryDecision, ContainerObservation inventory, BankEvidence bank) {
			this.snapshot = snapshot;
			this.origin = origin;
			this.evaluatedAt = evaluatedAt;
			this.expiresAt = expiresAt;
			this.epoch = epoch;
			this.refusals = Collections.unmodifiableList(new ArrayList<>(refusals));
			this.witness = witness;
			this.source = f == null ? null : f.source;
			this.xp = f == null ? -1 : f.xp;
			this.level = f == null ? -1 : f.level;
			this.ordinaryWorldVerified = world;
			this.eligibleAccountType = witness == null ? null : witness.mode();
			this.xpFresh = xpFresh;
			this.baseLevelFresh = levelFresh;
			this.inventoryDecision = inventoryDecision;
			this.inventory = inventory;
			this.bank = bank;
		}

		public boolean qualified() { return refusals.isEmpty(); }

		/** Any thread: still usable. False after any retirement, outside its window, or when it never qualified. */
		public boolean current(Instant now) {
			return qualified() && epoch == PlannerQualification.this.epoch.get() && expiresAt != null
				&& !now.isBefore(evaluatedAt) && now.isBefore(expiresAt);
		}
	}

	private final Supplier<Instant> clock;
	private final AtomicLong epoch = new AtomicLong();
	/** Any-thread retirement instant: sources read at or before it never qualify again. */
	private volatile Instant retiredAt;
	// EDT only.
	private Policy policy;
	private Sink sink;
	private Instant lastClock;
	private String lastAccount;
	private AccountScope lastScope;
	private int lastGeneration;
	private long lastRevision;
	private UUID lastRun;
	private long lastBinding;
	private long lastSequence;
	private String lastSequenceAccount;

	public PlannerQualification(Supplier<Instant> clock) { this.clock = Objects.requireNonNull(clock); }

	/** EDT. A null policy or sink disables it (the default). Any change invalidates earlier envelopes. */
	public void enable(Policy policy, Sink sink) {
		requireEdt();
		boolean on = policy != null && sink != null;
		this.policy = on ? policy : null;
		this.sink = on ? sink : null;
		epoch.incrementAndGet();
	}

	public boolean enabled() { return sink != null && policy != null; }

	/** Any thread, synchronous: retire admission and every pending envelope or reply, before any queued delivery. */
	public void retire() {
		retiredAt = clock.get();
		epoch.incrementAndGet();
	}

	/** EDT, from {@link LiveFrame} after the dispatcher accepted {@code snapshot}, built from {@code origin}. */
	public void accepted(FixtureSnapshot snapshot, LiveObservation origin, AccountStore.Saved saved) {
		Sink out = sink;
		Policy p = policy;
		if (out == null || p == null || snapshot == null || origin == null) return;
		requireEdt();
		Instant now = clock.get();
		List<String> refusals = new ArrayList<>();
		if (lastClock != null && now.isBefore(lastClock)) {
			retire();
			refusals.add("clock-regressed");
		}
		if (lastClock == null || now.isAfter(lastClock)) lastClock = now;
		AccountScope scope = snapshot.scope();
		if (!scope.live() || !origin.accountKey().equals(scope.account())) refusals.add("scope");
		if (lastAccount != null && !lastAccount.equals(scope.account())) {
			retire();
			refusals.add("account-replaced");
		}
		lastAccount = scope.account();
		if (scope.equals(lastScope) && (snapshot.generation() < lastGeneration
				|| (snapshot.generation() == lastGeneration && snapshot.revision() <= lastRevision))) {
			refusals.add("out-of-order");
		} else {
			lastScope = scope;
			lastGeneration = snapshot.generation();
			lastRevision = snapshot.revision();
		}
		long issued = epoch.get();
		Instant retired = retiredAt;

		FiremakingEvidence f = origin.firemaking();
		ModeWitness w = snapshot.modeWitness().orElse(null);
		Instant expires = null;
		boolean world = false, xpFresh = false, levelFresh = false;
		if (w == null) refusals.add("no-mode-witness");
		if (f == null) refusals.add("no-firemaking-source");
		else {
			LiveObservation.SourceStamp s = f.source;
			if (w != null && (!w.equals(s.mode) || !w.witnesses(s.mode.run(), s.mode.binding(), scope.account())))
				refusals.add("witness-mismatch");
			if (s.at.isAfter(now)) refusals.add("source-in-future");
			if (retired != null && !s.at.isAfter(retired)) refusals.add("source-before-retirement");
			boolean sameBinding = s.mode.run().equals(lastRun) && s.mode.binding() == lastBinding
				&& scope.account().equals(lastSequenceAccount);
			if (sameBinding && s.sequence < lastSequence) refusals.add("sequence-regressed");
			else {
				lastRun = s.mode.run();
				lastBinding = s.mode.binding();
				lastSequenceAccount = scope.account();
				lastSequence = s.sequence;
			}
			expires = s.at.plus(p.sourceValidity);
			if (!now.isBefore(expires)) refusals.add("expired");
			SkillObservation skill = snapshot.skill(FIREMAKING);
			xpFresh = sameReading(skill.exactXp(), f.xp, s.at);
			levelFresh = sameReading(skill.level(), (long) f.level, s.at);
			Evidence<Boolean> members = snapshot.membersWorld();
			world = members.status() == EvidenceStatus.VERIFIED && members.value() != null && s.at.equals(members.observedAt())
				&& members.value() == (s.world == BankCapture.World.MEMBERS);
			if (!world) refusals.add("world");
			if (!xpFresh || !levelFresh) refusals.add("skill-not-from-source");
		}
		Set<Integer> disputed = disputedForms(f, origin, saved, now);
		Inventory inv = inventory(snapshot, f, w, disputed);
		ContainerObservation admittedInventory = INVENTORY_ADMISSION && inv == Inventory.ELIGIBLE
			? snapshot.container(Container.INVENTORY) : null;
		BankEvidence bank = bank(snapshot, origin, saved, w, now, p, disputed);
		Envelope e = new Envelope(snapshot, origin, now, expires, issued, refusals, w, f, world, xpFresh, levelFresh, inv,
			admittedInventory, bank);
		try { out.qualified(e); } catch (RuntimeException ignored) { /* a failing consumer never affects the host */ }
	}

	private static boolean sameReading(Evidence<? extends Number> e, long value, Instant at) {
		return e.status() == EvidenceStatus.VERIFIED && e.value() != null && e.value().longValue() == value && at.equals(e.observedAt());
	}

	/** INV-1 and INV-3 for carried inventory (computed for the record; never admitted under INV-4). */
	static Inventory inventory(FixtureSnapshot snapshot, FiremakingEvidence f, ModeWitness w, Set<Integer> disputed) {
		InventoryEvidence inv = f == null ? null : f.inventory;
		if (inv == null) return Inventory.ABSENT;
		if (inv.origin == InventoryOrigin.EVENT) return Inventory.EVENT_ORIGIN;
		ContainerObservation c = snapshot.container(Container.INVENTORY);
		if (c == null || c.state() != ContainerState.CURRENT) return Inventory.NOT_CURRENT;
		if (!inv.source.at.equals(c.observedAt()) || !f.source.at.equals(c.observedAt())) return Inventory.TIME_MISMATCH;
		if (!c.items().equals(inv.items)) return Inventory.ITEMS_MISMATCH;
		String account = snapshot.scope().account();
		if (w == null || !w.equals(inv.source.mode) || !w.witnesses(w.run(), w.binding(), account)) return Inventory.WITNESS_MISMATCH;
		if (!inv.forms.keySet().containsAll(inv.items.keySet())) return Inventory.UNRESOLVED_FORM;
		if (inv.items.keySet().stream().anyMatch(disputed::contains)) return Inventory.DISPUTED_FORM;
		return Inventory.ELIGIBLE;
	}

	/** Bank custody: the exact accepted capture, or a same-account restore, with its original lineage. */
	static BankEvidence bank(FixtureSnapshot snapshot, LiveObservation o, AccountStore.Saved saved, ModeWitness w,
			Instant now, Policy p, Set<Integer> disputed) {
		ContainerObservation c = snapshot.container(Container.BANK);
		BankOrigin origin;
		BankCapture.Custody custody;
		Instant at;
		Map<Integer, Long> items;
		if (o.bank() != null) {
			origin = BankOrigin.CAPTURE;
			BankCapture.Accepted a = o.bankCapture();
			if (a == null || a.custody == null || !a.at.equals(o.bankObservedAt()) || !a.items.equals(o.bank()))
				return new BankEvidence(Bank.DISPLAY_ONLY, origin, c, null, o.bankObservedAt());
			custody = a.custody;
			at = a.at;
			items = a.items;
		} else if (saved != null && saved.bank != null && saved.bankAt != null) {
			origin = BankOrigin.RESTORE;
			custody = saved.bankCustody(now);
			at = saved.bankAt;
			items = saved.bank;
			if (custody == null) return new BankEvidence(Bank.DISPLAY_ONLY, origin, c, null, at);
		} else return new BankEvidence(Bank.ABSENT, null, c, null, null);
		Bank d;
		String account = snapshot.scope().account();
		BankCapture.Source s = custody.source;
		if (c == null || c.state() != ContainerState.HISTORICAL || !at.equals(c.observedAt()) || !c.items().equals(items))
			d = Bank.CONTAINER_MISMATCH;
		else if (!account.equals(custody.account) || !account.equals(s.account) || s.modeObservedAt == null || s.binding < 1)
			d = Bank.FOREIGN;
		else if (w == null || s.mode != w.mode() || s.modeObservedAt.isAfter(at)) d = Bank.MODE_INELIGIBLE;
		else if (at.isAfter(now)) d = Bank.CLOCK;
		else if (Duration.between(at, now).compareTo(p.bankMaxAge) > 0) d = Bank.TOO_OLD;
		else if (!s.forms.keySet().containsAll(items.keySet())) d = Bank.UNRESOLVED_FORM;
		else if (items.keySet().stream().anyMatch(disputed::contains)) d = Bank.DISPUTED_FORM;
		else d = Bank.ELIGIBLE;
		return new BankEvidence(d, origin, c, custody, at);
	}

	/** Exact item IDs whose verified form differs between the carried receipt and the bank custody. */
	private static Set<Integer> disputedForms(FiremakingEvidence f, LiveObservation o, AccountStore.Saved saved, Instant now) {
		Set<Integer> disputed = new HashSet<>();
		if (f == null || f.inventory == null) return disputed;
		BankCapture.Custody custody = o.bankCapture() != null ? o.bankCapture().custody
			: saved == null ? null : saved.bankCustody(now);
		if (custody == null) return disputed;
		f.inventory.forms.forEach((id, form) -> {
			Integer other = custody.source.forms.get(id);
			if (other != null && !other.equals(form)) disputed.add(id);
		});
		return disputed;
	}

	private static void requireEdt() {
		if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("planner qualification is EDT only");
	}
}
