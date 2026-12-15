package com.feralenterprises.raccoon.playtest.r02.shared;

import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Account-aware combat planning for R02 pages (PLAY only), RuneLite-free and dependency-free. The PLAY host provides
 * the implementation over the Java 11 port of Burrow's combat core (playtest/combat: Feral Gear Lab, Best in Bank);
 * REVIEW and demo fixtures use {@link #NONE}. Plans are computed off the EDT from the snapshot's own evidence (bank,
 * worn items, inventory, verified levels) and delivered on the EDT; a plan never shows unowned equipment as owned.
 */
public interface CombatAdvisor {
	/** No planner (REVIEW, demo, tests): pages keep their approved fixture behaviour. */
	CombatAdvisor NONE = new CombatAdvisor() {
		@Override public boolean supports(String encounter, String style) { return false; }
		@Override public void bestInBank(FixtureSnapshot s, String encounter, String style, Consumer<Plan> ready) { }
	};

	/** True when a Best in Bank profile exists for this encounter (display name) and style (melee, ranged, magic). */
	boolean supports(String encounter, String style);

	/**
	 * Plans Best in Bank for the encounter and style from {@code snapshot}'s evidence. {@code ready} runs on the EDT,
	 * at most once, and only while the plan still describes the snapshot's account and evidence.
	 */
	void bestInBank(FixtureSnapshot snapshot, String encounter, String style, Consumer<Plan> ready);

	/** Independent planning state for a snapshot scan. Only a distinct planner is owned by the caller. */
	default CombatAdvisor bountyPlanner() { return this; }

	/** Null for unrestricted or covered encounters. Otherwise explain the missing repeat-kill assignment. */
	default String slayerGate(FixtureSnapshot s, String encounter) { return null; }

	/** Equipment fit is a comparison with a method's recommended tier, not a kill probability. */
	enum Fit { LOW_DEFENCE, BELOW, CLOSE, ABOVE, UNKNOWN }
	default Fit bountyFit(String encounter, Plan plan, String style) { return Fit.UNKNOWN; }
	default List<String> bountyQuests(String encounter) { return List.of(); }
	default Map<String,Integer> bountyLevels(String encounter) { return Map.of(); }

	default DropOdds dropOdds() { return DropOdds.NONE; }

	/**
	 * BIB-003 (owner decision 2026-11-30): the three Best in Bank objectives of the one shared optimizer. Each is a fixed
	 * order of priorities, never a weighted sum: no scoring weights are approved.
	 */
	enum Mode {
		/** Highest damage; empty armour slots take defence. */
		DPS("DPS"),
		/** The default for every boss: the same damage as DPS, then the most defence against the boss's own attacks in
		 *  every slot where an item adds no damage. No damage is traded for defence. */
		BALANCED("Balanced"),
		/** The most defence against the boss's own attacks in every armour slot, keeping a weapon that can damage it. */
		DEFENSIVE("Defensive");
		public final String label;
		Mode(String label) { this.label = label; }
	}

	/** True when objectives are kept per account and boss (PLAY); otherwise every plan uses the default objective. */
	default boolean storesSettings() { return false; }

	/**
	 * The account's objective for {@code encounter} (EDT): its saved choice, else Balanced (the owner's default for every
	 * new boss); null while the account's choices are being read. Never another account's or another boss's choice.
	 */
	default Mode objective(String account, String encounter) { return Mode.BALANCED; }

	/** Reads the live account's saved objectives when they are not yet known; {@code loaded} runs on the EDT afterwards. */
	default void loadObjectives(FixtureSnapshot snapshot, Runnable loaded) { }

	/** Sets and saves the live account's objective for one boss (EDT); {@code done} runs on the EDT once saved (or refused). */
	default void setObjective(FixtureSnapshot snapshot, String encounter, Mode mode, Runnable done) { }

