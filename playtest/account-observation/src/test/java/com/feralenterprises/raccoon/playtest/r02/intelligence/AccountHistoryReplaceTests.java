package com.feralenterprises.raccoon.playtest.r02.intelligence;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.host.AccountStore;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.intelligence.AccountObservation.Source;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import javax.swing.SwingUtilities;

/**
 * STABILITY-002B: deterministic fault-injected regressions for the bounded retry of the confirmed Windows refusal
 * ({@link AccessDeniedException} on {@code AccountHistory.write()}'s atomic replace, PR #41). Refusals are injected through
 * the package-private replace seam, so every case is exact and OS-independent; the real atomic move is used whenever a
 * case lets a replace through.
 */
public final class AccountHistoryReplaceTests {
	private static int checks;
	private static final String QP = RuneLiteAccountObserver.QUEST_POINTS;

	public static void main(String[] args) throws Exception {
		if (args.length > 0 && args[0].equals("client")) { System.exit(client(Path.of(args[1]), Integer.parseInt(args[2]))); return; }
		run("retry policy is small and bounded", AccountHistoryReplaceTests::policy);
		run("temporary refusal", AccountHistoryReplaceTests::temporaryRefusal);
		run("permanent refusal", AccountHistoryReplaceTests::permanentRefusal);
		run("exhausted retries", AccountHistoryReplaceTests::exhaustedRetries);
		run("interruption", AccountHistoryReplaceTests::interruption);
		run("unrelated failures are not retried", AccountHistoryReplaceTests::unrelatedNotRetried);
		run("damaged-file preservation", AccountHistoryReplaceTests::damagedFilePreserved);
		run("account isolation", AccountHistoryReplaceTests::accountIsolation);
		run("concurrent store clients", AccountHistoryReplaceTests::concurrentStores);
		run("concurrent client processes", AccountHistoryReplaceTests::concurrentProcesses);
		run("no IO or retry delay on Swing", AccountHistoryReplaceTests::neverOnEdt);
		run("privacy-safe receipts", AccountHistoryReplaceTests::receipts);
		run("temp cleanup failure keeps the original failure", AccountHistoryReplaceTests::cleanupFailureKeepsOriginal);
		run("receipt compatibility", AccountHistoryReplaceTests::receiptCompatibility);
		run("shutdown stays responsive", AccountHistoryReplaceTests::shutdownResponsive);
		run("isolation during another account's backoff", AccountHistoryReplaceTests::isolationDuringBackoff);
		for (String failure : FAILED) System.out.println("FAILED " + failure);
		System.out.println("AccountHistoryReplaceTests: " + checks + " checks passed; " + FAILED.size() + " of " + CASES + " cases failed");
		if (!FAILED.isEmpty()) System.exit(1);
	}

	private interface Case { void run() throws Exception; }
	private static final List<String> FAILED = new ArrayList<>();
	private static int CASES;

	/** Every case gets a fresh directory and the real replace restored afterwards. A hang fails instead of blocking CI. */
	private static void run(String name, Case body) throws Exception {
		CASES++;
		Throwable[] thrown = new Throwable[1];
		Thread t = new Thread(() -> {
			AccountHistory.Replace original = AccountHistory.replaceForTests(AccountHistory.ATOMIC_REPLACE);
			try { body.run(); }
			catch (Throwable e) { thrown[0] = e; }
			finally { AccountHistory.replaceForTests(original); }
		}, "replace test: " + name);
		t.setDaemon(true);
		t.start();
		t.join(TimeUnit.SECONDS.toMillis(120));
		// Each case is reported on its own, so one failure never hides another.
		if (t.isAlive()) FAILED.add(name + ": did not finish within 120 s");
		else if (thrown[0] instanceof AssertionError) FAILED.add(name + ": " + thrown[0].getMessage());
		else if (thrown[0] != null) FAILED.add(name + ": " + thrown[0]);
	}

	// ------------------------------------------------------------------ cases

	private static void policy() {
		check(AccountHistory.REPLACE_ATTEMPTS >= 2 && AccountHistory.REPLACE_ATTEMPTS <= 5,
			"replace is retried a small bounded number of times (" + AccountHistory.REPLACE_ATTEMPTS + " attempts)");
		long total = Arrays.stream(AccountHistory.REPLACE_BACKOFF_MS).sum();
		check(total == AccountHistory.REPLACE_BACKOFF_TOTAL_MS && total <= 250 && total < AccountHistory.LOCK_WAIT_MS / 4,
			"total backoff " + total + " ms stays far below another client's " + AccountHistory.LOCK_WAIT_MS + " ms lock wait");
	}

