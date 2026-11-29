package com.feralenterprises.raccoon.playtest.r02.host;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountSkills;
import com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;

/**
 * PLAY mode: the persistent, per-account record of what the game client last verified (owner round 2: "collect once,
 * persist, observe, compare, update incrementally"). One file per opaque account key (never a name, never credentials)
 * in Raccoon's own folder of the owner's home: real levels and experience, worn items, inventory, the bank, and the
 * cache names of those items, each with the time it was verified. A returning login shows them as saved (stale) until
 * observed again; an unchanged reading writes nothing; another account never sees this file. Writes run on one
 * background thread, atomically. REVIEW mode never creates a store.
 */
public final class AccountStore {
	/** Provenance of values carried from an earlier observation. */
	public static final String SAVED_SOURCE = "Saved from an earlier observation";
	/** An unchanged observation still refreshes its saved time, at most this often (no write on every reading). */
	static final Duration REFRESH = Duration.ofMinutes(15);

	/** What was last verified for one account. Immutable. */
	public static final class Saved {
		public final Map<String, Integer> levels;
		public final Map<String, Long> xp;
		public final Instant skillsAt;
		public final Map<Integer, Long> worn, inventory, bank;
		public final Instant wornAt, inventoryAt, bankAt;
		public final Map<Integer, ObservedItem> items;

		Saved(Map<String, Integer> levels, Map<String, Long> xp, Instant skillsAt, Map<Integer, Long> worn, Instant wornAt,
				Map<Integer, Long> inventory, Instant inventoryAt, Map<Integer, Long> bank, Instant bankAt, Map<Integer, ObservedItem> items) {
			this.levels = Collections.unmodifiableMap(new LinkedHashMap<>(levels));
			this.xp = Collections.unmodifiableMap(new LinkedHashMap<>(xp));
			this.skillsAt = skillsAt;
			this.worn = worn == null ? null : Collections.unmodifiableMap(new LinkedHashMap<>(worn));
			this.wornAt = wornAt;
			this.inventory = inventory == null ? null : Collections.unmodifiableMap(new LinkedHashMap<>(inventory));
			this.inventoryAt = inventoryAt;
			this.bank = bank == null ? null : Collections.unmodifiableMap(new LinkedHashMap<>(bank));
			this.bankAt = bankAt;
			this.items = Collections.unmodifiableMap(new LinkedHashMap<>(items));
		}

		static final Saved EMPTY = new Saved(Collections.emptyMap(), Collections.emptyMap(), null, null, null, null, null, null, null, Collections.emptyMap());

		/** Every skill of the pinned set has a saved real level. */
		public boolean skillsComplete() {
			for (String s : AccountSkills.ALL) if (levels.getOrDefault(s, 0) < 1) return false;
			return skillsAt != null;
		}
	}

	private final Path dir;
	private final ExecutorService writer;
	private final BiConsumer<String, String> record;
	private final Map<String, Saved> loaded = new HashMap<>();
	private volatile int writes;

