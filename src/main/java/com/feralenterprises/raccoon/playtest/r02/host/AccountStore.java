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
 * observed again; an unchanged reading writes nothing; another account never sees this file. Reads and writes run on
 * one background thread, in order, atomically; the EDT never touches the disk or waits for it (Solis review of #14):
 * {@link #request} loads asynchronously, and updates for an account not loaded yet are held, then merged (observed
 * values win) once it is. REVIEW mode never creates a store.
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
	private final RecordFiles records;
	private final ExecutorService writer;
	private final BiConsumer<String, String> record;
	private final Map<String, Saved> loaded = new HashMap<>();
	private final Map<String, LiveObservation> held = new HashMap<>();
	/** Accounts whose record is being read, with every callback that asked meanwhile (each fences itself). */
	private final Map<String, java.util.List<Runnable>> pending = new HashMap<>();
	private volatile boolean closed;
	// Independent permanent fence: close's legacy held-reading flush temporarily toggles closed.
	private boolean intelligenceClosed;
	private int intelligencePending;
	private static final int MAX_INTELLIGENCE_PENDING = 16, MAX_FINAL_INTELLIGENCE_PENDING = 4;
	private int finalIntelligencePending;
	private volatile Thread writerThread;
	private final Map<String, Integer> inconsistent = new HashMap<>();
	private volatile int writes;
	/** Test seam: a slow disk (milliseconds added to every read). */
	static volatile long readDelayMs;
	/** Consecutive complete readings below the saved XP before the record is recalibrated (a transient read never is). */
	static final int RECALIBRATE_AFTER = 3;
	/** XP-only progress (no level, container or bank change) is written at most this often; the rest at once. */
	static final Duration XP_WRITE_INTERVAL = Duration.ofMinutes(1);
	private final Map<String, Instant> lastWrite = new HashMap<>();
	private final java.util.Set<String> dirty = new java.util.HashSet<>();

	/** Storage behind the existing single writer. Filenames are validated opaque account record names. */
	public interface RecordFiles {
		Reader open(String name) throws IOException;
		void replace(String name, Properties properties) throws IOException;
	}

	public AccountStore(Path dir, BiConsumer<String, String> record) {
		this(Objects.requireNonNull(dir), new RecordFiles() {
			@Override public Reader open(String name) throws IOException {
				Path file = dir.resolve(name);
				return Files.isRegularFile(file) ? Files.newBufferedReader(file, StandardCharsets.UTF_8) : null;
			}

			@Override public void replace(String name, Properties p) throws IOException {
				Files.createDirectories(dir);
				Path tmp = dir.resolve(name + ".tmp");
				try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
					p.store(w, "Raccoon R02 PLAY account record (game observations only)");
				}
				Files.move(tmp, dir.resolve(name), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			}
		}, record);
	}

	public AccountStore(RecordFiles records, BiConsumer<String, String> record) {
		this(null, records, record);
	}

	private AccountStore(Path dir, RecordFiles records, BiConsumer<String, String> record) {
		this.dir = dir;
		this.records = Objects.requireNonNull(records);
		this.record = Objects.requireNonNull(record);
		// Not a daemon: a queued write still completes when the client exits (each is one small file).
		this.writer = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "raccoon-r02-account-store"); writerThread = t; return t; });
	}

	/** The opaque key is the whole file name: "live-" and 12 hex digits, never anything else. */
	private String file(String key) {
		if (!key.matches("live-[0-9a-f]{12}")) throw new IllegalArgumentException("not a live account key");
		return key + ".properties";
	}

	/** What this account last verified, or null while it has not been loaded yet. Never touches the disk. */
	public synchronized Saved cached(String key) { return loaded.get(key); }

	/**
	 * Loads this account's record on the background thread (once per account per run), then runs {@code onLoaded} on
	 * the EDT. A held update is merged first, so values observed meanwhile are never overwritten by the older record.
	 */
	public void request(String key, Runnable onLoaded) {
		file(key);
		synchronized (this) {
			if (closed || loaded.containsKey(key)) return;
			java.util.List<Runnable> waiting = pending.get(key);
			// Already being read (e.g. A, B, then A again before the first read finished): this scope waits for it too.
			if (waiting != null) { if (onLoaded != null) waiting.add(onLoaded); return; }
			waiting = new java.util.ArrayList<>();
			if (onLoaded != null) waiting.add(onLoaded);
			pending.put(key, waiting);
		}
		try {
			writer.execute(() -> {
				Saved s = read(key);
				javax.swing.SwingUtilities.invokeLater(() -> completed(key, s));
			});
		} catch (java.util.concurrent.RejectedExecutionException e) {
			synchronized (this) { pending.remove(key); }
		}
	}

	/** EDT: a record finished loading. After close it is fenced: close already handed held data to the store thread. */
	private void completed(String key, Saved s) {
		java.util.List<Runnable> run;
		LiveObservation h;
		synchronized (this) {
			run = pending.remove(key);
			if (closed) return;
			loaded.putIfAbsent(key, s);
			h = held.remove(key);
		}
		if (h != null) update(key, h);
		if (run != null) for (Runnable r : run) r.run();
	}

	/** Background thread: the record from disk (empty for a first login; a damaged file is not trusted, never deleted). */
	private Saved read(String key) {
		if (readDelayMs > 0) try { Thread.sleep(readDelayMs); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
		try (Reader reader = records.open(file(key))) {
			if (reader == null) {
				record.accept("account-cache", "first login; calibrating");
				return Saved.EMPTY;
			}
			Properties p = new Properties();
			p.load(reader);
			Saved saved = parse(p);
			record.accept("account-cache", "loaded " + describe(saved));
			return saved;
		} catch (IOException | RuntimeException e) {
			// A damaged file is never trusted or deleted. Calibrate from observed values.
			record.accept("account-cache", "unreadable; calibrating from live observations (" + e.getClass().getSimpleName() + ")");
			return Saved.EMPTY;
		}
	}

	/** Tests: loads synchronously on the calling (non-EDT) thread. */
	synchronized Saved loadNowForTest(String key) {
		Saved s = loaded.get(key);
		if (s == null) { s = read(key); loaded.put(key, s); }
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

	/**
	 * Records what this reading verified; writes (in the background) only when something changed. Not loaded yet: the
	 * newest reading is held and merged once the record arrives. A reading with lower XP than saved is not progression:
	 * it is held (nothing persisted) unless it persists over {@value #RECALIBRATE_AFTER} complete readings. EDT.
	 */
	public synchronized void update(String key, LiveObservation o) {
		if (closed) return;
		Saved s = loaded.get(key);
		if (s == null) { held.put(key, o); return; }
		boolean consistent = skillsConsistent(s, o);
		if (!consistent) {
			boolean complete = true;
			for (String k : AccountSkills.ALL) if (o.levels().getOrDefault(k, 0) < 1) complete = false;
			int n = complete ? inconsistent.merge(key, 1, Integer::sum) : inconsistent.getOrDefault(key, 0);
			if (n < RECALIBRATE_AFTER) {
				if (n <= 1) record.accept("account-cache", "reading inconsistent with the saved record (lower XP); held, nothing saved");
				return;
			}
			record.accept("account-cache", "lower XP confirmed by " + n + " complete readings; recalibrating skills");
		}
		inconsistent.remove(key);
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
		boolean xpOnly = consistent && levels.equals(s.levels) && Objects.equals(worn, s.worn) && Objects.equals(inv, s.inventory)
			&& Objects.equals(bank, s.bank) && items.equals(s.items) && !(o.bank() != null && !Objects.equals(o.bankObservedAt(), s.bankAt))
			&& !older(s.wornAt, wornAt) && !older(s.inventoryAt, invAt) && !older(s.skillsAt, skillsAt);
		Saved next = new Saved(levels, xp, changedTime(s.skillsAt, skillsAt, !levels.equals(s.levels) || !xp.equals(s.xp)),
			worn, changedTime(s.wornAt, wornAt, !Objects.equals(worn, s.worn)), inv, changedTime(s.inventoryAt, invAt, !Objects.equals(inv, s.inventory)),
			bank, bankAt, items);
		loaded.put(key, next);
		Instant lw = lastWrite.get(key);
		if (xpOnly && lw != null && o.observedAt().isBefore(lw.plus(XP_WRITE_INTERVAL))) { dirty.add(key); return; }
		lastWrite.put(key, o.observedAt());
		dirty.remove(key);
		Properties p = format(next);
		String f = file(key);
		submit(() -> write(f, p));
	}

	/** On the store thread itself (close's merge) the write runs inline; otherwise it is queued. Never throws. */
	private void submit(Runnable w) {
		if (Thread.currentThread() == writerThread) { w.run(); return; }
		try { writer.execute(w); } catch (java.util.concurrent.RejectedExecutionException e) { record.accept("account-cache", "write after close skipped"); }
	}

	/** True when an unchanged value's saved time is older than {@link #REFRESH} (refresh it without a write per reading). */
	private static boolean older(Instant saved, Instant now) {
		return saved != null && now != null && now.isAfter(saved.plus(REFRESH));
	}

	private static Instant changedTime(Instant saved, Instant now, boolean changed) {
		return changed || saved == null || (now != null && now.isAfter(saved.plus(REFRESH))) ? now : saved;
	}

	private void write(String file, Properties p) {
		try {
			records.replace(file, p);
			writes++;
		} catch (IOException e) {
			record.accept("account-cache", "not written (" + e.getClass().getSimpleName() + ")");
		}
	}

	/** Optional intelligence tasks share the existing single disk worker, with a separate bounded admission budget.
	 * Caller must supply only bounded file work; never a client callback or an EDT wait. */
	public boolean submitIntelligenceWork(java.util.function.Consumer<Path> work) {
		Objects.requireNonNull(work);
		return dir != null && submitStorageWork(() -> work.accept(dir));
	}

	public synchronized boolean submitStorageWork(Runnable work) {
		Objects.requireNonNull(work);
		if (intelligenceClosed || closed || intelligencePending >= MAX_INTELLIGENCE_PENDING) return false;
		intelligencePending++;
		try {
			writer.execute(() -> {
				try { work.run(); }
				finally { synchronized (AccountStore.this) { intelligencePending--; } }
			});
			return true;
		} catch (java.util.concurrent.RejectedExecutionException e) {
			intelligencePending--;
			return false;
		}
	}

	/** A small reserved terminal-write budget; accepted work completes even when close follows immediately. */
	public boolean submitFinalIntelligenceWork(java.util.function.Consumer<Path> work) {
		Objects.requireNonNull(work);
		return dir != null && submitFinalStorageWork(() -> work.accept(dir));
	}

	public synchronized boolean submitFinalStorageWork(Runnable work) {
		Objects.requireNonNull(work);
		if (intelligenceClosed || closed || finalIntelligencePending >= MAX_FINAL_INTELLIGENCE_PENDING) return false;
		finalIntelligencePending++;
		try {
			writer.execute(() -> {
				try { work.run(); }
				finally { synchronized (AccountStore.this) { finalIntelligencePending--; } }
			});
			return true;
		} catch (java.util.concurrent.RejectedExecutionException e) {
			finalIntelligencePending--;
			return false;
		}
	}

	/** Privacy-safe terminal receipt, independent of any retired UI callback. */
	public void intelligenceFinalReceipt(boolean success) { intelligenceFinalReceipt(success, null); }

	/** STABILITY-002B: as above, plus the failure's privacy-safe cause (exception class name and retry count only). A
	 * cause with any other characters (a path, a message) is not recorded. */
	public void intelligenceFinalReceipt(boolean success, String cause) {
		record.accept("account-intelligence", success ? "final history saved or unchanged" : "final history not saved");
		if (!success && cause != null)
			record.accept("account-intelligence", "final history failure cause (" + (cause.matches("[A-Za-z0-9 ;]{1,160}") ? cause : "unrecognized failure") + ")");
	}

	public synchronized boolean intelligenceOpen() { return !intelligenceClosed && !closed; }

	/** Waits for queued writes (tests and shutdown). */
	public void flush() {
		try { writer.submit(() -> { }).get(10, TimeUnit.SECONDS); } catch (Exception e) { throw new IllegalStateException(e); }
	}

	public int writes() { return writes; }

	/** Never waits: deferred XP progress is queued, and queued writes finish on their own (non-daemon) thread. EDT-safe. */
	public void close() {
		Map<String, LiveObservation> unmerged;
		synchronized (this) {
			if (intelligenceClosed || closed) return;
			intelligenceClosed = true;
			for (String key : dirty) { Properties p = format(loaded.get(key)); String f = file(key); writer.execute(() -> write(f, p)); }
			dirty.clear();
			// Readings held for a record still loading: merged (observed values win) and written by the store thread
			// after that read; the late EDT completion is fenced by {@code closed}. Nothing here waits.
			unmerged = new HashMap<>(held);
			held.clear();
			closed = true;
		}
		unmerged.forEach((key, o) -> writer.execute(() -> {
			Saved s = read(key);
			synchronized (this) {
				loaded.putIfAbsent(key, s);
				boolean was = closed;
				closed = false;
				try { update(key, o); } finally { closed = was; }
			}
		}));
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
