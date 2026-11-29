package com.feralenterprises.raccoon.playtest.r02.panel.bank;

import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures;

/** P0-01 test access: Bank Memory's account line. */
public final class BankAccess {
	private BankAccess() { }

	public static String accountNote(FixtureSnapshot s) { return BankModel.of(s, TestFixtures.registry(), RetainedBankRegression.inputs()).accountNote; }
}