	private static void temporaryRefusal() throws Exception {
		Path dir = dir();
		String account = account(31);
		history(account, 100, 173).write(dir);
		Injected refuse = new Injected(2);
		AccountHistory.replaceForTests(refuse);
		long t0 = System.nanoTime();
		check(history(account, 200, 175).write(dir), "write succeeds after two transient refusals");
		long ms = (System.nanoTime() - t0) / 1_000_000;
		check(refuse.calls.get() == 3, "exactly one attempt past the refusals (" + refuse.calls.get() + ")");
		check(ms < AccountHistory.LOCK_WAIT_MS, "transient refusal resolved within the lock budget (" + ms + " ms)");
		check(Integer.valueOf(175).equals(saved(dir, account)), "the replacement is the merged new history");
		check(tempFiles(dir).isEmpty(), "no temp file left after a retried replace");
	}

	private static void permanentRefusal() throws Exception {
		Path dir = dir();
		String account = account(31);
		history(account, 100, 173).write(dir);
		byte[] before = Files.readAllBytes(AccountHistory.file(dir, account));
		Injected refuse = new Injected(Integer.MAX_VALUE);
		AccountHistory.replaceForTests(refuse);
		IOException failure = writeFails(history(account, 200, 175), dir);
		check(failure == refuse.first.get(), "the first refusal is the reported failure (original cause preserved)");
		check(refuse.calls.get() == AccountHistory.REPLACE_ATTEMPTS, "permanent refusal stops at the bound (" + refuse.calls.get() + ")");
		check(countSuppressed(failure, AccessDeniedException.class) == AccountHistory.REPLACE_ATTEMPTS - 1,
			"later refusals kept as suppressed");
		AccountHistory.ReplaceRetries retries = retries(failure);
		check(retries != null && retries.attempts == AccountHistory.REPLACE_ATTEMPTS && !retries.interrupted, "retry summary attached");
		check(Arrays.equals(before, Files.readAllBytes(AccountHistory.file(dir, account))), "saved history left exactly as it was");
		check(tempFiles(dir).isEmpty(), "no temp file left after permanent refusal");
		check(refuse.targetsOnlyExistingTmp.get(), "every attempt replaced with the same complete temp file");
	}

	private static void exhaustedRetries() throws Exception {
		Path dir = dir();
		String account = account(31);
		history(account, 100, 173).write(dir);
		byte[] before = Files.readAllBytes(AccountHistory.file(dir, account));
		// Would succeed on one more attempt: the bound must still hold.
		Injected refuse = new Injected(AccountHistory.REPLACE_ATTEMPTS);
		AccountHistory.replaceForTests(refuse);
		writeFails(history(account, 200, 175), dir);
		check(refuse.calls.get() == AccountHistory.REPLACE_ATTEMPTS, "no attempt beyond the bound");
		check(Arrays.equals(before, Files.readAllBytes(AccountHistory.file(dir, account))), "exhausted retry leaves the saved history");
		// The next write (a later checkpoint) is independent and succeeds normally.
		AccountHistory.replaceForTests(AccountHistory.ATOMIC_REPLACE);
		check(history(account, 200, 175).write(dir) && Integer.valueOf(175).equals(saved(dir, account)), "a later write succeeds");
	}

	private static void interruption() throws Exception {
		Path dir = dir();
		String account = account(31);
		history(account, 100, 173).write(dir);
		byte[] before = Files.readAllBytes(AccountHistory.file(dir, account));
		Injected refuse = new Injected(Integer.MAX_VALUE) {
			@Override public void move(Path tmp, Path target) throws IOException {
				Thread.currentThread().interrupt();
				super.move(tmp, target);
			}
		};
		AccountHistory.replaceForTests(refuse);
		IOException failure = writeFails(history(account, 200, 175), dir);
		boolean flag = Thread.interrupted();
		check(flag, "interrupt status preserved for the store worker");
		check(refuse.calls.get() == 1, "an interrupted backoff stops retrying (" + refuse.calls.get() + ")");
		AccountHistory.ReplaceRetries retries = retries(failure);
		check(failure instanceof AccessDeniedException && retries != null && retries.interrupted, "interrupted retry reported");
		check(Arrays.equals(before, Files.readAllBytes(AccountHistory.file(dir, account))), "interrupted retry leaves the saved history");
		check(tempFiles(dir).isEmpty(), "no temp file left after interruption");
	}

