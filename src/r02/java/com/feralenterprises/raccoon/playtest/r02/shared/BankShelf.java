package com.feralenterprises.raccoon.playtest.r02.shared;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/** A Pre-Pot layout and the headings for its reserved blank rows. */
public final class BankShelf {
	public static final class Heading {
		public final String label, detail;
		/** Zero-based row in the bank layout. */
		public final int row;

		public Heading(String label, int row) {
			this(label, row, null);
		}

		public Heading(String label, int row, String detail) {
			this.label = Objects.requireNonNull(label);
			this.row = row;
			this.detail = detail;
		}

		@Override public boolean equals(Object other) {
			if (!(other instanceof Heading)) return false;
			Heading h = (Heading) other;
			return row == h.row && label.equals(h.label) && Objects.equals(detail, h.detail);
		}

		@Override public int hashCode() { return Objects.hash(label, row, detail); }
	}

	private final int[] items;
	public final List<Heading> headings;
	/** Rows reserved per planner category, including those now empty in this opening. */
	public final List<Integer> allocatedRows;

	public BankShelf(int[] items, List<Heading> headings) { this(items, headings, List.of()); }

	public BankShelf(int[] items, List<Heading> headings, List<Integer> allocatedRows) {
		this.items = items.clone();
		this.headings = List.copyOf(headings);
		this.allocatedRows = List.copyOf(allocatedRows);
	}

	/** Quantities and allocation metadata alone do not change the displayed bank layout. */
	public boolean sameLayout(BankShelf other) {
		return other != null && Arrays.equals(items, other.items) && headings.equals(other.headings);
	}

	public int[] items() { return items.clone(); }
}
