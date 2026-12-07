package com.feralenterprises.raccoon.playtest.r02.panel.home;

import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.objective.Objective;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveProgress;
import com.feralenterprises.raccoon.playtest.r02.objective.Objectives;
import com.feralenterprises.raccoon.playtest.r02.objective.PersonalGoal;
import com.feralenterprises.raccoon.playtest.r02.panel.home.AdventureUi.Art;
import com.feralenterprises.raccoon.playtest.r02.panel.home.AdventureUi.Label;
import com.feralenterprises.raccoon.playtest.r02.panel.home.AdventureUi.Row;
import com.feralenterprises.raccoon.playtest.r02.panel.home.AdventureUi.Section;
import com.feralenterprises.raccoon.playtest.r02.panel.home.AdventureUi.Style;
import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteContext;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.layout.StackLayout;
import com.feralenterprises.raccoon.ui.lifecycle.Disposable;
import com.feralenterprises.raccoon.ui.shell.RouteRequest;
import java.awt.Dimension;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.border.EmptyBorder;

/** The normal Home route. Only signed-in live snapshots may add personal rows. */
final class HomeDashboard extends JPanel implements HeightForWidth, Disposable {
	private final RouteContext context;
	private final Art art;
	private final Section spotlight, dashboard, tips;
	private final Label signIn;
	private final Runnable stopActivity, stopObjectives;
	private final Runnable layoutChanged = this::relayout;
	private final Timer clock = new Timer(60_000, e -> refresh());
	private List<Entry> lastSpotlight = List.of(), lastDashboard = List.of(), lastTip = List.of();
	private boolean refreshQueued, disposed;
	private Row activityRow;

	HomeDashboard(RouteContext context, HomeInputs inputs) {
		super(new StackLayout(7));
		this.context = context;
		art = new Art(inputs.stone, inputs.wood, inputs.plaster);
		setName("home");
		setOpaque(false);
		spotlight = section("home-win", "Biggest Win of the Week", true);
		dashboard = section("home-dashboard", "Account dashboard", false);
		tips = section("home-tips", "Did You Know?", false);
		signIn = new Label(context.ui(), "Sign in to see your activity, account reminders, and achievements.",
			Style.SMALL, AdventureUi.HEAD);
		signIn.setName("home-sign-in");
		signIn.setBorder(new EmptyBorder(6, 7, 4, 7));
		add(signIn);
		add(spotlight);
		add(dashboard);
		add(tips);

		context.onSnapshot(s -> scheduleRefresh());
		stopActivity = context.activityFeed().onChange(this::scheduleRefresh);
		stopObjectives = context.objectives().onChange(this::scheduleRefresh);
		context.ui().addChangeListener(layoutChanged);
		refresh();
	}

	@Override public void addNotify() {
		super.addNotify();
		scheduleRefresh();
		clock.start();
	}

	@Override public void removeNotify() {
		clock.stop();
		super.removeNotify();
	}

	@Override public void dispose() {
		disposed = true;
		clock.stop();
		stopActivity.run();
		stopObjectives.run();
		context.ui().removeChangeListener(layoutChanged);
	}

	private void scheduleRefresh() {
		if (refreshQueued || disposed) return;
		refreshQueued = true;
		SwingUtilities.invokeLater(() -> {
			refreshQueued = false;
			if (!disposed) refresh();
		});
	}

	private Section section(String id, String title, boolean feature) {
		Section s = new Section(context.ui(), art, title, null, feature, false);
		s.setName(id);
		return s;
	}

