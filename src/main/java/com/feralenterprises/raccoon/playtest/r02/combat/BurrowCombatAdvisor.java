package com.feralenterprises.raccoon.playtest.r02.combat;

import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem;
import com.feralenterprises.raccoon.playtest.r02.host.AccountStore;
import com.feralenterprises.raccoon.playtest.r02.shared.BankShelf;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.shared.DropOdds;
import com.feralenterprises.raccoon.playtest.r02.shared.WildernessSafety;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import gg.feral.burrow.bib.BossTaskMatrix;
import gg.feral.burrow.bib.SlayerTask;
import gg.feral.burrow.core.AccountContext;
import gg.feral.burrow.core.BankEvidence;
import gg.feral.burrow.core.NeverRisk;
import gg.feral.burrow.core.BestBankPlanner;
import gg.feral.burrow.core.BestBankPreloader;
import gg.feral.burrow.core.BossRegistry;
import gg.feral.burrow.core.CustomLoadout;
import gg.feral.burrow.core.CustomLoadoutStore;
import gg.feral.burrow.core.ItemFacts;
import gg.feral.burrow.core.OwnedGearStats;
import gg.feral.burrow.core.PrePotPlanner;
import gg.feral.burrow.core.PrePotRoutine;
import gg.feral.burrow.core.TieredOutfitterCatalog;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.BooleanSupplier;
import javax.swing.SwingUtilities;

/**
 * PLAY: Best in Bank for R02's Outfitter, computed by Burrow's own engine (Feral Gear Lab through
 * {@link BestBankPlanner}, prepared on {@link BestBankPreloader}'s single low-priority worker; never the EDT, never a
 * RuneLite API). The evidence is the snapshot's own: the gated bank (a live stable read, or the account record's saved
 * bank as Burrow's read-only HISTORICAL_ARCHIVE), worn items and inventory (unknown when not observed), verified real
 * levels and RuneLite item names. Verified quest states are derived from the same snapshot; stale or missing requirements remain unknown (VERIFY), never met. Wilderness bosses follow Burrow's policy: Best in Bank off, guide only. A result is delivered only while it
 * still describes the same account and evidence.
 */
public final class BurrowCombatAdvisor implements CombatAdvisor {
	private final BiConsumer<String, String> record;
	private final BestBankPreloader preloader = new BestBankPreloader(BestBankPreloader.knownProfiles());
	private final ItemFacts facts = ItemFacts.catalogDerived();
	private com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope evidenceScope;
	private Object evidenceKey;
	private long wildernessRevision = -1;
	private long evidenceGeneration = -1;
	private BankEvidence evidence;
	private AccountContext context;
	/** Custom setups: Burrow's store over one file per opaque account key, read and written on one IO thread. */
	private final Path loadoutDir;
	private final LoadoutFiles files;
	private final CustomLoadoutStore loadouts;
	private final ExecutorService io;
	/** Host stop: set once; every delivery checks it on the EDT, and requests after it are ignored. */
	private volatile boolean closed;

	public BurrowCombatAdvisor(BiConsumer<String, String> record) { this(record, null); }

	public BurrowCombatAdvisor(BiConsumer<String, String> record, Path loadoutDir) {
		this(record, loadoutDir, null, new java.util.HashMap<>(), new java.util.HashMap<>());
	}

	@Override public CombatAdvisor bountyPlanner() {
		// Separate worker and evidence generation so a background scan cannot cancel a live Outfitter request.
		// Preferences are still loaded once by the host advisor. Both read switch limits on the EDT.
		return new BurrowCombatAdvisor(record, null, null, limits, supplyExclusions);
	}

	public interface LoadoutFiles {
		/** Client-thread capture. Null on unavailable evidence. Result delivered on EDT. */
		void capture(String account, String encounter, String style, Consumer<Loadout> done);
		java.util.function.BooleanSupplier binding(String account);
		void compareAndReplace(String name, String expected, String value, java.util.function.BooleanSupplier valid) throws IOException;
		String read(String name) throws IOException;
		void replace(String name, String value) throws IOException;
	}

	public static BurrowCombatAdvisor usingFiles(BiConsumer<String, String> record, LoadoutFiles files) {
		return new BurrowCombatAdvisor(record, null, Objects.requireNonNull(files), new java.util.HashMap<>(), new java.util.HashMap<>());
	}

	private BurrowCombatAdvisor(BiConsumer<String, String> record, Path loadoutDir, LoadoutFiles files,
			Map<String, Map<String, Integer>> limits, Map<String, java.util.Set<String>> supplyExclusions) {
		this.limits = limits;
		this.supplyExclusions = supplyExclusions;
		this.record = Objects.requireNonNull(record);
		this.loadoutDir = loadoutDir;
		this.files = files;
		preloader.pauseForOutfitter(true); // compute on demand only: no background sweep over every boss
		loadouts = new CustomLoadoutStore(this::readFile, this::writeFile);
		io = loadoutDir == null && files == null ? null : Executors.newSingleThreadExecutor(r -> {
			Thread t = new Thread(r, "Raccoon-R02-Loadouts");
			t.setDaemon(true);
			return t;
		});
	}

	// ------------------------------------------------------------------ custom setups

	@Override public void close() {
		if (closed) return;
		closed = true;
		preloader.close(); // Burrow's own close: retracts its plans and shuts its worker down (no wait)
		if (io != null) io.shutdownNow();
		evidenceKey = null;
		evidenceScope = null;
		record.accept("combat", "planner closed");
	}

	/** Test access: both workers have been told to stop. */
	boolean workersStopped() { return closed && (io == null || io.isShutdown()); }

	@Override public boolean storesLoadouts() { return io != null && !closed; }

	@Override public void loadouts(FixtureSnapshot s, Consumer<Loadouts> ready) {
		run(s, ready, account -> view(s.scope().account(), loadouts.read(account), false, ""));
	}

	@Override public void captureLoadout(FixtureSnapshot s, String encounter, String style, Consumer<Loadout> done) {
		if (closed || files == null || !s.scope().live()) { done.accept(null); return; }
		files.capture(s.scope().account(), encounter, style, done);
	}

	@Override public void saveLoadout(FixtureSnapshot s, Loadout l, Consumer<Loadouts> done) {
		editLoadout(s, null, Edit.SAVE, null, l, null, () -> true, done);
	}

	@Override public void deleteLoadout(FixtureSnapshot s, String id, Consumer<Loadouts> done) {
		loadouts(s, result -> result.all.stream().filter(l -> l.id.equals(id)).findFirst().ifPresent(l ->
			editLoadout(s, result, Edit.DELETE, l, null, null, () -> true, done)));
	}

	@Override public void editLoadout(FixtureSnapshot s, Loadouts expected, Edit edit, Loadout target, Loadout input,
			String newName, BooleanSupplier selected, Consumer<Loadouts> done) {
		String key = s.scope().account();
		BooleanSupplier bound = files == null ? () -> true : files.binding(key);
		BooleanSupplier valid = () -> !closed && bound.getAsBoolean() && selected.getAsBoolean();
		run(s, done, account -> {
			String raw = readFile(CustomLoadoutStore.key(account));
			// Pin the transaction's initial read. The existing store also verifies its write by reading back.
			CustomLoadoutStore store = new CustomLoadoutStore(this::readFile, (k, value) -> {
				if (!valid.getAsBoolean()) throw new IllegalStateException("Setup selection retired");
				if (files == null) writeFile(k, value);
				else try { files.compareAndReplace(filename(k), raw, value, valid); }
				catch (IOException ex) { throw new java.io.UncheckedIOException(ex); }
			});
			CustomLoadoutStore.Snapshot current = store.read(account);
			if (!valid.getAsBoolean() || !current.readable() || expected != null &&
					(!key.equals(expected.account) || !current.equals(expected.revision)))
				return view(key, current, false, "Setup or account changed. Review and retry.");
			CustomLoadout prior = target == null ? null : current.find(target.id).orElse(null);
			if (edit != Edit.SAVE && (prior == null || prior.activityPreset() || !target.encounter.equals(prior.boss())
					|| !target.style.equals(prior.method())))
				return view(key, current, false, "Saved setup changed. Review and retry.");
			CustomLoadoutStore.Outcome result;
			if (edit == Edit.RENAME) result = store.rename(account, target.id, newName);
			else if (edit == Edit.DELETE) result = store.delete(account, target.id);
			else if (input == null || input.isEmpty()) return view(key, current, false, "Nothing to save.");
			else if (edit == Edit.OVERWRITE) {
				if (!target.encounter.equals(input.encounter) || !target.style.equals(input.style))
					return view(key, current, false, "Destination changed. Capture again.");
				result = store.overwrite(account, prior, slots(input.gear), slots(input.inventory), prior.runePouch());
			} else {
				String name = null;
				for (int n = 1; name == null || taken(current, name); n++) {
					String suffix = " " + n;
					String prefix = input.encounter + " · " + capital(input.style);
					name = prefix.substring(0, Math.min(prefix.length(), CustomLoadout.MAX_NAME_LENGTH - suffix.length())).trim() + suffix;
				}
				String id;
				do { id = Long.toString(System.currentTimeMillis(), 36) + Integer.toString(ThreadLocalRandom.current().nextInt(36 * 36 * 36), 36); }
				while (current.find(id).isPresent());
				result = store.save(account, new CustomLoadout(id, name, input.encounter, input.style,
					System.currentTimeMillis(), slots(input.gear), slots(input.inventory)));
			}
			return view(key, result.snapshot(), result.saved(), result.message());
		});
	}

