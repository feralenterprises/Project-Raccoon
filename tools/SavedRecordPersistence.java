package com.feralenterprises.raccoon.playtest.r02.host;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountSkills;
import com.feralenterprises.raccoon.playtest.r02.intelligence.AccountHistory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * TPT-FINAL-QUAL-002: account persistence and isolation replayed on the owner's real saved record.
 *
 * <pre>java ... SavedRecordPersistence ACCOUNTS_DIR [live-xxxxxxxxxxxx]</pre>
 *
 * Works only on a private temporary copy; the owner's folder is never written. Drives the production
 * {@link AccountStore} and {@link AccountHistory} exactly as the client does and checks:
 * an unchanged reading writes nothing; a newer bank/XP reading persists across a restart without losing any other saved
 * fact; a transient lower-XP reading never overwrites the record; a second account in the same store (A, B, A) shares
 * no facts and leaves A byte-for-byte intact; the saved intelligence history decodes for its own account only, is
 * refused for another, and an identical re-merge is a no-op. Prints counts and verdicts only, never item lists.
 */
public final class SavedRecordPersistence {
	private static int failures, checks;

	public static void main(String[] args) throws Exception {
		try { run(args); } catch (Throwable t) { t.printStackTrace(); System.exit(1); }
		System.exit(0);
	}

