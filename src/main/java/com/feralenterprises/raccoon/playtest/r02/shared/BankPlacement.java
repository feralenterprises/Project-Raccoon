package com.feralenterprises.raccoon.playtest.r02.shared;

/** Profile preference and the last result reported by the bank UI for the open bank. */
public interface BankPlacement {
	enum Preference {
		AUTO("Side-tab rail (Auto)"), HEADER("Bank header");
		public final String label;
		Preference(String label) { this.label = label; }
	}

	enum Effective {
		RAIL("Side-tab rail"), HEADER("Bank header"), UNAVAILABLE("Unavailable");
		public final String label;
		Effective(String label) { this.label = label; }
	}

	final class Status {
		public final Effective bestInBank, prePot;
		public Status(Effective bestInBank, Effective prePot) {
			this.bestInBank = bestInBank;
			this.prePot = prePot;
		}
	}

	/** Null means the active configuration profile is unavailable. */
	Preference preference();
	boolean setPreference(Preference preference);
	/** Null means there is no current bank placement to show. */
	Status effective();
}