	private static void unrelatedNotRetried() throws Exception {
		List<IOException> unrelated = List.of(
			new FileSystemException("a", "b", "The process cannot access the file because it is being used by another process"),
			new NoSuchFileException("a"),
			new AtomicMoveNotSupportedException("a", "b", "unsupported"),
			new IOException("disk full"));
		for (IOException other : unrelated) {
			AccountHistory.replaceForTests(AccountHistory.ATOMIC_REPLACE); // the setup write uses the real replace
			Path dir = dir();
			String account = account(31);
			history(account, 100, 173).write(dir);
			AtomicInteger calls = new AtomicInteger();
			AccountHistory.replaceForTests((tmp, target) -> { calls.incrementAndGet(); throw other; });
			IOException failure = writeFails(history(account, 200, 175), dir);
			String type = other.getClass().getSimpleName();
			check(failure == other && calls.get() == 1, type + " is not retried");
			check(retries(failure) == null, type + " carries no retry summary");
			check(Integer.valueOf(173).equals(saved(dir, account)), type + " leaves the saved history");
		}
		// A temp file that vanished cannot be replaced by retrying: stop at once.
		AccountHistory.replaceForTests(AccountHistory.ATOMIC_REPLACE);
		Path dir = dir();
		String account = account(31);
		history(account, 100, 173).write(dir);
		AtomicInteger calls = new AtomicInteger();
		AccountHistory.replaceForTests((tmp, target) -> {
			calls.incrementAndGet();
			Files.delete(tmp);
			throw new AccessDeniedException(tmp.toString(), target.toString(), "injected");
		});
		writeFails(history(account, 200, 175), dir);
		check(calls.get() == 1, "refusal with the temp file gone is not retried");
	}

	private static void damagedFilePreserved() throws Exception {
		Path dir = dir();
		String account = account(31);
		Path file = AccountHistory.file(dir, account);
		byte[] damaged = {1, 2, 3};
		Files.write(file, damaged);
		Injected refuse = new Injected(2);
		AccountHistory.replaceForTests(refuse);
		writeFails(history(account, 200, 175), dir);
		check(refuse.calls.get() == 0, "a damaged file is refused before any replace attempt");
		check(Arrays.equals(damaged, Files.readAllBytes(file)), "damaged file preserved byte for byte");
		check(tempFiles(dir).isEmpty(), "no temp file left beside the damaged file");
	}

	private static void accountIsolation() throws Exception {
		Path dir = dir();
		String a = account(31), b = account(32);
		history(a, 100, 173).write(dir);
		history(b, 100, 50).write(dir);
		byte[] aBefore = Files.readAllBytes(AccountHistory.file(dir, a));
		List<String> targets = Collections.synchronizedList(new ArrayList<>());
		AccountHistory.replaceForTests((tmp, target) -> {
			targets.add(target.getFileName().toString());
			if (target.getFileName().toString().startsWith(a)) throw new AccessDeniedException(tmp.toString(), target.toString(), "injected");
			AccountHistory.ATOMIC_REPLACE.move(tmp, target);
		});
		writeFails(history(a, 200, 175), dir);
		check(history(b, 200, 55).write(dir), "the other account writes while one account is refused");
		check(Arrays.equals(aBefore, Files.readAllBytes(AccountHistory.file(dir, a))), "refused account's history unchanged");
		check(Integer.valueOf(55).equals(saved(dir, b)), "other account's history saved");
		long aCalls = targets.stream().filter(n -> n.startsWith(a)).count(), bCalls = targets.stream().filter(n -> n.startsWith(b)).count();
		check(aCalls == AccountHistory.REPLACE_ATTEMPTS && bCalls == 1, "retries confined to the refused account's own file (" + targets + ")");
		check(targets.stream().allMatch(n -> n.equals(a + ".intelligence-v1") || n.equals(b + ".intelligence-v1")),
			"only account history files are ever replaced");
	}

