package com.feralenterprises.raccoon.playtest.r02.shared;

import java.util.List;

/** A Pre-Pot layout and the headings for its reserved blank rows. */
public final class BankShelf {
	public static final class Heading {
		public final String label;
		/** Zero-based row in the bank layout. */
		public final int row;

		public Heading(String label, int row) {
			this.label = label;
			this.row = row;
		}
	}

	private final int[] items;
	public final List<Heading> headings;

	public BankShelf(int[] items, List<Heading> headings) {
		this.items = items.clone();
		this.headings = List.copyOf(headings);
	}

	public int[] items() { return items.clone(); }
}
