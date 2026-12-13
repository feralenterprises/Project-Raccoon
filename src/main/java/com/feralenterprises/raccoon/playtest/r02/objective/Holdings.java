package com.feralenterprises.raccoon.playtest.r02.objective;

import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.host.AccountStore;
import java.time.Instant;

/**
 * OBJ-001: what the bank, inventory and worn equipment of one Central Intelligence snapshot prove about item holdings.
 * Read-only over {@link FixtureSnapshot#container}; nothing is inferred from item movement.
 *
 * <p>Overlap rule (same as Burrow's {@code BankEvidence.combined()}, which the r02 layer cannot depend on): carried and
 * worn items add together; the bank adds to them only when it was read at the same moment (both CURRENT). A bank read
 * earlier than the carried read is merged by maximum per item, so a withdrawal never proves a second copy.
 *
 * <p>Qualification: a container read by the live client in this login (including the bank as it was when last opened)
 * is {@link Basis#OBSERVED}. A value carried over from an earlier run ({@link AccountStore#SAVED_SOURCE}) is
 * {@link Basis#SAVED}: shown, never enough to verify completion. The POH costume room and other storage are never
 * observed, so absence is only ever "not seen", never "not owned".
 */
public final class Holdings {
	public enum Basis { OBSERVED, SAVED, NONE }

	/** One quantity with how it is known. {@code quantity} is a lower bound when {@link #complete} is false. */
	public static final class Count {
		public final long quantity;
		public final Basis basis;
		/** Every container that could hold the item was read (by the live client or saved), so zero means "not seen". */
		public final boolean complete;
		/** Oldest observation time behind the value, or null when nothing was read. */
		public final Instant asOf;
		public final String source;

		Count(long quantity, Basis basis, boolean complete, Instant asOf, String source) {
			this.quantity = quantity; this.basis = basis; this.complete = complete; this.asOf = asOf; this.source = source;
		}

		/** No container could be read: nothing may be shown as a number. */
		public boolean unknown() { return basis == Basis.NONE; }
	}

	private final FixtureSnapshot snapshot;

	public Holdings(FixtureSnapshot snapshot) { this.snapshot = snapshot; }

	/** Total held of any of {@code ids}. */
	public Count count(int... ids) {
		ContainerObservation bank = snapshot.container(Container.BANK);
		ContainerObservation inv = snapshot.container(Container.INVENTORY);
		ContainerObservation worn = snapshot.container(Container.EQUIPMENT);
		boolean anyRead = read(bank) || read(inv) || read(worn);
		if (!anyRead) return new Count(0, Basis.NONE, false, null, null);
		long total = combined(bank, inv, worn, ids, false);
		long observedOnly = combined(bank, inv, worn, ids, true);
		boolean anySaved = saved(bank) || saved(inv) || saved(worn);
		Basis basis = total > 0 ? (observedOnly >= total ? Basis.OBSERVED : Basis.SAVED) : anySaved ? Basis.SAVED : Basis.OBSERVED;
		boolean complete = complete(bank) && complete(inv) && complete(worn);
		return new Count(total, basis, complete, oldest(bank, inv, worn), source(bank, inv, worn));
	}

	/** Bank plus carried when read at the same moment; otherwise the larger of the two per item id. */
	private static long combined(ContainerObservation bank, ContainerObservation inv, ContainerObservation worn, int[] ids,
			boolean observedOnly) {
		ContainerObservation b = observedOnly && saved(bank) ? null : bank;
		ContainerObservation i = observedOnly && saved(inv) ? null : inv;
		ContainerObservation w = observedOnly && saved(worn) ? null : worn;
		boolean sameMoment = current(b) && current(i) && current(w);
		long total = 0;
		for (int id : ids) {
			long carried = qty(i, id) + qty(w, id), banked = qty(b, id);
			total += sameMoment ? carried + banked : Math.max(carried, banked);
		}
		return total;
	}

	private static long qty(ContainerObservation c, int id) {
		if (!read(c)) return 0;
		Long n = c.items().get(id);
		return n == null ? 0 : n;
	}

	private static boolean read(ContainerObservation c) { return c != null && c.state() != ContainerState.UNAVAILABLE; }
	private static boolean current(ContainerObservation c) { return c != null && c.state() == ContainerState.CURRENT; }
	private static boolean complete(ContainerObservation c) {
		return c != null && (c.state() == ContainerState.CURRENT || c.state() == ContainerState.HISTORICAL);
	}
	private static boolean saved(ContainerObservation c) { return read(c) && AccountStore.SAVED_SOURCE.equals(c.source()); }

	private static Instant oldest(ContainerObservation... cs) {
		Instant at = null;
		for (ContainerObservation c : cs)
			if (read(c) && c.observedAt() != null && (at == null || c.observedAt().isBefore(at))) at = c.observedAt();
		return at;
	}

	private static String source(ContainerObservation bank, ContainerObservation inv, ContainerObservation worn) {
		if (!read(bank) && !read(inv) && !read(worn)) return null;
		StringBuilder s = new StringBuilder();
		if (read(bank)) s.append(saved(bank) ? "saved bank" : "bank when last opened");
		if (read(inv)) s.append(s.length() > 0 ? ", " : "").append(saved(inv) ? "saved inventory" : "inventory");
		if (read(worn)) s.append(s.length() > 0 ? ", " : "").append(saved(worn) ? "saved equipment" : "equipment");
		return s.toString();
	}
}
