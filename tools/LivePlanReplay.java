package com.feralenterprises.raccoon.playtest.r02.panel.outfit;

import com.feralenterprises.raccoon.playtest.r02.combat.BurrowCombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.host.AccountStore;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.host.LiveSnapshots;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.shared.WildernessSafety;
import gg.feral.burrow.core.WildernessBestInBankPolicy;
import gg.feral.burrow.core.WildernessDeathRisk;
import gg.feral.burrow.gearlab.TptOptimizerBridge;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.swing.SwingUtilities;

/**
 * Saved-record live-account plan replay (TPT-WINDOWS-FINAL-001 step 8), read-only:
 *
 * <pre>java ... LivePlanReplay %USERPROFILE%\.runelite\plugin-data\trash-panda-tracker\accounts [live-xxxxxxxxxxxx]</pre>
 *
 * Copies the account's saved record (levels, worn, inventory, bank) and saved Best in Bank objectives to a temporary
 * folder, loads them with the plugin's own readers (the owner's files are never opened for writing), and plans every catalogue encounter: each supported method under its saved
 * objective, plus DPS and Defensive on the first method (the TPT-LIVE-001 rule that produced 305 plans). A plan fails
 * when an OWNED cell needs more of an item than the saved worn, inventory and bank hold. Output names encounters,
 * methods and verdicts only: no item list, quantity, account name or file content.
 */