	private void refresh() {
		Instant now = Instant.now();
		FixtureSnapshot snapshot = context.snapshot();
		boolean personal = snapshot.scope().live();
		signIn.setVisible(!personal);
		List<Entry> winRows = new ArrayList<>();
		List<Entry> rows = new ArrayList<>();
		if (personal) {
			Objectives.Board board = context.objectives().board();
			List<ObjectiveProgress> goals = snapshot.scope().account().equals(board.account) ? board.entries : List.of();
			var history = HomeHighlights.history(snapshot);
			HomeHighlights.Win win = HomeHighlights.win(goals, history, context.registry(), now);
			if (win != null)
				winRows.add(new Entry("home-win-link", win.title, win.detail, null, 0,
					RouteRequest.of(RouteId.FILES.id(), win.link, win.id)));
			addActivity(rows, snapshot);
			HomeHighlights.Improvement improvement = HomeHighlights.improvement(history, now);
			if (improvement != null)
				rows.add(new Entry("home-improvement", improvement.percent + "% shorter Ræun laps",
					"Compared with your earlier timed laps", improvement.evidence, 11849, null));
			List<HomeReminders.Row> reminders = HomeReminders.rows(snapshot, now);
			if (!reminders.isEmpty()) {
				rows.add(new Entry("home-maintenance-heading", "Account upkeep", null, null, 0, null));
				for (HomeReminders.Row reminder : reminders)
					rows.add(new Entry("home-maintenance", reminder.title, reminder.text, reminder.detail, reminder.itemId, null));
			}
			ActivityFeed.View view = context.activityFeed().view();
			String activity = view != null && view.active && snapshot.scope().account().equals(view.account) ? view.activityId : null;
			Objectives.GoalSummary personalGoal = snapshot.scope().account().equals(board.account)
				? board.activeGoal(activity).orElse(null) : null;
			if (personalGoal != null) addPersonalGoal(rows, personalGoal);
			else addGoal(rows, snapshot, goals);
			rows.add(new Entry("home-profile-action", "Account Capture", null, null, 0, RouteRequest.of(RouteId.CAPTURE.id())));
		}
		HomeTips.Tip tip = HomeTips.at(now);
		lastSpotlight = replace(spotlight, lastSpotlight, winRows);
		lastDashboard = replace(dashboard, lastDashboard, rows);
		lastTip = replace(tips, lastTip, List.of(new Entry("home-tip", tip.title, null, tip.answer, tip.itemId, null)));
	}

	private void addActivity(List<Entry> rows, FixtureSnapshot snapshot) {
		ActivityFeed.View view = context.activityFeed().view();
		// The feed can still hold the previous login's last publication while the new scope mounts.
		if (view == null || !snapshot.scope().account().equals(view.account) || view.title.isBlank()) {
			rows.add(new Entry("home-activity", "Current Activity", "Waiting for activity evidence", null, 0,
				RouteRequest.of(RouteId.ACTIVITY.id())));
			return;
		}
		String summary = view.active ? view.title : view.state.isBlank() ? "Last seen · " + view.title : view.state + " · " + view.title;
		if (view.active && view.attributedXp != null && view.attributedXp > 0)
			summary += " · " + HomeModel.fmt(view.attributedXp) + " XP";
		rows.add(new Entry("home-activity", "Current Activity", summary, null, view.iconItemId,
			RouteRequest.of(RouteId.ACTIVITY.id())));
	}

	private static void addPersonalGoal(List<Entry> rows, Objectives.GoalSummary goal) {
		String unit = goal.metric == PersonalGoal.Metric.SKILL_LEVEL || goal.metric == PersonalGoal.Metric.XP_GAIN ? " XP" : "";
		String value = goal.progress == null ? "Waiting for evidence" : progress(goal.progress, goal.target, unit);
		if (goal.progress != null && !goal.evidenceAvailable) value += " · Waiting for evidence";
		rows.add(new Entry("home-goal", goal.title, value, null, 0, goal.destination));
	}

	private static void addGoal(List<Entry> rows, FixtureSnapshot snapshot, List<ObjectiveProgress> goals) {
		ObjectiveProgress goal = goals.stream().filter(g -> g.objective.state == Objective.State.ACTIVE && !g.complete())
			.findFirst().orElse(null);
		if (goal == null) return;
		String progress = "Progress unverified";
		if (goal.objective.requirements.size() == 1) {
			Objective.Requirement requirement = goal.objective.requirements.get(0);
			if (requirement.kind == Objective.Requirement.Kind.SKILL_XP) {
				var xp = snapshot.skill(requirement.key).exactXp();
				if (HomeReminders.current(xp)) progress = progress(xp.value(), requirement.target, " XP");
			} else if (requirement.kind == Objective.Requirement.Kind.COUNT) {
				var count = snapshot.officialKc(requirement.key);
				if (HomeReminders.current(count)) progress = progress(count.value(), requirement.target, "");
			}
		}
		int verified = 0, relevant = 0;
		for (ObjectiveProgress.Line line : goal.lines) {
			if (line.iconItemId <= 0 || line.need == null) continue;
			relevant++;
			if (line.state == ObjectiveProgress.LineState.MET) verified++;
		}
		if (relevant > 0 && verified > 0) progress = progress(verified, relevant, " items verified");
		rows.add(new Entry("home-goal", goal.objective.title, progress, null, 0,
			RouteRequest.of(RouteId.FILES.id(), RouteRequest.Param.OBJECTIVE, goal.objective.id)));
	}