	public AccountStore(Path dir, BiConsumer<String, String> record) {
		this.dir = Objects.requireNonNull(dir);
		this.record = Objects.requireNonNull(record);
		this.writer = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "raccoon-r02-account-store"); t.setDaemon(true); return t; });
	}

	/** The opaque key is the whole file name: "live-" and 12 hex digits, never anything else. */
	private Path file(String key) {
		if (!key.matches("live-[0-9a-f]{12}")) throw new IllegalArgumentException("not a live account key");
		return dir.resolve(key + ".properties");
	}

	/** What this account last verified (empty for a first login). Read once per account per run. EDT. */
	public synchronized Saved load(String key) {
		Saved s = loaded.get(key);
		if (s != null) return s;
		Path f = file(key);
		s = Saved.EMPTY;
		if (Files.isRegularFile(f)) {
			Properties p = new Properties();
			try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
				p.load(r);
				s = parse(p);
				record.accept("account-cache", "loaded " + describe(s));
			} catch (IOException | RuntimeException e) {
				// A damaged file is never trusted (and never deleted): this login calibrates from what it observes.
				record.accept("account-cache", "unreadable; calibrating from live observations (" + e.getClass().getSimpleName() + ")");
				s = Saved.EMPTY;
			}
		} else record.accept("account-cache", "first login; calibrating");
		loaded.put(key, s);
		return s;
	}

	/**
	 * XP never decreases for the same account: a reading below a saved total means the saved skills cannot describe
	 * this observation (an incomplete or mistaken reading). Those saved skills are then not shown, and are recalibrated.
	 */
	public static boolean skillsConsistent(Saved s, LiveObservation o) {
		for (Map.Entry<String, Long> e : o.xp().entrySet()) {
			Long before = s.xp.get(e.getKey());
			Integer lvl = o.levels().get(e.getKey());
			if (before != null && lvl != null && lvl >= 1 && e.getValue() != null && e.getValue() >= 0 && e.getValue() < before) return false;
		}
		return true;
	}

	/** Records what this reading verified; writes (in the background) only when something changed. EDT. */
	public synchronized void update(String key, LiveObservation o) {
		Saved s = load(key);
		boolean consistent = skillsConsistent(s, o);
		if (!consistent) record.accept("account-cache", "skills inconsistent with the saved record (lower XP); recalibrating skills");
		Map<String, Integer> levels = new LinkedHashMap<>(consistent ? s.levels : Collections.<String, Integer>emptyMap());
		Map<String, Long> xp = new LinkedHashMap<>(consistent ? s.xp : Collections.<String, Long>emptyMap());
		boolean all = true;
		for (String k : AccountSkills.ALL) {
			Integer l = o.levels().get(k);
			if (l == null || l < 1) { all = false; continue; }
			levels.put(k, l);
			Long x = o.xp().get(k);
			if (x != null && x >= 0) xp.put(k, x);
		}
		Instant skillsAt = all ? o.observedAt() : consistent ? s.skillsAt : null;
		Map<Integer, Long> worn = o.equipment() != null ? o.equipment() : s.worn, inv = o.inventory() != null ? o.inventory() : s.inventory,
			bank = o.bank() != null ? o.bank() : s.bank;
		Instant wornAt = o.equipment() != null ? o.observedAt() : s.wornAt, invAt = o.inventory() != null ? o.observedAt() : s.inventoryAt,
			bankAt = o.bank() != null ? o.bankObservedAt() : s.bankAt;
		Map<Integer, ObservedItem> items = new LinkedHashMap<>(s.items);
		o.items().forEach((id, d) -> items.put(id, new ObservedItem(d.name(), d.group(), null))); // prices are never persisted
		boolean changed = !levels.equals(s.levels) || !xp.equals(s.xp) || !Objects.equals(worn, s.worn) || !Objects.equals(inv, s.inventory)
			|| !Objects.equals(bank, s.bank) || !items.equals(s.items) || !consistent
			|| (o.bank() != null && !Objects.equals(o.bankObservedAt(), s.bankAt))
			|| older(s.skillsAt, skillsAt) || older(s.wornAt, wornAt) || older(s.inventoryAt, invAt);
		if (!changed) return;
		Saved next = new Saved(levels, xp, changedTime(s.skillsAt, skillsAt, !levels.equals(s.levels) || !xp.equals(s.xp)),
			worn, changedTime(s.wornAt, wornAt, !Objects.equals(worn, s.worn)), inv, changedTime(s.inventoryAt, invAt, !Objects.equals(inv, s.inventory)),
			bank, bankAt, items);
		loaded.put(key, next);
		Properties p = format(next);
		Path f = file(key);
		writer.execute(() -> write(f, p));
	}

	/** True when an unchanged value's saved time is older than {@link #REFRESH} (refresh it without a write per reading). */
	private static boolean older(Instant saved, Instant now) {
		return saved != null && now != null && now.isAfter(saved.plus(REFRESH));
	}

	private static Instant changedTime(Instant saved, Instant now, boolean changed) {
		return changed || saved == null || (now != null && now.isAfter(saved.plus(REFRESH))) ? now : saved;
	}

	private void write(Path f, Properties p) {
		try {
			Files.createDirectories(f.getParent());
			Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
			try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) { p.store(w, "Raccoon R02 PLAY account record (game observations only)"); }
			Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			writes++;
		} catch (IOException e) {
			record.accept("account-cache", "not written (" + e.getClass().getSimpleName() + ")");
		}
	}

	/** Waits for queued writes (tests and shutdown). */
	public void flush() {
		try { writer.submit(() -> { }).get(10, TimeUnit.SECONDS); } catch (Exception e) { throw new IllegalStateException(e); }
	}

	public int writes() { return writes; }

	public void close() {
		flush();
		writer.shutdown();
	}

	// ------------------------------------------------------------------ format

	private static Properties format(Saved s) {
		Properties p = new Properties();
		p.setProperty("format", "1");
		s.levels.forEach((k, v) -> p.setProperty("skill." + k, v + "," + s.xp.getOrDefault(k, -1L)));
		put(p, "skills.at", s.skillsAt);
		items(p, "worn", s.worn, s.wornAt);
		items(p, "inventory", s.inventory, s.inventoryAt);
		items(p, "bank", s.bank, s.bankAt);
		s.items.forEach((id, d) -> p.setProperty("item." + id, (d.group() == null ? "" : d.group()) + "|" + (d.name() == null ? "" : d.name())));
		return p;
	}

	private static void put(Properties p, String k, Instant t) { if (t != null) p.setProperty(k, t.toString()); }

	private static void items(Properties p, String k, Map<Integer, Long> m, Instant at) {
		if (m == null) return;
		StringBuilder b = new StringBuilder();
		m.forEach((id, n) -> b.append(b.length() == 0 ? "" : ",").append(id).append(':').append(n));
		p.setProperty(k, b.toString());
		put(p, k + ".at", at);
	}

	private static Saved parse(Properties p) {
		if (!"1".equals(p.getProperty("format"))) throw new IllegalArgumentException("unknown format");
		Map<String, Integer> levels = new LinkedHashMap<>();
		Map<String, Long> xp = new LinkedHashMap<>();
		Map<Integer, ObservedItem> items = new LinkedHashMap<>();
		for (String k : p.stringPropertyNames()) {
			if (k.startsWith("skill.")) {
				String name = k.substring(6);
				if (!AccountSkills.ALL.contains(name)) continue;
				String[] v = p.getProperty(k).split(",");
				int l = Integer.parseInt(v[0]);
				if (l < 1 || l > 99) throw new IllegalArgumentException("level");
				levels.put(name, l);
				long x = Long.parseLong(v[1]);
				if (x >= 0) xp.put(name, x);
			} else if (k.startsWith("item.")) {
				String[] v = p.getProperty(k).split("\\|", 2);
				items.put(Integer.parseInt(k.substring(5)), new ObservedItem(v.length > 1 ? v[1] : null, v[0].isEmpty() ? null : v[0], null));
			}
		}
		return new Saved(levels, xp, time(p, "skills.at"), items(p, "worn"), time(p, "worn.at"), items(p, "inventory"), time(p, "inventory.at"),
			items(p, "bank"), time(p, "bank.at"), items);
	}

	private static Instant time(Properties p, String k) { String v = p.getProperty(k); return v == null ? null : Instant.parse(v); }

	private static Map<Integer, Long> items(Properties p, String k) {
		String v = p.getProperty(k);
		if (v == null) return null;
		if (p.getProperty(k + ".at") == null) throw new IllegalArgumentException(k + " without a time");
		Map<Integer, Long> m = new LinkedHashMap<>();
		if (!v.isEmpty()) for (String e : v.split(",")) {
			String[] kv = e.split(":");
			long n = Long.parseLong(kv[1]);
			if (n <= 0) throw new IllegalArgumentException("quantity");
			m.put(Integer.parseInt(kv[0]), n);
		}
		return m;
	}

	private static String describe(Saved s) {
		return "skills=" + s.levels.size() + (s.worn != null ? " worn" : "") + (s.inventory != null ? " inventory" : "") + (s.bank != null ? " bank=" + s.bank.size() : "");
	}
}
