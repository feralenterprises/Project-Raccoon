package com.feralenterprises.raccoon.playtest.r02.intelligence;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.host.AccountStore;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.intelligence.AccountObservation.Source;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * STABILITY-002: isolated reproduction of the intermittent account persistence failure (PR #30, run 46431227240 attempt
 * 1: "concurrent store writes failed 1 times", Windows only). Every failed read or write is recorded with its scenario,
 * operation, exception type and message, so the cause can be told apart from the symptom.
 * <ul>
 * <li>S1 the exact CI scenario (two store instances, one account, read-merge-write), repeated;</li>
 * <li>S2 two client PROCESSES sharing the directory (the real multi-client case: OS lock plus Windows replace);</li>
 * <li>S3 prolonged play: one store's routine checkpoints while another store reads;</li>
 * <li>S4 account switching across two stores (isolation and union kept per account);</li>
 * <li>S5 interrupted-write leftovers (temporary files, a stale lock file) and a damaged file;</li>
 * <li>S6 the CI test's exact sequence on ONE reused account: write, read, delete the file, stale-read replace, delete,
 * then the concurrent stores, then delete (the deletes are the difference from S1);</li>
 * <li>S7 S6 once per fresh JVM and brand-new directory, many times (the CI test's exact conditions).</li>
 * </ul>
 * Arguments: {@code stress [scale]} runs everything; {@code client <dir> <account> <id> <cycles>} is S2's child process.
 */
public final class AccountPersistenceStress {
	private static final String QP = RuneLiteAccountObserver.QUEST_POINTS;
	private static final Map<String, AtomicInteger> FAILURES = new ConcurrentHashMap<>();
	private static final List<String> SAMPLES = java.util.Collections.synchronizedList(new ArrayList<>());
	private static final List<String> VIOLATIONS = java.util.Collections.synchronizedList(new ArrayList<>());
	private static final AtomicLong OPERATIONS = new AtomicLong();

	private AccountPersistenceStress() { }

	public static void main(String[] args) throws Exception {
		if (args.length > 0 && args[0].equals("selftest")) { System.exit(selfTest()); return; }
		if (args.length > 0 && args[0].equals("child-sleep")) { Thread.sleep(TimeUnit.MINUTES.toMillis(10)); System.out.println("DONE"); return; }
		if (args.length > 0 && args[0].equals("child-exit")) { System.out.println("OPS 0"); System.exit(Integer.parseInt(args[1])); return; }
		if (args.length > 0 && args[0].equals("child-silent")) { System.out.println("OPS 0"); System.exit(0); return; }
		if (args.length > 0 && args[0].equals("child-ok")) { System.out.println("OPS 0"); System.out.println("DONE"); return; }
		if (args.length > 0 && args[0].equals("once")) {
			// S7 child: the exact sequence once, in a fresh JVM and a brand-new directory, as the CI test runs it.
			Path fresh = Files.createTempDirectory("raccoon-persistence-integrity");
			s6ExactTestSequenceWithDeletes(fresh, 1);
			System.out.println("OPS " + OPERATIONS.get());
			for (Map.Entry<String, AtomicInteger> e : new TreeMap<>(FAILURES).entrySet()) System.out.println("FAIL " + e.getKey() + "\t" + e.getValue() + "\t" + (SAMPLES.isEmpty() ? "" : SAMPLES.get(0)));
			for (String v : VIOLATIONS) System.out.println("VIOLATION " + v);
			System.out.println("DONE");
			System.exit(0);
			return;
		}
		if (args.length > 0 && args[0].equals("client")) {
			int code;
			try { code = client(Path.of(args[1]), args[2], Integer.parseInt(args[3]), Integer.parseInt(args[4])); }
			catch (Throwable failure) { System.out.println("CHILD-ERROR " + failure); code = 2; }
			System.exit(code);
			return;
		}
		int scale = args.length > 1 ? Integer.parseInt(args[1]) : 1;
		System.out.println("AccountPersistenceStress on " + System.getProperty("os.name") + " " + System.getProperty("os.version")
			+ ", Java " + System.getProperty("java.version") + ", scale " + scale);
		Path root = Files.createTempDirectory("raccoon-stability-002");
		long t0 = System.nanoTime();
		s1ExactCiScenario(root.resolve("s1"), 60 * scale);
		s2TwoClientProcesses(root.resolve("s2"), 200 * scale);
		s3ProlongedPlayWithReader(root.resolve("s3"), 400 * scale);
		s4AccountSwitching(root.resolve("s4"), 100 * scale);
		s5InterruptedWriteRecovery(root.resolve("s5"));
		s6ExactTestSequenceWithDeletes(root.resolve("s6"), 12 * scale);
		s7FreshJvmsAndDirectories(Math.max(4, scale * 5));
		long ms = (System.nanoTime() - t0) / 1_000_000;
		System.out.println("operations " + OPERATIONS.get() + " in " + ms + " ms");
		System.out.println("worker submissions accepted " + ACCEPTED.get() + ", rejected and retried " + RETRIED.get() + ", rejected outright " + REJECTED.get());
		System.out.println("failures by scenario/operation/type: " + new TreeMap<>(FAILURES));
		synchronized (SAMPLES) { for (String s : SAMPLES) System.out.println("  sample " + s); }
		synchronized (VIOLATIONS) { for (String v : VIOLATIONS) System.out.println("  VIOLATION " + v); }
		int failed = FAILURES.values().stream().mapToInt(AtomicInteger::get).sum();
		if (failed > 0 || !VIOLATIONS.isEmpty()) {
			System.out.println("AccountPersistenceStress: " + failed + " failed operations, " + VIOLATIONS.size() + " integrity violations");
			System.exit(1);
		}
		System.out.println("AccountPersistenceStress: 0 failed operations, 0 integrity violations");
	}

	// ------------------------------------------------------------------ accounting (Solis review of #41)

	private static final AtomicLong ACCEPTED = new AtomicLong(), RETRIED = new AtomicLong(), REJECTED = new AtomicLong();
	static final long SUBMIT_RETRY_SECONDS = 10, LATCH_SECONDS = 30;

	/** One submission where the scenario stays within the store's admission: a rejection is an explicit violation. */
	static boolean submit(String scenario, AccountStore store, java.util.function.Consumer<Path> work) {
		if (store.submitIntelligenceWork(work)) { ACCEPTED.incrementAndGet(); return true; }
		REJECTED.incrementAndGet();
		VIOLATIONS.add(scenario + ": a worker submission was rejected");
		return false;
	}

	/** A submission that may meet a full queue: retried (counted) for a bounded time, then an explicit violation. */
	static boolean submitWithin(String scenario, AccountStore store, java.util.function.Consumer<Path> work) throws InterruptedException {
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(SUBMIT_RETRY_SECONDS);
		while (true) {
			if (store.submitIntelligenceWork(work)) { ACCEPTED.incrementAndGet(); return true; }
			if (System.nanoTime() > deadline) {
				REJECTED.incrementAndGet();
				VIOLATIONS.add(scenario + ": a worker submission was rejected for " + SUBMIT_RETRY_SECONDS + " s");
				return false;
			}
			RETRIED.incrementAndGet();
			Thread.sleep(1);
		}
	}

	/** A latch that did not open in time is an explicit violation, never a silent continue. */
	static boolean await(String scenario, CountDownLatch latch, long seconds, String what) throws InterruptedException {
		if (latch.await(seconds, TimeUnit.SECONDS)) return true;
		VIOLATIONS.add(scenario + ": " + what + " did not complete within " + seconds + " s");
		return false;
	}

	/** Flushes then closes; a flush that times out is an explicit violation. */
	static void settle(String scenario, AccountStore... stores) {
		for (AccountStore store : stores) {
			try { store.flush(); }
			catch (IllegalStateException timedOut) { VIOLATIONS.add(scenario + ": a store's queued work did not finish (" + timedOut.getCause() + ")"); }
		}
		for (AccountStore store : stores) store.close();
	}

	/**
	 * A child JVM whose output goes to a file (never a pipe that could block it or us). It passes only if it ends within
	 * its timeout, exits 0 and prints the DONE marker; otherwise it is killed if still running and a violation is
	 * recorded. A failed child can never silently pass.
	 */
	static final class Child {
		final String label;
		final Process process;
		final Path output;

		private Child(String label, Process process, Path output) { this.label = label; this.process = process; this.output = output; }

		static Child start(String label, String... args) throws IOException {
			Path output = Files.createTempFile("raccoon-stress-child-", ".log");
			List<String> command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
				"-cp", System.getProperty("java.class.path"), AccountPersistenceStress.class.getName()));
			command.addAll(List.of(args));
			Process p = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(output.toFile()).start();
			return new Child(label, p, output);
		}

		/** The child's lines when it ended normally; null (with a recorded violation) otherwise. */
		List<String> finish(long seconds) throws IOException, InterruptedException {
			try {
				if (!process.waitFor(seconds, TimeUnit.SECONDS)) {
					process.descendants().forEach(ProcessHandle::destroyForcibly);
					process.destroyForcibly();
					process.waitFor(10, TimeUnit.SECONDS);
					VIOLATIONS.add(label + " did not finish within " + seconds + " s and was killed");
					return null;
				}
				List<String> lines = Files.readAllLines(output, java.nio.charset.StandardCharsets.UTF_8);
				if (process.exitValue() != 0) {
					VIOLATIONS.add(label + " exited " + process.exitValue() + ": " + String.join(" | ", lines.subList(0, Math.min(3, lines.size()))));
					return null;
				}
				if (!lines.contains("DONE")) {
					VIOLATIONS.add(label + " exited 0 without its completion marker");
					return null;
				}
				return lines;
			} finally {
				Files.deleteIfExists(output);
			}
		}
	}

	// ------------------------------------------------------------------ self-test of the accounting

	private interface Case { void run() throws Exception; }

	/**
	 * Proves the harness cannot pass silently: a hung child is killed at its timeout and reported; a crashed child, a
	 * child that exits 0 without its marker and a rejected submission or timed-out latch are each reported; a healthy
	 * child passes. Each case runs under a watchdog, so a broken harness fails here instead of hanging the build.
	 */
	static int selfTest() throws Exception {
		List<String> problems = new ArrayList<>();
		java.util.function.BiConsumer<String, Case> watched = (name, body) -> {
			Throwable[] thrown = new Throwable[1];
			Thread t = new Thread(() -> { try { body.run(); } catch (Throwable e) { thrown[0] = e; } }, "self-test " + name);
			t.setDaemon(true);
			t.start();
			try { t.join(TimeUnit.SECONDS.toMillis(60)); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
			if (t.isAlive()) {
				ProcessHandle.current().descendants().forEach(ProcessHandle::destroyForcibly);
				problems.add(name + ": blocked for 60 s (the harness did not enforce its own timeout)");
			} else if (thrown[0] != null) problems.add(name + ": threw " + thrown[0]);
		};
		watched.accept("hung child", () -> {
			int before = VIOLATIONS.size();
			long t0 = System.nanoTime();
			Child c = Child.start("self-test hung child", "child-sleep");
			List<String> out = c.finish(3);
			long ms = (System.nanoTime() - t0) / 1_000_000;
			if (out != null || !newViolation(before, "did not finish within 3 s and was killed")) problems.add("hung child: not reported as timed out");
			if (c.process.isAlive()) problems.add("hung child: still running after its timeout");
			if (ms > 30_000) problems.add("hung child: took " + ms + " ms to be reported");
		});
		watched.accept("crashed child", () -> {
			int before = VIOLATIONS.size();
			if (Child.start("self-test crashed child", "child-exit", "3").finish(60) != null || !newViolation(before, "exited 3"))
				problems.add("crashed child: a non-zero exit passed");
		});
		watched.accept("silent child", () -> {
			int before = VIOLATIONS.size();
			if (Child.start("self-test silent child", "child-silent").finish(60) != null || !newViolation(before, "without its completion marker"))
				problems.add("silent child: exit 0 without the marker passed");
		});
		watched.accept("healthy child", () -> {
			int before = VIOLATIONS.size();
			List<String> out = Child.start("self-test healthy child", "child-ok").finish(60);
			if (out == null || VIOLATIONS.size() != before) problems.add("healthy child: reported as failed " + VIOLATIONS.subList(before, VIOLATIONS.size()));
		});
		watched.accept("rejected submission", () -> {
			int before = VIOLATIONS.size();
			AccountStore closed = new AccountStore(Files.createTempDirectory("raccoon-stress-selftest"), (event, detail) -> { });
			closed.close();
			if (submit("self-test", closed, path -> { }) || !newViolation(before, "submission was rejected"))
				problems.add("rejected submission: not accounted");
			before = VIOLATIONS.size();
			if (submitWithin("self-test", closed, path -> { }) || !newViolation(before, "rejected for"))
				problems.add("rejected submission with retry: not accounted");
		});
		watched.accept("latch timeout", () -> {
			int before = VIOLATIONS.size();
			if (await("self-test", new CountDownLatch(1), 1, "a latch that never opens") || !newViolation(before, "did not complete within 1 s"))
				problems.add("latch timeout: not reported");
		});
		for (String problem : problems) System.out.println("SELF-TEST FAIL " + problem);
		System.out.println("AccountPersistenceStress self-test: " + (6 - problems.stream().map(x -> x.split(":")[0]).distinct().count()) + " of 6 cases passed");
		return problems.isEmpty() ? 0 : 1;
	}

	private static boolean newViolation(int before, String text) {
		synchronized (VIOLATIONS) { return VIOLATIONS.subList(before, VIOLATIONS.size()).stream().anyMatch(v -> v.contains(text)); }
	}

	// ------------------------------------------------------------------ helpers

	static AccountHistory history(String account, long time, int questPoints, Object... extra) throws IOException {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (DataOutputStream out = new DataOutputStream(bytes)) {
			out.writeInt(0x52414931);
			out.writeUTF(account);
			out.writeInt(1 + extra.length / 2);
			row(out, Source.QUESTS, QP, time, questPoints);
			for (int i = 0; i + 1 < extra.length; i += 2) row(out, Source.QUESTS, (String) extra[i], time, (Integer) extra[i + 1]);
		}
		return AccountHistory.decode(bytes.toByteArray(), account);
	}

	private static void row(DataOutputStream out, Source source, String key, long time, int value) throws IOException {
		out.writeUTF(source.name());
		out.writeUTF(key);
		out.writeLong(time);
		out.writeInt(0);
		out.writeUTF("stress provenance");
		out.writeByte(2);
		out.writeInt(value);
	}

	private static final Map<String, Long> HASHES = new ConcurrentHashMap<>();

	/** An account key whose authenticated hash is remembered, so its history can be restored as a new login would. */
	static String account(long hash) {
		String key = LiveObservation.accountKey(hash);
		HASHES.put(key, hash);
		return key;
	}

	static Evidence<?> restored(AccountHistory history, String key) {
		long hash = HASHES.get(history.account());
		AccountObservationLedger ledger = new AccountObservationLedger(AccountScope.of(history.account(), 9), hash);
		if (!history.restore(ledger, hash)) throw new AssertionError("history restore refused");
		return ledger.rows(Source.QUESTS).get(key);
	}

	private static void failed(String scenario, String operation, Throwable t) {
		String key = scenario + " " + operation + " " + t.getClass().getSimpleName();
		FAILURES.computeIfAbsent(key, k -> new AtomicInteger()).incrementAndGet();
		if (SAMPLES.size() < 25) SAMPLES.add(key + ": " + t.getMessage() + (t.getCause() == null ? "" : " / cause " + t.getCause()));
	}

	/** One read-merge-write as the CI test and the worker do it. */
	private static void readMergeWrite(String scenario, Path dir, AccountHistory h) {
		OPERATIONS.incrementAndGet();
		try { AccountHistory.read(dir, h.account()).map(saved -> saved.mergeNewer(h)).orElse(h).write(dir); }
		catch (IOException | RuntimeException e) { failed(scenario, "write", e); }
	}

	// ------------------------------------------------------------------ S1

	static void s1ExactCiScenario(Path dir, int repetitions) throws Exception {
		Files.createDirectories(dir);
		for (int r = 0; r < repetitions; r++) {
			String account = account(20 + r);
			AccountHistory hx = history(account, 100, 173);
			AccountHistory hy = history(account, 200, 0, "stress-y", 7);
			AccountStore sx = new AccountStore(dir, (event, detail) -> { }), sy = new AccountStore(dir, (event, detail) -> { });
			CountDownLatch go = new CountDownLatch(1);
			for (int round = 0; round < 8; round++) {
				for (Object[] job : new Object[][] {{sx, hx}, {sy, hy}}) {
					AccountHistory h = (AccountHistory) job[1];
					submit("S1", (AccountStore) job[0], path -> {
						try { await("S1", go, LATCH_SECONDS, "the start signal"); }
						catch (InterruptedException e) { Thread.currentThread().interrupt(); VIOLATIONS.add("S1: a worker was interrupted"); }
						readMergeWrite("S1", path, h);
					});
				}
			}
			go.countDown();
			settle("S1", sx, sy);
			AccountHistory union = AccountHistory.read(dir, account).orElseThrow();
			if (restored(union, QP) == null || restored(union, "stress-y") == null) VIOLATIONS.add("S1 repetition " + r + ": union lost an update");
		}
	}

	// ------------------------------------------------------------------ S2

	static void s2TwoClientProcesses(Path dir, int cycles) throws Exception {
		Files.createDirectories(dir);
		String account = account(4242);
		List<Child> clients = new ArrayList<>();
		for (int id = 1; id <= 2; id++)
			clients.add(Child.start("S2 client " + id, "client", dir.toString(), account, Integer.toString(id), Integer.toString(cycles)));
		for (Child c : clients) {
			List<String> out = c.finish(300);
			if (out == null) continue;
			for (String line : out) {
				if (line.startsWith("FAIL ")) {
					String[] f = line.substring(5).split("\t", 3);
					FAILURES.computeIfAbsent("S2 " + f[0], k -> new AtomicInteger()).addAndGet(Integer.parseInt(f[1]));
					if (SAMPLES.size() < 25 && f.length > 2) SAMPLES.add("S2 " + f[0] + ": " + f[2]);
				} else if (line.startsWith("OPS ")) OPERATIONS.addAndGet(Long.parseLong(line.substring(4).trim()));
			}
		}
		AccountHistory union = AccountHistory.read(dir, account).orElseThrow();
		for (int id = 1; id <= 2; id++)
			if (restored(union, "client-" + id) == null) VIOLATIONS.add("S2: client " + id + "'s rows lost from the shared file");
	}

	/** S2 child: one client's checkpoints, each a newer observation of its own row plus the shared quest points. */
	static int client(Path dir, String account, int id, int cycles) throws IOException {
		Map<String, AtomicInteger> counts = new TreeMap<>();
		Map<String, String> sample = new TreeMap<>();
		long ops = 0;
		for (int c = 1; c <= cycles; c++) {
			AccountHistory h = history(account, c * 10L + id, c, "client-" + id, c);
			ops++;
			try { AccountHistory.read(dir, account).map(saved -> saved.mergeNewer(h)).orElse(h).write(dir); }
			catch (IOException | RuntimeException e) {
				String key = "write " + e.getClass().getSimpleName();
				counts.computeIfAbsent(key, k -> new AtomicInteger()).incrementAndGet();
				sample.putIfAbsent(key, String.valueOf(e.getMessage()));
			}
		}
		System.out.println("OPS " + ops);
		for (Map.Entry<String, AtomicInteger> e : counts.entrySet()) System.out.println("FAIL " + e.getKey() + "\t" + e.getValue() + "\t" + sample.get(e.getKey()));
		System.out.println("DONE");
		return 0;
	}

	// ------------------------------------------------------------------ S3

	static void s3ProlongedPlayWithReader(Path dir, int checkpoints) throws Exception {
		Files.createDirectories(dir);
		String account = account(7);
		AccountStore writer = new AccountStore(dir, (event, detail) -> { }), reader = new AccountStore(dir, (event, detail) -> { });
		AtomicInteger written = new AtomicInteger();
		CountDownLatch done = new CountDownLatch(1);
		Thread readerLoop = new Thread(() -> {
			while (done.getCount() > 0) {
				CountDownLatch one = new CountDownLatch(1);
				boolean ok;
				try { ok = submitWithin("S3 reader", reader, path -> {
					OPERATIONS.incrementAndGet();
					try {
						java.util.Optional<AccountHistory> h = AccountHistory.read(path, account);
						if (h.isPresent() && restored(h.get(), QP) == null) VIOLATIONS.add("S3 reader saw a history without the routine row");
					} catch (IOException | RuntimeException e) { failed("S3", "read", e); }
					finally { one.countDown(); }
				}); } catch (InterruptedException e) { return; }
				if (!ok) return;
				try { if (!await("S3", one, LATCH_SECONDS, "a reader's read")) return; } catch (InterruptedException e) { return; }
			}
		});
		readerLoop.start();
		for (int c = 1; c <= checkpoints; c++) {
			AccountHistory h = history(account, c, c);
			CountDownLatch one = new CountDownLatch(1);
			if (!submitWithin("S3 writer", writer, path -> { readMergeWrite("S3", path, h); written.incrementAndGet(); one.countDown(); })) break;
			if (!await("S3", one, LATCH_SECONDS, "a checkpoint write")) break;
		}
		done.countDown();
		readerLoop.join(TimeUnit.SECONDS.toMillis(LATCH_SECONDS));
		if (readerLoop.isAlive()) { VIOLATIONS.add("S3: the reader did not stop within " + LATCH_SECONDS + " s"); readerLoop.interrupt(); }
		settle("S3", writer, reader);
		Evidence<?> last = restored(AccountHistory.read(dir, account).orElseThrow(), QP);
		if (last == null || !Integer.valueOf(checkpoints).equals(last.value())) VIOLATIONS.add("S3: the last checkpoint is not the saved value (" + (last == null ? null : last.value()) + ")");
	}

	// ------------------------------------------------------------------ S4

	static void s4AccountSwitching(Path dir, int switches) throws Exception {
		Files.createDirectories(dir);
		String[] accounts = {account(101), account(102), account(103)};
		AccountStore sx = new AccountStore(dir, (event, detail) -> { }), sy = new AccountStore(dir, (event, detail) -> { });
		for (int s = 1; s <= switches; s++) {
			String account = accounts[s % accounts.length];
			AccountHistory hx = history(account, s * 2L, s, "store-x", s), hy = history(account, s * 2L + 1, s, "store-y", s);
			CountDownLatch both = new CountDownLatch(2);
			boolean a = submitWithin("S4", sx, path -> { readMergeWrite("S4", path, hx); both.countDown(); });
			boolean b = submitWithin("S4", sy, path -> { readMergeWrite("S4", path, hy); both.countDown(); });
			if (!a || !b || !await("S4", both, LATCH_SECONDS, "an account switch's writes")) break;
		}
		settle("S4", sx, sy);
		for (String account : accounts) {
			AccountHistory h = AccountHistory.read(dir, account).orElseThrow();
			if (!account.equals(h.account())) VIOLATIONS.add("S4: another account's file was read");
			if (restored(h, "store-x") == null || restored(h, "store-y") == null) VIOLATIONS.add("S4: an account lost one store's rows");
		}
	}

	// ------------------------------------------------------------------ S6

	static void s6ExactTestSequenceWithDeletes(Path dir, int repetitions) throws Exception {
		Files.createDirectories(dir);
		String account = account(20);
		Path file = AccountHistory.file(dir, account);
		for (int r = 0; r < repetitions; r++) {
			AccountHistory h1 = history(account, 100, 173), h2 = history(account, 100, 150);
			AccountHistory hx = history(account, 100, 173), hy = history(account, 200, 0, "stress-y", 7);
			step("S6 round-trip write", () -> h1.mergeNewer(h2).write(dir));
			step("S6 round-trip read", () -> AccountHistory.read(dir, account).orElseThrow());
			step("S6 delete", () -> Files.deleteIfExists(file));
			step("S6 stale-read replace", () -> {
				java.util.Optional<AccountHistory> stale = AccountHistory.read(dir, account);
				hy.write(dir);
				return stale.map(saved -> saved.mergeNewer(hx)).orElse(hx).write(dir);
			});
			step("S6 delete", () -> Files.deleteIfExists(file));
			AccountStore sx = new AccountStore(dir, (event, detail) -> { }), sy = new AccountStore(dir, (event, detail) -> { });
			CountDownLatch go = new CountDownLatch(1);
			for (int round = 0; round < 8; round++) {
				for (Object[] job : new Object[][] {{sx, hx}, {sy, hy}}) {
					AccountHistory h = (AccountHistory) job[1];
					submit("S6", (AccountStore) job[0], path -> {
						try { await("S6", go, LATCH_SECONDS, "the start signal"); }
						catch (InterruptedException e) { Thread.currentThread().interrupt(); VIOLATIONS.add("S6: a worker was interrupted"); }
						readMergeWrite("S6 concurrent", path, h);
					});
				}
			}
			go.countDown();
			settle("S6", sx, sy);
			step("S6 union read", () -> {
				AccountHistory union = AccountHistory.read(dir, account).orElseThrow();
				if (restored(union, QP) == null || restored(union, "stress-y") == null) VIOLATIONS.add("S6 repetition: union lost an update");
				return union;
			});
			step("S6 delete", () -> Files.deleteIfExists(file));
		}
	}

	static void s7FreshJvmsAndDirectories(int launches) throws Exception {
		for (int i = 0; i < launches; i++) {
			List<String> out = Child.start("S7 launch " + i, "once").finish(120);
			if (out == null) continue;
			for (String line : out) {
				if (line.startsWith("FAIL ")) {
					String[] f = line.substring(5).split("\t", 3);
					FAILURES.computeIfAbsent("S7(" + f[0] + ")", k -> new AtomicInteger()).addAndGet(Integer.parseInt(f[1]));
					if (SAMPLES.size() < 25 && f.length > 2) SAMPLES.add("S7 launch " + i + ": " + f[2]);
				} else if (line.startsWith("OPS ")) OPERATIONS.addAndGet(Long.parseLong(line.substring(4).trim()));
				else if (line.startsWith("VIOLATION ")) VIOLATIONS.add("S7 launch " + i + ": " + line.substring(10));
			}
		}
	}

	private interface Step { Object run() throws Exception; }

	private static void step(String what, Step step) {
		OPERATIONS.incrementAndGet();
		String[] parts = what.split(" ", 2);
		try { step.run(); } catch (Exception e) { failed(parts[0], parts[1], e); }
	}

	// ------------------------------------------------------------------ S5

	static void s5InterruptedWriteRecovery(Path dir) throws Exception {
		Files.createDirectories(dir);
		String account = account(55);
		Path file = AccountHistory.file(dir, account);
		history(account, 1, 1).write(dir);
		// A crash mid-write leaves a temporary file and the lock file behind.
		Files.write(dir.resolve("raccoon-intelligence-123.tmp"), new byte[] {1, 2, 3});
		Files.write(file.resolveSibling(file.getFileName() + ".lock"), new byte[0]);
		OPERATIONS.incrementAndGet();
		try {
			history(account, 2, 2).write(dir);
			Evidence<?> row = restored(AccountHistory.read(dir, account).orElseThrow(), QP);
			if (row == null || !Integer.valueOf(2).equals(row.value())) VIOLATIONS.add("S5: write after leftovers did not save");
		} catch (IOException | RuntimeException e) { failed("S5", "write after leftovers", e); }
		// A damaged file is an explicit failure and is never replaced.
		byte[] damaged = {0x52, 0x41, 0x49, 0x31, 0, 7, 'b', 'r', 'o', 'k', 'e', 'n', '!'};
		Files.write(file, damaged);
		boolean refused = false;
		try { history(account, 3, 3).write(dir); } catch (IOException expected) { refused = true; }
		if (!refused) VIOLATIONS.add("S5: a damaged file was replaced");
		if (!java.util.Arrays.equals(damaged, Files.readAllBytes(file))) VIOLATIONS.add("S5: a damaged file was changed");
	}
}