	private void run(FixtureSnapshot s, Consumer<Loadouts> ready, java.util.function.LongFunction<Loadouts> work) {
		if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("EDT only");
		if (closed || io == null || s == null || !s.scope().live()) return;
		String key = s.scope().account();
		long account = accountNumber(key);
		try { io.execute(() -> {
			Loadouts result;
			try { result = work.apply(account); }
			catch (RuntimeException e) {
				record.accept("combat", "custom setups unavailable (" + e.getClass().getSimpleName() + ")");
				result = new Loadouts(key, false, false, "Saved setups could not be read or written.", java.util.Collections.emptyList());
			}
			Loadouts r = result;
			SwingUtilities.invokeLater(() -> { if (!closed) ready.accept(r); });
		}); } catch (java.util.concurrent.RejectedExecutionException stopped) { /* closed meanwhile */ }
	}

	/** The opaque account key ("live-" + hex) as Burrow's account number; never -1 (Burrow's "no account"). */
	static long accountNumber(String key) {
		String hex = key.startsWith("live-") ? key.substring(5) : "";
		long n;
		if (!hex.isEmpty() && hex.length() <= 16 && hex.matches("[0-9a-f]+")) n = Long.parseUnsignedLong(hex, 16);
		else {
			n = 0xcbf29ce484222325L; // FNV-1a
			for (byte b : key.getBytes(StandardCharsets.UTF_8)) { n ^= b & 0xff; n *= 0x100000001b3L; }
		}
		return n == -1L ? -2L : n;
	}

	private static String filename(String storeKey) {
		// BIB-003: objectives are stored per account (one line per boss); the retired account-wide mode file is never opened.
		if (!storeKey.matches("(custom_loadouts|best_in_bank_objectives|wilderness_risk)_[0-9a-f]{1,16}")) throw new IllegalArgumentException("store key");
		return storeKey + ".txt";
	}

	private String readFile(String storeKey) {
		try {
			String name = filename(storeKey);
			if (files != null) return files.read(name);
			Path file = loadoutDir.resolve(name);
			return Files.exists(file) ? new String(Files.readAllBytes(file), StandardCharsets.UTF_8) : null;
		} catch (IOException e) { throw new java.io.UncheckedIOException(e); }
	}

	private void writeFile(String storeKey, String value) {
		try {
			String name = filename(storeKey);
			if (files != null) {
				files.replace(name, value);
				return;
			}
			Path file = loadoutDir.resolve(name);
			Files.createDirectories(loadoutDir);
			Path tmp = Files.createTempFile(loadoutDir, storeKey, ".tmp");
			Files.write(tmp, value.getBytes(StandardCharsets.UTF_8));
			try { Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
			catch (AtomicMoveNotSupportedException e) { Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING); }
		} catch (IOException e) { throw new java.io.UncheckedIOException(e); }
	}

	private static List<CustomLoadout.Slot> slots(List<Cell> cells) {
		List<CustomLoadout.Slot> out = new ArrayList<>(cells.size());
		for (Cell c : cells) out.add(c.kind == Cell.Kind.OWNED ? new CustomLoadout.Slot(c.itemId, c.quantity, c.bankItemId, c.name) : null);
		return out;
	}

	private static Loadouts view(String account, CustomLoadoutStore.Snapshot snap, boolean changed, String message) {
		List<Loadout> out = new ArrayList<>();
		for (CustomLoadout c : snap.loadouts()) {
			if (c.activityPreset() || c.boss() == null || c.method() == null) continue;
			out.add(new Loadout(c.id(), c.name(), c.boss(), c.method(), cells(c.equipment()), cells(c.inventory())));
		}
		return new Loadouts(account, snap.readable(), changed, message, out, snap);
	}

	private static List<Cell> cells(List<CustomLoadout.Slot> slots) {
		List<Cell> out = new ArrayList<>(slots.size());
		for (CustomLoadout.Slot s : slots)
			out.add(s == null ? new Cell(Cell.Kind.EMPTY, 0, 0, 0, "", "") : new Cell(Cell.Kind.OWNED, s.itemId(), s.quantity(), s.itemId(), s.name(), "", Cell.Warning.NONE, s.bankItemId()));
		return out;
	}

	private static boolean taken(CustomLoadoutStore.Snapshot current, String name) {
		for (CustomLoadout o : current.loadouts()) if (o.name().equalsIgnoreCase(name)) return true;
		return false;
	}

