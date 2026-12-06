package com.feralenterprises.raccoon.playtest.r02.host;

import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.ModeWitness;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * PLAY mode: one read of the signed-in account, taken on the RuneLite client thread from the game client itself (never
 * from a file, the network or the demo package). RuneLite-independent so the host core stays testable offline. A
 * container that was not read is {@code null} (unknown), never empty; an observed empty container is an empty map.
 *
 * <p>The account is identified by an opaque key derived from RuneLite's account hash, so run records and scopes never
 * carry the character name. The display name is held only for the sidebar and is never written to disk.
 */
public final class LiveObservation {
	private final String accountKey;
	private final String displayName;
	private final Instant observedAt;
	private final Map<String, Integer> levels;
	private final Map<String, Long> xp;
	private final Map<Integer, com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem> items;
	private final Map<Integer, Long> equipment, inventory, bank;
	private final Instant bankObservedAt;
	private final BankCapture.Accepted bankCapture;
	private final FiremakingEvidence firemaking;
	/** The current world's members flag (true members, false free-to-play); null when not read. */
	private final Boolean membersWorld;

	private LiveObservation(Builder b) {
		accountKey = Objects.requireNonNull(b.accountKey, "accountKey");
		displayName = b.displayName;
		observedAt = Objects.requireNonNull(b.observedAt, "observedAt");
		levels = Collections.unmodifiableMap(new LinkedHashMap<>(b.levels));
		xp = Collections.unmodifiableMap(new LinkedHashMap<>(b.xp));
		items = Collections.unmodifiableMap(new LinkedHashMap<>(b.items));
		equipment = copy(b.equipment);
		inventory = copy(b.inventory);
		bank = copy(b.bank);
		bankObservedAt = b.bank == null ? null : Objects.requireNonNull(b.bankObservedAt, "bank time");
		bankCapture = b.bankCapture != null && accountKey.equals(accountKey(b.bankCapture.account))
			? b.bankCapture : null;
		membersWorld = b.membersWorld;
		FiremakingEvidence evidence = b.firemaking;
		firemaking = evidence != null && evidence.source.mode.scope().account().equals(accountKey)
			&& Objects.equals(levels.get("firemaking"), evidence.level) && Objects.equals(xp.get("firemaking"), evidence.xp)
			&& (evidence.inventory == null || Objects.equals(inventory, evidence.inventory.items)) ? evidence : null;
	}

	private static Map<Integer, Long> copy(Map<Integer, Long> m) { return m == null ? null : Collections.unmodifiableMap(new LinkedHashMap<>(m)); }

