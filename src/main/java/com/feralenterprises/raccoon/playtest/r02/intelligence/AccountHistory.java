package com.feralenterprises.raccoon.playtest.r02.intelligence;

import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.QuestState;
import com.feralenterprises.raccoon.playtest.r02.intelligence.AccountObservation.Source;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import javax.swing.SwingUtilities;

/** PAR-02.06: immutable, versioned per-account history. Disk operations belong on the existing store worker.
 * No new worker, credentials, raw account hash or character name is persisted. Malformed files are not trusted. */
public final class AccountHistory {
	static final int MAX_BYTES = 2 * 1024 * 1024, MAX_ROWS = 16_384;
	private static final int MAGIC = 0x52414931; // RAI1
	private final String account;
	private final Map<Source, Map<String, Evidence<?>>> rows;

	private AccountHistory(String account, Map<Source, Map<String, Evidence<?>>> rows) {
		validateAccount(account);
		this.account = account;
		Map<Source, Map<String, Evidence<?>>> copy = new EnumMap<>(Source.class);
		rows.forEach((source, values) -> copy.put(source, Map.copyOf(values)));
		this.rows = Map.copyOf(copy);
	}

	static AccountHistory capture(AccountObservationLedger ledger) {
		Map<Source, Map<String, Evidence<?>>> rows = new EnumMap<>(Source.class);
		for (Source source : Source.values()) {
			// The active spellbook changes freely and only its current value means anything: never persisted, so the
			// history file format is unchanged and stays readable by builds that predate it.
			if (source == Source.SPELLBOOK) continue;
			Map<String, Evidence<?>> values = new TreeMap<>();
			ledger.rows(source).forEach((key, row) -> {
				if (row.hasValue() && row.observedAt() != null && row.source() != null)
					values.put(key, Evidence.stale(row.value(), row.observedAt(), row.source()));
			});
			rows.put(source, values);
		}
		return new AccountHistory(ledger.scope().account(), rows);
	}

	/** Persisted marker for contradictory equal-time observations: never restored as a fact; a later row supersedes it. */
	enum Marker { CONFLICT }
	static final String CONFLICT_SOURCE = "Contradictory observations at the same time";

	boolean restore(AccountObservationLedger ledger, long authenticatedHash) {
		if (!account.equals(ledger.scope().account())) return false;
		for (Source source : Source.values()) {
			Map<String, Evidence<?>> facts = new TreeMap<>(rows.getOrDefault(source, Map.of()));
			facts.values().removeIf(AccountHistory::conflict);
			if (!ledger.restore(authenticatedHash, source, facts)) return false;
		}
		return true;
	}

	/** Preserve unseen historical rows and prefer later evidence. Equal-time rows that disagree (or meet an earlier
	 * conflict) become a persisted conflict, so neither side silently becomes a fact in either merge order.
	 * Called on the single store worker, inside {@link #write}'s locked read-merge-replace. */
	AccountHistory mergeNewer(AccountHistory incoming) {
		if (!account.equals(incoming.account)) throw new IllegalArgumentException("foreign history merge");
		Map<Source, Map<String, Evidence<?>>> merged = new EnumMap<>(Source.class);
		for (Source source : Source.values()) {
			Map<String, Evidence<?>> previous = rows.getOrDefault(source, Map.of());
			Map<String, Evidence<?>> next = incoming.rows.getOrDefault(source, Map.of());
			Map<String, Evidence<?>> values = new TreeMap<>(previous);
			if (source == Source.COLLECTION_LOG_FULL) {
				Evidence<?> oldReceipt = previous.get("full:listed"), newReceipt = next.get("full:listed");
				if (newReceipt != null && oldReceipt != null) {
					int order = newReceipt.observedAt().compareTo(oldReceipt.observedAt());
					if (order < 0) next = Map.of();
					if (order > 0) values.clear();
				}
			}
			next.forEach((key, row) -> values.merge(key, row, AccountHistory::newer));
			merged.put(source, values);
		}
		return new AccountHistory(account, merged);
	}

	private static Evidence<?> newer(Evidence<?> old, Evidence<?> next) {
		if (next.observedAt().isAfter(old.observedAt())) return next;
		if (old.observedAt().isAfter(next.observedAt())) return old;
		if (conflict(old)) return old;
		if (conflict(next) || !java.util.Objects.equals(old.value(), next.value())) return Evidence.stale(Marker.CONFLICT, old.observedAt(), CONFLICT_SOURCE);
		return old;
	}