public final class LivePlanReplay {
	public static void main(String[] args) throws Exception {
		if (args.length < 1 || args.length > 2) throw new IllegalArgumentException("Usage: LivePlanReplay ACCOUNTS_DIR [live-xxxxxxxxxxxx]");
		Path dir = Paths.get(args[0]).toAbsolutePath();
		String key = args.length == 2 ? args[1] : onlyAccount(dir);
		if (!key.matches("live-[0-9a-f]{12}")) throw new IllegalArgumentException("Not a live account key");

		// Work on a private temporary copy: nothing the replay does can change the owner's saved files.
		Path work = Files.createTempDirectory("tpt-live-replay");
		String number = Long.toHexString(Long.parseUnsignedLong(key.substring(5), 16));
		for (String name : List.of(key + ".properties", "best_in_bank_objectives_" + number + ".txt",
				"custom_loadouts_" + number + ".txt", "wilderness_risk_" + number + ".txt"))
			if (Files.isRegularFile(dir.resolve(name))) Files.copy(dir.resolve(name), work.resolve(name));
		AccountStore store = new AccountStore(new ReadOnlyFiles(work), (event, detail) -> { });
		CountDownLatch loaded = new CountDownLatch(1);
		store.request(key, loaded::countDown);
		if (!loaded.await(60, TimeUnit.SECONDS)) throw new IllegalStateException("Saved record did not load");
		AccountStore.Saved saved = store.cached(key);
		store.close();
		if (saved == null || saved.bank == null || !saved.skillsComplete())
			throw new IllegalStateException("Saved record lacks a complete bank or skill set; open the bank once in game first");

		AccountScope scope = AccountScope.of(key, 1);
		Instant at = saved.bankAt != null ? saved.bankAt : Instant.now();
		FixtureSnapshot snapshot = LiveSnapshots.build(LiveObservation.builder(key, at).membersWorld(true).build(), saved, scope, 1, 1);
		// World type is session-only (never saved); the audit-period plans were made on a members world.
		Map<Integer, Long> stock = new HashMap<>(saved.bank);
		if (saved.worn != null) saved.worn.forEach((id, n) -> stock.merge(id, n, Long::sum));
		if (saved.inventory != null) saved.inventory.forEach((id, n) -> stock.merge(id, n, Long::sum));

		TptOptimizerBridge.useGson(new com.google.gson.Gson());
		CombatCatalog catalog = CombatCatalog.bundled();
		BurrowCombatAdvisor advisor = new BurrowCombatAdvisor((event, detail) -> { }, work);
		CountDownLatch objectives = new CountDownLatch(1);
		SwingUtilities.invokeAndWait(() -> advisor.loadObjectives(snapshot, objectives::countDown));
		objectives.await(30, TimeUnit.SECONDS);

		int plans = 0, failed = 0, timeouts = 0, unavailable = 0, encounters = 0;
		long ownedCells = 0;
		Map<String, Integer> statuses = new TreeMap<>();
		try {
			for (var entry : catalog.encounters()) {
				if (WildernessSafety.boss(snapshot, entry.key, entry.category).wilderness())
					WildernessBestInBankPolicy.enable(WildernessDeathRisk.standardRules());
				else WildernessBestInBankPolicy.disable();
				List<List<String>> methods = new ArrayList<>();
				for (String style : List.of("melee", "ranged", "magic")) if (advisor.supports(entry.name, style)) methods.add(List.of(style));
				for (var hybrid : advisor.switchStyleCombinations(entry.name)) if (!methods.contains(hybrid)) methods.add(hybrid);
				if (methods.isEmpty()) continue;
				encounters++;
				CompletableFuture<CombatAdvisor.Mode> savedMode = new CompletableFuture<>();
				SwingUtilities.invokeAndWait(() -> savedMode.complete(advisor.objective(key, entry.name)));
				CombatAdvisor.Mode objective = savedMode.get() == null ? CombatAdvisor.Mode.BALANCED : savedMode.get();
				for (int m = 0; m < methods.size(); m++) {
					Set<CombatAdvisor.Mode> modes = new LinkedHashSet<>(List.of(objective));
					if (m == 0) { modes.add(CombatAdvisor.Mode.DPS); modes.add(CombatAdvisor.Mode.DEFENSIVE); }
					for (CombatAdvisor.Mode mode : modes) {
						plans++;
						List<String> method = methods.get(m);
						CompletableFuture<CombatAdvisor.Plan> done = new CompletableFuture<>();
						SwingUtilities.invokeAndWait(() -> advisor.bestInBank(snapshot, entry.name, method, mode, done::complete));
						String label = entry.key + "|" + String.join("+", method) + "|" + mode;
						try {
							CombatAdvisor.Plan plan = done.get(30, TimeUnit.SECONDS);
							if (plan == null) { unavailable++; System.out.println("PLAN|" + label + "|UNAVAILABLE"); continue; }
							Map<Integer, Long> owned = new HashMap<>();
							Stream.concat(plan.gear.stream(), plan.inventory.stream())
								.filter(cell -> cell.kind == CombatAdvisor.Cell.Kind.OWNED)
								.forEach(cell -> owned.merge(cell.itemId, (long) Math.max(1, cell.quantity), Long::sum));
							ownedCells += owned.size();
							long overdraw = owned.entrySet().stream().filter(e -> e.getValue() > stock.getOrDefault(e.getKey(), 0L)).count();
							if (overdraw > 0) failed++;
							statuses.merge(String.valueOf(plan.status), 1, Integer::sum);
							System.out.println("PLAN|" + label + "|" + plan.status + "|" + (overdraw == 0 ? "PASS" : "FAIL owned-stock gaps=" + overdraw));
						} catch (TimeoutException slow) {
							timeouts++;
							System.out.println("PLAN|" + label + "|TIMEOUT");
						}
					}
				}
			}
		} finally {
			WildernessBestInBankPolicy.disable();
			SwingUtilities.invokeAndWait(advisor::close);
		}
		System.out.println("Live plans " + plans + " across " + encounters + " encounters (TPT-LIVE-001 audit: 305); statuses " + statuses
			+ "; owned item cells checked " + ownedCells + "; owned-stock failures " + failed + "; unavailable " + unavailable + "; timeouts " + timeouts);
		if (failed > 0 || timeouts > 0 || ownedCells == 0) throw new AssertionError("Live plan replay failed");
		System.out.println("PASS live plan replay: no plan recommends more of an owned item than the saved record holds");
	}

	static String onlyAccount(Path dir) throws Exception {
		try (Stream<Path> s = Files.list(dir)) {
			List<String> keys = s.map(p -> p.getFileName().toString()).filter(n -> n.matches("live-[0-9a-f]{12}\\.properties"))
				.map(n -> n.substring(0, n.length() - ".properties".length())).sorted().collect(Collectors.toList());
			if (keys.size() != 1) throw new IllegalArgumentException(keys.size() + " saved accounts found; name one live-xxxxxxxxxxxx key");
			return keys.get(0);
		}
	}

	/** The record files, read-only: the replay never changes the owner's saved data. */
	static final class ReadOnlyFiles implements AccountStore.RecordFiles {
		private final Path dir;
		ReadOnlyFiles(Path dir) { this.dir = dir; }
		@Override public java.io.Reader open(String name) throws java.io.IOException {
			Path f = dir.resolve(name);
			return Files.isRegularFile(f) ? Files.newBufferedReader(f, java.nio.charset.StandardCharsets.UTF_8) : null;
		}
		@Override public void replace(String name, java.util.Properties p) { throw new UnsupportedOperationException("read-only replay"); }
	}

}