	static String progress(long current, long target, String unit) {
		if (current < 0 || target <= 0) return "Progress unverified";
		if (current >= target) return HomeModel.fmt(current) + unit + " (target " + HomeModel.fmt(target) + " met)";
		return HomeModel.fmt(current) + " / " + HomeModel.fmt(target) + unit;
	}

	private List<Entry> replace(Section section, List<Entry> before, List<Entry> entries) {
		if (before.equals(entries) && section.isVisible() == !entries.isEmpty()) return before;
		if (section == dashboard && activityRow != null && before.size() == entries.size()
				&& !entries.isEmpty() && before.subList(1, before.size()).equals(entries.subList(1, entries.size()))) {
			Entry activity = entries.get(0);
			var icon = activity.itemId > 0 ? context.assets().item(activity.itemId) : null;
			activityRow.set(activity.title, activity.subtitle, null, icon, activity.title);
			activityRow.setIconless(icon == null);
			relayout();
			return List.copyOf(entries);
		}
		if (section == dashboard) activityRow = null;
		section.body.removeAll();
		List<JComponent> components = new ArrayList<>();
		for (Entry entry : entries) {
			if (entry.id.equals("home-maintenance-heading")) {
				Label heading = new Label(context.ui(), entry.title, Style.SMALL, AdventureUi.HEAD);
				heading.setBorder(new EmptyBorder(6, 7, 1, 7));
				components.add(heading);
				continue;
			}
			var icon = entry.itemId > 0 ? context.assets().item(entry.itemId) : null;
			Runnable open = entry.link == null ? null : () -> navigate(entry.link);
			Row row = new Row(context.ui(), icon, null, entry.title, entry.subtitle, null,
				"›", entry.detail, open);
			row.setName(entry.id);
			row.setIconless(icon == null);
			if (entry.id.equals("home-activity")) activityRow = row;
			if (section == spotlight) row.setTitleColor(new java.awt.Color(0xf3ca75));
			row.setToolTipText(entry.detail);
			components.add(row);
		}
		if (!components.isEmpty()) section.body.add(AdventureUi.rows(components.toArray(new JComponent[0])));
		section.setVisible(!components.isEmpty());
		relayout();
		return List.copyOf(entries);
	}

	private void navigate(RouteRequest link) {
		RouteId route = RouteId.of(link.route());
		if (link.hasParam()) context.navigate(route, link.param(), link.paramId());
		else context.navigate(route);
	}

	private void relayout() { revalidate(); repaint(); }

	@Override public int heightForWidth(int width) { return ((StackLayout) getLayout()).heightForWidth(this, width); }

	@Override public Dimension getPreferredSize() {
		int width = getWidth() > 0 ? getWidth() : 225;
		return new Dimension(width, heightForWidth(width));
	}

	private static final class Entry {
		final String id, title, subtitle, detail;
		final int itemId;
		final RouteRequest link;

		Entry(String id, String title, String subtitle, String detail, int itemId, RouteRequest link) {
			this.id = id;
			this.title = title;
			this.subtitle = subtitle;
			this.detail = detail;
			this.itemId = itemId;
			this.link = link;
		}

		@Override public boolean equals(Object other) {
			if (!(other instanceof Entry)) return false;
			Entry entry = (Entry) other;
			return itemId == entry.itemId && id.equals(entry.id) && title.equals(entry.title)
				&& Objects.equals(subtitle, entry.subtitle) && Objects.equals(detail, entry.detail) && Objects.equals(link, entry.link);
		}

		@Override public int hashCode() { return Objects.hash(id, title, subtitle, detail, itemId, link); }
	}
}