	private static boolean conflict(Evidence<?> row) { return row.value() == Marker.CONFLICT; }

	String account() { return account; }

	private static void validateAccount(String key) {
		if (key == null || !key.matches("live-[0-9a-f]{12}")) throw new IllegalArgumentException("invalid account key");
	}

	static Path file(Path accountDir, String key) {
		return accountDir.resolve(storageName(key));
	}

	/** A bounded file containing the account's verified evidence, for host-specific storage. */
	public static String storageName(String account) {
		validateAccount(account);
		return account + ".intelligence-v1";
	}

	public static int maximumBytes() { return MAX_BYTES; }

	public static AccountHistory fromStorage(byte[] bytes, String account) throws IOException {
		requireWorker();
		if (bytes.length > MAX_BYTES) throw new IOException("account history too large");
		return decode(bytes, account);
	}

	/** The same read-merge-encode operation used by the playtest writer. Call within the host's file lock. */
	public byte[] mergeForStorage(byte[] previous) throws IOException {
		requireWorker();
		AccountHistory merged = previous == null ? this : fromStorage(previous, account).mergeNewer(this);
		return merged.encode();
	}

	public String storageName() { return storageName(account); }

	private static void requireWorker() {
		if (SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("account history IO off EDT only");
	}

	/** Read only the expected account's file. Empty means no saved history; corruption is an explicit IO failure. */
	public static Optional<AccountHistory> read(Path accountDir, String expectedAccount) throws IOException {
		requireWorker();
		Path path = file(accountDir, expectedAccount).toAbsolutePath().normalize();
		if (Files.notExists(path)) return Optional.empty();
		// Under the same lock as write(): a read never overlaps another store's replace (Windows refuses that move).
		return locked(path, () -> Files.notExists(path) ? Optional.<AccountHistory>empty() : Optional.of(decode(readBounded(path), expectedAccount)));
	}

	private interface Locked<T> { T run() throws IOException; }

	/** Serializes this account file's IO within this JVM and, through an OS lock file, across clients; bounded wait. */
	private static <T> T locked(Path target, Locked<T> work) throws IOException {
		synchronized (LOCKS.computeIfAbsent(target, ignored -> new Object())) {
			Path lockPath = target.resolveSibling(target.getFileName() + ".lock");
			try (java.nio.channels.FileChannel channel = java.nio.channels.FileChannel.open(lockPath,
					java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.WRITE);
					java.nio.channels.FileLock lock = acquire(channel)) {
				if (!lock.isValid()) throw new IOException("account history lock lost");
				return work.run();
			}
		}
	}

	private static byte[] readBounded(Path path) throws IOException {
		try (InputStream input = Files.newInputStream(path)) {
			byte[] bytes = input.readNBytes(MAX_BYTES + 1);
			if (bytes.length > MAX_BYTES) throw new IOException("account history too large");
			return bytes;
		}
	}

	/** Bounded wait for another store (this JVM or another client) to finish its read-merge-replace. */
	static final long LOCK_WAIT_MS = 2_000;
	private static final java.util.concurrent.ConcurrentHashMap<Path, Object> LOCKS = new java.util.concurrent.ConcurrentHashMap<>();

	/** One locked read-merge-replace on a store worker: this history merged into whatever the file holds now (rows
	 * another store instance wrote are kept), atomic replacement, no write for identical bytes. Serialized per account
	 * file within this JVM and, through an OS lock file, across clients sharing the directory; a lock not obtained within
	 * {@value #LOCK_WAIT_MS} ms is an explicit failure. An unreadable or foreign file is never replaced.
	 * Callers must schedule/coalesce writes, not invoke this from gameplay callbacks. */
	public boolean write(Path accountDir) throws IOException {
		requireWorker();
		Path target = file(accountDir, account).toAbsolutePath().normalize();
		Files.createDirectories(accountDir);
		return locked(target, () -> {
			byte[] previous = Files.exists(target) ? readBounded(target) : null;
			AccountHistory next = previous == null ? this : decode(previous, account).mergeNewer(this);
			byte[] bytes = next.encode();
			if (previous != null && Arrays.equals(bytes, previous)) return false;
			Path tmp = Files.createTempFile(target.getParent(), "raccoon-intelligence-", ".tmp");
			try {
				Files.write(tmp, bytes);
				replaceWithRetry(tmp, target);
			} catch (IOException | RuntimeException failure) {
				// A temp-file cleanup failure (the same holder can block the delete) never replaces the original failure.
				try { Files.deleteIfExists(tmp); } catch (IOException | RuntimeException cleanup) { failure.addSuppressed(cleanup); }
				throw failure;
			}
			Files.deleteIfExists(tmp); // a completed replace has already consumed the temp file
			return true;
		});
	}

	// ------------------------------------------------------------------ STABILITY-002B: bounded replace retry

	/** The atomic replace step. Package-private so tests in this package can inject a refusal deterministically. */
	interface Replace { void move(Path tmp, Path target) throws IOException; }
	static final Replace ATOMIC_REPLACE =
		(tmp, target) -> Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
	private static volatile Replace replace = ATOMIC_REPLACE;

	/** Tests only: installs a replace step and returns the previous one (restore it in a finally). */
	static Replace replaceForTests(Replace next) {
		Replace previous = replace;
		replace = java.util.Objects.requireNonNull(next);
		return previous;
	}

	/** Delays before attempts 2..n. Small and bounded: worst case {@value #REPLACE_BACKOFF_TOTAL_MS} ms inside the lock,
	 * well under another client's {@value #LOCK_WAIT_MS} ms lock wait. */
	static final long[] REPLACE_BACKOFF_MS = {10, 40, 100};
	static final long REPLACE_BACKOFF_TOTAL_MS = 150;
	static final int REPLACE_ATTEMPTS = REPLACE_BACKOFF_MS.length + 1;

	/**
	 * Windows can briefly refuse {@code MoveFileEx} onto a just-written target while another process (typically a scanner
	 * or indexer) holds it: observed as {@link AccessDeniedException} on this replace (STABILITY-002, PR #41). Only that
	 * refusal is retried, at most {@value #REPLACE_ATTEMPTS} attempts, on the calling store worker and inside the caller's
	 * per-account lock, so no other writer or reader of this account interleaves. The saved file is never deleted or
	 * truncated to make a replace succeed: each attempt is the same atomic replace of the same complete temp file. A
	 * refusal that persists, an interrupted backoff or a vanished temp file stops retrying and rethrows the first refusal
	 * (later refusals suppressed) with a privacy-safe {@link ReplaceRetries} summary. Every other failure propagates at
	 * once, unretried.
	 */
	private static void replaceWithRetry(Path tmp, Path target) throws IOException {
		requireWorker();
		AccessDeniedException first = null;
		for (int attempt = 1; ; attempt++) {
			try {
				replace.move(tmp, target);
				return;
			} catch (AccessDeniedException refused) {
				if (first == null) first = refused;
				else first.addSuppressed(refused);
				boolean interrupted = false;
				if (attempt < REPLACE_ATTEMPTS && Files.exists(tmp)) {
					try {
						Thread.sleep(REPLACE_BACKOFF_MS[attempt - 1]);
						continue;
					} catch (InterruptedException e) {
						Thread.currentThread().interrupt();
						interrupted = true;
					}
				}
				first.addSuppressed(new ReplaceRetries(attempt, interrupted));
				throw first;
			}
		}
	}

	/** Attached to a failed replace: attempts made and whether the retry was interrupted. No paths or account data. */
	static final class ReplaceRetries extends IOException {
		private static final long serialVersionUID = 1L;
		final int attempts;
		final boolean interrupted;

		ReplaceRetries(int attempts, boolean interrupted) {
			super("atomic replace refused " + attempts + (attempts == 1 ? " time" : " times") + (interrupted ? "; retry interrupted" : ""));
			this.attempts = attempts;
			this.interrupted = interrupted;
		}
	}

	/** Privacy-safe failure summary for receipts: the exception's class name and any replace-retry count. Never a
	 * message, path, account key or character name; anything outside names and counts becomes "unrecognized failure". */
	static String diagnostic(Throwable failure) {
		String summary = summarize(failure);
		return summary.matches("[A-Za-z0-9 ;]{1,160}") ? summary : "unrecognized failure";
	}

	private static String summarize(Throwable failure) {
		String name = failure.getClass().getName();
		StringBuilder summary = new StringBuilder(name.substring(Math.max(name.lastIndexOf('.'), name.lastIndexOf('$')) + 1));
		for (Throwable suppressed : failure.getSuppressed()) {
			if (suppressed instanceof ReplaceRetries) summary.append("; ").append(suppressed.getMessage());
		}
		return summary.toString();
	}

	private static java.nio.channels.FileLock acquire(java.nio.channels.FileChannel channel) throws IOException {
		long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(LOCK_WAIT_MS);
		while (true) {
			java.nio.channels.FileLock lock = channel.tryLock();
			if (lock != null) return lock;
			if (System.nanoTime() >= deadline) throw new IOException("account history busy in another client");
			try { Thread.sleep(10); }
			catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IOException("account history lock interrupted", e); }
		}
	}

