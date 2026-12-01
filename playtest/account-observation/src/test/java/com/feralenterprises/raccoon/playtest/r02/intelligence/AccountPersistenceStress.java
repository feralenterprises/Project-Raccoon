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
		if (args.length > 0 && args[0].equals("once")) {
			// S7 child: the exact sequence once, in a fresh JVM and a brand-new directory, as the CI test runs it.
			Path fresh = Files.createTempDirectory("raccoon-persistence-integrity");
			s6ExactTestSequenceWithDeletes(fresh, 1);
			System.out.println("OPS " + OPERATIONS.get());
			for (Map.Entry<String, AtomicInteger> e : new TreeMap<>(FAILURES).entrySet()) System.out.println("FAIL " + e.getKey() + "\t" + e.getValue() + "\t" + (SAMPLES.isEmpty() ? "" : SAMPLES.get(0)));
			for (String v : VIOLATIONS) System.out.println("VIOLATION " + v);
			System.exit(0);
			return;
		}
		if (args.length > 0 && args[0].equals("client")) { System.exit(client(Path.of(args[1]), args[2], Integer.parseInt(args[3]), Integer.parseInt(args[4]))); return; }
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
					((AccountStore) job[0]).submitIntelligenceWork(path -> {
						try { go.await(10, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
						readMergeWrite("S1", path, h);
					});
				}
			}
			go.countDown();
			sx.flush(); sy.flush(); sx.close(); sy.close();
			AccountHistory union = AccountHistory.read(dir, account).orElseThrow();
			if (restored(union, QP) == null || restored(union, "stress-y") == null) VIOLATIONS.add("S1 repetition " + r + ": union lost an update");
		}
	}

	// ------------------------------------------------------------------ S2

	static void s2TwoClientProcesses(Path dir, int cycles) throws Exception {
		Files.createDirectories(dir);
		String account = account(4242);
		String javaExe = Path.of(System.getProperty("java.home"), "bin", "java").toString();
		List<Process> clients = new ArrayList<>();
		for (int id = 1; id <= 2; id++)
			clients.add(new ProcessBuilder(javaExe, "-cp", System.getProperty("java.class.path"), AccountPersistenceStress.class.getName(),
				"client", dir.toString(), account, Integer.toString(id), Integer.toString(cycles)).redirectErrorStream(true).start());
		for (Process p : clients) {
			String out = new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
			if (!p.waitFor(300, TimeUnit.SECONDS)) { p.destroyForcibly(); VIOLATIONS.add("S2 client did not finish"); }
			for (String line : out.split("\\R")) {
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
				boolean ok = reader.submitIntelligenceWork(path -> {
					OPERATIONS.incrementAndGet();
					try {
						java.util.Optional<AccountHistory> h = AccountHistory.read(path, account);
						if (h.isPresent() && restored(h.get(), QP) == null) VIOLATIONS.add("S3 reader saw a history without the routine row");
					} catch (IOException | RuntimeException e) { failed("S3", "read", e); }
					finally { one.countDown(); }
				});
				try { if (ok) one.await(5, TimeUnit.SECONDS); else Thread.sleep(1); } catch (InterruptedException e) { return; }
			}
		});
		readerLoop.start();
		for (int c = 1; c <= checkpoints; c++) {
			AccountHistory h = history(account, c, c);
			CountDownLatch one = new CountDownLatch(1);
			while (!writer.submitIntelligenceWork(path -> { readMergeWrite("S3", path, h); written.incrementAndGet(); one.countDown(); })) Thread.sleep(1);
			one.await(10, TimeUnit.SECONDS);
		}
		done.countDown();
		readerLoop.join(10_000);
		writer.flush(); reader.flush(); writer.close(); reader.close();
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
			while (!sx.submitIntelligenceWork(path -> { readMergeWrite("S4", path, hx); both.countDown(); })) Thread.sleep(1);
			while (!sy.submitIntelligenceWork(path -> { readMergeWrite("S4", path, hy); both.countDown(); })) Thread.sleep(1);
			both.await(10, TimeUnit.SECONDS);
		}
		sx.flush(); sy.flush(); sx.close(); sy.close();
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
					((AccountStore) job[0]).submitIntelligenceWork(path -> {
						try { go.await(10, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
						readMergeWrite("S6 concurrent", path, h);
					});
				}
			}
			go.countDown();
			sx.flush(); sy.flush(); sx.close(); sy.close();
			step("S6 union read", () -> {
				AccountHistory union = AccountHistory.read(dir, account).orElseThrow();
				if (restored(union, QP) == null || restored(union, "stress-y") == null) VIOLATIONS.add("S6 repetition: union lost an update");
				return union;
			});
			step("S6 delete", () -> Files.deleteIfExists(file));
		}
	}

	static void s7FreshJvmsAndDirectories(int launches) throws Exception {
		String javaExe = Path.of(System.getProperty("java.home"), "bin", "java").toString();
		for (int i = 0; i < launches; i++) {
			Process p = new ProcessBuilder(javaExe, "-cp", System.getProperty("java.class.path"), AccountPersistenceStress.class.getName(), "once")
				.redirectErrorStream(true).start();
			String out = new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
			if (!p.waitFor(120, TimeUnit.SECONDS)) { p.destroyForcibly(); VIOLATIONS.add("S7 launch " + i + " did not finish"); continue; }
			if (p.exitValue() != 0) { VIOLATIONS.add("S7 launch " + i + " exited " + p.exitValue() + ": " + out.lines().limit(3).collect(java.util.stream.Collectors.joining(" | "))); continue; }
			for (String line : out.split("\\R")) {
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