	/**
	 * BIB-003.2: the limits a player can choose for the most equipment actions in any one style change (0 = no limit).
	 * The offered values and the default (no limit) are proposals for owner review, not approved defaults.
	 */
	List<Integer> SWITCH_LIMITS = List.of(0, 1, 2, 3, 4, 5, 6, 8);

	/**
	 * BIB-003.3: Burrow's standalone Pre-pot shelf for {@code bank} (item ID to quantity): owned potions, food, boosts,
	 * protection, restoration, teleports and special preparation in 8-column rows (-1 = empty), independent of any boss,
	 * Outfitter selection or Pathfinder; null when the bank holds none. Pure and thread-safe (read on the client thread).
	 */
	default BankShelf prePotShelf(java.util.Map<Integer, ? extends Number> bank) { return null; }

	/** Refresh capability. A verified empty bank can produce a blank shelf with the previous allocation. */
	default BankShelf prePotShelf(java.util.Map<Integer, ? extends Number> bank, BankShelf previous) { return null; }

	/**
	 * WILD-001: the account's Never Risk item IDs (EDT): an absolute exclusion from every Wilderness activity, objective,
	 * equipment, inventory and switch. Empty for a new account; null while the account's Wilderness settings are read.
	 */
	default java.util.Set<Integer> neverRisk(String account) { return java.util.Set.of(); }

	/** WILD-001: the account's estimated GP-loss budget for Wilderness setups (EDT); null when none is set (no default). */
	default Long riskBudget(String account) { return null; }

	/** WILD-001: reads the live account's Never Risk items and budget when not yet known; {@code loaded} runs on the EDT. */
	default void loadWilderness(FixtureSnapshot snapshot, Runnable loaded) { }

	/** WILD-001: replaces the live account's Never Risk items (EDT); {@code done} runs on the EDT once saved. */
	default void setNeverRisk(FixtureSnapshot snapshot, java.util.Set<Integer> items, Runnable done) { }

	/** WILD-001: sets (or clears, with null) the live account's GP-loss budget (EDT); {@code done} runs on the EDT. */
	default void setRiskBudget(FixtureSnapshot snapshot, Long budget, Runnable done) { }

	/**
	 * WILD-001: the Wilderness reading of a setup (equipment and inventory cells, switches included) for the snapshot's
	 * account, from its own evidence; null when not available or the account's settings are not read yet. Never changes
	 * the setup.
	 */
	default WildernessCheck wildernessCheck(FixtureSnapshot snapshot, List<Cell> gear, List<Cell> inventory) { return null; }

	/** True when this boss and style plan a setup that changes combat style (a switch limit applies). */
	default boolean switchesStyles(String encounter, String style) { return false; }

	/** The account's switch limit for {@code encounter} (EDT), 0 = no limit; read with {@link #loadObjectives}. */
	default int switchLimit(String account, String encounter) { return 0; }

	/** Sets and saves the live account's switch limit for one boss (EDT; 0 = no limit); {@code done} runs on the EDT. */
	default void setSwitchLimit(FixtureSnapshot snapshot, String encounter, int limit, Runnable done) { }

	/** Reviewed encounter methods that require multiple combat styles, in encounter order. */
	default List<List<String>> switchStyleCombinations(String encounter) { return List.of(); }

	/** Requests the selected styles together. The first is the preferred opening style. */
	default void bestInBank(FixtureSnapshot snapshot, String encounter, List<String> styles, Mode mode, Consumer<Plan> ready) {
		if (styles.size() == 1) bestInBank(snapshot, encounter, styles.get(0), mode, ready);
	}

	/** As {@link #bestInBank(FixtureSnapshot, String, String, Consumer)}, planned for {@code mode}. */
	default void bestInBank(FixtureSnapshot snapshot, String encounter, String style, Mode mode, Consumer<Plan> ready) {
		bestInBank(snapshot, encounter, style, ready);
	}

	/**
	 * Host stop (EDT): retires every queued delivery and stops the workers without waiting on the EDT. Afterwards no
	 * callback runs and requests are ignored. Idempotent.
	 */
	default void close() { }