	byte[] encode() throws IOException {
		int count = rows.values().stream().mapToInt(Map::size).sum();
		if (count > MAX_ROWS) throw new IOException("too many account history rows");
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (DataOutputStream out = new DataOutputStream(bytes)) {
			out.writeInt(MAGIC);
			out.writeUTF(account);
			out.writeInt(count);
			for (Source source : Source.values()) {
				for (Map.Entry<String, Evidence<?>> entry : new TreeMap<>(rows.getOrDefault(source, Map.of())).entrySet()) {
					Evidence<?> row = entry.getValue();
					out.writeUTF(source.name());
					writeText(out, entry.getKey());
					out.writeLong(row.observedAt().getEpochSecond());
					out.writeInt(row.observedAt().getNano());
					writeText(out, row.source());
					writeValue(out, row.value());
					if (bytes.size() > MAX_BYTES) throw new IOException("account history too large");
				}
			}
		}
		return bytes.toByteArray();
	}

	static AccountHistory decode(byte[] bytes, String expectedAccount) throws IOException {
		validateAccount(expectedAccount);
		if (bytes.length > MAX_BYTES) throw new IOException("account history too large");
		try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
			if (in.readInt() != MAGIC || !expectedAccount.equals(in.readUTF()))
				throw new IOException("account history identity or version mismatch");
			int count = in.readInt();
			if (count < 0 || count > MAX_ROWS) throw new IOException("invalid account history count");
			Map<Source, Map<String, Evidence<?>>> rows = new EnumMap<>(Source.class);
			for (int i = 0; i < count; i++) {
				Source source = Source.valueOf(in.readUTF());
				String key = readText(in);
				long seconds = in.readLong();
				int nanos = in.readInt();
				if (nanos < 0 || nanos >= 1_000_000_000) throw new IOException("invalid observation time");
				Instant time = Instant.ofEpochSecond(seconds, nanos);
				String provenance = readText(in);
				Object value = readValue(in);
				if (rows.computeIfAbsent(source, ignored -> new TreeMap<>())
						.putIfAbsent(key, Evidence.stale(value, time, provenance)) != null)
					throw new IOException("duplicate account history identity");
			}
			if (in.read() != -1) throw new IOException("trailing account history bytes");
			return new AccountHistory(expectedAccount, rows);
		} catch (RuntimeException invalid) { throw new IOException("invalid account history", invalid); }
	}

	private static void writeText(DataOutputStream out, String text) throws IOException {
		if (text.length() > 512 || text.indexOf('\0') >= 0) throw new IOException("invalid history text");
		out.writeUTF(text);
	}

	private static String readText(DataInputStream in) throws IOException {
		String text = in.readUTF();
		if (text.length() > 512 || text.indexOf('\0') >= 0) throw new IOException("invalid history text");
		return text;
	}

	private static void writeValue(DataOutputStream out, Object value) throws IOException {
		if (value instanceof Boolean) { out.writeByte(1); out.writeBoolean((Boolean) value); }
		else if (value instanceof Integer) { out.writeByte(2); out.writeInt((Integer) value); }
		else if (value instanceof Long) { out.writeByte(3); out.writeLong((Long) value); }
		else if (value instanceof String) { out.writeByte(4); writeText(out, (String) value); }
		else if (value instanceof QuestState) { out.writeByte(5); out.writeUTF(((QuestState) value).name()); }
		else if (value instanceof RuneLiteAccountObserver.AccountType) {
			out.writeByte(6); out.writeUTF(((RuneLiteAccountObserver.AccountType) value).name());
		} else if (value == Marker.CONFLICT) out.writeByte(7);
		else throw new IOException("unsupported history value");
	}

	private static Object readValue(DataInputStream in) throws IOException {
		switch (in.readUnsignedByte()) {
			case 1: int bool = in.readUnsignedByte(); if (bool > 1) throw new IOException("invalid boolean"); return bool == 1;
			case 2: return in.readInt();
			case 3: return in.readLong();
			case 4: return readText(in);
			case 5: return QuestState.valueOf(in.readUTF());
			case 6: return RuneLiteAccountObserver.AccountType.valueOf(in.readUTF());
			case 7: return Marker.CONFLICT;
			default: throw new IOException("unknown history value");
		}
	}
}
