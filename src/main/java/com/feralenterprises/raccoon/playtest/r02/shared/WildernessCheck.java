package com.feralenterprises.raccoon.playtest.r02.shared;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * WILD-001: what a setup would mean in the Wilderness for the signed-in account. It only reports: nothing here changes,
 * removes or replaces any item, and a setup is never claimed compliant while any critical fact is unknown.
 */
public final class WildernessCheck {
	/** The overall reading, from the most to the least severe. */
	public enum Verdict {
		/** A Never Risk item (or a variant of one) is in the setup: never allowed, whatever the budget or protection. */
		NEVER_RISK_CONFLICT("Never Risk item in this setup"),
		/** The estimated loss exceeds the budget in at least one counted scenario. */
		OVER_BUDGET("Over your GP-loss budget"),
		/** A price, an item's death outcome or the evidence is unknown, or the range straddles the budget: not compliant. */
		UNKNOWN("Risk unknown: not treated as safe"),
		/** No budget is set: the estimate is shown but nothing is certified. */
		NO_BUDGET("No GP-loss budget set"),
		/** Every counted scenario's highest estimated loss is within the budget. */
		WITHIN_BUDGET("Within your GP-loss budget");
		public final String label;
		Verdict(String label) { this.label = label; }
	}

	/** One death scenario's estimated GP loss, as a range; {@code low}/{@code high} are null when unknown. */
	public static final class Scenario {
		public final String label;
		public final Long low, high;
		public final String unknown;

		public Scenario(String label, Long low, Long high, String unknown) {
			this.label = label; this.low = low; this.high = high; this.unknown = unknown == null ? "" : unknown;
		}

		public boolean known() { return low != null && high != null; }
	}

	public final Verdict verdict;
	/** Names of Never Risk items (or variants) in the setup. */
	public final List<String> neverRisk;
	/** Names of setup items not found in the bank, inventory or worn items now (stale or unavailable). */
	public final List<String> unavailable;
	public final List<Scenario> scenarios;
	/** The account's GP-loss budget, or null when not set. */
	public final Long budget;
	/** Why the estimate is unknown or uncertain (empty when known). */
	public final List<String> unknowns;

	public WildernessCheck(Verdict verdict, List<String> neverRisk, List<String> unavailable, List<Scenario> scenarios, Long budget,
			List<String> unknowns) {
		this.verdict = java.util.Objects.requireNonNull(verdict);
		this.neverRisk = Collections.unmodifiableList(new ArrayList<>(neverRisk));
		this.unavailable = Collections.unmodifiableList(new ArrayList<>(unavailable));
		this.scenarios = Collections.unmodifiableList(new ArrayList<>(scenarios));
		this.budget = budget;
		this.unknowns = Collections.unmodifiableList(new ArrayList<>(unknowns));
	}
}