		/** True when named custom setups persist per account (PLAY); false keeps the approved session-only demo copy. */
	default void captureLoadout(FixtureSnapshot snapshot, String encounter, String style, Consumer<Loadout> done) { done.accept(null); }

	enum Edit { SAVE, OVERWRITE, RENAME, DELETE }

	/** Only immutable player intent and a thread-safe selection fence cross to the IO worker. */
	default void editLoadout(FixtureSnapshot snapshot, Loadouts expected, Edit edit, Loadout target, Loadout input,
			String name, java.util.function.BooleanSupplier selected, Consumer<Loadouts> done) { }

	default boolean storesLoadouts() { return false; }

	/** The live account's saved setups; {@code ready} runs on the EDT, at most once. Never another account's. */
	default void loadouts(FixtureSnapshot snapshot, Consumer<Loadouts> ready) { }

	/** Saves a setup for the live account (named automatically); {@code done} runs on the EDT with the store's result. */
	default void saveLoadout(FixtureSnapshot snapshot, Loadout loadout, Consumer<Loadouts> done) { }

	/** Deletes one of the live account's setups; {@code done} runs on the EDT with the store's result. */
	default void deleteLoadout(FixtureSnapshot snapshot, String id, Consumer<Loadouts> done) { }

	/** An advisory pre-pot routine: ordered steps with their stock evidence. Nothing here withdraws or drinks. */
	final class PrePot {
		public final List<Step> steps;
		public final List<String> warnings;

		public PrePot(List<Step> steps, List<String> warnings) {
			this.steps = Collections.unmodifiableList(steps); this.warnings = Collections.unmodifiableList(warnings);
		}

		/** One step; {@code stock} is the evidence for it (Owned, Missing, Saved bank, Unknown, Not usable here) or empty for an instruction. */
		public static final class Step {
			public final int order, itemId;
			public final String label, stock, detail;

			public Step(int order, String label, String stock, String detail, int itemId) {
				this.order = order; this.itemId = itemId;
				this.label = label == null ? "" : label; this.stock = stock == null ? "" : stock; this.detail = detail == null ? "" : detail;
			}
		}
	}

	/** A saved custom setup: 11 equipment cells and 28 inventory cells, each OWNED (an item) or EMPTY. */
	final class Loadout {
		public final String id, name, encounter, style;
		public final List<Cell> gear, inventory;

		public Loadout(String id, String name, String encounter, String style, List<Cell> gear, List<Cell> inventory) {
			if (gear.size() != 11 || inventory.size() != 28) throw new IllegalArgumentException("loadout geometry");
			for (Cell c : gear) if (c.kind != Cell.Kind.OWNED && c.kind != Cell.Kind.EMPTY) throw new IllegalArgumentException("a setup holds items or empty slots");
			for (Cell c : inventory) if (c.kind != Cell.Kind.OWNED && c.kind != Cell.Kind.EMPTY) throw new IllegalArgumentException("a setup holds items or empty slots");
			this.id = id == null ? "" : id; this.name = name == null ? "" : name;
			this.encounter = Objects.requireNonNull(encounter); this.style = Objects.requireNonNull(style);
			this.gear = Collections.unmodifiableList(gear); this.inventory = Collections.unmodifiableList(inventory);
		}

		public boolean isEmpty() {
			for (Cell c : gear) if (c.kind == Cell.Kind.OWNED) return false;
			for (Cell c : inventory) if (c.kind == Cell.Kind.OWNED) return false;
			return true;
		}
	}

	/** The store's view for one account: {@code readable} false means saved data exists but is not understood (writes refused). */
	final class Loadouts {
		public final String account, message;
		public final boolean readable, changed;
		public final List<Loadout> all;
		/** Opaque store snapshot for stale edit detection. */
		public final Object revision;

		public Loadouts(String account, boolean readable, boolean changed, String message, List<Loadout> all) {
			this(account, readable, changed, message, all, null);
		}