	private static void concurrentStores() throws Exception {
		Path dir = dir();
		String account = account(31);
		ConcurrentHashMap<Path, AtomicInteger> inFlight = new ConcurrentHashMap<>();
		AtomicInteger overlaps = new AtomicInteger(), lockNotHeld = new AtomicInteger(), calls = new AtomicInteger();
		AccountHistory.replaceForTests((tmp, target) -> {
			AtomicInteger here = inFlight.computeIfAbsent(target, k -> new AtomicInteger());
			if (here.incrementAndGet() != 1) overlaps.incrementAndGet();
			try {
				// The OS lock must still be held by this JVM on every attempt, including after a backoff.
				try (FileChannel channel = FileChannel.open(target.resolveSibling(target.getFileName() + ".lock"), StandardOpenOption.WRITE)) {
					channel.tryLock().release();
					lockNotHeld.incrementAndGet();
				} catch (OverlappingFileLockException held) { /* expected */ }
				if (calls.incrementAndGet() % 2 == 1) throw new AccessDeniedException(tmp.toString(), target.toString(), "injected");
				AccountHistory.ATOMIC_REPLACE.move(tmp, target);
			} finally { here.decrementAndGet(); }
		});
		AccountStore sx = new AccountStore(dir, (event, detail) -> { }), sy = new AccountStore(dir, (event, detail) -> { });
		CountDownLatch go = new CountDownLatch(1);
		AtomicInteger errors = new AtomicInteger(), rejected = new AtomicInteger(), timeouts = new AtomicInteger();
		int rounds = 8;
		for (int round = 0; round < rounds; round++) {
			int r = round;
			for (AccountStore store : List.of(sx, sy)) {
				AccountHistory h = store == sx ? history(account, 100 + r, 100 + r) : history(account, Source.ACCOUNT_TYPE, "type", 100 + r,
					RuneLiteAccountObserver.AccountType.IRONMAN);
				if (!store.submitIntelligenceWork(path -> {
					try {
						if (!go.await(30, TimeUnit.SECONDS)) timeouts.incrementAndGet();
						h.write(path);
					} catch (Exception failure) { errors.incrementAndGet(); }
				})) rejected.incrementAndGet();
			}
		}
		go.countDown();
		boolean flushed = true;
		for (AccountStore store : List.of(sx, sy)) {
			try { store.flush(); } catch (IllegalStateException timedOut) { flushed = false; }
		}
		sx.close();
		sy.close();
		check(rejected.get() == 0 && timeouts.get() == 0 && flushed, "every concurrent write was accepted and ran");
		check(errors.get() == 0, "transient refusals under concurrency all recovered (" + errors.get() + " failures)");
		check(overlaps.get() == 0, "no two replaces of one account file overlapped");
		check(lockNotHeld.get() == 0, "the account lock was held through every retry");
		AccountHistory union = AccountHistory.read(dir, account).orElseThrow();
		check(Integer.valueOf(100 + rounds - 1).equals(restored(union, Source.QUESTS, QP)) && restored(union, Source.ACCOUNT_TYPE, "type") != null,
			"both stores' rows kept (union)");
	}