	private static void run(String[] args) throws Exception {
		if (args.length < 1 || args.length > 2) throw new IllegalArgumentException("Usage: SavedRecordPersistence ACCOUNTS_DIR [live-xxxxxxxxxxxx]");
		Path source = Paths.get(args[0]).toAbsolutePath();
		String key = args.length == 2 ? args[1] : onlyAccount(source);
		if (!key.matches("live-[0-9a-f]{12}")) throw new IllegalArgumentException("Not a live account key");
		Path work = Files.createTempDirectory("tpt-persistence");
		for (String name : new String[] {key + ".properties", key + ".intelligence-v1"})
			if (Files.isRegularFile(source.resolve(name))) Files.copy(source.resolve(name), work.resolve(name));
		Path record = work.resolve(key + ".properties");
		byte[] original = Files.readAllBytes(record);
		List<String> events = new ArrayList<>();

		// 1. Load and an unchanged reading.
		AccountStore store = new AccountStore(work, (e, d) -> { synchronized (events) { events.add(e + ": " + d); } });
		AccountStore.Saved s0 = load(store, key);
		check(s0 != null && s0 != AccountStore.Saved.EMPTY, "saved record loads");
		check(s0.bank != null && !s0.bank.isEmpty() && s0.skillsComplete(), "saved record holds a bank and a complete skill set");
		Instant later = latest(s0).plusSeconds(3600);
		store.update(key, same(key, s0, latest(s0).plusSeconds(60)).build());
		store.update(key, same(key, s0, later.minusSeconds(3000)).build());
		store.flush();
		AccountStore.Saved refreshed = store.cached(key);
		// Each fact's time is refreshed at most once per AccountStore.REFRESH; facts themselves must not change.
		check(store.writes() <= 2 && refreshed.levels.equals(s0.levels) && refreshed.xp.equals(s0.xp) && Objects.equals(refreshed.bank, s0.bank)
			&& Objects.equals(refreshed.bankAt, s0.bankAt) && Objects.equals(refreshed.worn, s0.worn) && Objects.equals(refreshed.inventory, s0.inventory)
			&& refreshed.items.keySet().equals(s0.items.keySet()),
			"unchanged readings change no saved fact (" + store.writes() + " time-refresh writes, bank capture time kept)");

		// 2. A transient lower-XP reading is held, never saved.
		String skill = s0.xp.keySet().iterator().next();
		LiveObservation.Builder lower = same(key, s0, later.minusSeconds(1800));
		lower.skill(skill, s0.levels.get(skill), Math.max(0, s0.xp.get(skill) - 1));
		store.update(key, lower.build());
		store.flush();
		check(Objects.equals(store.cached(key).xp, s0.xp), "one lower-XP reading does not overwrite saved skills");

		// 3. Newer bank and XP persist; every other saved fact is preserved.
		int bankItem = s0.bank.keySet().iterator().next();
		Map<Integer, Long> bank = new LinkedHashMap<>(s0.bank);
		bank.merge(bankItem, 1L, Long::sum);
		LiveObservation.Builder newer = same(key, s0, later);
		newer.skill(skill, s0.levels.get(skill), s0.xp.get(skill) + 10);
		newer.bank(bank, later);
		store.update(key, newer.build());

		// 4. Account B in the same store, then A again.
		String other = "live-" + String.format("%012x", (Long.parseUnsignedLong(key.substring(5), 16) + 1) & 0xffffffffffffL);
		AccountStore.Saved b0 = load(store, other);
		check(b0 == AccountStore.Saved.EMPTY, "a never-seen account starts empty, not with A's record");
		LiveObservation.Builder bObs = LiveObservation.builder(other, later);
		for (String sk : AccountSkills.ALL) bObs.skill(sk, 1, 0);
		bObs.bank(Map.of(995, 7L), later).equipment(Map.of()).inventory(Map.of());
		store.update(other, bObs.build());
		store.close();

		AccountStore restart = new AccountStore(work, (e, d) -> { });
		AccountStore.Saved a1 = load(restart, key), b1 = load(restart, other);
		restart.close();
		check(a1.bank.equals(bank), "newer bank persists across restart");
		check(a1.xp.get(skill) == s0.xp.get(skill) + 10, "newer XP persists across restart");
		Map<String, Long> otherXp = new HashMap<>(a1.xp); otherXp.remove(skill);
		Map<String, Long> expectXp = new HashMap<>(s0.xp); expectXp.remove(skill);
		check(otherXp.equals(expectXp) && a1.levels.equals(s0.levels), "all other skills preserved");
		check(Objects.equals(a1.worn, s0.worn) && Objects.equals(a1.inventory, s0.inventory), "worn and inventory preserved");
		check(a1.items.keySet().containsAll(s0.items.keySet()), "item descriptions preserved (" + s0.items.size() + ")");
		check(b1.bank != null && b1.bank.equals(Map.of(995, 7L)) && !b1.bank.keySet().equals(a1.bank.keySet()), "account B keeps only its own bank");
		check(Files.isRegularFile(work.resolve(other + ".properties")) && !new String(Files.readAllBytes(record)).contains(other),
			"B is stored in its own file and A's file never names B");

		// 5. A/B/A on the untouched original: A comes back identical.
		Path abaDir = Files.createTempDirectory("tpt-aba");
		Files.write(abaDir.resolve(key + ".properties"), original);
		AccountStore aba = new AccountStore(abaDir, (e, d) -> { });
		AccountStore.Saved first = load(aba, key);
		load(aba, other);
		AccountStore.Saved again = load(aba, key);
		aba.close();
		check(first == again && java.util.Arrays.equals(original, Files.readAllBytes(abaDir.resolve(key + ".properties"))),
			"A, B, A without new readings leaves A's record byte-for-byte unchanged");

		// 6. Intelligence history: own account only, idempotent re-merge.
		Path history = work.resolve(key + ".intelligence-v1");
		if (Files.isRegularFile(history)) {
			Optional<AccountHistory> h = AccountHistory.read(work, key);
			check(h.isPresent(), "saved intelligence history decodes for its own account");
			boolean refused;
			try { AccountHistory.fromStorage(Files.readAllBytes(history), other); refused = false; }
			catch (java.io.IOException | RuntimeException expected) { refused = true; }
			check(refused, "the history file is refused for another account");
			byte[] before = Files.readAllBytes(history);
			boolean wrote = h.get().write(work);
			check(!wrote && java.util.Arrays.equals(before, Files.readAllBytes(history)), "re-merging the same history writes nothing");
		} else System.out.println("SKIP  no saved intelligence history for this account");

		check(java.util.Arrays.equals(original, Files.readAllBytes(source.resolve(key + ".properties"))), "the owner's own record was not touched");
		try (Stream<Path> s = Files.walk(work)) { s.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete()); }
		try (Stream<Path> s = Files.walk(abaDir)) { s.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete()); }
		System.out.println("Saved-record persistence: " + (checks - failures) + "/" + checks + " checks passed");
		if (failures > 0) throw new AssertionError(failures + " persistence check(s) failed");
	}

	private static LiveObservation.Builder same(String key, AccountStore.Saved s, Instant at) {
		LiveObservation.Builder b = LiveObservation.builder(key, at);
		for (String sk : AccountSkills.ALL) b.skill(sk, s.levels.getOrDefault(sk, 0), s.xp.getOrDefault(sk, 0L));
		if (s.worn != null) b.equipment(s.worn);
		if (s.inventory != null) b.inventory(s.inventory);
		return b;
	}

	private static Instant latest(AccountStore.Saved s) {
		Instant t = Instant.EPOCH;
		for (Instant i : new Instant[] {s.skillsAt, s.wornAt, s.inventoryAt, s.bankAt}) if (i != null && i.isAfter(t)) t = i;
		return t;
	}

	private static AccountStore.Saved load(AccountStore store, String key) throws InterruptedException {
		if (store.cached(key) != null) return store.cached(key); // already loaded this run: request() is then a no-op
		CountDownLatch done = new CountDownLatch(1);
		store.request(key, done::countDown);
		if (!done.await(60, TimeUnit.SECONDS)) throw new IllegalStateException("record did not load");
		return store.cached(key);
	}

	private static void check(boolean ok, String what) {
		checks++;
		if (!ok) failures++;
		System.out.println((ok ? "PASS  " : "FAIL  ") + what);
	}

	static String onlyAccount(Path dir) throws Exception {
		try (Stream<Path> s = Files.list(dir)) {
			List<String> keys = s.map(p -> p.getFileName().toString()).filter(n -> n.matches("live-[0-9a-f]{12}\\.properties"))
				.map(n -> n.substring(0, n.length() - ".properties".length())).sorted().collect(Collectors.toList());
			if (keys.size() != 1) throw new IllegalArgumentException(keys.size() + " saved accounts found; name one live-xxxxxxxxxxxx key");
			return keys.get(0);
		}
	}
}