		public Loadouts(String account, boolean readable, boolean changed, String message, List<Loadout> all, Object revision) {
			this.revision = revision;
			this.account = Objects.requireNonNull(account); this.readable = readable; this.changed = changed;
			this.message = message == null ? "" : message; this.all = Collections.unmodifiableList(all);
		}
	}

	/** One planned slot. {@code owned}: the shown item is in the player's verified stock (never true for a guess). */
	final class Cell {
		public enum Kind { OWNED, EMPTY, NOT_OWNED, UNKNOWN }
		public enum Warning { NONE, CAUTION, SIGNIFICANT }
		public final Kind kind;
		public final int itemId, quantity, plannedId, bankItemId;
		public final String name, note;
		public final Warning warning;

		public Cell(Kind kind, int itemId, int quantity, int plannedId, String name, String note) {
			this(kind, itemId, quantity, plannedId, name, note, Warning.NONE);
		}

		public Cell(Kind kind, int itemId, int quantity, int plannedId, String name, String note, Warning warning) {
			this(kind, itemId, quantity, plannedId, name, note, warning, itemId);
		}

		public Cell(Kind kind, int itemId, int quantity, int plannedId, String name, String note, Warning warning, int bankItemId) {
			this.bankItemId = bankItemId;
			this.warning = Objects.requireNonNull(warning);
			this.kind = Objects.requireNonNull(kind);
			if (kind == Kind.OWNED && (itemId <= 0 || quantity <= 0)) throw new IllegalArgumentException("an owned cell has an item");
			this.itemId = itemId; this.quantity = quantity; this.plannedId = plannedId;
			this.name = name == null ? "" : name; this.note = note == null ? "" : note;
		}
	}

	/** A Best in Bank plan: 11 equipment cells (Outfitter slot order) and 28 inventory cells. */
	/** Resolve only against positively observed item IDs for a combat swap. */
	default int resolveSwapItem(int target, java.util.Set<Integer> observed) { return observed.contains(target) ? target : -1; }

	/** Actual planner stage. Keys are RuneLite worn-container slot indices. */
	final class SwapSet {
		public final String style, label;
		public final Map<Integer, Integer> equipment;

		public SwapSet(String style, String label, Map<Integer, Integer> equipment) {
			this.style = Objects.requireNonNull(style);
			this.label = Objects.requireNonNull(label);
			this.equipment = Collections.unmodifiableMap(new java.util.LinkedHashMap<>(equipment));
		}

		@Override public boolean equals(Object other) {
			if (!(other instanceof SwapSet)) return false;
			SwapSet set = (SwapSet) other;
			return style.equals(set.style) && label.equals(set.label) && equipment.equals(set.equipment);
		}

		@Override public int hashCode() { return Objects.hash(style, label, equipment); }
	}

	final class Plan {
		public enum Validity { VERIFIED, PROVISIONAL, INVALID, UNKNOWN, OFF }

		/**
		 * BIB-001: what the plan means for the player. Equipment quality and encounter readiness are separate: a plan
		 * NOT_READY for a missing switch, supply or access item still shows its owned best-available equipment.
		 */
		public enum Status {
			RECOMMENDED("Recommended"), VIABLE_ALTERNATIVE("Viable alternative"), NOT_READY("Not ready"),
			NOT_VIABLE("Mechanically not viable"), INSUFFICIENT_EVIDENCE("Insufficient evidence"), OFF("Off");
			public final String label;
			Status(String label) { this.label = label; }
		}

		public final Validity validity;
		public final Status status;
		/** Encounter readiness still to prepare (switches, supplies, access items); never an equipment-quality problem. */
		public final List<String> readiness;
		public final String headline, trust, method;
		public final List<Cell> gear, inventory;
		public final List<String> blockers, checks, shortages, switches;
		public final List<SwapSet> swapSets;

		/**
		 * The one readiness verdict every panel uses (owner live audit 2026-12-12: Outfitter said Ready while Bandit's
		 * Bounties said Unverified for the same plan). Ready needs a verified plan with nothing left to prepare.
		 */
		public boolean verifiedReady() { return validity == Validity.VERIFIED && preparedRecommendation(); }

