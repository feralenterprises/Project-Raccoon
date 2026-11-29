package com.feralenterprises.raccoon.playtest.r02.panel.activity;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;

/** P0-01 test access: Activity's data-details wording per scope. */
public final class ActivityAccess {
	private ActivityAccess() { }

	public static String dataDetails(AccountScope scope) { return ActivityModel.dataDetails(scope); }
}
