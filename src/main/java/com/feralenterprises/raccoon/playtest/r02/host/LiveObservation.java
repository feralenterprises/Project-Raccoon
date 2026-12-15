package com.feralenterprises.raccoon.playtest.r02.host;

import gg.feral.burrow.core.RunePouchEvidence;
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
	/** The current world's members flag (true members, false free-to-play); null when not read. */
	private final Boolean membersWorld;
	private final boolean banking;
	/** The bank is open now and its newest read is the accepted, stable one: its contents are current, not a last look. */
	private final boolean bankCurrent;
	private final RunePouchEvidence runePouch;
	public RunePouchEvidence runePouch() { return runePouch; }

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
		membersWorld = b.membersWorld;
		banking = b.banking;
		runePouch = b.runePouch;
		bankCurrent = b.banking && b.bankCurrent && bank != null;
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

	/** True on a members world, false on a free-to-play world, null when the world type was not read. */
	public Boolean membersWorld() { return membersWorld; }
	public boolean banking() { return banking; }
	/** True only while the bank is open and the accepted read reflects it (not while a changed bank is re-stabilizing). */
	public boolean bankCurrent() { return bankCurrent; }

	public static Builder builder(String accountKey, Instant observedAt) { return new Builder(accountKey, observedAt); }

	public Builder toBuilder(Instant at) {
		Builder b = new Builder(accountKey, at).displayName(displayName);
		b.levels.putAll(levels);
		b.items.putAll(items);
		b.xp.putAll(xp);
		b.equipment = equipment; b.inventory = inventory; b.bank = bank; b.bankObservedAt = bankObservedAt;
		b.membersWorld = membersWorld;
		b.banking = banking;
		b.bankCurrent = bankCurrent; b.runePouch = runePouch;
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
		private Boolean membersWorld;
		private boolean banking, bankCurrent;
		private RunePouchEvidence runePouch = RunePouchEvidence.UNKNOWN;
		public Builder runePouch(RunePouchEvidence value) { runePouch = Objects.requireNonNull(value); return this; }

		private Builder(String accountKey, Instant observedAt) { this.accountKey = accountKey; this.observedAt = observedAt; }

		public Builder displayName(String n) { displayName = n; return this; }
		public Builder skill(String skill, int level, long experience) {
			String k = skill.toLowerCase(java.util.Locale.ROOT);
			levels.put(k, level); xp.put(k, experience); return this;
		}
		public Builder item(int id, com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem info) { items.put(id, Objects.requireNonNull(info)); return this; }
		public Builder equipment(Map<Integer, Long> items) { equipment = items; return this; }
		public Builder inventory(Map<Integer, Long> items) { inventory = items; return this; }
		public Builder bank(Map<Integer, Long> items, Instant at) { bank = items; bankObservedAt = at; return this; }
		public Builder membersWorld(Boolean members) { membersWorld = members; return this; }
		public Builder banking(boolean open) { banking = open; return this; }
		public Builder bankCurrent(boolean current) { bankCurrent = current; return this; }
		public LiveObservation build() { return new LiveObservation(this); }
	}
}
