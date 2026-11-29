package com.feralenterprises.raccoon.playtest.r02.panel.bank;

import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures;

/** P0-01 test access: Bank Memory's account line. */
public final class BankAccess {
	private BankAccess() { }

	/** "id|name|category|price" per row, in ID order, then the value note last. */
	public static java.util.List<String> rows(FixtureSnapshot s) {
		BankModel m = BankModel.of(s, TestFixtures.registry(), RetainedBankRegression.inputs());
		java.util.List<String> out = new java.util.ArrayList<>();
		if (m.items != null) for (BankModel.Row r : m.items) out.add(r.id + "|" + r.name + "|" + r.category + "|" + r.unitPrice);
		out.add(m.valueNote);
		return out;
	}

	public static String accountNote(FixtureSnapshot s) { return BankModel.of(s, TestFixtures.registry(), RetainedBankRegression.inputs()).accountNote; }
}