	/** A second client JVM writes the same account with the real replace while this JVM's replaces are refused once
	 * each: the cross-client lock must cover the backoff, and both clients' rows must survive. */
	private static void concurrentProcesses() throws Exception {
		Path dir = dir();
		String account = account(31);
		int writes = 30;
		AtomicInteger calls = new AtomicInteger();
		AccountHistory.replaceForTests((tmp, target) -> {
			if (calls.incrementAndGet() % 2 == 1) throw new AccessDeniedException(tmp.toString(), target.toString(), "injected");
			AccountHistory.ATOMIC_REPLACE.move(tmp, target);
		});
		Path output = Files.createTempFile("raccoon-replace-client-", ".log");
		List<String> command = List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-cp",
			System.getProperty("java.class.path"), AccountHistoryReplaceTests.class.getName(), "client", dir.toString(), Integer.toString(writes));
		Process child = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(output.toFile()).start();
		int failures = 0;
		try {
			for (int i = 0; i < writes; i++) {
				try { history(account, 1_000 + i, 1_000 + i).write(dir); }
				catch (IOException failure) { failures++; }
			}
			boolean ended = child.waitFor(120, TimeUnit.SECONDS);
			if (!ended) { child.descendants().forEach(ProcessHandle::destroyForcibly); child.destroyForcibly(); }
			List<String> lines = Files.readAllLines(output, StandardCharsets.UTF_8);
			check(ended, "client process finished within 120 s");
			check(child.exitValue() == 0 && lines.contains("DONE"), "client process completed cleanly: " + lines);
			check(lines.contains("FAILURES 0"), "client process writes all succeeded: " + lines);
		} finally { Files.deleteIfExists(output); }
		check(failures == 0, "this client's refused writes all recovered (" + failures + " failures)");
		AccountHistory union = AccountHistory.read(dir, account).orElseThrow();
		check(Integer.valueOf(1_000 + writes - 1).equals(restored(union, Source.QUESTS, QP)), "this client's last row saved");
		check(restored(union, Source.ACCOUNT_TYPE, "type") != null, "other client's rows kept");
	}

	/** Child JVM for {@link #concurrentProcesses}: real replace, prints FAILURES n and DONE; any error exits non-zero. */
	private static int client(Path dir, int writes) {
		try {
			String account = account(31);
			int failures = 0;
			for (int i = 0; i < writes; i++) {
				try { history(account, Source.ACCOUNT_TYPE, "type", 1_000 + i, RuneLiteAccountObserver.AccountType.IRONMAN).write(dir); }
				catch (IOException failure) { failures++; System.out.println("CLIENT-FAILURE " + AccountHistory.diagnostic(failure)); }
			}
			System.out.println("FAILURES " + failures);
			System.out.println("DONE");
			return 0;
		} catch (Throwable failure) {
			System.out.println("CLIENT-ERROR " + failure);
			return 2;
		}
	}

	private static void neverOnEdt() throws Exception {
		Path dir = dir();
		String account = account(31);
		AtomicInteger calls = new AtomicInteger();
		AccountHistory.replaceForTests((tmp, target) -> { calls.incrementAndGet(); throw new AccessDeniedException("x"); });
		AccountHistory h = history(account, 100, 173);
		boolean[] refused = new boolean[1];
		SwingUtilities.invokeAndWait(() -> {
			try { h.write(dir); } catch (IllegalStateException expected) { refused[0] = true; } catch (IOException e) { throw new AssertionError(e); }
		});
		check(refused[0] && calls.get() == 0 && Files.notExists(AccountHistory.file(dir, account)), "write and its retries refused on the Swing thread");
	}

	private static void receipts() throws Exception {
		// Routine checkpoint: the receipt names the cause and retry count, never a path or account key.
		Path dir = dir();
		String account = account(31);
		AccountScope scope = AccountScope.of(account, 1);
		history(account, 100, 173).write(dir);
		AccountHistory.replaceForTests(new Injected(Integer.MAX_VALUE));
		List<String> routine = Collections.synchronizedList(new ArrayList<>()), finals = Collections.synchronizedList(new ArrayList<>());
		AccountStore store = new AccountStore(dir, (event, detail) -> finals.add(detail));
		AccountHistoryWorker[] worker = new AccountHistoryWorker[1];
		AccountHistory restoredHistory = history(account, 200, 175);
		SwingUtilities.invokeAndWait(() -> {
			AccountPublication bridge = new AccountPublication(scope, 31, 1, Map.of(), Map.of());
			bridge.project(com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(scope), 1);
			check(bridge.restore(restoredHistory, scope, 1), "worker test bridge holds rows");
			worker[0] = new AccountHistoryWorker(store, bridge, scope, 1, routine::add);
			check(worker[0].checkpoint(Instant.EPOCH, false) == AccountHistoryWorker.Result.QUEUED, "routine write queued");
		});
		store.flush();
		SwingUtilities.invokeAndWait(() -> { });
		String cause = "(AccessDeniedException; atomic replace refused " + AccountHistory.REPLACE_ATTEMPTS + " times)";
		check(routine.equals(List.of("history write failed", "history write failure cause " + cause)),
			"routine receipt unchanged, cause on its own line: " + routine);
		for (String r : routine) check(privacySafe(r, dir, account), "routine receipt is privacy-safe: " + r);
		// Final write, permanent refusal: explicit terminal receipt plus the cause.
		SwingUtilities.invokeAndWait(() -> check(worker[0].finish() == AccountHistoryWorker.Result.QUEUED, "final write queued"));
		store.flush();
		check(finals.contains("final history not saved"), "final refusal has the terminal receipt: " + finals);
		check(finals.contains("final history failure cause " + cause), "final refusal receipt keeps the cause: " + finals);
		for (String r : finals) check(privacySafe(r, dir, account), "final receipt is privacy-safe: " + r);
		check(Integer.valueOf(173).equals(saved(dir, account)), "refused final write left the saved history");
		store.close();
		// Final write, transient refusal: saved, and no failure receipt.
		Path dir2 = dir();
		AccountHistory.replaceForTests(new Injected(1));
		List<String> finals2 = Collections.synchronizedList(new ArrayList<>());
		AccountStore store2 = new AccountStore(dir2, (event, detail) -> finals2.add(detail));
		SwingUtilities.invokeAndWait(() -> {
			AccountPublication bridge = new AccountPublication(scope, 31, 1, Map.of(), Map.of());
			bridge.project(com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(scope), 1);
			bridge.restore(restoredHistory, scope, 1);
			check(new AccountHistoryWorker(store2, bridge, scope, 1, s -> { }).finish() == AccountHistoryWorker.Result.QUEUED, "final write queued");
		});
		store2.flush();
		store2.close();
		check(finals2.contains("final history saved or unchanged") && finals2.stream().noneMatch(s -> s.contains("failed")),
			"transiently refused final write saved: " + finals2);
		check(Integer.valueOf(175).equals(saved(dir2, account)), "final history on disk after a transient refusal");
		// The store records only a recognised summary, never a message or path.
		List<String> sanitized = new ArrayList<>();
		AccountStore store3 = new AccountStore(dir(), (event, detail) -> sanitized.add(detail));
		store3.intelligenceFinalReceipt(false, "C:\\Users\\someone\\AppData\\live-0123456789ab.tmp");
		store3.close();
		check(sanitized.contains("final history failure cause (unrecognized failure)"), "a path-bearing cause is not recorded: " + sanitized);
		check(AccountHistory.diagnostic(new IOException("C:\\Users\\someone\\x.tmp") { private static final long serialVersionUID = 1L; })
			.matches("[A-Za-z0-9 ;]{1,160}"), "diagnostic never carries characters beyond names and counts");
	}

	// ------------------------------------------------------------------ integration-preparation cases

	/**
	 * A refused replace followed by a temp-file cleanup that also fails (the same scanner can hold the temp file):
	 * the original refusal must stay the reported failure, with the cleanup failure kept as suppressed, never thrown
	 * in its place. The temp path is turned into a non-empty directory so deleteIfExists fails on every OS.
	 */
	private static void cleanupFailureKeepsOriginal() throws Exception {
		Path dir = dir();
		String account = account(31);
		history(account, 100, 173).write(dir);
		byte[] before = Files.readAllBytes(AccountHistory.file(dir, account));
		List<Path> blocked = Collections.synchronizedList(new ArrayList<>());
		Injected refuse = new Injected(Integer.MAX_VALUE) {
			@Override public void move(Path tmp, Path target) throws IOException {
				if (blocked.isEmpty()) {
					Files.delete(tmp);
					Files.createDirectory(tmp);
					Files.write(tmp.resolve("held"), new byte[] {1});
					blocked.add(tmp);
				}
				super.move(tmp, target);
			}
		};
		AccountHistory.replaceForTests(refuse);
		IOException failure;
		try { failure = writeFails(history(account, 200, 175), dir); }
		finally {
			for (Path p : blocked) { Files.deleteIfExists(p.resolve("held")); Files.deleteIfExists(p); }
		}
		check(failure == refuse.first.get(), "the original refusal is still the reported failure, not the cleanup failure (" + failure + ")");
		check(countSuppressed(failure, java.nio.file.DirectoryNotEmptyException.class) == 1, "the cleanup failure is kept as suppressed");
		AccountHistory.ReplaceRetries retries = retries(failure);
		check(retries != null && retries.attempts == AccountHistory.REPLACE_ATTEMPTS, "the retry summary survives the cleanup failure");
		check(AccountHistory.diagnostic(failure).equals("AccessDeniedException; atomic replace refused " + AccountHistory.REPLACE_ATTEMPTS + " times"),
			"the receipt cause is the original refusal: " + AccountHistory.diagnostic(failure));
		check(Arrays.equals(before, Files.readAllBytes(AccountHistory.file(dir, account))), "saved history unchanged");
	}

	/** Successful and unchanged writes keep their exact pre-existing receipts and add nothing. */
	private static void receiptCompatibility() throws Exception {
		Path dir = dir();
		String account = account(31);
		AccountScope scope = AccountScope.of(account, 1);
		List<String> routine = Collections.synchronizedList(new ArrayList<>()), finals = Collections.synchronizedList(new ArrayList<>());
		AccountStore store = new AccountStore(dir, (event, detail) -> finals.add(detail));
		AccountHistory h = history(account, 200, 175);
		AccountHistoryWorker[] worker = new AccountHistoryWorker[1];
		SwingUtilities.invokeAndWait(() -> {
			AccountPublication bridge = new AccountPublication(scope, 31, 1, Map.of(), Map.of());
			bridge.project(com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(scope), 1);
			bridge.restore(h, scope, 1);
			worker[0] = new AccountHistoryWorker(store, bridge, scope, 1, routine::add);
			worker[0].checkpoint(Instant.EPOCH, false);
		});
		store.flush();
		SwingUtilities.invokeAndWait(() -> worker[0].checkpoint(Instant.EPOCH.plusSeconds(3_600), false));
		store.flush();
		SwingUtilities.invokeAndWait(() -> worker[0].finish());
		store.flush();
		SwingUtilities.invokeAndWait(() -> { });
		store.close();
		check(routine.equals(List.of("history saved", "history unchanged")), "routine receipts exactly as before: " + routine);
		List<String> historyFinals = new ArrayList<>();
		for (String r : finals) if (r.contains("history")) historyFinals.add(r);
		check(historyFinals.equals(List.of("final history saved or unchanged")), "final receipt exactly as before: " + finals);
	}

	/**
	 * Closing the store while a write is retrying never waits on the Swing thread, and the writer drains every queued
	 * write (routine and final, all permanently refused) within the retry bound instead of holding the client open.
	 */
	private static void shutdownResponsive() throws Exception {
		Path dir = dir();
		String a = account(31), b = account(32);
		history(a, 100, 173).write(dir);
		history(b, 100, 50).write(dir);
		CountDownLatch retrying = new CountDownLatch(1);
		AccountHistory.replaceForTests((tmp, target) -> {
			retrying.countDown();
			throw new AccessDeniedException(tmp.toString(), target.toString(), "injected");
		});
		AccountStore store = new AccountStore(dir, (event, detail) -> { });
		int writes = 6;
		CountDownLatch done = new CountDownLatch(writes);
		AtomicInteger refused = new AtomicInteger(), rejected = new AtomicInteger();
		for (int i = 0; i < writes; i++) {
			AccountHistory h = i % 2 == 0 ? history(a, 200 + i, 175) : history(b, 200 + i, 55);
			if (!store.submitIntelligenceWork(path -> {
				try { h.write(path); } catch (IOException expected) { refused.incrementAndGet(); }
				finally { done.countDown(); }
			})) rejected.incrementAndGet();
		}
		check(rejected.get() == 0, "all queued writes accepted");
		check(retrying.await(30, TimeUnit.SECONDS), "a write is retrying when the store closes");
		long[] closeMs = new long[1];
		SwingUtilities.invokeAndWait(() -> {
			long t0 = System.nanoTime();
			store.close();
			closeMs[0] = (System.nanoTime() - t0) / 1_000_000;
		});
		long t0 = System.nanoTime();
		check(closeMs[0] < 500, "close() on Swing returns without waiting for the retry (" + closeMs[0] + " ms)");
		check(!store.intelligenceOpen(), "no new intelligence work admitted after close");
		long bound = writes * (AccountHistory.REPLACE_BACKOFF_TOTAL_MS + 1_000);
		check(done.await(bound, TimeUnit.MILLISECONDS), "every queued write ended within " + bound + " ms after close");
		long drainMs = (System.nanoTime() - t0) / 1_000_000;
		check(refused.get() == writes, "each refused write ended in an explicit failure (" + refused.get() + ")");
		System.out.println("shutdown: close() " + closeMs[0] + " ms; " + writes + " permanently refused writes drained in " + drainMs + " ms");
		check(Integer.valueOf(173).equals(saved(dir, a)) && Integer.valueOf(50).equals(saved(dir, b)), "both saved histories unchanged");
	}

	/** While one account's replace is refused and backing off inside its lock, another account's write (another store,
	 * as with two clients) completes: the lock and the delay are per account. */
	private static void isolationDuringBackoff() throws Exception {
		Path dir = dir();
		String a = account(31), b = account(32);
		history(a, 100, 173).write(dir);
		history(b, 100, 50).write(dir);
		CountDownLatch bWritten = new CountDownLatch(1);
		AtomicInteger aCalls = new AtomicInteger();
		boolean[] bDuringA = new boolean[1];
		AccountHistory.replaceForTests((tmp, target) -> {
			if (target.getFileName().toString().startsWith(a)) {
				if (aCalls.incrementAndGet() == 2) {
					// A is between retries and still holds its lock: B must be able to finish now.
					try { bDuringA[0] = bWritten.await(30, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
				}
				throw new AccessDeniedException(tmp.toString(), target.toString(), "injected");
			}
			AccountHistory.ATOMIC_REPLACE.move(tmp, target);
		});
		AccountStore sa = new AccountStore(dir, (event, detail) -> { }), sb = new AccountStore(dir, (event, detail) -> { });
		CountDownLatch aEnded = new CountDownLatch(1);
		AtomicInteger aFailures = new AtomicInteger(), bFailures = new AtomicInteger();
		AccountHistory ha = history(a, 200, 175), hb = history(b, 200, 60);
		check(sa.submitIntelligenceWork(path -> {
			try { ha.write(path); } catch (IOException expected) { aFailures.incrementAndGet(); } finally { aEnded.countDown(); }
		}), "A's write accepted");
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
		while (aCalls.get() < 2 && System.nanoTime() < deadline) Thread.sleep(1);
		check(aCalls.get() >= 2, "A reached its second attempt (inside its retry, holding its lock)");
		check(sb.submitIntelligenceWork(path -> {
			try { hb.write(path); } catch (IOException failure) { bFailures.incrementAndGet(); } finally { bWritten.countDown(); }
		}), "B's write accepted");
		check(aEnded.await(60, TimeUnit.SECONDS), "A's refused write ended");
		sa.close();
		sb.close();
		check(bDuringA[0], "B's write completed while A was backing off in its own lock");
		check(bFailures.get() == 0 && Integer.valueOf(60).equals(saved(dir, b)), "B saved");
		check(aFailures.get() == 1 && Integer.valueOf(173).equals(saved(dir, a)) && aCalls.get() == AccountHistory.REPLACE_ATTEMPTS,
			"A failed after its bound with its history unchanged");
	}

	// ------------------------------------------------------------------ helpers

	/** Refuses the first {@code refusals} replaces with AccessDeniedException, then performs the real atomic replace. */
	private static class Injected implements AccountHistory.Replace {
		final int refusals;
		final AtomicInteger calls = new AtomicInteger();
		final java.util.concurrent.atomic.AtomicReference<AccessDeniedException> first = new java.util.concurrent.atomic.AtomicReference<>();
		final java.util.concurrent.atomic.AtomicBoolean targetsOnlyExistingTmp = new java.util.concurrent.atomic.AtomicBoolean(true);
		private volatile Path lastTmp;

		Injected(int refusals) { this.refusals = refusals; }

		@Override public void move(Path tmp, Path target) throws IOException {
			int call = calls.incrementAndGet();
			if (!Files.isRegularFile(tmp) || (lastTmp != null && !lastTmp.equals(tmp))) targetsOnlyExistingTmp.set(false);
			lastTmp = tmp;
			if (call <= refusals) {
				AccessDeniedException refused = new AccessDeniedException(tmp.toString(), target.toString(), "injected refusal " + call);
				first.compareAndSet(null, refused);
				throw refused;
			}
			AccountHistory.ATOMIC_REPLACE.move(tmp, target);
		}
	}

	private static IOException writeFails(AccountHistory h, Path dir) {
		try { h.write(dir); }
		catch (IOException expected) { return expected; }
		throw new AssertionError("write was expected to fail");
	}

	private static AccountHistory.ReplaceRetries retries(Throwable failure) {
		for (Throwable s : failure.getSuppressed()) if (s instanceof AccountHistory.ReplaceRetries) return (AccountHistory.ReplaceRetries) s;
		return null;
	}

	private static long countSuppressed(Throwable failure, Class<?> type) {
		return Arrays.stream(failure.getSuppressed()).filter(type::isInstance).count();
	}

	private static boolean privacySafe(String receipt, Path dir, String account) {
		return !receipt.contains(account) && !receipt.contains(dir.getFileName().toString()) && receipt.indexOf('/') < 0
			&& receipt.indexOf('\\') < 0 && !receipt.contains("injected") && !receipt.contains(".tmp");
	}

	private static Path dir() throws IOException {
		Path dir = Files.createTempDirectory("raccoon-replace-test");
		dir.toFile().deleteOnExit();
		return dir;
	}

	private static List<Path> tempFiles(Path dir) throws IOException {
		try (Stream<Path> files = Files.list(dir)) { return files.filter(p -> p.getFileName().toString().endsWith(".tmp")).collect(java.util.stream.Collectors.toList()); }
	}

	private static String account(long hash) { return LiveObservation.accountKey(hash); }

	private static long hashOf(String account) {
		for (long h = 0; h < 100; h++) if (LiveObservation.accountKey(h).equals(account)) return h;
		throw new AssertionError("unknown test account");
	}

	private static AccountHistory history(String account, long time, int questPoints) throws IOException {
		return history(account, Source.QUESTS, QP, time, questPoints);
	}

	/** A one-row history through the file format's own decoder. */
	private static AccountHistory history(String account, Source source, String key, long time, Object value) throws IOException {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (DataOutputStream out = new DataOutputStream(bytes)) {
			out.writeInt(0x52414931);
			out.writeUTF(account);
			out.writeInt(1);
			out.writeUTF(source.name());
			out.writeUTF(key);
			out.writeLong(time);
			out.writeInt(0);
			out.writeUTF("test provenance");
			if (value instanceof Integer) { out.writeByte(2); out.writeInt((Integer) value); }
			else { out.writeByte(6); out.writeUTF(((RuneLiteAccountObserver.AccountType) value).name()); }
		}
		return AccountHistory.decode(bytes.toByteArray(), account);
	}

	private static Object restored(AccountHistory history, Source source, String key) {
		long hash = hashOf(history.account());
		AccountObservationLedger ledger = new AccountObservationLedger(AccountScope.of(history.account(), 9), hash);
		if (!history.restore(ledger, hash)) throw new AssertionError("history restore refused");
		Evidence<?> row = ledger.rows(source).get(key);
		return row == null ? null : row.value();
	}

	private static Object saved(Path dir, String account) throws IOException {
		return restored(AccountHistory.read(dir, account).orElseThrow(), Source.QUESTS, QP);
	}

	private static void check(boolean pass, String label) {
		if (!pass) throw new AssertionError(label);
		synchronized (AccountHistoryReplaceTests.class) { checks++; }
	}
}
