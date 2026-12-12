package com.feralenterprises.raccoon.playtest.r02.panel.home;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.ArchiveRecord;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.ActivityObservation;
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
import com.feralenterprises.raccoon.ui.shell.RouteAware;
import com.feralenterprises.raccoon.ui.shell.RouteRequest;
import java.awt.Dimension;
import java.awt.event.HierarchyEvent;
import java.awt.image.BufferedImage;
import com.feralenterprises.raccoon.playtest.r02.panel.activity.ActivityInputs;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveText;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Objects;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;

/** The normal Home route. Only signed-in live snapshots may add personal rows. */
final class HomeDashboard extends JPanel implements HeightForWidth, Disposable, RouteAware {
	private final RouteContext context;
	private final Art art;
	private final BufferedImage rogue = ActivityInputs.bundledRogue();
	private final SectionRows spotlight, dashboard, tips;
	private final Label signIn;
	private final Runnable layoutChanged = this::relayout;
	private final Runnable itemSpriteLoaded = this::repaint;
	private AccountScope renderedScope;
	private boolean showingRefreshQueued, disposed;
	private final Runnable stopActivityFeed;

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
		add(spotlight.section);
		add(dashboard.section);
		add(tips.section);

		context.ui().addChangeListener(layoutChanged);
		addHierarchyListener(event -> {
			if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing())
				refreshWhenSidebarOpens();
		});
		// Re-test 2026-12-12: Home stayed on its pre-login layout (no upkeep rows, "Waiting for activity evidence" with
		// the bank open) until it was navigated to again. While shown, it follows the shared snapshot and activity feed;
		// hidden, it refreshes when shown, as before. Coalesced like the showing refresh.
		context.onSnapshot(s -> { if (isShowing()) refreshWhenSidebarOpens(); });
		stopActivityFeed = context.activityFeed().onChange(() -> { if (isShowing()) refreshWhenSidebarOpens(); });
	}

	@Override public void routeShown(RouteRequest request, boolean returning) {
		// A route mount can also fire SHOWING_CHANGED. One refresh is enough.
		showingRefreshQueued = false;
		if (!disposed && (!isDisplayable() || isShowing())) refresh();
	}

	@Override public void dispose() {
		disposed = true;
		context.ui().removeChangeListener(layoutChanged);
		stopActivityFeed.run();
	}

	private void refreshWhenSidebarOpens() {
		if (showingRefreshQueued || disposed) return;
		showingRefreshQueued = true;
		SwingUtilities.invokeLater(() -> {
			if (!showingRefreshQueued) return;
			showingRefreshQueued = false;
			if (!disposed && isShowing()) refresh();
		});
	}

	private SectionRows section(String id, String title, boolean feature) {
		Section section = new Section(context.ui(), art, title, null, feature, false);
		section.setName(id);
		return new SectionRows(section, feature);
	}

	private void refresh() {
		Instant now = Instant.now();
		FixtureSnapshot snapshot = context.snapshot();
		if (!snapshot.scope().equals(renderedScope)) {
			spotlight.clear();
			dashboard.clear();
			renderedScope = snapshot.scope();
		}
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
				winRows.add(winEntry(win, history, goals));
			ActivityFeed.View view = context.activityFeed().view();
			addActivity(rows, snapshot, view);
			HomeHighlights.Improvement improvement = HomeHighlights.improvement(history, now);
			if (improvement != null)
				rows.add(new Entry("home-improvement", improvement.percent + "% shorter Ræun laps",
					"Compared with your earlier timed laps", improvement.evidence, 0, null, "agility", "prison_of_raeun"));
			List<HomeReminders.Row> reminders = HomeReminders.rows(snapshot, now);
			if (!reminders.isEmpty()) {
				rows.add(new Entry("home-maintenance-heading", "Account upkeep", null, null, 0, null));
				for (HomeReminders.Row reminder : reminders)
					rows.add(new Entry("home-maintenance", reminder.title, reminder.text, reminder.detail, reminder.itemId, null));
			}
			String activity = view != null && view.active && snapshot.scope().account().equals(view.account) ? view.activityId : null;
			Objectives.GoalSummary personalGoal = snapshot.scope().account().equals(board.account)
				? board.activeGoal(activity).orElse(null) : null;
			if (personalGoal != null) addPersonalGoal(rows, personalGoal, goals);
			else addGoal(rows, goals);
			for (HomeProgress.Row row : HomeProgress.rows(snapshot, context.registry())) {
				rows.add(new Entry(row.id, row.title, row.summary, row.detail, row.itemId, null, row.skill, null));
			}
		}
		HomeTips.Tip tip = HomeTips.at(now);
		spotlight.update(winRows);
		dashboard.update(rows);
		tips.update(List.of(new Entry("home-tip", tip.title, null, tip.answer, tip.itemId, null)));
	}

	private void addActivity(List<Entry> rows, FixtureSnapshot snapshot, ActivityFeed.View view) {
		if (snapshot.activity().mode() == ActivityObservation.Mode.BANKING) {
			rows.add(new Entry("home-activity", "Current Activity", "Banking", null, 0,
				RouteRequest.of(RouteId.ACTIVITY.id())));
			return;
		}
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
			RouteRequest.of(RouteId.ACTIVITY.id()), activitySkill(view.activityId), view.activityId));
	}

	private static void addPersonalGoal(List<Entry> rows, Objectives.GoalSummary goal, List<ObjectiveProgress> goals) {
		String unit = goal.metric == PersonalGoal.Metric.SKILL_LEVEL || goal.metric == PersonalGoal.Metric.XP_GAIN ? " XP" : "";
		String value = goal.progress == null ? "Waiting for evidence" : progress(goal.progress, goal.target, unit);
		if (goal.progress != null && !goal.evidenceAvailable) value += " · Waiting for evidence";
		ObjectiveProgress source = goals.stream().filter(entry -> entry.objective.id.equals(goal.id)).findFirst().orElse(null);
		rows.add(goalEntry("home-goal", goal.title, value, goal.destination, source));
	}

	private static void addGoal(List<Entry> rows, List<ObjectiveProgress> goals) {
		ObjectiveProgress goal = goals.stream().filter(g -> g.objective.state == Objective.State.ACTIVE && !g.complete())
			.findFirst().orElse(null);
		if (goal == null) return;
		String progress = ObjectiveText.summary(goal);
		rows.add(goalEntry("home-goal", goal.objective.title, progress,
			RouteRequest.of(RouteId.FILES.id(), RouteRequest.Param.OBJECTIVE, goal.objective.id), goal));
	}

	static String progress(long current, long target, String unit) {
		if (current < 0 || target <= 0) return "Progress unverified";
		if (current >= target) return HomeModel.fmt(current) + unit + " (target " + HomeModel.fmt(target) + " met)";
		return HomeModel.fmt(current) + " / " + HomeModel.fmt(target) + unit;
	}

	private static String activitySkill(String activity) {
		if ("prison_of_raeun".equals(activity)) return "agility";
		return activity;
	}

	private static Entry winEntry(HomeHighlights.Win win, List<ArchiveRecord> history, List<ObjectiveProgress> goals) {
		RouteRequest link = RouteRequest.of(RouteId.FILES.id(), win.link, win.id);
		if (win.link == RouteRequest.Param.OBJECTIVE) {
			ObjectiveProgress goal = goals.stream().filter(g -> g.objective.id.equals(win.id)).findFirst().orElse(null);
			return goalEntry("home-win-link", win.title, win.detail, link, goal);
		}
		ArchiveRecord record = history.stream().filter(r -> r.id().equals(win.id)).findFirst().orElse(null);
		return new Entry("home-win-link", win.title, win.detail, null, 0, link,
			record == null ? null : activitySkill(record.activityKey()), record == null ? null
				: "prison_of_raeun".equals(record.activityKey()) ? record.activityKey() : record.encounterKey());
	}

	private static Entry goalEntry(String id, String title, String subtitle, RouteRequest link, ObjectiveProgress goal) {
		int itemId = 0;
		String skill = null, encounter = null;
		if (goal != null) {
			for (ObjectiveProgress.Line line : goal.lines) {
				if (line.iconItemId > 0) { itemId = line.iconItemId; break; }
			}
			for (Objective.Requirement requirement : goal.objective.requirements) {
				if (requirement.kind == Objective.Requirement.Kind.SKILL_XP) skill = requirement.key;
				else if (requirement.kind == Objective.Requirement.Kind.COUNT) encounter = requirement.key;
			}
			if (goal.objective.goal != null) {
				var metric = goal.objective.goal.metric;
				if (metric == PersonalGoal.Metric.RAEUN_TREASURE || metric == PersonalGoal.Metric.RAEUN_LAPS)
					skill = "agility";
			}
		}
		return new Entry(id, title, subtitle, null, itemId, link, skill, encounter);
	}

	private BufferedImage icon(Entry entry) {
		if (rogue != null && "prison_of_raeun".equals(entry.portrait)) return rogue;
		var assets = context.assets();
		BufferedImage image = entry.itemId > 0 ? assets.item(entry.itemId) : null;
		if (image == null && entry.itemId > 0) image = context.ui().assets().itemIcon(entry.itemId, 1, itemSpriteLoaded);
		if (image == null && entry.portrait != null) image = assets.portrait(entry.portrait);
		if (image == null && entry.skill != null) image = assets.skillIcon(entry.skill);
		// No letter tiles: record keys like slayer-task use the skill's icon, Banking the coins, progress the overall icon.
		if (image == null && entry.skill != null && entry.skill.startsWith("slayer")) image = assets.skillIcon("slayer");
		if (image == null && "home-activity".equals(entry.id))
			image = "Banking".equals(entry.subtitle) ? context.ui().assets().itemIcon(995, 10000, itemSpriteLoaded) : assets.skillIcon("overall");
		if (image == null && entry.id.contains("progress")) image = assets.skillIcon("overall");
		return image;
	}

	/** Reconcile the visible components by subject, not by index: updates must not destroy open rows or focus. */
	private final class SectionRows {
		final Section section;
		final JPanel content = AdventureUi.rows();
		final boolean feature;
		final Map<String, MountedEntry> mounted = new LinkedHashMap<>();

		SectionRows(Section section, boolean feature) {
			this.section = section;
			this.feature = feature;
			section.body.add(content);
			section.setVisible(false);
		}

		void clear() {
			content.removeAll();
			mounted.clear();
		}

		void update(List<Entry> entries) {
			Set<String> retained = new HashSet<>();
			boolean changed = section.isVisible() != !entries.isEmpty();
			for (int i = 0; i < entries.size(); i++) {
				Entry entry = entries.get(i);
				String key = entry.key();
				retained.add(key);
				MountedEntry row = mounted.get(key);
				if (row == null) {
					row = new MountedEntry(entry, feature);
					mounted.put(key, row);
					content.add(row.component);
					changed = true;
				} else if (row.update(entry)) {
					changed = true;
				}
				if (content.getComponentZOrder(row.component) != i) {
					content.setComponentZOrder(row.component, i);
					changed = true;
				}
			}
			var iterator = mounted.entrySet().iterator();
			while (iterator.hasNext()) {
				var entry = iterator.next();
				if (!retained.contains(entry.getKey())) {
					content.remove(entry.getValue().component);
					iterator.remove();
					changed = true;
				}
			}
			if (!changed) return;
			AdventureUi.markLast(content);
			section.setVisible(!entries.isEmpty());
			relayout();
		}
	}

	private final class MountedEntry {
		final JComponent component;
		Entry current;
		BufferedImage currentIcon;

		MountedEntry(Entry entry, boolean feature) {
			current = entry;
			if (entry.id.equals("home-maintenance-heading")) {
				Label heading = new Label(context.ui(), entry.title, Style.SMALL, AdventureUi.HEAD);
				heading.setBorder(new EmptyBorder(6, 7, 1, 7));
				component = heading;
			} else {
				currentIcon = icon(entry);
				Row row = new Row(context.ui(), currentIcon, entry.title, entry.title, entry.subtitle, null,
					"›", entry.detail, () -> { if (current.link != null) navigate(current.link); });
				if (feature) row.setTitleColor(new java.awt.Color(0xf3ca75));
				row.setToolTipText(entry.detail);
				component = row;
			}
			component.setName(entry.id);
		}

		boolean update(Entry entry) {
			if (!(component instanceof Row)) return false;
			if (current.equals(entry) && currentIcon != null) return false;
			var nextIcon = icon(entry);
			if (current.equals(entry) && currentIcon == nextIcon) return false;
			current = entry;
			currentIcon = nextIcon;
			Row row = (Row) component;
			row.set(entry.title, entry.subtitle, null, currentIcon, entry.title);
			row.setDetailText(entry.detail);
			row.setToolTipText(entry.detail);
			return true;
		}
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
		final String id, title, subtitle, detail, skill, portrait;
		final int itemId;
		final RouteRequest link;

		Entry(String id, String title, String subtitle, String detail, int itemId, RouteRequest link) {
			this(id, title, subtitle, detail, itemId, link, null, null);
		}

		Entry(String id, String title, String subtitle, String detail, int itemId, RouteRequest link, String skill, String portrait) {
			this.skill = skill;
			this.portrait = portrait;
			this.id = id;
			this.title = title;
			this.subtitle = subtitle;
			this.detail = detail;
			this.itemId = itemId;
			this.link = link;
		}

		String key() { return id.equals("home-maintenance") ? id + ":" + title : id; }

		@Override public boolean equals(Object other) {
			if (!(other instanceof Entry)) return false;
			Entry entry = (Entry) other;
			return itemId == entry.itemId && id.equals(entry.id) && title.equals(entry.title)
				&& Objects.equals(subtitle, entry.subtitle) && Objects.equals(detail, entry.detail) && Objects.equals(link, entry.link)
				&& Objects.equals(skill, entry.skill) && Objects.equals(portrait, entry.portrait);
		}

		@Override public int hashCode() { return Objects.hash(id, title, subtitle, detail, itemId, link, skill, portrait); }
	}
}
