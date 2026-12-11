package com.feralenterprises.raccoon.playtest.r02.panel.activity;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveProgress;
import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Read-only public view of {@link ActivityModel} for alternative Current Activity presentations (Living Gielinor).
 * Every rule stays in ActivityModel, RaeunSections and ObjectiveSections: this class only exposes their results, so
 * the live feed's wording, evidence tags, warming-up states, replay rules and Ræun course sections are identical in
 * every presentation.
 */
public final class ActivityModelView {
	public static final class LineView {
		private final String label, value;
		LineView(String label, String value) { this.label = label; this.value = value; }
		public String label() { return label; }
		/** Null means unavailable, never zero. */
		public String value() { return value; }
	}

	public static final class MetricView {
		private final String label, quality;
		private final Long value;
		MetricView(ActivityModel.Metric m) { label = m.label; quality = m.quality; value = m.value; }
		public String label() { return label; }
		public String quality() { return quality; }
		public Long value() { return value; }
	}

	public static final class SectionView {
		private final String id, heading, note;
		private final List<LineView> lines;
		SectionView(String id, String heading, List<ActivityModel.Line> lines, String note) {
			this.id = id; this.heading = heading; this.note = note; this.lines = convert(lines);
		}
		public String id() { return id; }
		public String heading() { return heading; }
		public String note() { return note; }
		public List<LineView> lines() { return lines; }
	}

	private final ActivityModel m;
	private final AccountScope scope;

	private ActivityModelView(ActivityModel m, AccountScope scope) { this.m = m; this.scope = scope; }

	/** The same model the standard page builds; {@code inputs} may be null for live and signed-out scopes. */
	public static ActivityModelView of(FixtureSnapshot s, Registry registry, ActivityInputs inputs, Instant now, ActivityFeed.View tracked) {
		return new ActivityModelView(ActivityModel.of(s, registry, inputs, now, tracked), s.scope());
	}

	public String kind() { return m.kind; }
	public String title() { return m.title; }
	public String subtitle() { return m.subtitle; }
	public String status() { return m.status; }
	public String heading() { return m.heading; }
	public String coverage() { return m.coverage; }
	public String sourceTag() { return m.sourceTag; }
	public String activityId() { return m.activityId; }
	public boolean active() { return m.state == ActivityModel.State.ACTIVE; }
	public boolean unavailable() { return m.state == ActivityModel.State.UNAVAILABLE; }
	public List<String> notes() { return m.notes; }
	public List<LineView> lines() { return convert(m.lines); }

	public List<MetricView> metrics() {
		List<MetricView> out = new ArrayList<>();
		for (ActivityModel.Metric x : m.metrics) out.add(new MetricView(x));
		return out;
	}

	/** Prison of Ræun course sections in the standard page's order (empty for every other activity). */
	public List<SectionView> sections() {
		List<SectionView> out = new ArrayList<>();
		ActivityFeed.Course c = m.course;
		if (c == null || m.state == ActivityModel.State.UNAVAILABLE) return out;
		out.add(new SectionView("activity-raeun-now", "Right now", RaeunSections.now(c), null));
		out.add(new SectionView("activity-raeun-laps", "Laps", RaeunSections.laps(c), null));
		out.add(new SectionView("activity-raeun-split", "Hands-on vs AFK", RaeunSections.split(c), null));
		out.add(new SectionView("activity-raeun-chest", "Reward chest", RaeunSections.chest(c), null));
		List<ActivityModel.Line> history = RaeunSections.history(c);
		if (!history.isEmpty()) out.add(new SectionView("activity-raeun-history", "Lap history", history, RaeunSections.historyNote(c)));
		return out;
	}

	/** Data details lines: the scope's wording, course notes and diagnostics, as the standard page shows them. */
	public List<String> details() {
		List<String> out = new ArrayList<>();
		out.add(m.course == null ? ActivityModel.DATA_DETAILS_2 : "Course metrics follow the activity session. Finished records are available in Feral Files.");
		if (m.course != null) {
			if (m.coverage != null) out.add(m.coverage);
			out.add(RaeunSections.PACE_NOTE);
			out.add(RaeunSections.SPLIT_NOTE);
			out.add(RaeunSections.CHEST_NOTE);
			out.addAll(m.diagnostics);
			out.addAll(RaeunSections.diagnostics(m.course));
		}
		return out;
	}

	public String dataDetails() { return ActivityModel.dataDetails(scope); }

	/** The compact objective lines the standard page shows under each objective. */
	public static List<LineView> goalLines(ObjectiveProgress p) { return convert(ObjectiveSections.lines(p)); }

	/** The note the standard page shows under its Objectives card. */
	public static String objectivesNote(List<ObjectiveProgress> entries) { return ObjectiveSections.note(entries); }

	private static List<LineView> convert(List<ActivityModel.Line> lines) {
		List<LineView> out = new ArrayList<>();
		for (ActivityModel.Line l : lines) out.add(new LineView(l.label, l.value));
		return out;
	}
}