		/** Recommended or viable, nothing to prepare, but checks remain: provisional, never Ready. */
		public boolean provisionalReady() { return validity == Validity.PROVISIONAL && preparedRecommendation(); }

		private boolean preparedRecommendation() {
			return (status == Status.RECOMMENDED || status == Status.VIABLE_ALTERNATIVE)
				&& blockers.isEmpty() && readiness.isEmpty() && shortages.isEmpty();
		}
		/** Burrow's advisory pre-pot routine for the same evidence; null when not planned (never a guess). */
		public final PrePot prePot;

		public Plan(Validity validity, String headline, String trust, String method, List<Cell> gear, List<Cell> inventory,
				List<String> blockers, List<String> checks, List<String> shortages) {
			this(validity, headline, trust, method, gear, inventory, blockers, checks, shortages, null);
		}

		public Plan(Validity validity, String headline, String trust, String method, List<Cell> gear, List<Cell> inventory,
				List<String> blockers, List<String> checks, List<String> shortages, PrePot prePot) {
			this(validity, defaultStatus(validity), headline, trust, method, gear, inventory, blockers, Collections.emptyList(), checks, shortages, prePot);
		}

		/** BIB-001: {@code blockers} are equipment problems only; {@code readiness} what to prepare before the trip. */
		public Plan(Validity validity, Status status, String headline, String trust, String method, List<Cell> gear, List<Cell> inventory,
				List<String> blockers, List<String> readiness, List<String> checks, List<String> shortages, PrePot prePot) {
			this(validity, status, headline, trust, method, gear, inventory, blockers, readiness, checks, shortages, prePot, List.of());
		}

		public Plan(Validity validity, Status status, String headline, String trust, String method, List<Cell> gear, List<Cell> inventory,
				List<String> blockers, List<String> readiness, List<String> checks, List<String> shortages, PrePot prePot, List<String> switches) {
			this(validity, status, headline, trust, method, gear, inventory, blockers, readiness, checks, shortages,
				prePot, switches, List.of());
		}

		public Plan(Validity validity, Status status, String headline, String trust, String method, List<Cell> gear, List<Cell> inventory,
				List<String> blockers, List<String> readiness, List<String> checks, List<String> shortages, PrePot prePot,
				List<String> switches, List<SwapSet> swapSets) {
			this.swapSets = List.copyOf(swapSets);
			this.switches = List.copyOf(switches);
			this.prePot = prePot;
			this.status = Objects.requireNonNull(status);
			this.readiness = Collections.unmodifiableList(readiness);
			if (gear.size() != 11 || inventory.size() != 28) throw new IllegalArgumentException("plan geometry");
			this.validity = Objects.requireNonNull(validity);
			this.headline = headline; this.trust = trust; this.method = method;
			this.gear = Collections.unmodifiableList(gear); this.inventory = Collections.unmodifiableList(inventory);
			this.blockers = Collections.unmodifiableList(blockers); this.checks = Collections.unmodifiableList(checks);
			this.shortages = Collections.unmodifiableList(shortages);
		}

		/** A plan the page may present as the player's own kit (Burrow: INVALID, UNKNOWN and OFF never are). */
		public boolean recommendable() { return validity == Validity.VERIFIED || validity == Validity.PROVISIONAL; }

		/** The owned best-available equipment may be shown (Recommended, Viable alternative, or Not ready for readiness only). */
		public boolean showsEquipment() { return status == Status.RECOMMENDED || status == Status.VIABLE_ALTERNATIVE || status == Status.NOT_READY && blockers.isEmpty(); }

		static Status defaultStatus(Validity v) {
			switch (v) {
				case VERIFIED: case PROVISIONAL: return Status.RECOMMENDED;
				case INVALID: return Status.NOT_READY;
				case OFF: return Status.OFF;
				default: return Status.INSUFFICIENT_EVIDENCE;
			}
		}
	}
}