	/** Opaque per-account key ("live-" + 12 hex of SHA-256 of the account hash); stable across runs, not reversible to a name. */
	public static String accountKey(long accountHash) {
		try {
			byte[] d = MessageDigest.getInstance("SHA-256").digest(("raccoon-r02-live:" + accountHash).getBytes(StandardCharsets.UTF_8));
			StringBuilder sb = new StringBuilder("live-");
			for (int i = 0; i < 6; i++) sb.append(String.format("%02x", d[i]));
			return sb.toString();
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	public String accountKey() { return accountKey; }
	/** The character's display name for the sidebar only, or null while the client has not supplied it. */
	public String displayName() { return displayName; }
	public Instant observedAt() { return observedAt; }
	/** Real (unboosted) levels by lower-case skill name. */
	public Map<String, Integer> levels() { return levels; }
	public Map<String, Long> xp() { return xp; }
	/** The client's own description (name, category, price) of item IDs in this reading's containers. */
	public Map<Integer, com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem> items() { return items; }
	public Map<Integer, Long> equipment() { return equipment; }
	public Map<Integer, Long> inventory() { return inventory; }
	/** The bank as last read while it was open this session, or null if it has not been opened yet. */
	public Map<Integer, Long> bank() { return bank; }
	/** When the bank was read (null with no bank). */
	public Instant bankObservedAt() { return bankObservedAt; }
	/** The exact producer record, when supplied by the bank collector. */
	public BankCapture.Accepted bankCapture() { return bankCapture; }

	/** Collector evidence for C3 qualification. This is not a dispatcher admission. */
	public FiremakingEvidence firemaking() { return firemaking; }

	/** Read-only provenance from the same authenticated client-thread read. */
	public static final class SourceStamp {
		public final ModeWitness mode;
		public final BankCapture.World world;
		public final long sequence;
		public final Instant at;

		private SourceStamp(ModeWitness mode, BankCapture.World world, long sequence, Instant at) {
			this.mode = mode; this.world = world; this.sequence = sequence; this.at = at;
		}

		public static SourceStamp match(String account, ModeWitness before, ModeWitness after, BankCapture.World beforeWorld,
				BankCapture.World afterWorld, long sequence, Instant at, Instant checkedAt) {
			if (before == null || after == null || !before.equals(after) || beforeWorld == null || beforeWorld != afterWorld
					|| sequence < 1 || at == null || checkedAt == null || at.isAfter(checkedAt) || before.observedAt().isAfter(at)
					|| !after.witnesses(before.run(), before.binding(), account)) return null;
			return new SourceStamp(before, beforeWorld, sequence, at);
		}

		public boolean carries(SourceStamp original) {
			return mode.equals(original.mode) && world == original.world
				&& original.sequence <= sequence && !original.at.isAfter(at);
		}

		public BankCapture.Source bankSource(Map<Integer, Integer> forms) {
			return new BankCapture.Source(mode.run(), mode.binding(), world, mode.mode(), forms, mode.observedAt(), mode.scope().account());
		}
	}

	public enum InventoryOrigin { DIRECT, EVENT, SETTLED_EMPTY }

	/** The container receipt stays bound to its original copy, time, mode, and item definitions. */
	public static final class InventoryEvidence {
		public final SourceStamp source;
		public final InventoryOrigin origin;
		public final Map<Integer, Long> items;
		public final Map<Integer, Integer> forms;

		public InventoryEvidence(SourceStamp source, InventoryOrigin origin, Map<Integer, Long> items, Map<Integer, Integer> forms) {
			this.source = Objects.requireNonNull(source);
			this.origin = Objects.requireNonNull(origin);
			this.items = Map.copyOf(items);
			this.forms = Map.copyOf(forms);
			if (!this.items.keySet().containsAll(this.forms.keySet())
					|| (origin == InventoryOrigin.SETTLED_EMPTY && !this.items.isEmpty()))
				throw new IllegalArgumentException("invalid inventory evidence");
		}

		public boolean belongsTo(SourceStamp reading, Map<Integer, Long> shown) {
			return reading.carries(source) && items.equals(shown);
		}
	}

	public static final class FiremakingEvidence {
		public final SourceStamp source;
		public final long xp;
		public final int level;
		public final InventoryEvidence inventory;

		public FiremakingEvidence(SourceStamp source, long xp, int level, InventoryEvidence inventory) {
			this.source = Objects.requireNonNull(source);
			if (level < 1 || level > 99 || xp < 0 || xp > 200_000_000L) throw new IllegalArgumentException("invalid Firemaking totals");
			this.xp = xp;
			this.level = level;
			this.inventory = inventory != null && source.carries(inventory.source) ? inventory : null;
		}
	}

	/** True on a members world, false on a free-to-play world, null when the world type was not read. */
	public Boolean membersWorld() { return membersWorld; }

	public static Builder builder(String accountKey, Instant observedAt) { return new Builder(accountKey, observedAt); }

	public Builder toBuilder(Instant at) {
		Builder b = new Builder(accountKey, at).displayName(displayName);
		b.levels.putAll(levels);
		b.items.putAll(items);
		b.xp.putAll(xp);
		b.equipment = equipment; b.inventory = inventory; b.bank = bank; b.bankObservedAt = bankObservedAt;
		b.bankCapture = bankCapture;
		b.firemaking = firemaking;
		b.membersWorld = membersWorld;
		return b;
	}

	public static final class Builder {
		private final String accountKey;
		private final Instant observedAt;
		private String displayName;
		private final Map<String, Integer> levels = new LinkedHashMap<>();
		private final Map<String, Long> xp = new LinkedHashMap<>();
		private final Map<Integer, com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem> items = new LinkedHashMap<>();
		private Map<Integer, Long> equipment, inventory, bank;
		private Instant bankObservedAt;
		private BankCapture.Accepted bankCapture;
		private FiremakingEvidence firemaking;
		private Boolean membersWorld;

		private Builder(String accountKey, Instant observedAt) { this.accountKey = accountKey; this.observedAt = observedAt; }

		public Builder displayName(String n) { displayName = n; return this; }
		public Builder skill(String skill, int level, long experience) {
			String k = skill.toLowerCase(java.util.Locale.ROOT);
			levels.put(k, level); xp.put(k, experience); return this;
		}
		public Builder item(int id, com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem info) { items.put(id, Objects.requireNonNull(info)); return this; }
		public Builder equipment(Map<Integer, Long> items) { equipment = items; return this; }
		public Builder inventory(Map<Integer, Long> items) { inventory = items; return this; }
		public Builder bank(Map<Integer, Long> items, Instant at) {
			bank = items;
			bankObservedAt = at;
			bankCapture = null;
			return this;
		}
		public Builder bank(BankCapture.Accepted capture) {
			if (!accountKey.equals(accountKey(capture.account))) throw new IllegalArgumentException("foreign bank capture");
			bank(capture.items, capture.at);
			bankCapture = capture;
			return this;
		}
		public Builder firemaking(FiremakingEvidence evidence) { firemaking = evidence; return this; }
		public Builder membersWorld(Boolean members) { membersWorld = members; return this; }
		public LiveObservation build() { return new LiveObservation(this); }
	}
}
