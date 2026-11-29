package com.feralenterprises.raccoon.playtest.r02.panel.activity;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;

/** P0-01 test access: Activity's data-details wording per scope. */
public final class ActivityAccess {
	private ActivityAccess() { }

	public static String dataDetails(AccountScope scope) { return ActivityModel.dataDetails(scope); }

	/** Owner native finding (R02 combat recovery): a live account's status tag, footer and title (no activity observed). */
	public static String[] liveTags(com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot s) {
		ActivityModel m = ActivityModel.of(s, null, null, java.time.Instant.EPOCH);
		return new String[] {m.sourceTag, String.valueOf(m.footer), m.title, String.valueOf(m.state)};
	}

	/** R02 Current Activity B2: the page's model for an engine view (title, state, first line, footer). */
	public static String[] tracked(com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot s,
			com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed.View v) {
		ActivityModel m = ActivityModel.of(s, null, null, java.time.Instant.EPOCH, v);
		String line = m.lines.isEmpty() ? "" : m.lines.get(0).label + "=" + m.lines.get(0).value;
		return new String[] {m.title, String.valueOf(m.state), line, String.valueOf(m.footer), m.sourceTag};
	}
}
