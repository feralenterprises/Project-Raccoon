package com.feralenterprises.raccoon.playtest.r02.shared;

import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import java.util.Collections;
import java.util.List;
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

	/** One planned slot. {@code owned}: the shown item is in the player's verified stock (never true for a guess). */
	final class Cell {
		public enum Kind { OWNED, EMPTY, NOT_OWNED, UNKNOWN }
		public final Kind kind;
		public final int itemId, quantity, plannedId;
		public final String name, note;

		public Cell(Kind kind, int itemId, int quantity, int plannedId, String name, String note) {
			this.kind = Objects.requireNonNull(kind);
			if (kind == Kind.OWNED && (itemId <= 0 || quantity <= 0)) throw new IllegalArgumentException("an owned cell has an item");
			this.itemId = itemId; this.quantity = quantity; this.plannedId = plannedId;
			this.name = name == null ? "" : name; this.note = note == null ? "" : note;
		}
	}

	/** A Best in Bank plan: 11 equipment cells (Outfitter slot order) and 28 inventory cells. */
	final class Plan {
		public enum Validity { VERIFIED, PROVISIONAL, INVALID, UNKNOWN, OFF }
		public final Validity validity;
		public final String headline, trust, method;
		public final List<Cell> gear, inventory;
		public final List<String> blockers, checks, shortages;

		public Plan(Validity validity, String headline, String trust, String method, List<Cell> gear, List<Cell> inventory,
				List<String> blockers, List<String> checks, List<String> shortages) {
			if (gear.size() != 11 || inventory.size() != 28) throw new IllegalArgumentException("plan geometry");
			this.validity = Objects.requireNonNull(validity);
			this.headline = headline; this.trust = trust; this.method = method;
			this.gear = Collections.unmodifiableList(gear); this.inventory = Collections.unmodifiableList(inventory);
			this.blockers = Collections.unmodifiableList(blockers); this.checks = Collections.unmodifiableList(checks);
			this.shortages = Collections.unmodifiableList(shortages);
		}

		/** A plan the page may present as the player's own kit (Burrow: INVALID, UNKNOWN and OFF never are). */
		public boolean recommendable() { return validity == Validity.VERIFIED || validity == Validity.PROVISIONAL; }
	}
}