	private static String capital(String s) { return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1); }
	private static String clip(String s) { return s.length() <= CustomLoadout.MAX_NAME_LENGTH ? s : s.substring(0, CustomLoadout.MAX_NAME_LENGTH).trim(); }

	// ------------------------------------------------------------------ Best in Bank

	@Override
	public boolean supports(String encounter, String style) { return method(encounter, style) != null; }

	@Override public DropOdds dropOdds() { return BurrowDropOdds::byKills; }

	/**
	 * BIB-001.2: why the engine refuses this style at this boss (its own immunity and reach rules, against the phase
	 * target it plans for), or null. Wilderness and unregistered bosses keep their existing Off/guide-only handling.
	 */
	static String notViable(String encounter, String style) {
		if (encounter == null || style == null || method(encounter, style) != null || !BossRegistry.bestBankAllowed(encounter)) return null;
		gg.feral.burrow.core.CombatStyle cs;
		try { cs = gg.feral.burrow.core.CombatStyle.valueOf(style.toUpperCase(Locale.ROOT)); } catch (IllegalArgumentException e) { return null; }
		String reason = gg.feral.burrow.core.EngineStyleMethods.unavailableReason(encounter, cs);
		if (reason == null || !reason.contains("immune to")) return null;
		String target = gg.feral.burrow.core.FeralGearLabBestBank.target(encounter, gg.feral.burrow.gearlab.data.CombatClass.valueOf(cs.name()));
		return target == null || target.equalsIgnoreCase(encounter) ? reason : reason + " (planned against " + target + ")";
	}

	// ------------------------------------------------------------------ objectives (BIB-003: per account and boss)

	/**
	 * Read objectives per opaque account key, then per boss (EDT only). An absent account = not yet read; an absent boss =
	 * Balanced (the owner's default for every new boss). Never shared between accounts or bosses. There is no
	 * account-wide objective: the BIB-001 per-account file ({@code best_in_bank_mode_*}) is not read, so it can never act
	 * as a global override (migration of those values is an owner decision; see the BIB-003 decision package).
	 */
	private final Map<String, Map<String, Mode>> objectives = new java.util.HashMap<>();
	private final Map<String, java.util.Set<String>> supplyExclusions;
	/** BIB-003.2: switch limits per account, then per boss (EDT only); absent = no limit. Read and saved with objectives. */
	private final Map<String, Map<String, Integer>> limits;
	private final java.util.Set<String> objectiveReads = new java.util.HashSet<>();

	@Override public boolean storesSettings() { return io != null && !closed; }

	@Override public Mode objective(String account, String encounter) {
		if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("EDT only");
		if (io == null) return Mode.BALANCED;
		Map<String, Mode> mine = objectives.get(account);
		return mine == null ? null : mine.getOrDefault(encounter, Mode.BALANCED);
	}

	@Override public void loadObjectives(FixtureSnapshot s, Runnable loaded) {
		if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("EDT only");
		if (closed || io == null || s == null || !s.scope().live()) return;
		String key = s.scope().account();
		if (objectives.containsKey(key) || !objectiveReads.add(key)) return;
		String store = objectiveStore(key);
		try { io.execute(() -> {
			Map<String, Mode> read;
			Map<String, Integer> readLimits;
			java.util.Set<String> excluded;
			try {
				String text = readFile(store);
				read = parseObjectives(text);
				readLimits = parseSwitchLimits(text);
				excluded = parseExcludedSupplies(text);
			}
			catch (RuntimeException e) {
				record.accept("combat", "Best in Bank objectives unreadable (" + e.getClass().getSimpleName() + "); Balanced, no switch limit");
				read = new java.util.HashMap<>(); readLimits = new java.util.HashMap<>(); excluded = java.util.Set.of();
			}
			Map<String, Mode> m = read;
			Map<String, Integer> l = readLimits;
			java.util.Set<String> savedExclusions = excluded;
			SwingUtilities.invokeLater(() -> {
				objectiveReads.remove(key);
				if (closed) return;
				Map<String, Mode> mine = objectives.computeIfAbsent(key, k -> new java.util.HashMap<>());
				m.forEach(mine::putIfAbsent); // a choice made while reading wins
				Map<String, Integer> myLimits = limits.computeIfAbsent(key, k -> new java.util.HashMap<>());
				l.forEach(myLimits::putIfAbsent);
				supplyExclusions.putIfAbsent(key, savedExclusions);
				loaded.run();
			});
		}); } catch (java.util.concurrent.RejectedExecutionException stopped) { objectiveReads.remove(key); }
	}

	@Override public void setObjective(FixtureSnapshot s, String encounter, Mode mode, Runnable done) {
		if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("EDT only");
		if (closed || io == null || s == null || !s.scope().live() || encounter == null || encounter.isEmpty() || mode == null) return;
		String key = s.scope().account(), store = objectiveStore(key);
		objectives.computeIfAbsent(key, k -> new java.util.HashMap<>()).put(encounter, mode);
		record.accept("combat", "Best in Bank objective: " + mode.label);
		save(key, store, done);
	}

	@Override public java.util.Set<String> excludedSupplies(String account) {
		return account == null ? java.util.Set.of() : supplyExclusions.getOrDefault(account, java.util.Set.of());
	}

	@Override public void excludeSupply(FixtureSnapshot snapshot, String family, boolean exclude, Runnable changed) {
		if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("EDT only");
		if (!storesSettings() || !snapshot.scope().live() || objective(snapshot.scope().account(), "") == null
				|| !gg.feral.burrow.inventory.SupplyCatalog.family(family).filter(gg.feral.burrow.inventory.SupplyCatalog::canExclude).isPresent()) return;
		String key = snapshot.scope().account();
		java.util.Set<String> items = new java.util.TreeSet<>(excludedSupplies(key));
		if (!(exclude ? items.add(family) : items.remove(family))) return;
		supplyExclusions.put(key, java.util.Set.copyOf(items));
		changed.run();
		save(key, objectiveStore(key), () -> { });
	}

	static java.util.Set<String> parseExcludedSupplies(String saved) {
		if (saved == null) return java.util.Set.of();
		java.util.Set<String> out = new java.util.TreeSet<>();
		for (String line : saved.split("\n")) {
			if (!line.startsWith("@exclude\t")) continue;
			String key = line.substring("@exclude\t".length());
			if (gg.feral.burrow.inventory.SupplyCatalog.family(key).filter(gg.feral.burrow.inventory.SupplyCatalog::canExclude).isPresent())
				out.add(key);
		}
		return java.util.Set.copyOf(out);
	}

	static boolean excluded(int id, java.util.Set<String> families) {
		return gg.feral.burrow.inventory.SupplyCatalog.family(id).filter(gg.feral.burrow.inventory.SupplyCatalog::canExclude)
			.map(family -> families.contains(family.key())).orElse(false);
	}

	// ------------------------------------------------------------------ WILD-001: Never Risk and GP-loss budget

	/** Per opaque account key (EDT only): Never Risk item IDs and the GP-loss budget. Absent = not yet read. */
	private final Map<String, java.util.Set<Integer>> neverRisk = new java.util.HashMap<>();
	private final Map<String, Long> riskBudgets = new java.util.HashMap<>();
	private final java.util.Set<String> wildernessReads = new java.util.HashSet<>();

	@Override public java.util.Set<Integer> neverRisk(String account) {
		if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("EDT only");
		if (io == null) return java.util.Set.of();
		java.util.Set<Integer> mine = neverRisk.get(account);
		return mine == null ? null : java.util.Collections.unmodifiableSet(new java.util.TreeSet<>(mine));
	}

	@Override public Long riskBudget(String account) {
		if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("EDT only");
		return riskBudgets.get(account);
	}

	@Override public void loadWilderness(FixtureSnapshot s, Runnable loaded) {
		if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("EDT only");
		if (closed || io == null || s == null || !s.scope().live()) return;
		String key = s.scope().account();
		if (neverRisk.containsKey(key) || !wildernessReads.add(key)) return;
		String store = wildernessStore(key);
		try { io.execute(() -> {
			java.util.Set<Integer> items;
			Long budget;
			boolean unreadable = false;
			try { String text = readFile(store); items = parseNeverRisk(text); budget = parseRiskBudget(text); }
			catch (RuntimeException e) { items = new java.util.TreeSet<>(); budget = null; unreadable = true; }
			java.util.Set<Integer> i = items;
			Long b = budget;
			boolean bad = unreadable;
			SwingUtilities.invokeLater(() -> {
				wildernessReads.remove(key);
				if (closed) return;
				if (bad) {
					// Unreadable saved Never Risk items are not "none": nothing is known to be excluded, so every setup
					// reads as unknown until the player saves the list again (see wildernessCheck).
					record.accept("combat", "Wilderness settings unreadable; Never Risk unknown");
					neverRiskUnreadable.add(key);
				}
				neverRisk.putIfAbsent(key, new java.util.TreeSet<>(i));
				if (b != null) riskBudgets.putIfAbsent(key, b);
				loaded.run();
			});
		}); } catch (java.util.concurrent.RejectedExecutionException stopped) { wildernessReads.remove(key); }
	}
	private final java.util.Set<String> neverRiskUnreadable = new java.util.HashSet<>();

	@Override public void setNeverRisk(FixtureSnapshot s, java.util.Set<Integer> items, Runnable done) {
		if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("EDT only");
		if (closed || io == null || s == null || !s.scope().live() || items == null) return;
		String key = s.scope().account();
		java.util.Set<Integer> clean = new java.util.TreeSet<>();
		for (Integer id : items) if (id != null && id > 0) clean.add(id);
		neverRisk.put(key, clean);
		neverRiskUnreadable.remove(key);
		record.accept("combat", "Never Risk items: " + clean.size());
		saveWilderness(key, done);
	}

	@Override public void setRiskBudget(FixtureSnapshot s, Long budget, Runnable done) {
		if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("EDT only");
		if (closed || io == null || s == null || !s.scope().live() || (budget != null && budget < 0)) return;
		String key = s.scope().account();
		if (budget == null) riskBudgets.remove(key); else riskBudgets.put(key, budget);
		record.accept("combat", "Wilderness GP-loss budget " + (budget == null ? "cleared" : "set"));
		saveWilderness(key, done);
	}

	private void saveWilderness(String key, Runnable done) {
		String text = formatWilderness(neverRisk.getOrDefault(key, java.util.Set.of()), riskBudgets.get(key));
		String store = wildernessStore(key);
		try { io.execute(() -> {
			try { writeFile(store, text); }
			catch (RuntimeException e) { record.accept("combat", "Wilderness settings not saved (" + e.getClass().getSimpleName() + ")"); }
			SwingUtilities.invokeLater(() -> { if (!closed) done.run(); });
		}); } catch (java.util.concurrent.RejectedExecutionException stopped) { /* closed meanwhile */ }
	}

	/** Lines {@code never<TAB>itemId} and {@code budget<TAB>gp}; anything else is ignored. */
	static java.util.Set<Integer> parseNeverRisk(String saved) {
		java.util.Set<Integer> out = new java.util.TreeSet<>();
		if (saved == null) return out;
		for (String line : saved.split("\n")) {
			String[] f = line.split("\t", -1);
			if (f.length != 2 || !f[0].equals("never")) continue;
			try { int id = Integer.parseInt(f[1].trim()); if (id > 0) out.add(id); }
			catch (NumberFormatException e) { throw new IllegalArgumentException("Never Risk line"); } // never silently dropped
		}
		return out;
	}

	static Long parseRiskBudget(String saved) {
		if (saved == null) return null;
		for (String line : saved.split("\n")) {
			String[] f = line.split("\t", -1);
			if (f.length == 2 && f[0].equals("budget")) {
				try { long gp = Long.parseLong(f[1].trim()); return gp >= 0 ? gp : null; }
				catch (NumberFormatException e) { return null; }
			}
		}
		return null;
	}

	static String formatWilderness(java.util.Set<Integer> items, Long budget) {
		StringBuilder out = new StringBuilder();
		for (int id : new java.util.TreeSet<>(items)) out.append("never\t").append(id).append('\n');
		if (budget != null) out.append("budget\t").append(budget).append('\n');
		return out.toString();
	}

	private static String wildernessStore(String account) { return "wilderness_risk_" + Long.toHexString(accountNumber(account)); }

	/** WILD-001: the account's Never Risk exclusion for planning and checks; null while unknown (not read or unreadable). */
	NeverRisk neverRiskOf(String account) {
		java.util.Set<Integer> mine = neverRisk.get(account);
		return mine == null || neverRiskUnreadable.contains(account) ? null : NeverRisk.of(mine);
	}

	/** WILD-001: planning input for a Wilderness plan: the account's Never Risk items removed from every container. */
	static BankEvidence wildernessPlanningEvidence(BankEvidence evidence, NeverRisk never) {
		if (never == null) throw new IllegalStateException("Never Risk unknown: no Wilderness plan");
		return never.exclude(evidence);
	}

	@Override public com.feralenterprises.raccoon.playtest.r02.shared.WildernessCheck wildernessCheck(FixtureSnapshot s, List<Cell> gear, List<Cell> inventory) {
		if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("EDT only");
		if (s == null || !s.scope().live() || gear == null || inventory == null) return null;
		String account = s.scope().account();
		if (!neverRisk.containsKey(account)) return null;
		return WildernessChecks.check(s, gear, inventory, neverRiskOf(account), riskBudgets.get(account));
	}

	/** BIB-003.3: the donor's standalone shelf (gg.feral.burrow.core.PrePotShelf); pure, any thread. */
	@Override public BankShelf prePotShelf(Map<Integer, ? extends Number> bank) {
		return prePotShelf(bank, null);
	}

	@Override public BankShelf prePotShelf(Map<Integer, ? extends Number> bank, BankShelf previous) {
		if (bank == null) return null;
		var prepared = gg.feral.burrow.core.PrePotShelf.prepareWithRows(bank, previous == null ? List.of() : previous.allocatedRows);
		if (prepared.empty() && previous == null) return null;
		List<BankShelf.Heading> headings = new ArrayList<>();
		for (var section : prepared.sections) {
			int headingRow = section.firstItemPosition / gg.feral.burrow.core.PrePotShelf.COLUMNS - 1;
			headings.add(new BankShelf.Heading(section.label, headingRow));
		}
		return new BankShelf(prepared.ids(), headings, prepared.rows);
	}

	@Override public boolean switchesStyles(String encounter, String style) {
		String method = method(encounter, style);
		var roster = method == null ? null : gg.feral.burrow.core.HybridRosters.find(encounter, method);
		return roster != null && roster.stages().size() > 1;
	}

	@Override public int switchLimit(String account, String encounter) {
		if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("EDT only");
		Map<String, Integer> mine = limits.get(account);
		return mine == null ? 0 : mine.getOrDefault(encounter, 0);
	}

	@Override public void setSwitchLimit(FixtureSnapshot s, String encounter, int limit, Runnable done) {
		if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("EDT only");
		if (closed || io == null || s == null || !s.scope().live() || encounter == null || encounter.isEmpty() || limit < 0) return;
		String key = s.scope().account();
		Map<String, Integer> mine = limits.computeIfAbsent(key, k -> new java.util.HashMap<>());
		if (limit == 0) mine.remove(encounter); else mine.put(encounter, limit);
		record.accept("combat", "Best in Bank switch limit: " + (limit == 0 ? "none" : Integer.toString(limit)));
		save(key, objectiveStore(key), done);
	}

	/** Writes this account's objectives and switch limits (one line per boss) on the IO worker. */
	private void save(String key, String store, Runnable done) {
		StringBuilder document = new StringBuilder(formatObjectives(objectives.getOrDefault(key, Map.of()), limits.getOrDefault(key, Map.of())));
		for (String family : new java.util.TreeSet<>(excludedSupplies(key))) document.append("@exclude\t").append(family).append('\n');
		String text = document.toString();
		try { io.execute(() -> {
			try { writeFile(store, text); }
			catch (RuntimeException e) { record.accept("combat", "Best in Bank objective not saved (" + e.getClass().getSimpleName() + ")"); }
			SwingUtilities.invokeLater(() -> { if (!closed) done.run(); });
		}); } catch (java.util.concurrent.RejectedExecutionException stopped) { /* closed meanwhile */ }
	}

	/**
	 * One line per boss: {@code encounter<TAB>OBJECTIVE[<TAB>SWITCH_LIMIT]}. Unknown lines and values are ignored (that
	 * boss is Balanced with no switch limit).
	 */
	static Map<String, Mode> parseObjectives(String saved) {
		Map<String, Mode> out = new java.util.HashMap<>();
		if (saved == null) return out;
		for (String line : saved.split("\n")) {
			String[] f = line.split("\t", -1);
			if (f.length < 2 || f[0].trim().isEmpty()) continue;
			try { out.put(f[0].trim(), Mode.valueOf(f[1].trim())); }
			catch (IllegalArgumentException unknown) { /* that boss stays Balanced */ }
		}
		return out;
	}

	static Map<String, Integer> parseSwitchLimits(String saved) {
		Map<String, Integer> out = new java.util.HashMap<>();
		if (saved == null) return out;
		for (String line : saved.split("\n")) {
			String[] f = line.split("\t", -1);
			if (f.length < 3 || f[0].trim().isEmpty()) continue;
			try { int n = Integer.parseInt(f[2].trim()); if (n > 0 && n <= 20) out.put(f[0].trim(), n); }
			catch (NumberFormatException unknown) { /* no limit */ }
		}
		return out;
	}

	static String formatObjectives(Map<String, Mode> objectives) { return formatObjectives(objectives, Map.of()); }

	static String formatObjectives(Map<String, Mode> objectives, Map<String, Integer> switchLimits) {
		java.util.TreeSet<String> bosses = new java.util.TreeSet<>(objectives.keySet());
		bosses.addAll(switchLimits.keySet());
		StringBuilder out = new StringBuilder();
		for (String boss : bosses) {
			if (boss.indexOf('\n') >= 0 || boss.indexOf('\t') >= 0) continue;
			out.append(boss).append('\t').append(objectives.getOrDefault(boss, Mode.BALANCED).name());
			Integer n = switchLimits.get(boss);
			if (n != null && n > 0) out.append('\t').append(n);
			out.append('\n');
		}
		return out.toString();
	}

	private static String objectiveStore(String account) { return "best_in_bank_objectives_" + Long.toHexString(accountNumber(account)); }

	static OwnedGearStats.Focus focus(Mode mode) {
		return mode == Mode.DPS ? OwnedGearStats.Focus.DPS : mode == Mode.DEFENSIVE ? OwnedGearStats.Focus.DEFENSIVE : OwnedGearStats.Focus.BALANCED;
	}

	@Override
	public void bestInBank(FixtureSnapshot s, String encounter, String style, Consumer<Plan> ready) {
		if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("EDT only");
		Mode m = s == null ? null : objective(s.scope().account(), encounter);
		bestInBank(s, encounter, style, m == null ? Mode.BALANCED : m, ready);
	}

	@Override
	public void bestInBank(FixtureSnapshot s, String encounter, String style, Mode mode, Consumer<Plan> ready) {
		planMethod(s, encounter, style, method(encounter, style), mode, ready);
	}

	@Override public List<List<String>> switchStyleCombinations(String encounter) {
		return hybridMethods(encounter).stream().map(BurrowCombatAdvisor::rosterStyles).distinct().collect(java.util.stream.Collectors.toList());
	}

	@Override public void bestInBank(FixtureSnapshot s, String encounter, List<String> styles, Mode mode, Consumer<Plan> ready) {
		if (styles.size() == 1) {
			bestInBank(s, encounter, styles.get(0), mode, ready);
			return;
		}
		String method = hybridMethod(encounter, styles);
		if (method != null) planMethod(s, encounter, styles.get(0), method, mode, ready);
	}

	static String hybridMethod(String encounter, List<String> styles) {
		if (styles.size() < 2 || new java.util.HashSet<>(styles).size() != styles.size()) return null;
		String fallback = null;
		for (gg.feral.burrow.core.HybridRosters.Roster roster : hybridMethods(encounter)) {
			List<String> required = rosterStyles(roster);
			if (required.size() != styles.size() || !required.containsAll(styles)) continue;
			if (required.get(0).equals(styles.get(0))) return roster.method();
			if (fallback == null) fallback = roster.method();
		}
		return fallback;
	}

	private static List<gg.feral.burrow.core.HybridRosters.Roster> hybridMethods(String encounter) {
		return gg.feral.burrow.core.HybridRosters.all().stream()
			.filter(roster -> roster.boss().equals(encounter) && TieredOutfitterCatalog.find(encounter, roster.method(), Tier.RECOMMENDED) != null)
			.filter(roster -> roster.stages().stream().map(gg.feral.burrow.core.HybridRosters.Stage::style).distinct().count() > 1)
			.collect(java.util.stream.Collectors.toList());
	}

	private static List<String> rosterStyles(gg.feral.burrow.core.HybridRosters.Roster roster) {
		return roster.stages().stream().map(stage -> stage.style().name().toLowerCase(Locale.ROOT)).distinct()
			.collect(java.util.stream.Collectors.toList());
	}

	private void planMethod(FixtureSnapshot s, String encounter, String style, String method, Mode mode, Consumer<Plan> ready) {
		if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("EDT only");
		if (mode == null) mode = Mode.BALANCED;
		if (closed || s == null || !s.scope().live()) return;
		if (method == null) {
			String reason = notViable(encounter, style);
			if (reason != null) ready.accept(notViablePlan(encounter, style, reason));
			return;
		}
		// The donor switch is process-wide. Raccoon requires account-scoped evidence before lifting this gate.
		String category = BossRegistry.find(encounter).map(entry -> {
			switch (entry.risk()) {
				case NORMAL: return "Regular";
				case WILDERNESS: return "Wilderness";
				case WILDERNESS_ACCESS: return "Wilderness access";
				default: throw new AssertionError(entry.risk());
			}
		}).orElse(null);
		if (WildernessSafety.boss(s, encounter, category).ownedPlanning != WildernessSafety.OwnedPlanning.STANDARD_RULES) {
			ready.accept(convert(BestBankPlanner.wildernessBlocked(encounter, method, Tier.RECOMMENDED), Collections.emptyMap()));
			return;
		}
		// Solis review of #30: live eligibility never assumes membership for any boss. Until the world is observed
		// (normally the first live reading), there is no plan, only insufficient evidence.
		if (worldAccess(s) == gg.feral.burrow.pathfinder.SuggestionEngine.WorldAccess.UNKNOWN) {
			ready.accept(worldUnknown(convert(BestBankPlanner.unknown(encounter, method, Tier.RECOMMENDED), Collections.emptyMap())));
			return;
		}
		long generation = observe(s);
		com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope account = s.scope();
		Map<Integer, String> names = names(s);
		if (generation < 0) {
			ready.accept(convert(BestBankPlanner.unknown(encounter, method, Tier.RECOMMENDED), names));
			return;
		}
		if (BossRegistry.wilderness(encounter)) {
			long revision = gg.feral.burrow.core.WildernessBestInBankPolicy.revision();
			if (revision != wildernessRevision) {
				preloader.invalidatePlans();
				wildernessRevision = revision;
			}
		}
		BankEvidence ev = evidence;
		AccountContext ctx = context;
		OwnedGearStats.Focus focus = focus(mode);
		preloader.setFocus(focus); // a change re-plans the same evidence (new generation)
		// BIB-003.2: this boss's switch limit is a search input; a change re-plans (assumptions are part of the generation).
		int limit = switchLimit(account.account(), encounter);
		preloader.setAssumptions(preloader.assumptions().withSwitchLimit(encounter, limit));
		Mode planned = mode;
		java.util.Set<String> excluded = excludedSupplies(account.account());
		preloader.request(new BestBankPreloader.Key(encounter, method, Tier.RECOMMENDED), prepared -> {
			Plan plan = prepared.plan() == null ? null : labelled(convert(prepared.plan(), names, prePot(encounter, method, ev, ctx, names, prepared.plan())), planned);
			if (plan == null) return;
			Plan explained = explainExclusions(plan, excluded);
			SwingUtilities.invokeLater(() -> {
				// Fenced: the same account, the same evidence generation and the mode the request was made for.
				if (!closed && account.equals(evidenceScope) && preloader.generation() == prepared.generation()
						&& preloader.focus() == focus && preloader.assumptions().switchLimit(encounter) == limit
						&& excluded.equals(excludedSupplies(account.account()))) ready.accept(explained);
			});
		});
	}

	private static Plan explainExclusions(Plan plan, java.util.Set<String> excluded) {
		if (excluded.isEmpty()) return plan;
		List<String> checks = new java.util.ArrayList<>(plan.checks);
		java.util.Set<String> missing = new java.util.TreeSet<>();
		for (Cell cell : plan.inventory) {
			if (cell.kind == Cell.Kind.NOT_OWNED || cell.kind == Cell.Kind.UNKNOWN)
				gg.feral.burrow.inventory.SupplyCatalog.family(cell.plannedId).filter(family -> excluded.contains(family.key()))
					.ifPresent(family -> missing.add(family.name()));
		}
		if (missing.isEmpty()) return plan;
		checks.add("Excluded supplies without a verified substitute · " + String.join(", ", missing));
		return new Plan(plan.validity, plan.status, plan.headline, plan.trust, plan.method, plan.gear,
			plan.inventory, plan.blockers, plan.readiness, checks, plan.shortages, plan.prePot, plan.switches, plan.swapSets);
	}

	/** Burrow's method for this encounter whose profile style matches R02's style (melee, ranged, magic), or null. */
	static String method(String encounter, String style) {
		if (encounter == null || style == null) return null;
		for (String m : TieredOutfitterCatalog.methods(encounter)) {
			if (TieredOutfitterCatalog.find(encounter, m, Tier.RECOMMENDED) == null) continue;
			if (TieredOutfitterCatalog.style(encounter, m).toLowerCase(Locale.ROOT).contains(style.toLowerCase(Locale.ROOT))) return m;
		}
		return null;
	}

	@Override public Fit bountyFit(String encounter, Plan plan, String style) {
		return BountyGearFit.compare(encounter, plan, style);
	}

	@Override public List<String> bountyQuests(String encounter) {
		return BossRegistry.find(encounter).map(BossRegistry.Entry::quests).orElse(List.of());
	}

	@Override public Map<String,Integer> bountyLevels(String encounter) {
		return BossRegistry.find(encounter).map(BossRegistry.Entry::skills).orElse(Map.of());
	}

	static SlayerTask assignment(FixtureSnapshot s) {
		var a = s.slayer();
		if (a.active().status() != EvidenceStatus.VERIFIED) return SlayerTask.UNKNOWN;
		if (!Boolean.TRUE.equals(a.active().value())) return SlayerTask.NONE;
		if (a.remaining().status() != EvidenceStatus.VERIFIED || a.remaining().value() <= 0
				|| a.target().status() != EvidenceStatus.VERIFIED || a.master().status() != EvidenceStatus.VERIFIED)
			return SlayerTask.UNKNOWN;
		return SlayerTask.of(a.remaining().value(), a.target().value(), a.master().value(),
			a.area().status() == EvidenceStatus.VERIFIED ? a.area().value() : null);
	}

	@Override public String slayerGate(FixtureSnapshot s, String encounter) {
		if (!BossRegistry.slayerBoss(encounter)) return null;
		String id = BossRegistry.find(encounter).orElseThrow().id();
		SlayerTask task = assignment(s);
		if (task.state == SlayerTask.State.UNKNOWN) return "Verify Slayer task";
		BossTaskMatrix.Coverage coverage = BossTaskMatrix.coverage(id, task);
		if (coverage == BossTaskMatrix.Coverage.COVERED) return null;
		if (coverage == BossTaskMatrix.Coverage.UNCONFIRMED) return "Check task or area";
		if (task.state == SlayerTask.State.ACTIVE && task.master == SlayerTask.MASTER_KONAR
				&& BossTaskMatrix.coverage(id, SlayerTask.of(1, task.taskName)) == BossTaskMatrix.Coverage.COVERED)
			return "Outside assigned area";
		switch (id) {
			case "Grotesque Guardians": return "Gargoyles task";
			case "Abyssal Sire": return "Abyssal demons task";
			case "Kraken": return "Cave krakens task";
			case "Cerberus": return "Hellhounds task";
			case "Araxxor": return "Araxytes task";
			case "Thermonuclear smoke devil": return "Smoke devils task";
			case "Alchemical Hydra": return "Hydras task";
			case "Shellbane gryphon": return "Gryphons task";
			default: return "Slayer task required";
		}
	}

	/** Feeds the snapshot's evidence to the preloader when it changed; the evidence generation, or -1 when unknown. */
	private long observe(FixtureSnapshot s) {
		ContainerObservation bank = s.container(Container.BANK);
		if (bank.state() != ContainerState.HISTORICAL && bank.state() != ContainerState.CURRENT) {
			if (evidenceKey != null) { preloader.clear(); evidenceKey = null; evidenceScope = null; }
			return -1;
		}
		ContainerObservation inv = s.container(Container.INVENTORY), worn = s.container(Container.EQUIPMENT);
		boolean carried = inv.state() == ContainerState.CURRENT && worn.state() == ContainerState.CURRENT;
		Map<String, Integer> levels = levels(s);
		// The same relevant-evidence key the Outfitter fences its plan with (an XP drop alone changes nothing).
		java.util.Set<String> excluded = excludedSupplies(s.scope().account());
		List<Object> key = new java.util.ArrayList<>(com.feralenterprises.raccoon.playtest.r02.shared.CombatEvidence.key(s));
		key.add(excluded);
		if (key.equals(evidenceKey)) return evidenceGeneration;
		boolean saved = AccountStore.SAVED_SOURCE.equals(bank.source());
		// Owner live audit 2026-12-12: with the bank open and its accepted read current (Account Intelligence's bankOpen),
		// bank, pack and worn items are one moment's observation, so the plan is LIVE rather than "as of close".
		// Re-test 2026-12-12 16:27: with the bank open but worn and inventory unreported (everything deposited), the
		// header still said "as of bank close · not currently withdrawable". The bank is current either way; unreported
		// carried items stay "not reported" in the trust line and in the plan's own worn/inventory check.
		boolean open = !saved && s.bankCurrent();
		BankEvidence evidence = new BankEvidence(ints(bank.items()), carried ? ints(inv.items()) : Collections.emptyMap(),
			carried ? ints(worn.items()) : Collections.emptyMap(),
			saved ? BankEvidence.Population.HISTORICAL_ARCHIVE : BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT,
			bank.observedAt().toEpochMilli(), open, false, carried && !open ? System.currentTimeMillis() : 0L, carried);
		AccountContext context = accountContext(s);
		if (!s.scope().equals(evidenceScope)) preloader.clear();
		BankEvidence planningStock = excluded.isEmpty() ? evidence : evidence.excluding(id -> excluded(id, excluded));
		preloader.observe(planningStock, context, facts, names(s));
		evidenceGeneration = preloader.updateSlayerTask(assignment(s));
		this.evidence = planningStock;
		this.context = context;
		evidenceKey = key;
		evidenceScope = s.scope();
		record.accept("combat", "Best in Bank evidence: " + bank.items().size() + " bank types (" + (saved ? "saved" : open ? "open now" : "this session") + ")"
			+ (carried ? ", carried observed" : ", carried unknown") + ", " + levels.size() + " verified levels");
		return evidenceGeneration;
	}

	/** Domain boundary: translate the authoritative snapshot view to Burrow's existing requirement engine. */
	public static AccountContext accountContext(FixtureSnapshot s) {
		Map<String, String> quests = new LinkedHashMap<>();
		s.verifiedQuests().forEach((name, state) -> quests.put(name,
			state == com.feralenterprises.raccoon.playtest.r02.fixture.QuestState.COMPLETE ? "FINISHED" : state.name()));
		return new AccountContext(levels(s), quests, s.runePouch(),
			verifiedSpellbook(s), worldAccess(s),
			com.feralenterprises.raccoon.playtest.r02.shared.CombatEvidence.verifiedGiantAccess(s));
	}

	private static AccountContext.Spellbook verifiedSpellbook(FixtureSnapshot snapshot) {
		var book = snapshot.spellbook();
		if (book.status() != EvidenceStatus.VERIFIED) return AccountContext.Spellbook.UNKNOWN;
		switch (book.value()) {
			case "NORMAL": return AccountContext.Spellbook.STANDARD;
			case "ANCIENT": return AccountContext.Spellbook.ANCIENT;
			case "LUNAR": return AccountContext.Spellbook.LUNAR;
			case "ARCEUUS": return AccountContext.Spellbook.ARCEUUS;
			default: return AccountContext.Spellbook.UNKNOWN;
		}
	}

	/** BIB-001: the observed world decides members equipment (Burrow's own rule); unobserved stays UNKNOWN, never assumed. */
	static gg.feral.burrow.pathfinder.SuggestionEngine.WorldAccess worldAccess(FixtureSnapshot s) {
		com.feralenterprises.raccoon.playtest.r02.fixture.Evidence<Boolean> w = s.membersWorld();
		if (w.status() != com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus.VERIFIED || w.value() == null)
			return gg.feral.burrow.pathfinder.SuggestionEngine.WorldAccess.UNKNOWN;
		return w.value() ? gg.feral.burrow.pathfinder.SuggestionEngine.WorldAccess.MEMBERS : gg.feral.burrow.pathfinder.SuggestionEngine.WorldAccess.FREE;
	}

	/** Verified real levels only, by Burrow's skill names ("Attack", ...). */
	static Map<String, Integer> levels(FixtureSnapshot s) {
		Map<String, Integer> out = new LinkedHashMap<>();
		com.feralenterprises.raccoon.playtest.r02.shared.CombatEvidence.levels(s).forEach((k, v) -> {
			if (v >= 1 && v <= 99) out.put(k.substring(0, 1).toUpperCase(Locale.ROOT) + k.substring(1), v);
		});
		return out;
	}

	private static Map<Integer, String> names(FixtureSnapshot s) {
		Map<Integer, String> out = new LinkedHashMap<>();
		for (Container c : new Container[] {Container.BANK, Container.INVENTORY, Container.EQUIPMENT})
			for (Integer id : s.container(c).items().keySet()) {
				ObservedItem o = s.observedItem(id);
				if (o != null && o.name() != null) out.put(id, o.name());
			}
		return out;
	}

	private static Map<Integer, Integer> ints(Map<Integer, Long> m) {
		Map<Integer, Integer> out = new LinkedHashMap<>();
		m.forEach((k, v) -> out.put(k, (int) Math.min(Integer.MAX_VALUE, v)));
		return out;
	}

	/**
	 * NATIVE-AUDIT-002 F-10: the routine for a Best in Bank plan carries the plan's own food. Burrow's routine lists the
	 * archived Wiki profile's food, so the owner saw Dark crab x15 in the plan and "Shark · Owned · Keep for the trip" in
	 * the routine. Food steps not in the plan are replaced, in place, by the plan's owned food; potions, restores and
	 * travel steps are unchanged. Without a plan (or a plan with no food) the routine is as Burrow made it.
	 */
	PrePot prePot(String encounter, String method, BankEvidence ev, AccountContext ctx, Map<Integer, String> names, BestBankPlanner.Plan plan) {
		PrePot routine = prePot(encounter, method, ev, ctx, names);
		return routine == null || plan == null ? routine : withPlanSubstitutes(withPlanFood(routine, plan.inventory(), names), plan.inventory(), names);
	}

	/**
	 * Owner live audit 2026-12-12: the routine listed Extended super antifire and Anti-venom+ as Missing while the plan's
	 * inventory carried the owned Antifire potion and Anti-venom. A missing step stays Missing (the named potion is not
	 * owned); its detail names what the plan carries in its place and that item's own effect, so neither the shortage nor
	 * the substitution is hidden. Package-visible for tests.
	 */
	static PrePot withPlanSubstitutes(PrePot routine, List<BestBankPlanner.SupplyCell> inventory, Map<Integer, String> names) {
		if (routine == null) return null;
		List<PrePot.Step> out = new ArrayList<>(routine.steps.size());
		for (PrePot.Step st : routine.steps) {
			// Missing, or Unknown when worn and inventory were not reported (re-test 2026-12-12): either way the named
			// potion is not proven owned, and the plan's owned substitute is named beside it.
			gg.feral.burrow.inventory.SupplyCatalog.Family missing = !("Missing".equals(st.stock) || "Unknown".equals(st.stock)) || st.itemId <= 0 ? null
				: gg.feral.burrow.inventory.SupplyCatalog.family(st.itemId).orElse(null);
			gg.feral.burrow.inventory.SupplyCatalog.Family carried = null;
			int carriedId = -1;
			if (missing != null) for (BestBankPlanner.SupplyCell c : inventory) {
				Item shown = c.shown();
				boolean owned = c.status() == BestBankPlanner.SupplyStatus.STOCKED || c.status() == BestBankPlanner.SupplyStatus.LOWER_DOSE;
				if (!owned || shown == null || shown.id() <= 0) continue;
				var f = gg.feral.burrow.inventory.SupplyCatalog.family(shown.id()).orElse(null);
				if (f != null && f.role() == missing.role() && !f.key().equals(missing.key())) { carried = f; carriedId = shown.id(); break; }
			}
			if (carried == null) { out.add(st); continue; }
			String name = names.getOrDefault(carriedId, carried.name());
			String detail = (st.detail.isEmpty() ? "" : st.detail + " ") + "This plan carries owned " + name + " instead"
				+ (carried.effect() == null || carried.effect().isEmpty() ? "." : ": " + carried.effect().substring(0, 1).toLowerCase(Locale.ROOT) + carried.effect().substring(1) + ".");
			out.add(new PrePot.Step(st.order, st.label, st.stock, detail, st.itemId));
		}
		return new PrePot(out, routine.warnings);
	}

	/** Package-visible for PrePotPlanFoodTest. */
	static PrePot withPlanFood(PrePot routine, List<BestBankPlanner.SupplyCell> inventory, Map<Integer, String> names) {
		Map<Integer, Integer> food = new java.util.LinkedHashMap<>(); // family primary id -> carried units in the plan
		Map<Integer, String> foodName = new java.util.HashMap<>();
		for (BestBankPlanner.SupplyCell c : inventory) {
			Item shown = c.shown();
			boolean owned = c.status() == BestBankPlanner.SupplyStatus.STOCKED || c.status() == BestBankPlanner.SupplyStatus.LOWER_DOSE;
			if (!owned || shown == null || shown.id() <= 0) continue;
			gg.feral.burrow.inventory.SupplyCatalog.Family f = gg.feral.burrow.inventory.SupplyCatalog.family(shown.id()).orElse(null);
			if (f == null || f.role() != gg.feral.burrow.inventory.SupplyCatalog.Role.FOOD || f.potion()) continue;
			food.merge(f.primary().id(), Math.max(1, shown.amount()), Integer::sum);
			foodName.putIfAbsent(f.primary().id(), f.name());
		}
		if (food.isEmpty()) return routine;
		List<PrePot.Step> out = new ArrayList<>();
		boolean placed = false;
		java.util.Set<Integer> listed = new java.util.HashSet<>();
		for (PrePot.Step st : routine.steps) {
			gg.feral.burrow.inventory.SupplyCatalog.Family f = st.itemId > 0 ? gg.feral.burrow.inventory.SupplyCatalog.family(st.itemId).orElse(null) : null;
			boolean isFood = f != null && f.role() == gg.feral.burrow.inventory.SupplyCatalog.Role.FOOD && !f.potion();
			if (!isFood) { out.add(st); continue; }
			// Owner live audit 2026-12-12: food already inserted from the plan is never listed a second time.
			if (food.containsKey(f.primary().id())) { if (listed.add(f.primary().id())) out.add(st); continue; }
			if (!placed) {
				placed = true;
				for (Map.Entry<Integer, Integer> e : food.entrySet()) {
					if (listed.contains(e.getKey())) continue;
					listed.add(e.getKey());
					String label = names.getOrDefault(e.getKey(), foodName.get(e.getKey()));
					out.add(new PrePot.Step(st.order, label, "Owned", "Keep for the trip: " + e.getValue() + " in this plan's inventory.", e.getKey()));
				}
			}
		}
		return new PrePot(renumbered(out), routine.warnings);
	}

	/** Steps numbered 1..n in order (inserted plan food shared the replaced step's number). */
	static List<PrePot.Step> renumbered(List<PrePot.Step> steps) {
		List<PrePot.Step> out = new ArrayList<>(steps.size());
		int n = 0;
		for (PrePot.Step st : steps) out.add(new PrePot.Step(++n, st.label, st.stock, st.detail, st.itemId));
		return out;
	}

	/** Burrow's pre-pot routine for the same evidence (unknown boosts, unknown account mode); null when it cannot be planned. */
	PrePot prePot(String encounter, String method, BankEvidence ev, AccountContext ctx, Map<Integer, String> names) {
		if (ev == null || !BossRegistry.bestBankAllowed(encounter)) return null;
		try {
			PrePotRoutine.Routine r = PrePotRoutine.plan(encounter, method, Tier.RECOMMENDED, ev, PrePotPlanner.ActiveBoosts.unknown(),
				PrePotPlanner.Account.UNKNOWN, ctx == null ? AccountContext.UNKNOWN : ctx, ctx == null ? gg.feral.burrow.pathfinder.SuggestionEngine.WorldAccess.UNKNOWN : ctx.worldAccess());
			List<PrePot.Step> steps = new ArrayList<>();
			for (PrePotRoutine.Step st : r.steps()) {
				String label = st.itemId() > 0 && names.containsKey(st.itemId()) && st.label().isEmpty() ? names.get(st.itemId()) : st.label();
				steps.add(new PrePot.Step(st.order(), label, stock(st.stock()), st.detail(), st.itemId()));
			}
			return new PrePot(steps, r.warnings());
		} catch (RuntimeException e) {
			record.accept("combat", "pre-pot routine unavailable (" + e.getClass().getSimpleName() + ")");
			return null;
		}
	}

	static String stock(PrePotRoutine.Stock s) {
		switch (s) {
			case AVAILABLE: return "Owned";
			case MISSING: return "Missing";
			case STALE: return "Saved bank · may have changed";
			case HISTORICAL: return "Saved bank";
			case NOT_USABLE: return "Not usable here";
			case INSTRUCTION: return "";
			default: return "Unknown";
		}
	}

	static Plan convert(BestBankPlanner.Plan p, Map<Integer, String> names) { return convert(p, names, null); }

	/**
	 * Burrow's plan as R02 cells. Only verified-owned items are OWNED; an unowned planned item is never shown as owned.
	 * BIB-001: equipment quality and readiness are separate. Burrow's "CORE" blockers (no usable owned setup) are
	 * equipment problems; every other blocker (a switch, an essential supply, a strategy or finisher item, access) is
	 * readiness, and the owned best-available equipment is still shown with it.
	 */
	static Plan convert(BestBankPlanner.Plan p, Map<Integer, String> names, PrePot prePot) {
		Plan.Validity v = Plan.Validity.valueOf(p.validity().name());
		List<String> equipment = new ArrayList<>(), readiness = new ArrayList<>(), checks = new ArrayList<>();
		for (String b : p.blockers()) (readinessBlocker(b) ? readiness : equipment).add(b);
		// The dragonfire witness (Vorkath) is a check in Burrow: the worn setup carries no verified protection, so the
		// trip needs super antifire + Protect from Magic. Never Recommended without it; listed to prepare.
		for (String c : p.checks()) {
			if (dragonfireWitness(c)) readiness.add(withOwnedDragonfireShield(c, names));
			else checks.add(c);
		}
		// The engine's comparison describes this search, never a new readiness gate.
		String comparison = p.options().stream().filter(line -> line.contains(gg.feral.burrow.gearlab.calc.EncounterObjective.COMPARISON))
			.collect(java.util.stream.Collectors.joining(" · "));
		boolean ownedGear = false;
		for (BestBankPlanner.GearCell c : p.gear()) if (ownedStatus(c.status()) && c.shown() != null && c.shown().id() > 0) { ownedGear = true; break; }
		Plan.Status status = status(p, v, equipment, readiness);
		if (status == Plan.Status.NOT_READY && equipment.isEmpty() && !ownedGear) equipment.add("No usable owned equipment for this style");
		boolean show = status == Plan.Status.RECOMMENDED || status == Plan.Status.VIABLE_ALTERNATIVE
			|| status == Plan.Status.NOT_READY && equipment.isEmpty();
		List<Cell> gear = new ArrayList<>(11), inv = new ArrayList<>(28);
		String gradeStyle = gradeStyle(p.boss(), p.method());
		for (int slot = 0; slot < p.gear().size(); slot++) gear.add(gearCell(p.gear().get(slot), show, names, slot, gradeStyle));
		for (BestBankPlanner.SupplyCell c : p.inventory()) inv.add(supplyCell(c, show, names));
		boolean ready = (status == Plan.Status.RECOMMENDED || status == Plan.Status.VIABLE_ALTERNATIVE)
			&& (v == Plan.Validity.VERIFIED || v == Plan.Validity.PROVISIONAL);
		List<String> switches = show ? p.switches().stream().filter(s -> s.verified() && s.fits())
			.map(BestBankPlanner.SwitchCheck::label).collect(java.util.stream.Collectors.toList()) : List.of();
		return new Plan(v, status, headline(status, p, readiness, show), p.trust() + (show && !comparison.isEmpty() ? " · " + comparison : ""), p.method(), gear, inv,
			equipment, readiness, checks, p.shortages(), ready ? prePot : null, switches, show ? swapSets(p) : List.of());
	}

	@Override public int resolveSwapItem(int target, Set<Integer> observed) {
		var match = gg.feral.burrow.core.ItemVariantPolicy.resolve(target, observed);
		switch (match.kind()) {
			case EXACT: case EQUIVALENT_VARIANT: return match.layoutId();
			default: return -1;
		}
	}

	static List<SwapSet> swapSets(BestBankPlanner.Plan plan) {
		List<SwapSet> sets = new ArrayList<>();
		for (var stage : plan.hybridStages()) {
			Map<Integer, Integer> equipment = new LinkedHashMap<>();
			for (int i = 0; i < stage.gear().size(); i++) {
				var item = stage.gear().get(i);
				if (item != null && item.id() > 0) equipment.put(ItemFacts.CATALOG_TO_SLOT[i], item.id());
			}
			if (equipment.containsKey(ItemFacts.WEAPON)) sets.add(new SwapSet(stage.style().label(), stage.label(), equipment));
		}
		return List.copyOf(sets);
	}

	/**
	 * Solis review of #30: a conservative explicit gate. Only these planner blockers are trip readiness (something to
	 * pack, buy or unlock while the worn equipment stays valid); every other blocker, including any text not listed here,
	 * is an equipment problem (CORE, worn requirements, two-handed with a shield, strategy locks, required protection,
	 * method and spellbook conflicts, set completeness, stock overruns) and no kit is shown for it.
	 */
	static boolean readinessBlocker(String blocker) {
		if (blocker == null) return false;
		String b = blocker.trim();
		if (b.contains("CORE ")) return false;
		String composite = "No complete usable hybrid candidate: ";
		if (b.startsWith(composite)) {
			// Reasons are "Label: ..." joined by "; "; a segment without its own label continues the previous reason
			// (Burrow's Dusk finisher text itself contains "; ").
			List<String> reasons = new ArrayList<>();
			for (String part : b.substring(composite.length()).split("; ")) {
				if (reasons.isEmpty() || part.matches("[A-Z][^:]{0,60}:.*")) reasons.add(part);
				else reasons.set(reasons.size() - 1, reasons.get(reasons.size() - 1) + "; " + part);
			}
			for (String reason : reasons) if (!readinessBlocker(reason)) return false;
			return !reasons.isEmpty();
		}
		for (String prefix : READINESS_PREFIXES) if (b.startsWith(prefix)) return true;
		// LoadoutInventory's protection supplies (antifire, anti-venom families): potions to pack, never worn gear.
		return b.matches("[A-Z][A-Za-z ]{0,40}: no usable owned .+ or stronger protection observed")
			|| b.matches("[A-Z][A-Za-z ]{0,40}: no inventory slot; remove optional supplies before leaving")
			|| b.matches(".* needs \\d+ free inventory slot\\(s\\).*")
			|| b.matches(".*: \\d+ casts covered by packed runes / \\d+ minimum")
			|| b.matches(".*: \\d+ packed / \\d+ minimum ammunition");
	}

	private static final String[] READINESS_PREFIXES = {
		"Switch ", "Essential supply:", "Dusk finisher:", "Encounter access:", "Access:", "Mole entry:",
		"Venom management:", "Run energy:", "Inventory capacity:", "Selected spell:"};

	static boolean dragonfireWitness(String check) { return check != null && check.contains("dragonfire protection is not verified"); }

	/**
	 * Owner live audit 2026-12-12: the melee plan said Not ready for dragonfire while the account owns an anti-dragon
	 * shield. The readiness item stays (the chosen offhand is unprotected); it names the owned shield that resolves it.
	 */
	static String withOwnedDragonfireShield(String check, Map<Integer, String> owned) {
		for (Map.Entry<Integer, String> e : owned.entrySet()) {
			if (e.getValue() == null || !gg.feral.burrow.core.SlotCriticality.witnessedDragonfireShield(new Item(e.getKey(), e.getValue(), 1))) continue;
			return check + ". You own " + e.getValue() + ": wearing it in the shield slot instead gives this setup dragonfire protection";
		}
		return check;
	}

	private static boolean ownedStatus(BestBankPlanner.GearStatus s) {
		switch (s) {
			case OWNED: case OWNED_VARIANT: case OWNED_SUBSTITUTE: case LOW_STOCK: case PARTIAL_STACK: return true;
			default: return false;
		}
	}

	static Plan.Status status(BestBankPlanner.Plan p, Plan.Validity v, List<String> equipment, List<String> readiness) {
		if (p.verdict() == BestBankPlanner.Verdict.NOT_AVAILABLE_WILDERNESS || v == Plan.Validity.OFF) return Plan.Status.OFF;
		if (p.verdict() == BestBankPlanner.Verdict.UNKNOWN || v == Plan.Validity.UNKNOWN) return Plan.Status.INSUFFICIENT_EVIDENCE;
		if (!equipment.isEmpty() || !readiness.isEmpty() || p.verdict() == BestBankPlanner.Verdict.NOT_READY) return Plan.Status.NOT_READY;
		// A method the Wiki does not recommend (Burrow's engine-only methods) is a viable alternative, never hidden.
		return engineOnly(p.method()) ? Plan.Status.VIABLE_ALTERNATIVE : Plan.Status.RECOMMENDED;
	}

	/** BIB-003: Balanced and Defensive plans are labelled with their rule (equipment bonuses only, never a survival prediction). */
	static Plan labelled(Plan p, Mode mode) {
		if (mode == null || mode == Mode.DPS || p.status == Plan.Status.OFF || p.status == Plan.Status.INSUFFICIENT_EVIDENCE) return p;
		String note = mode == Mode.DEFENSIVE ? gg.feral.burrow.core.FeralGearLabBestBank.DEFENSIVE_NOTE : gg.feral.burrow.core.FeralGearLabBestBank.BALANCED_NOTE;
		List<String> checks = new ArrayList<>(p.checks);
		if (!checks.contains(note)) checks.add(0, note);
		String trust = mode == Mode.DEFENSIVE ? " · Defensive (protection first)"
			: " · Balanced (damage, defence and sustain)";
		return new Plan(p.validity, p.status, p.headline, p.trust + trust, p.method, p.gear,
			p.inventory, p.blockers, p.readiness, checks, p.shortages, p.prePot, p.switches, p.swapSets);
	}

	static Plan notViablePlan(String encounter, String style, String reason) {
		List<Cell> gear = new ArrayList<>(11), inv = new ArrayList<>(28);
		for (int i = 0; i < 11; i++) gear.add(new Cell(Cell.Kind.UNKNOWN, 0, 0, 0, "", ""));
		for (int i = 0; i < 28; i++) inv.add(new Cell(Cell.Kind.UNKNOWN, 0, 0, 0, "", ""));
		return new Plan(Plan.Validity.INVALID, Plan.Status.NOT_VIABLE, "Mechanically not viable · " + reason, "Feral Gear Lab encounter rules",
			capital(style), gear, inv, List.of(reason), Collections.emptyList(), Collections.emptyList(), Collections.emptyList(), null);
	}

	static Plan worldUnknown(Plan p) {
		return new Plan(p.validity, Plan.Status.INSUFFICIENT_EVIDENCE, "Insufficient evidence · world type not yet observed (members equipment is never assumed)",
			p.trust, p.method, p.gear, p.inventory, Collections.emptyList(), Collections.emptyList(), p.checks, p.shortages, null);
	}

	static boolean engineOnly(String method) { return method != null && method.toLowerCase(Locale.ROOT).contains("engine-only"); }

	static String compactHeadline(String status, String burrow) {
		if (burrow == null || burrow.isEmpty()) return status;
		java.util.List<String> out = new java.util.ArrayList<>();
		out.add(status);
		for (String part : burrow.split(" · ")) {
			String p = part.trim();
			if (p.equalsIgnoreCase(status)) continue;
			// Owner live audit 2026-12-12: Burrow's gear tier (Entry, Recommended, Optimal) read as a second, conflicting
			// status ("Viable alternative · ... · Recommended"). A tier that is not the status word is named as a tier.
			if (p.equals("Entry") || p.equals("Recommended") || p.equals("Optimal")) { out.add(p + " tier"); continue; }
			java.util.regex.Matcher verify = java.util.regex.Pattern.compile("VERIFY (\\d+)").matcher(p);
			if (verify.matches()) { int n = Integer.parseInt(verify.group(1)); out.add(n + (n == 1 ? " check" : " checks")); continue; }
			if (p.equals("PROVISIONAL")) { out.add("Provisional"); continue; }
			if (p.equals("KIT READY")) { out.add("Kit ready"); continue; }
			if (p.equals("KIT SUPPLIES SHORT")) { out.add("Supplies short"); continue; }
			out.add(p);
		}
		return String.join(" · ", out);
	}
	private static String headline(Plan.Status status, BestBankPlanner.Plan p, List<String> readiness, boolean show) {
		switch (status) {
			case RECOMMENDED: case VIABLE_ALTERNATIVE: case INSUFFICIENT_EVIDENCE:
				return compactHeadline(status.label, p.headline());
			case NOT_READY:
				return show ? "Not ready · best available owned equipment · " + readiness.size() + " to prepare"
					: "Not ready · no usable owned equipment for this style";
			default:
				return p.headline();
		}
	}

	private static Cell gearCell(BestBankPlanner.GearCell c, boolean show, Map<Integer, String> names, int slot, String style) {
		Item planned = c.planned(), shown = c.shown();
		int plannedId = planned == null ? 0 : planned.id();
		switch (c.status()) {
			case EMPTY: return new Cell(Cell.Kind.EMPTY, 0, 0, plannedId, "", c.note());
			case OWNED: case OWNED_VARIANT: case OWNED_SUBSTITUTE: case LOW_STOCK: case PARTIAL_STACK:
				if (show && shown != null && shown.id() > 0) {
					Downgrade d = c.status() == BestBankPlanner.GearStatus.OWNED_SUBSTITUTE ? downgrade(planned, shown, slot, style) : null;
					if (d != null) return new Cell(Cell.Kind.OWNED, shown.id(), Math.max(1, shown.amount()), plannedId, name(shown, names),
						"Weaker than " + name(planned, names) + ": " + d.shown + " vs " + d.planned + " " + style + " bonus", d.warning);
					return new Cell(Cell.Kind.OWNED, shown.id(), Math.max(1, shown.amount()), plannedId, name(shown, names), c.note());
				}
				return new Cell(Cell.Kind.UNKNOWN, 0, 0, plannedId, planned == null ? "" : name(planned, names), c.note());
			case NOT_OBSERVED: case REQUIREMENT_UNKNOWN:
				return new Cell(Cell.Kind.UNKNOWN, 0, 0, plannedId, planned == null ? "" : name(planned, names), c.note());
			default: // LEVEL_UNMET, QUEST_UNMET, OPTIONAL_MISSING: planned but not usable or not owned
				return new Cell(Cell.Kind.NOT_OWNED, 0, 0, plannedId, planned == null ? "" : name(planned, names), c.note());
		}
	}

	/** Owner table 2026-12-12: a suitable owned substitute is normal; a meaningful downgrade is yellow, a significant one red. */
	static final class Downgrade {
		final int planned, shown;
		final Cell.Warning warning;
		Downgrade(int planned, int shown, Cell.Warning warning) { this.planned = planned; this.shown = shown; this.warning = warning; }
	}

	static String gradeStyle(String boss, String method) {
		String st;
		try { st = TieredOutfitterCatalog.style(boss, method).toLowerCase(Locale.ROOT); }
		catch (RuntimeException unknown) { return null; }
		if (st.contains("hybrid") || st.contains("+")) return null;
		if (st.contains("rang")) return "Ranged";
		if (st.contains("mag")) return "Magic";
		if (st.contains("melee") || st.contains("stab") || st.contains("slash") || st.contains("crush")) return "Melee";
		return null;
	}

	/** Armour, cape, jewellery and boots only: weapon and ammo strength is not comparable by bonuses alone. */
	static Downgrade downgrade(Item planned, Item shown, int slot, String style) {
		if (style == null || planned == null || shown == null || slot == 3 || slot == 4) return null;
		gg.feral.burrow.gearlab.data.GearItem a = gg.feral.burrow.gearlab.TptOptimizerBridge.catalogEntryFor(planned.id());
		gg.feral.burrow.gearlab.data.GearItem b = gg.feral.burrow.gearlab.TptOptimizerBridge.catalogEntryFor(shown.id());
		if (a == null || b == null) return null;
		int pa = offence(a, style), pb = offence(b, style), loss = pa - pb;
		if (pa <= 4 || loss <= 3 || loss <= pa * 0.15) return null;
		return new Downgrade(pa, pb, loss > 10 && loss > pa * 0.4 ? Cell.Warning.SIGNIFICANT : Cell.Warning.CAUTION);
	}

	static int offence(gg.feral.burrow.gearlab.data.GearItem g, String style) {
		switch (style) {
			case "Ranged": return g.getRangedBonus() + g.getRangedStr();
			case "Magic": return g.getMagicBonus() + (int) Math.round(g.getMagicStr());
			default: return Math.max(g.getStabBonus(), Math.max(g.getSlashBonus(), g.getCrushBonus())) + g.getMeleeStr();
		}
	}

	private static Cell supplyCell(BestBankPlanner.SupplyCell c, boolean show, Map<Integer, String> names) {
		Item planned = c.planned(), shown = c.shown();
		int plannedId = planned == null ? 0 : planned.id();
		switch (c.status()) {
			case EMPTY: return new Cell(Cell.Kind.EMPTY, 0, 0, plannedId, "", c.note());
			case STOCKED: case LOWER_DOSE: case SWITCH_OWNED: case SHORT:
				if (show && shown != null && shown.id() > 0) return new Cell(Cell.Kind.OWNED, shown.id(), Math.max(1, shown.amount()), plannedId, name(shown, names), c.note(),
					Cell.Warning.valueOf(c.warning().name()));
				return new Cell(Cell.Kind.UNKNOWN, 0, 0, plannedId, planned == null ? "" : name(planned, names), c.note());
			case NOT_OBSERVED: case SWITCH_NOT_OBSERVED: case SWITCH_REQUIREMENT_UNMET:
				return new Cell(show ? Cell.Kind.NOT_OWNED : Cell.Kind.UNKNOWN, 0, 0, plannedId,
					planned == null ? "" : name(planned, names), c.note(), Cell.Warning.valueOf(c.warning().name()));
			default:
				return new Cell(Cell.Kind.UNKNOWN, 0, 0, plannedId, planned == null ? "" : name(planned, names), c.note());
		}
	}

	private static String name(Item i, Map<Integer, String> names) {
		String n = names.get(i.id());
		return n != null ? n : i.name() == null ? "" : i.name();
	}
}
