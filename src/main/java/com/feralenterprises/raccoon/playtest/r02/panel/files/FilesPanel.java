package com.feralenterprises.raccoon.playtest.r02.panel.files;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.ImportedLoot;
import com.feralenterprises.raccoon.playtest.r02.objective.Objective;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveProgress;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveTemplates;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveText;
import com.feralenterprises.raccoon.playtest.r02.objective.Objectives;
import com.feralenterprises.raccoon.playtest.r02.panel.files.FilesModel.Item;
import com.feralenterprises.raccoon.playtest.r02.panel.files.FilesModel.Rec;
import com.feralenterprises.raccoon.playtest.r02.panel.home.AdventureUi;
import com.feralenterprises.raccoon.playtest.r02.panel.home.AdventureUi.Label;
import com.feralenterprises.raccoon.playtest.r02.panel.home.AdventureUi.Section;
import com.feralenterprises.raccoon.playtest.r02.panel.home.AdventureUi.Style;
import com.feralenterprises.raccoon.playtest.r02.shared.R02Assets;
import com.feralenterprises.raccoon.playtest.r02.shared.PersonalGoalDialog;
import com.feralenterprises.raccoon.playtest.r02.objective.PersonalGoal;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteContext;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.ui.component.RDropdown;
import com.feralenterprises.raccoon.ui.component.SearchField;
import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.layout.StackLayout;
import com.feralenterprises.raccoon.ui.layout.StackPanel;
import com.feralenterprises.raccoon.ui.layout.TextWrap;
import com.feralenterprises.raccoon.ui.lifecycle.Disposable;
import com.feralenterprises.raccoon.ui.shell.LocalBack;
import com.feralenterprises.raccoon.ui.shell.RouteAware;
import com.feralenterprises.raccoon.ui.shell.RouteRequest;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import javax.accessibility.AccessibleContext;
import javax.accessibility.AccessibleRole;
import javax.accessibility.AccessibleState;
import javax.accessibility.AccessibleStateSet;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;

/**
 * R02 Feral Files (frozen {@code #feral-files}): Adventurer's journal with Journal and Sessions views, a record detail
 * (Loot, Supplies, Details) as a local Back level, and typed links: a {@code SESSION} payload opens that record,
 * combat records open Boss Chronicle by encounter, the current-login card opens Current Activity. View state (mode,
 * search, filter, open detail, earlier-history fold) lives in the page and is discarded with it on a scope change.
 */
final class FilesPanel extends JPanel implements HeightForWidth, LocalBack, RouteAware, Disposable {
	static final Color TITLE = new Color(0xf0ddae), SMALL = new Color(0xc6b79b), CHEVRON = new Color(0xc9a56a), LINE_LABEL = new Color(0xcfc0a4),
		LINE_VALUE = new Color(0xf0dfb9), NOTE = new Color(0xd4bc90), RULE = new Color(0x78, 0x63, 0x41, 0x45), OK = new Color(0xb8cc94),
		OFF = new Color(0xb8b1a5), FOLD = new Color(0xe1c998), EMPTY = new Color(0xd8c9ad), METRIC = new Color(0xf1dda9), METRIC_LABEL = new Color(0xcdbd9e);

	private final RouteContext context;
	private final UiContext uiContext;
	private final FilesModel.Presentation presentation;
	private final BufferedImage stone, wood;
	private final Runnable textScaleChanged = this::render;
	private final Runnable itemSpriteLoaded = this::repaint;
	private final SearchField search;
	private final RDropdown<String> filter;
	private final StackPanel sessionList = new StackPanel(0);
	private JComponent sessionHistory;
	private FilesModel model;
	private boolean sessions, foldOpen;
	private String query = "", category = "All", detailId, detailTab = "loot";
	private ListReturn listReturn;
	private long transition;
	private int lootPage, lootItemsPage;
	private String lootSource;
	private Runnable onBackChanged = () -> { };
	/** OBJ-001: the Objectives tab and its open objective (a local detail level, like a session record). */
	private boolean objectivesMode, objectivesQueued, disposed, archivedOpen;
	/**
	 * Owner live audit 2026-12-12: a detail opened from another page (Home's Fremennik Graceful row) is that page's
	 * destination, so Back returns to that page, not to this panel's list. Cleared by any in-panel navigation.
	 */
	private boolean routed;
	private String objectiveId;
	private int levelChoice;
	private Runnable stopObjectives = () -> { };
    private final Runnable stopActivity;
    private List<Object> recentDrops = List.of();

	FilesPanel(RouteContext context, FilesModel.Presentation presentation, BufferedImage stone, BufferedImage wood) {
		super(new StackLayout(7));
		this.context = context;
		this.uiContext = context.ui();
		this.presentation = presentation;
		this.stone = stone;
		this.wood = wood;
		setName("files");
		setOpaque(true);
		setBorder(new EmptyBorder(7, 7, 2, 7));
		search = new SearchField(uiContext, "Search sessions…", q -> { query = q; renderSessionList(); });
		search.setName("files-search");
		search.getAccessibleContext().setAccessibleName("Search sessions");
		filter = new RDropdown<>(uiContext, "Session category", Arrays.asList(FilesModel.FILTERS), s -> s, s -> { category = s; renderSessionList(); });
		filter.setName("files-filter");
		sessionList.setOpaque(false);
		model = FilesModel.of(context.snapshot(), context.registry(), presentation);
		render();
		context.onSnapshot(this::onSnapshot);
        stopActivity = context.activityFeed().onChange(() -> {
            var observed = com.feralenterprises.raccoon.playtest.r02.shared.BossAcquisitions.liveDrops(context).stream()
                .map(row -> (Object) List.of(row.drop.itemId(), row.currentSession)).collect(java.util.stream.Collectors.toList());
            if (!observed.equals(recentDrops)) {
                recentDrops = observed;
                if (!disposed && detailId == null && !objectivesMode) render();
            }
        });
		uiContext.addChangeListener(textScaleChanged);
		stopObjectives = context.objectives().onChange(() -> {
			if (objectivesQueued || disposed || !objectivesMode) return;
			objectivesQueued = true;
			SwingUtilities.invokeLater(() -> { objectivesQueued = false; if (!disposed && objectivesMode) render(); });
		});
	}

	@Override public void dispose() {
		disposed = true;
		stopObjectives.run();
        stopActivity.run();
		transition++;
		listReturn = null;
		uiContext.removeChangeListener(textScaleChanged);
	}

	private void onSnapshot(FixtureSnapshot s) {
		model = FilesModel.of(s, context.registry(), presentation);
		if (detailId != null && model.record(detailId) == null) closeDetail(false);
		else render();
	}

	FilesModel model() { return model; }

	// ------------------------------------------------------------------ navigation contracts

	@Override public void routeShown(RouteRequest request, boolean returning) { routeShown(request, returning, null); }

	@Override public void routeShown(RouteRequest request, boolean returning, String from) {
		// Opened for another page (Home's row): Back belongs to that page. Opened from this page: Back is local.
		boolean elsewhere = from != null && !from.equals(RouteId.FILES.id());
		transition++;
		if (!returning && request != null && request.param() == RouteRequest.Param.OBJECTIVE
				&& objective(request.paramId()) != null) {
			detailId = null;
			listReturn = null;
			objectivesMode = true;
			openObjective(request.paramId());
			routed = elsewhere;
			onBackChanged.run();
		} else if (!returning && request != null && request.param() == RouteRequest.Param.SESSION
				&& model.record(request.paramId()) != null) {
			objectiveId = null;
			openDetail(request.paramId(), null);
			routed = elsewhere;
			onBackChanged.run();
		} else if (routed && !returning) {
			// Reopened from the rail after Back left a routed detail: show the panel itself, not the old destination.
			routed = false;
			objectiveId = null;
			if (detailId != null) closeDetail(false);
			else { render(); onBackChanged.run(); }
		} else if (detailId == null) restoreList();
	}

	@Override public boolean hasLocalBack() { return !routed && (detailId != null || objectiveId != null); }

	@Override public void localBack() {
		if (objectiveId != null) closeObjective();
		else closeDetail(true);
	}

	@Override public void setLocalBackListener(Runnable onChange) { onBackChanged = onChange == null ? () -> { } : onChange; }

	private void openDetail(String id, String openerName) {
		routed = false;
		if (detailId == null) {
			JViewport viewport = mountedViewport();
			int y = listReturn != null ? listReturn.y : viewport == null ? 0 : viewport.getViewPosition().y;
			listReturn = new ListReturn(context.snapshot().scope(), id, openerName, y);
		}
		transition++;
		detailId = id;
		detailTab = "loot";
		render();
		onBackChanged.run();
	}

	private void closeDetail(boolean restoreFocus) {
		if (detailId == null) return;
		transition++;
		detailId = null;
		if (!restoreFocus && listReturn != null)
			listReturn = new ListReturn(listReturn.scope, listReturn.recordId, null, listReturn.y);
		render();
		onBackChanged.run();
		restoreList();
	}

	private JViewport mountedViewport() {
		JViewport viewport = (JViewport) SwingUtilities.getAncestorOfClass(JViewport.class, this);
		Component view = viewport == null ? null : viewport.getView();
		return view != null && SwingUtilities.isDescendingFrom(this, view) ? viewport : null;
	}

	private void restoreList() {
		ListReturn state = listReturn;
		JViewport viewport = mountedViewport();
		if (state == null || viewport == null) return; // A detached page retries when the shell shows it again.
		long scheduled = transition;
		SwingUtilities.invokeLater(() -> {
			if (transition != scheduled || listReturn != state || detailId != null
				|| !state.scope.equals(context.snapshot().scope()) || mountedViewport() != viewport) return;
			listReturn = null;
			Component view = viewport.getView();
			int max = Math.max(0, view.getPreferredSize().height - viewport.getExtentSize().height);
			viewport.setViewPosition(new Point(viewport.getViewPosition().x, Math.min(Math.max(0, state.y), max)));
			JComponent opener = find(this, state.openerName);
			if (opener instanceof RecordRow && state.recordId.equals(((RecordRow) opener).recordId) && opener.isShowing()
				&& viewport.getViewRect().intersects(SwingUtilities.convertRectangle(opener.getParent(), opener.getBounds(), view)))
				opener.requestFocusInWindow();
		});
	}

	private static final class ListReturn {
		final AccountScope scope;
		final String recordId, openerName;
		final int y;

		ListReturn(AccountScope scope, String recordId, String openerName, int y) {
			this.scope = scope;
			this.recordId = recordId;
			this.openerName = openerName;
			this.y = y;
		}
	}

	// ------------------------------------------------------------------ rendering

	private void render() {
		removeAll();
		sessionHistory = null;
		Rec detail = model.record(detailId);
		ObjectiveProgress objective = objectiveId == null ? null : objective(objectiveId);
		if (objectiveId != null && objective == null) { objectiveId = null; onBackChanged.run(); }
		if (detail != null) renderDetail(detail);
		else if (objective != null) renderObjective(objective);
		else renderJournal();
		revalidate();
		repaint();
	}

	private void renderJournal() {
		// Owner decision (2 Dec 2026): no "Adventurer's journal" banner; the page opens on the status line and tabs.
		add(status());
		// OBJ-001: the Objectives tab exists only where an objective service does (PLAY); REVIEW keeps two tabs.
		boolean withObjectives = context.objectives().board().availability != Objectives.Availability.NONE;
		String[] modes = withObjectives ? new String[] {"Journal", "Sessions", "Objectives"} : new String[] {"Journal", "Sessions"};
		add(tabs(modes, objectivesMode && withObjectives ? 2 : sessions ? 1 : 0, i -> {
			sessions = i == 1;
			objectivesMode = i == 2;
			query = "";
			category = "All";
			search.setText("");
			filter.restore("All");
			render();
		}, "files-mode"));
		if (objectivesMode && withObjectives) {
			renderObjectives();
			return;
		}
        var drops = com.feralenterprises.raccoon.playtest.r02.shared.BossAcquisitions.liveDrops(context);
        if (!drops.isEmpty()) {
            Section live = card("Drops recorded this session");
            live.body.add(new Items(drops.stream()
                .map(drop -> new Item(drop.drop.itemId(), drop.drop.name(), drop.currentSession))
                .collect(java.util.stream.Collectors.toList())));
            add(live);
        }
		if (model.records == null && model.current == null) {
			boolean signedIn = model.account != null;
			add(card(signedIn ? "Loading your journal" : "Log in to view your journal", empty(signedIn
				? "Your saved sessions appear here once they finish loading." : "Log in to see your saved sessions.")));
			return;
		}
		if (!sessions) {
			Rec spoil = model.latestSpoil();
			// Owner live audit 2026-12-12: live records carry loot but no notable-item ranking (no verified values), so
			// "no notable loot" was a false negative. Say what is actually missing instead.
			boolean unranked = spoil == null && context.snapshot().scope().live() && model.records != null
				&& model.records.stream().anyMatch(rec -> !rec.loot.isEmpty());
			add(card("Latest spoils", spoil == null ? empty(unranked
					? "Open a session to see its loot."
					: "No loot recorded yet. Finish a boss trip, or import RuneLite Loot Tracker data in Settings.")
				: new RecordRow(itemImage(spoil.notable.id), spoil.notable.name, "×" + FilesModel.number(spoil.notable.quantity) + " · " + spoil.title,
					spoil.date + " · View loot", true, spoil.id, "files-spoil")));
			if (model.records == null) add(card("Recent sessions", empty("Your session history couldn't be loaded yet.")));
			else if (model.records.isEmpty()) add(card("Recent sessions", empty("No sessions yet. Finish an activity and it is saved here.")));
			else {
				Section recent = card("Recent sessions");
				recent.setName("files-recent");
				List<Rec> meaningful = model.records.stream().filter(Rec::meaningful).limit(4).collect(java.util.stream.Collectors.toList());
				if (meaningful.isEmpty()) recent.body.add(empty("No recorded activities yet."));
				for (Rec r : meaningful) recent.body.add(row(r));
				recent.body.add(action("View all sessions ›", "files-view-all", () -> {
					sessions = true;
					render();
				}));
				add(recent);
			}
			if (model.records != null) add(history());
			return;
		}
		Section current = card("Current login");
		current.setName("files-current");
		if (model.current == null) current.body.add(empty(context.snapshot().scope().live() ? "This login appears here once you start an activity."
			: "No account-bound current-login observation in this fixture."));
		else {
			// Journal-card layout (owner choice A, 2 Dec 2026): what you are doing beside an icon well, then the
			// numbers as tiles. Unobserved values read as "Not tracked yet" rather than a bare "Unavailable".
			String activity = model.current.activity == null || model.current.activity.trim().isEmpty() || model.current.activity.trim().equals("-")
				? "No activity yet" : model.current.activity;
			String time = model.current.elapsed != null ? duration(model.current.elapsed)
				: model.current.activeMinutes != null ? model.current.activeMinutes + " min" : null;
			var view = context.activityFeed().view();
			String activityKey = view != null && view.active && java.util.Objects.equals(context.snapshot().scope().account(), view.account)
				? view.activityId : null;
			current.body.add(new Lead(activityIcon(activityKey), activity, time == null ? "Current login" : "Logged in " + time, "files-current-lead"));
			List<Tile> tiles = new ArrayList<>();
			Long xp = model.current.xp, count = model.current.count;
			tiles.add(new Tile("Observed XP", xp == null ? null : FilesModel.compact(xp), xp == null ? null : FilesModel.number(xp)));
			tiles.add(new Tile(model.current.elapsed != null ? "Elapsed" : "Active time", time, time));
			tiles.add(new Tile(model.current.countLabel, count == null ? null : FilesModel.number(count), count == null ? null : FilesModel.number(count)));
			current.body.add(new Tiles(tiles));
			if (model.current.elapsed == null) current.body.add(note("Live from Current Activity"));
			current.body.add(action("Open Current Activity ›", "files-open-activity", () -> context.navigate(RouteId.ACTIVITY)));
		}
		add(current);
		if (context.snapshot().scope().live()) add(importedLoot());
		if (model.records == null) {
			add(card("Session history", empty("Your session history couldn't be loaded yet.")));
			return;
		}
		add(new FilterRow());
		add(sessionList);
		renderSessionList();
	}

	private void renderSessionList() {
		if (sessionList.getParent() != this || model.records == null) return;
		sessionList.removeAll();
		boolean searching = !query.trim().isEmpty() || !category.equals("All");
		List<Rec> found = model.matching(query, category);
		List<Rec> shown = searching ? found : found.stream().filter(Rec::meaningful).limit(10).collect(java.util.stream.Collectors.toList());
		Section list = card(searching ? "Matching sessions" : "Recent sessions");
		list.setName("files-session-list");
		list.body.add(note(searching ? found.size() + " matching · All archived records" : shown.size() + " shown · " + model.records.size() + " archived"));
		if (shown.isEmpty()) list.body.add(empty(model.records.isEmpty() ? "No sessions yet. Finish an activity and it is saved here." : "No matching sessions."));
		for (Rec r : shown) list.body.add(row(r));
		sessionList.add(list);
		if (searching && sessionHistory != null) {
			remove(sessionHistory);
			sessionHistory = null;
		} else if (!searching && sessionHistory == null) {
			sessionHistory = history();
			add(sessionHistory, getComponentZOrder(sessionList) + 1);
		}
		sessionList.revalidate();
		revalidate();
		repaint();
	}

	private JComponent history() {
		Section fold = card(null);
		fold.setName("files-earlier");
		java.util.Set<String> recent = model.records.stream().filter(Rec::meaningful).limit(10).map(r -> r.id).collect(java.util.stream.Collectors.toSet());
		List<Rec> older = model.records.stream().filter(r -> !recent.contains(r.id)).collect(java.util.stream.Collectors.toList());
		StackPanel body = new StackPanel(0);
		body.setOpaque(false);
		if (older.isEmpty()) body.add(note("No earlier records."));
		for (Rec r : older) body.add(row(r));
		body.add(note("Completed login and activity records. An activity record can also be part of a login total."));
		body.setVisible(foldOpen);
		Fold summary = new Fold("Earlier sessions & login history", open -> { foldOpen = open; body.setVisible(open); revalidate(); repaint(); });
		summary.open = foldOpen;
		fold.body.add(summary);
		fold.body.add(body);
		return fold;
	}

	private Section importedLoot() {
		Section section = card("Loot tracker");
		FixtureSnapshot snapshot = context.snapshot();
		section.body.add(action("Data & Synchronization ›", "files-loot-settings",
            () -> context.navigate(com.feralenterprises.raccoon.playtest.r02.shared.RouteId.SETTINGS)));
		List<ImportedLoot> rows = snapshot.importedLoot();
		if (rows.isEmpty()) return section;
		section.body.add(note("Imported source totals can overlap recorded sessions."));
		int from = Math.min(lootPage * 5, ((rows.size() - 1) / 5) * 5);
		int to = Math.min(rows.size(), from + 5);
		for (int i = from; i < to; i++) {
			ImportedLoot row = rows.get(i);
			boolean selected = row.key().equals(lootSource);
			section.body.add(action(row.name() + " · " + row.type(), "files-import-source-" + i, () -> {
				lootSource = selected ? null : row.key();
				lootItemsPage = 0;
				render();
			}));
			if (!selected) continue;
			section.body.add(line("Tracked completions", FilesModel.number(row.encounters())));
			List<Item> items = new ArrayList<>();
			row.items().forEach((id, quantity) -> items.add(new Item(id, context.registry().itemName(id), quantity)));
			if (items.isEmpty()) continue;
			int start = Math.min(lootItemsPage * 20, ((items.size() - 1) / 20) * 20);
			int end = Math.min(items.size(), start + 20);
			section.body.add(new Items(items.subList(start, end)));
			if (items.size() > 20) section.body.add(action("More items ›", "files-import-more-items", () -> {
				lootItemsPage = end == items.size() ? 0 : lootItemsPage + 1;
				render();
			}));
		}
		if (rows.size() > 5) section.body.add(action("More sources ›", "files-import-more-sources", () -> {
			lootPage = to == rows.size() ? 0 : to / 5;
			lootSource = null;
			render();
		}));
		return section;
	}

	private static String duration(java.time.Duration elapsed) {
		long seconds = elapsed.getSeconds();
		return seconds / 60 + "m " + seconds % 60 + "s";
	}

	private void renderDetail(Rec r) {
		add(status());
		add(hero(recordIcon(r), r.title, r.date + " · Completed record", "files-detail-hero"));
		String[] ids = {"loot", "supplies", "details"};
		add(tabs(new String[] {"Loot", "Supplies", "Details"}, Arrays.asList(ids).indexOf(detailTab), i -> { detailTab = ids[i]; render(); }, "files-detail-tab"));
		Section summary = card(r.combat() ? "Login summary" : "Activity summary");
		summary.setName("files-summary");
		summary.body.add(new Metrics(r.count == null ? "—" : FilesModel.number(r.count), r.countLabel, r.xp == null ? "—" : FilesModel.number(r.xp),
			r.raeun() ? "XP attributed" : "XP gained"));
		summary.body.add(line("Active time", r.active == null ? "Unavailable" : r.raeun() ? duration(r.active) : r.activeMinutes + " min"));
		summary.body.add(line("Elapsed time", r.elapsed == null ? "Unavailable" : duration(r.elapsed)));
		if (r.combat()) summary.body.add(line("Deaths", "Unavailable"));
		add(summary);
		Section goals = card("Login objectives");
		for (ObjectiveProgress goal : context.objectives().board().entries) {
			if (goal.objective.goal == null || goal.objective.goal.scope != PersonalGoal.Scope.LOGIN_SESSION
				|| !r.id.equals(goal.objective.goal.loginId)) continue;
			goals.body.add(action(goal.objective.title + " · " + ObjectiveText.status(goal), "files-login-goal-" + goal.objective.id,
				() -> {
					detailId = null;
					objectivesMode = true;
					openObjective(goal.objective.id);
				}));
		}
		if (goals.body.getComponentCount() > 0) add(goals);
		if (detailTab.equals("loot")) {
			Section loot = card("Observed loot");
			loot.setName("files-loot");
			loot.body.add(r.loot.isEmpty() ? empty("No loot recorded for this session.") : new Items(r.loot));
			loot.body.add(line("Value estimate", "Unavailable"));
			loot.body.add(note("Illustrative valuation, not live prices. No unobserved drops inferred."));
			add(loot);
		} else if (detailTab.equals("supplies")) {
			Section sup = card("Observed supplies used");
			sup.setName("files-supplies");
			sup.body.add(r.supplies.isEmpty() ? empty("No supplies recorded for this session.") : new Items(r.supplies));
			sup.body.add(note("Only witnessed supply changes. Not inferred from Bank Memory; unknown is not zero."));
			add(sup);
		} else {
			Section d = card("Record details");
			d.setName("files-details");
			d.body.add(line("Type", r.kind));
			d.body.add(line("Activity", r.combat() || r.rowMetric.isEmpty() ? r.title : r.rowMetric));
			if (r.combat()) {
				String kc = model.accountKc(r);
				d.body.add(line("Account-wide KC", kc == null ? "Unavailable" : kc));
				d.body.add(line("Login " + r.countLabel.toLowerCase(Locale.ROOT), FilesModel.number(r.count)));
			}
			if (r.raeun()) r.xpBySkill.forEach((skill, xp) -> d.body.add(line(skill + " XP", FilesModel.number(xp))));
			r.bosses.forEach((boss, count) -> d.body.add(line(
				context.registry().encounter(boss).map(e -> e.name()).orElse(boss), FilesModel.number(count) + " loot completions")));
			// The activity engine's own tracked time for each activity, not the login's elapsed time (owner live audit).
			r.activities.forEach((name, seconds) -> d.body.add(line("Tracked as " + name, duration(java.time.Duration.ofSeconds(seconds)))));
			d.body.add(line("Source", context.snapshot().scope().live() ? "Raccoon session ledger" : "Sample session ledger"));
			if (r.note != null) d.body.add(note(r.note));
			if (r.combat() && r.encounterKey != null)
				d.body.add(action("Open in Boss Chronicle ›", "files-open-chronicle",
					() -> context.navigate(RouteId.CHRONICLE, RouteRequest.Param.ENCOUNTER, r.encounterKey)));
			add(d);
		}
	}

	// ------------------------------------------------------------------ OBJ-001 objectives

	/** Completed-objective gold (approved design language). */
	static final Color GOLD = new Color(0xe8c46a), METER = new Color(0xb8cc94);

	private ObjectiveProgress objective(String id) {
		Objectives.Board board = context.objectives().board();
		if (!java.util.Objects.equals(board.account, context.snapshot().scope().account())) return null;
		for (ObjectiveProgress p : board.entries) if (p.objective.id.equals(id)) return p;
		return null;
	}

	private void openObjective(String id) {
		routed = false;
		transition++;
		objectiveId = id;
		render();
		onBackChanged.run();
	}

	private void closeObjective() {
		transition++;
		objectiveId = null;
		render();
		onBackChanged.run();
	}

	private void renderObjectives() {
		Objectives.Board board = context.objectives().board();
		if (board.availability == Objectives.Availability.SIGNED_OUT) {
			add(card("Log in to view objectives", empty("No active account. Objectives are kept for each account.")));
			return;
		}
		if (board.availability == Objectives.Availability.LOADING) {
			add(card("Objectives", empty("Reading this account's saved objectives…")));
			return;
		}
		List<ObjectiveProgress> open = new ArrayList<>(), done = new ArrayList<>(), archived = new ArrayList<>();
		for (ObjectiveProgress p : board.entries)
			(p.objective.state.open() ? open : p.objective.state == Objective.State.COMPLETED ? done : archived).add(p);
		Section active = card("Objectives");
		active.setName("files-objectives");
		if (board.notice != null) active.body.add(note(board.notice));
		if (open.isEmpty()) active.body.add(empty("No objectives yet. Choose one below."));
		for (ObjectiveProgress p : open) active.body.add(new ObjectiveRow(p));
		add(active);
		if (board.availability == Objectives.Availability.READY) add(newObjective(open));
		if (!done.isEmpty()) {
			Section completed = card("Completed");
			completed.setName("files-objectives-completed");
			for (ObjectiveProgress p : done) completed.body.add(new ObjectiveRow(p));
			add(completed);
		}
		if (!archived.isEmpty()) {
			Section fold = card(null);
			fold.setName("files-objectives-archived");
			StackPanel body = new StackPanel(0);
			body.setOpaque(false);
			for (ObjectiveProgress p : archived) body.add(new ObjectiveRow(p));
			body.setVisible(archivedOpen);
			Fold summary = new Fold("Objective history (" + archived.size() + ")", o -> { archivedOpen = o; body.setVisible(o); revalidate(); repaint(); });
			summary.open = archivedOpen;
			fold.body.add(summary);
			fold.body.add(body);
			add(fold);
		}
		add(note("Personal goals can track one login or continue across logins."));
	}

	/** Templates not already open; Agility only during the Prison of Ræun pilot. */
	private Section newObjective(List<ObjectiveProgress> open) {
		Section create = card("New objective");
		create.setName("files-objectives-new");
		if (context.snapshot().scope().live()) create.body.add(action("Create personal goal ›", "files-goal-new",
			() -> PersonalGoalDialog.create(this, context, null)));
		java.util.Set<String> openTemplates = new java.util.HashSet<>();
		for (ObjectiveProgress p : open) openTemplates.add(p.objective.templateId + (p.objective.templateId.equals(ObjectiveTemplates.SKILL_LEVEL) ? p.objective.requirements.get(0).key : ""));
		FixtureSnapshot s = context.snapshot();
		for (ObjectiveTemplates.Template t : context.objectives().templates()) {
			if (t.id.equals(ObjectiveTemplates.SKILL_LEVEL)) {
				if (openTemplates.contains(t.id + "agility")) continue;
				com.feralenterprises.raccoon.playtest.r02.fixture.Evidence<Integer> level = s.skill("agility").level();
				int from = level.hasValue() ? Math.min(99, level.value() + 1) : 2;
				List<Integer> levels = new ArrayList<>();
				for (int l = from; l <= 99; l++) levels.add(l);
				if (levels.isEmpty()) continue;
				if (levelChoice < from || levelChoice > 99) levelChoice = from;
				RDropdown<Integer> pick = new RDropdown<>(uiContext, "Agility level target", levels, l -> "Level " + l, l -> levelChoice = l);
				pick.restore(levelChoice);
				pick.setName("files-objective-level");
				JPanel p = new StackPanel(0);
				p.setOpaque(false);
				p.setBorder(new EmptyBorder(5, 5, 0, 5));
				p.add(pick);
				create.body.add(p);
				create.body.add(action("Track Agility level ›", "files-objective-new-agility", () -> create(t.id,
					java.util.Map.of("skill", "agility", "level", Integer.toString(levelChoice)))));
				continue;
			}
			if (openTemplates.contains(t.id)) continue;
			create.body.add(action(t.title + " ›", "files-objective-new-" + t.id, () -> create(t.id, java.util.Map.of())));
		}
		if (create.body.getComponentCount() == 0) create.body.add(empty("Every available objective is already open."));
		return create;
	}

	private void create(String templateId, java.util.Map<String, String> params) {
		if (context.objectives().create(context.snapshot().scope(), templateId, params)) render();
	}

	private void renderObjective(ObjectiveProgress p) {
		add(status());
		String subtitle = p.objective.goal == null ? ObjectiveText.status(p) : durationLabel(p.objective.goal);
		add(hero(objectiveIcon(p), p.objective.title, subtitle, "files-objective-hero"));
		Section progress = card("Progress");
		progress.setName("files-objective-progress");
		progress.body.add(new ObjectiveRow(p, false));
		if (p.objective.goal != null) {
			if (p.objective.goal.metric == PersonalGoal.Metric.SKILL_LEVEL) {
				ObjectiveProgress.Line l = p.lines.get(0);
				String level = l.have == null ? "Unavailable" : Integer.toString(Math.min(99, ObjectiveTemplates.levelForXp(l.have)));
				progress.body.add(line("Current level", level));
				progress.body.add(line("Target level", Integer.toString(ObjectiveTemplates.levelForXp(l.need))));
			}
			add(progress);
			renderPersonalGoal(p);
			return;
		}
		for (ObjectiveText.Row r : ObjectiveText.requirements(p)) progress.body.add(line(r.label, r.value == null ? "Unknown" : r.value));
		add(progress);
		List<ObjectiveText.Row> needed = ObjectiveText.outstanding(p);
		if (!needed.isEmpty() && !p.complete()) {
			Section still = card("Still needed");
			still.setName("files-objective-needed");
			for (ObjectiveText.Row r : needed) still.body.add(line(r.label.trim(), r.value));
			still.body.add(note("For missing pieces only. Costs from the OSRS Wiki; Sunken treasure exchanges one for one at Volf Olafson."));
			add(still);
		}
		Section contributions = card("Contributions");
		contributions.setName("files-objective-contributions");
		List<ObjectiveText.Row> rows = ObjectiveText.contributions(p);
		if (rows.isEmpty()) contributions.body.add(empty("No sessions toward this goal yet."));
		for (ObjectiveText.Row r : rows) contributions.body.add(line(r.label.trim(), r.value));
		if (p.objective.requirements.get(0).kind == Objective.Requirement.Kind.SKILL_XP && !p.complete())
			contributions.body.add(line("Time left", p.etaSeconds == null ? "Unavailable" : ObjectiveText.eta(p)));
		contributions.body.add(note(p.etaSeconds == null && p.etaReason != null && !p.complete()
			? p.etaReason + ". " + ObjectiveText.SESSION_NOTE
			: ObjectiveText.SESSION_NOTE));
		add(contributions);
		Section evidence = card("Evidence");
		evidence.setName("files-objective-evidence");
		evidence.body.add(line("Source", ObjectiveText.evidence(p)));
		evidence.body.add(line("Created", java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", Locale.UK)
			.withZone(java.time.ZoneId.systemDefault()).format(p.objective.createdAt)));
		evidence.body.add(note("Owned means seen by the live client: the bank as last opened, the inventory or worn items. Saved values never complete an objective. Costume room storage is not observed."));
		boolean ready = context.objectives().board().availability == Objectives.Availability.READY;
		String id = p.objective.id;
		if (ready && p.objective.state == Objective.State.ACTIVE)
			evidence.body.add(action("Pause objective", "files-objective-pause", () -> state(id, Objective.State.PAUSED)));
		if (ready && p.objective.state == Objective.State.PAUSED)
			evidence.body.add(action("Resume objective", "files-objective-resume", () -> state(id, Objective.State.ACTIVE)));
		if (ready && p.objective.state != Objective.State.ARCHIVED)
			evidence.body.add(action("Archive objective", "files-objective-archive", () -> state(id, Objective.State.ARCHIVED)));
		add(evidence);
	}

	private static String durationLabel(PersonalGoal goal) {
		return goal.scope == PersonalGoal.Scope.LOGIN_SESSION ? "This login" : "Across logins";
	}

	private void renderPersonalGoal(ObjectiveProgress p) {
		Objective goal = p.objective;
		Section section = card("Goal details");
		section.body.add(line(goal.state == Objective.State.COMPLETED ? "Completion evidence" : "Evidence", ObjectiveText.evidence(p)));
		if (goal.goal.scope == PersonalGoal.Scope.LOGIN_SESSION && model.record(goal.goal.loginId) != null)
			section.body.add(action("View login session ›", "files-goal-session", () -> {
				objectiveId = null;
				openDetail(goal.goal.loginId, null);
			}));
		if (context.objectives().board().availability == Objectives.Availability.READY) {
			if (goal.state == Objective.State.ACTIVE) {
				section.body.add(action("Edit target or name", "files-goal-edit", () -> PersonalGoalDialog.edit(this, context, p)));
				if (goal.goal.scope == PersonalGoal.Scope.PERSISTENT)
					section.body.add(action("Pause goal", "files-objective-pause", () -> state(goal.id, Objective.State.PAUSED)));
			}
			if (goal.state == Objective.State.PAUSED)
				section.body.add(action("Resume goal", "files-objective-resume", () -> state(goal.id, Objective.State.ACTIVE)));
			if (goal.state.open())
				section.body.add(action("Abandon goal", "files-goal-abandon", () -> confirmGoal(goal.id, Objective.State.ABANDONED)));
			if (goal.state == Objective.State.COMPLETED)
				section.body.add(action("Archive goal", "files-objective-archive", () -> confirmGoal(goal.id, Objective.State.ARCHIVED)));
		}
		add(section);
	}

	private void confirmGoal(String id, Objective.State to) {
		com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope scope = context.snapshot().scope();
		String message = to == Objective.State.ABANDONED ? "Stop tracking this goal and keep its result in your journal?"
			: "Move this accomplishment to objective history?";
		if (javax.swing.JOptionPane.showConfirmDialog(this, message, "Personal goal", javax.swing.JOptionPane.OK_CANCEL_OPTION)
			== javax.swing.JOptionPane.OK_OPTION && context.objectives().setState(scope, id, to)) render();
	}

	private void state(String id, Objective.State to) {
		if (context.objectives().setState(context.snapshot().scope(), id, to)) render();
	}

	private BufferedImage objectiveIcon(ObjectiveProgress p) {
		Objective.Requirement r = p.objective.requirements.get(0);
		if (p.objective.goal != null && p.objective.goal.metric == PersonalGoal.Metric.RAEUN_TREASURE) {
			BufferedImage treasure = itemImage(ObjectiveTemplates.SUNKEN_TREASURE);
			return treasure != null ? treasure : activityIcon(ObjectiveTemplates.RAEUN);
		}
		if (r.kind == Objective.Requirement.Kind.ITEMS) {
			for (Objective.Piece piece : r.pieces) {
				BufferedImage sprite = itemImage(piece.iconItemId);
				if (sprite != null) return sprite;
			}
			BufferedImage mark = itemImage(ObjectiveTemplates.MARK_OF_GRACE);
			return mark != null ? mark : context.assets().skillIcon("agility");
		}
		if (r.kind == Objective.Requirement.Kind.SKILL_XP
				|| p.objective.goal != null && p.objective.goal.metric == PersonalGoal.Metric.XP_GAIN) {
			return context.assets().skillIcon(r.key);
		}
		return context.assets().portrait(r.key);
	}

	/** The level goal displays absolute XP; the progress meter must use the same numerator and denominator. */
	static double visibleObjectiveFraction(ObjectiveProgress p) {
		Objective.Requirement req = p.objective.requirements.get(0);
		if (req.kind != Objective.Requirement.Kind.SKILL_XP
				|| p.objective.goal != null && p.objective.goal.metric != PersonalGoal.Metric.SKILL_LEVEL)
			return ObjectiveText.fraction(p);
		if (p.complete()) return 1;
		ObjectiveProgress.Line line = p.lines.get(0);
		return line.have == null || line.need == null || line.need <= 0 ? -1
			: Math.max(0, Math.min(1, line.have / (double) line.need));
	}

	/** One objective: icon, title (gold once verified complete), progress, status and a thin meter. */
	private final class ObjectiveRow extends JComponent implements HeightForWidth {
		private final ObjectiveProgress p;
		private final BufferedImage img;
		private final String title, line1, line2;
		private final double fraction;
		private final boolean opens;
		private final List<BufferedImage> outfitSprites;

		ObjectiveRow(ObjectiveProgress p) { this(p, true); }

		ObjectiveRow(ObjectiveProgress p, boolean opens) {
			this.p = p;
			this.opens = opens;
			img = opens ? objectiveIcon(p) : null;
			title = opens ? p.objective.title : ObjectiveText.summary(p);
			line1 = opens ? ObjectiveText.summary(p) : ObjectiveText.status(p);
			String status = ObjectiveText.status(p);
			if (opens && p.status == ObjectiveProgress.Status.IN_PROGRESS && p.objective.state == Objective.State.ACTIVE
					&& p.objective.requirements.get(0).kind == Objective.Requirement.Kind.SKILL_XP
					&& (p.objective.goal == null || p.objective.goal.metric == PersonalGoal.Metric.SKILL_LEVEL)) {
				ObjectiveProgress.Line xp = p.lines.get(0);
				if (xp.have != null && xp.need != null) status = ObjectiveText.number(Math.max(0, xp.need - xp.have)) + " XP to target";
			}
			line2 = opens ? status : null;
			fraction = visibleObjectiveFraction(p);
			boolean graceful = ObjectiveTemplates.GRACEFUL.equals(p.objective.templateId)
				|| ObjectiveTemplates.FREMENNIK.equals(p.objective.templateId);
			outfitSprites = graceful && p.lines.size() == 6 ? new ArrayList<>() : java.util.Collections.emptyList();
			if (graceful && p.lines.size() == 6) {
				for (ObjectiveProgress.Line piece : p.lines) outfitSprites.add(itemImage(piece.iconItemId));
			}
			setName("files-objective-" + p.objective.id);
			if (opens) AdventureUi.activator(this, () -> openObjective(p.objective.id));
		}

		private int iconW() { return opens ? 35 : 0; }

		private int textW(int w) { return Math.max(1, w - 10 - iconW() - (opens ? 6 + 14 : 0)); }

		private int textHeight(int w) {
			FontMetrics t = getFontMetrics(Style.ROW.font(uiContext)), s = getFontMetrics(Style.TINY.font(uiContext));
			int tw = textW(w);
			int h = TextWrap.wrap(title, t, tw).size() * t.getHeight() + 3 + TextWrap.wrap(line1, s, tw).size() * s.getHeight();
			if (line2 != null) h += 2 + TextWrap.wrap(line2, s, tw).size() * s.getHeight();
			return h + 9;
		}

		private int stripHeight() { return outfitSprites.isEmpty() ? 0 : 28; }

		@Override public int heightForWidth(int width) { return Math.max(opens ? 35 : 0, textHeight(width)) + stripHeight() + 12; }

		@Override public Dimension getPreferredSize() { return new Dimension(209, heightForWidth(209)); }

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = AdventureUi.prepare(g);
			int w = getWidth(), h = getHeight();
			boolean gold = ObjectiveText.gold(p);
			int rowHeight = h - stripHeight();
			if (opens) {
				if (img != null) {
					// Native skill icons can be dark silhouettes against the stone artwork.
					if (p.objective.requirements.get(0).kind == Objective.Requirement.Kind.SKILL_XP) {
						g2.setColor(new Color(0xb79a68));
						g2.fillRoundRect(5, (rowHeight - 33) / 2, 33, 33, 8, 8);
					}
					AdventureUi.contain(g2, img, 7, (rowHeight - 29) / 2, 29, 29);
				} else paintCategoryBadge(g2, "Goal", 5, (rowHeight - 33) / 2);
			}
			int x = opens ? 5 + iconW() + 6 : 6, tw = textW(w), y = (rowHeight - textHeight(w)) / 2;
			FontMetrics t = g2.getFontMetrics(Style.ROW.font(uiContext)), s = g2.getFontMetrics(Style.TINY.font(uiContext));
			g2.setFont(Style.ROW.font(uiContext));
			g2.setColor(gold ? GOLD : TITLE);
			for (String l : TextWrap.wrap(title, t, tw)) { g2.drawString(l, x, y + t.getAscent()); y += t.getHeight(); }
			g2.setFont(Style.TINY.font(uiContext));
			g2.setColor(SMALL);
			y += 3;
			for (String l : TextWrap.wrap(line1, s, tw)) { g2.drawString(l, x, y + s.getAscent()); y += s.getHeight(); }
			if (line2 != null) {
				y += 2;
				g2.setColor(ObjectiveText.confirm(p) ? FOLD : gold ? GOLD : SMALL);
				for (String l : TextWrap.wrap(line2, s, tw)) { g2.drawString(l, x, y + s.getAscent()); y += s.getHeight(); }
			}
			y += 4;
			g2.setColor(new Color(0x181610));
			g2.fillRoundRect(x, y, tw, 5, 4, 4);
			if (fraction > 0) {
				g2.setColor(gold ? GOLD : p.objective.state == Objective.State.PAUSED ? OFF : METER);
				g2.fillRoundRect(x, y, Math.max(3, (int) Math.round(tw * fraction)), 5, 4, 4);
			}
			g2.setColor(new Color(0x887041));
			g2.drawRoundRect(x, y, tw - 1, 4, 4, 4);
			if (!outfitSprites.isEmpty()) paintOutfit(g2, w, rowHeight);
			if (opens) {
				g2.setFont(Style.HEAD.font(uiContext));
				FontMetrics c = g2.getFontMetrics();
				g2.setColor(CHEVRON);
				g2.drawString("›", w - 5 - c.stringWidth("›"), (rowHeight + c.getAscent()) / 2 - 2);
				g2.setColor(new Color(0x76, 0x60, 0x41, 0x65));
				g2.fillRect(0, h - 1, w, 1);
				AdventureUi.focusRing(g2, this);
			}
			g2.dispose();
		}

		private void paintOutfit(Graphics2D g, int width, int y) {
			int size = Math.min(23, (width - 24) / 6);
			if (size < 12) return;
			int x = (width - (6 * size + 5 * 3)) / 2;
			for (int i = 0; i < outfitSprites.size(); i++, x += size + 3) {
				ObjectiveProgress.Line line = p.lines.get(i);
				g.setColor(new Color(0x2e2618));
				g.fillRoundRect(x, y, size, size, 4, 4);
				BufferedImage art = outfitSprites.get(i);
				boolean verified = line.state == ObjectiveProgress.LineState.MET;
				if (art != null) AdventureUi.contain(g, art, x + 2, y + 2, size - 4, size - 4);
				else {
					g.setFont(Style.TINY.font(uiContext).deriveFont(8f));
					FontMetrics fm = g.getFontMetrics();
					String slot = line.key.substring(0, Math.min(line.key.length(), 2)).toUpperCase(Locale.ROOT);
					g.setColor(SMALL);
					g.drawString(slot, x + (size - fm.stringWidth(slot)) / 2,
						y + (size - fm.getHeight()) / 2 + fm.getAscent());
				}
				g.setColor(verified ? GOLD : new Color(0x79694b));
				g.drawRoundRect(x, y, size - 1, size - 1, 4, 4);
			}
		}


		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {
				@Override public AccessibleRole getAccessibleRole() { return opens ? AccessibleRole.PUSH_BUTTON : AccessibleRole.PROGRESS_BAR; }
				@Override public String getAccessibleName() { return p.objective.title + ", " + ObjectiveText.summary(p)
					+ ", " + (line2 == null ? ObjectiveText.status(p) : line2)
					+ (outfitSprites.isEmpty() ? "" : p.lines.stream().map(l -> ", " + l.label + " "
						+ l.state.name().toLowerCase(Locale.ROOT).replace('_', ' ')).collect(java.util.stream.Collectors.joining())); }
			};
			return accessibleContext;
		}
	}

	// ------------------------------------------------------------------ pieces

	private Section card(String title) {
		Section s = Section.plain(uiContext, stone, wood, title == null ? "" : title);
		if (title == null) s.getComponent(0).setVisible(false);
		else s.corners(art("PR-064_bronze_corner_bracket", null));
		return s;
	}

	private Section card(String title, JComponent body) {
		Section s = card(title);
		s.body.add(body);
		return s;
	}

	private JComponent status() {
		boolean ok = model.archive == FilesModel.Archive.POPULATED || model.archive == FilesModel.Archive.EMPTY;
		String text = model.status + (model.account != null ? " · " + context.snapshot().scope().label() : "");
		return new Status(text, ok ? OK : OFF);
	}

	private JComponent row(Rec r) {
		String subject = r.journalTitle();
		String metric = r.rowMetric.isEmpty() ? r.xp != null && r.xp > 0 ? FilesModel.number(r.xp) + " XP" : "" : r.rowMetric;
		return new RecordRow(recordIcon(r), subject, metric.isEmpty() ? r.rowTime : metric + " · " + r.rowTime, r.date, false, r.id, "files-row-" + r.id);
	}

	private JComponent empty(String text) {
		Label l = new Label(uiContext, text, Style.SMALL, EMPTY);
		l.setName("files-empty");
		JPanel p = new StackPanel(0);
		p.setOpaque(false);
		p.setBorder(new EmptyBorder(8, 8, 8, 8));
		p.add(l);
		return p;
	}

	private JComponent note(String text) {
		Label l = new Label(uiContext, text, Style.TINY, NOTE);
		l.setName("files-note");
		JPanel p = new StackPanel(0);
		p.setOpaque(false);
		p.setBorder(new EmptyBorder(6, 6, 6, 6));
		p.add(l);
		return p;
	}

	private static final class SessionArt {
		// Same bundled, approved artwork used by Current Activity.
		private static final BufferedImage ROGUE = load();
		private static BufferedImage load() {
			try (java.io.InputStream in = FilesPanel.class.getResourceAsStream(
					"/com/feralenterprises/raccoon/playtest/r02/panel/activity/Raccoon-Rogue.png")) {
				return in == null ? null : javax.imageio.ImageIO.read(in);
			} catch (java.io.IOException e) { return null; }
		}
	}

	BufferedImage activityIcon(String activityKey) {
		if (activityKey == null) return null;
		if (ObjectiveTemplates.RAEUN.equals(activityKey)) {
			return SessionArt.ROGUE != null ? SessionArt.ROGUE : context.assets().skillIcon("agility");
		}
		BufferedImage portrait = context.assets().portrait(activityKey);
		if (portrait != null) return portrait;
		return context.assets().skillIcon(activityKey.startsWith("slayer") ? "slayer" : activityKey);
	}

	private BufferedImage recordIcon(Rec r) {
		BufferedImage existing = icon(r.icon);
		if (existing != null) return existing;
		BufferedImage activity = activityIcon(r.activityKey);
		if (activity != null) return activity;
		return r.combat() ? context.assets().skillIcon("attack") : null;
	}

	private void paintCategoryBadge(Graphics2D g, String title, int x, int y) {
		g.setColor(new Color(0x53452d));
		g.fillRoundRect(x, y, 33, 33, 7, 7);
		Font oldFont = g.getFont();
		g.setFont(Style.TINY.font(uiContext).deriveFont(9f));
		FontMetrics fm = g.getFontMetrics();
		g.setColor(TITLE);
		g.drawString(title, x + (33 - fm.stringWidth(title)) / 2, y + (33 - fm.getHeight()) / 2 + fm.getAscent());
		g.setFont(oldFont);
	}

	private BufferedImage itemImage(int id) {
		BufferedImage frozen = context.assets().item(id);
		return frozen != null ? frozen : uiContext.assets().itemIcon(id, 1, itemSpriteLoaded);
	}

	/** Frozen icon keys: {@code i<id>.png} item, {@code s-<skill>.png} skill, {@code <encounter>.png} portrait. */
	private BufferedImage icon(String key) {
		if (key == null || !key.endsWith(".png")) return null;
		String k = key.substring(0, key.length() - 4);
		R02Assets a = context.assets();
		if (k.matches("i\\d+")) return itemImage(Integer.parseInt(k.substring(1)));
		if (k.startsWith("s-")) return a.skillIcon(k.substring(2));
		return a.portrait(k);
	}

	private JComponent line(String label, String value) { return new Line(label, value); }

	private JComponent action(String text, String name, Runnable run) {
		FfAction b = new FfAction(text);
		b.setName(name);
		b.addActionListener(e -> run.run());
		JPanel p = new StackPanel(0);
		p.setOpaque(false);
		p.setBorder(new EmptyBorder(5, 5, 5, 5));
		p.add(b);
		return p;
	}

	private JComponent tabs(String[] labels, int selected, java.util.function.IntConsumer onSelect, String name) {
		JPanel p = new JPanel(null) {
			@Override public void doLayout() {
				int n = getComponentCount(), w = (getWidth() - 4 * (n - 1)) / n;
				for (int i = 0; i < n; i++) getComponent(i).setBounds(i * (w + 4), 0, i == n - 1 ? getWidth() - i * (w + 4) : w, getHeight());
			}
			@Override public Dimension getPreferredSize() { return new Dimension(211, tabHeight()); }
		};
		p.setOpaque(false);
		p.setName(name);
		for (int i = 0; i < labels.length; i++) {
			Tab t = new Tab(labels[i], i == selected);
			t.setName(name + "-" + labels[i].toLowerCase(Locale.ROOT));
			final int index = i;
			t.addActionListener(e -> onSelect.accept(index));
			p.add(t);
		}
		return new Fixed(p, tabHeight());
	}

	private int tabHeight() { return getFontMetrics(tabFont()).getHeight() + 14; }

	private Font tabFont() { return Style.ROW.font(uiContext); }

	static JComponent find(java.awt.Component c, String name) {
		if (name != null && name.equals(c.getName()) && c instanceof JComponent) return (JComponent) c;
		if (c instanceof java.awt.Container) for (java.awt.Component k : ((java.awt.Container) c).getComponents()) {
			JComponent j = find(k, name);
			if (j != null) return j;
		}
		return null;
	}

	@Override public int heightForWidth(int width) { return ((StackLayout) getLayout()).heightForWidth(this, width); }

	@Override public Dimension getPreferredSize() {
		int w = getWidth() > 0 ? getWidth() : 225;
		return new Dimension(w, heightForWidth(w));
	}

	/** Frozen {@code #feral-files}: fieldstone at 160px under a light veil, darker 12% side bands. */
	@Override protected void paintComponent(Graphics g) {
		Graphics2D g2 = AdventureUi.prepare(g);
		int w = getWidth(), h = getHeight();
		g2.setColor(new Color(0x211d17));
		g2.fillRect(0, 0, w, h);
		AdventureUi.tile(g2, stone, w, h, 160);
		g2.setPaint(new GradientPaint(0, 0, new Color(0x29, 0x25, 0x1b, 0x25), 0, h, new Color(0x21, 0x1d, 0x17, 0x55)));
		g2.fillRect(0, 0, w, h);
		int band = Math.round(w * 0.12f);
		g2.setPaint(new GradientPaint(0, 0, new Color(0x12, 0x10, 0x0b, 0x80), band, 0, new Color(0x12, 0x10, 0x0b, 0)));
		g2.fillRect(0, 0, band, h);
		g2.setPaint(new GradientPaint(w - band, 0, new Color(0x12, 0x10, 0x0b, 0), w, 0, new Color(0x12, 0x10, 0x0b, 0x80)));
		g2.fillRect(w - band, 0, band, h);
		g2.dispose();
	}

	// ------------------------------------------------------------------ components

	/** A component with a fixed height (tab strips). */
	private static final class Fixed extends JPanel implements HeightForWidth {
		private final int h;

		Fixed(JComponent c, int h) {
			super(new java.awt.BorderLayout());
			this.h = h;
			setOpaque(false);
			add(c);
		}

		@Override public int heightForWidth(int width) { return h; }

		@Override public Dimension getPreferredSize() { return new Dimension(211, h); }
	}

	/** Frozen {@code .ff-hero}: image 48x53, title and subtitle, bronze-edged gradient box. */
	private JComponent hero(BufferedImage img, String title, String subtitle, String name) {
		Hero h = new Hero(img, title, subtitle);
		h.setName(name);
		return h;
	}

	private final class Hero extends JComponent implements HeightForWidth {
		private final BufferedImage img;
		private final String title, subtitle;

		Hero(BufferedImage img, String title, String subtitle) {
			this.img = img;
			this.title = title;
			this.subtitle = subtitle;
		}

		private int textWidth(int w) { return Math.max(1, w - 14 - 48 - 8); }

		@Override public int heightForWidth(int width) {
			FontMetrics t = getFontMetrics(Style.HEAD.font(uiContext)), s = getFontMetrics(Style.TINY.font(uiContext));
			int h = TextWrap.wrap(title, t, textWidth(width)).size() * t.getHeight() + 2 + TextWrap.wrap(subtitle, s, textWidth(width)).size() * s.getHeight();
			return Math.max(53, h) + 14;
		}

		@Override public Dimension getPreferredSize() { return new Dimension(211, heightForWidth(211)); }

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = AdventureUi.prepare(g);
			int w = getWidth(), h = getHeight();
			g2.setPaint(new GradientPaint(0, 0, new Color(0x41, 0x36, 0x26, 0xe8), w, h / 3f, new Color(0x21, 0x1d, 0x17, 0xdd)));
			g2.fillRoundRect(0, 0, w - 1, h - 1, 6, 6);
			g2.setColor(new Color(0x9b7c4c));
			g2.drawRoundRect(0, 0, w - 1, h - 1, 6, 6);
			g2.setColor(new Color(0xd2, 0xb6, 0x81, 0x38));
			g2.drawLine(3, 1, w - 4, 1);
			if (img != null) AdventureUi.contain(g2, img, 7, (h - 53) / 2, 48, 53);
			int x = 7 + 48 + 8, tw = textWidth(w);
			FontMetrics t = g2.getFontMetrics(Style.HEAD.font(uiContext)), s = g2.getFontMetrics(Style.TINY.font(uiContext));
			int total = TextWrap.wrap(title, t, tw).size() * t.getHeight() + 2 + TextWrap.wrap(subtitle, s, tw).size() * s.getHeight();
			int y = (h - total) / 2;
			g2.setFont(Style.HEAD.font(uiContext));
			for (String l : TextWrap.wrap(title, t, tw)) { g2.setColor(new Color(0x10, 0x0a, 0x04, 0xc0)); g2.drawString(l, x, y + t.getAscent() + 1); g2.setColor(AdventureUi.HEAD); g2.drawString(l, x, y + t.getAscent()); y += t.getHeight(); }
			y += 2;
			g2.setFont(Style.TINY.font(uiContext));
			g2.setColor(new Color(0xe0d0b7));
			for (String l : TextWrap.wrap(subtitle, s, tw)) { g2.drawString(l, x, y + s.getAscent()); y += s.getHeight(); }
			g2.dispose();
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {
				@Override public AccessibleRole getAccessibleRole() { return AccessibleRole.HEADER; }
				@Override public String getAccessibleName() { return title + ", " + subtitle + (img == null ? " (image unavailable)" : ""); }
			};
			return accessibleContext;
		}
	}

	/** Frozen {@code .ff-status}: dot and text, 10px. */
	private final class Status extends JComponent implements HeightForWidth {
		private final String text;
		private final Color color;

		Status(String text, Color color) {
			this.text = text;
			this.color = color;
			setName("files-status");
		}

		@Override public int heightForWidth(int width) {
			FontMetrics fm = getFontMetrics(Style.TINY.font(uiContext));
			return 6 + TextWrap.wrap(text, fm, Math.max(1, width - 16)).size() * fm.getHeight();
		}

		@Override public Dimension getPreferredSize() { return new Dimension(211, heightForWidth(211)); }

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = AdventureUi.prepare(g);
			g2.setFont(Style.TINY.font(uiContext));
			FontMetrics fm = g2.getFontMetrics();
			g2.setColor(color);
			g2.fillOval(2, 3 + (fm.getHeight() - 7) / 2, 7, 7);
			int y = 3;
			for (String l : TextWrap.wrap(text, fm, Math.max(1, getWidth() - 16))) { g2.drawString(l, 14, y + fm.getAscent()); y += fm.getHeight(); }
			g2.dispose();
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {
				@Override public AccessibleRole getAccessibleRole() { return AccessibleRole.LABEL; }
				@Override public String getAccessibleName() { return text; }
			};
			return accessibleContext;
		}
	}

	/** Frozen {@code .ff-tabs button}: 11px bold, pressed state gold. */
	private final class Tab extends JButton {
		private final boolean selected;

		Tab(String text, boolean selected) {
			super(text);
			this.selected = selected;
			setOpaque(false);
			setContentAreaFilled(false);
			setBorderPainted(false);
			setFocusPainted(false);
		}

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = AdventureUi.prepare(g);
			int w = getWidth(), h = getHeight();
			g2.setPaint(selected ? new GradientPaint(0, 0, new Color(0x685034), 0, h, new Color(0x3f3020))
				: new GradientPaint(0, 0, new Color(0x3e3527), 0, h, new Color(0x24211b)));
			g2.fillRoundRect(0, 0, w - 1, h - 1, 6, 6);
			g2.setColor(selected ? new Color(0xcc9c52) : new Color(0x786445));
			g2.drawRoundRect(0, 0, w - 1, h - 1, 6, 6);
			g2.setFont(tabFont());
			FontMetrics fm = g2.getFontMetrics();
			g2.setColor(selected ? new Color(0xffe3a2) : new Color(0xddc9a6));
			g2.drawString(getText(), (w - fm.stringWidth(getText())) / 2, (h + fm.getAscent()) / 2 - 2);
			AdventureUi.focusRing(g2, this);
			g2.dispose();
		}

		@Override public AccessibleContext getAccessibleContext() {
			AccessibleContext c = super.getAccessibleContext();
			return c;
		}

		@Override public boolean isSelected() { return selected; }
	}

	/** Frozen {@code .ff-row} / {@code .ff-spoil}: icon, bold title, two small lines, chevron; opens the record. */
	private final class RecordRow extends JComponent implements HeightForWidth {
		private final BufferedImage img;
		private final String title, line1, line2, recordId;
		private final boolean boxed;

		RecordRow(BufferedImage img, String title, String line1, String line2, boolean boxed, String recordId, String name) {
			this.img = img;
			this.title = title;
			this.line1 = line1;
			this.line2 = line2;
			this.boxed = boxed;
			this.recordId = recordId;
			setName(name);
			AdventureUi.activator(this, () -> openDetail(recordId, getName()));
		}

		private int iconW() { return img == null ? 0 : boxed ? 40 : 35; }

		private int textW(int w) { return Math.max(1, w - 10 - iconW() - 6 - 8 - 6); }

		private int textHeight(int w) {
			FontMetrics t = getFontMetrics(Style.ROW.font(uiContext)), s = getFontMetrics(Style.TINY.font(uiContext));
			int tw = textW(w);
			return TextWrap.wrap(title, t, tw).size() * t.getHeight() + 3 + TextWrap.wrap(line1, s, tw).size() * s.getHeight()
				+ 3 + TextWrap.wrap(line2, s, tw).size() * s.getHeight();
		}

		@Override public int heightForWidth(int width) { return Math.max(img == null ? 0 : boxed ? 38 : 35, textHeight(width)) + (boxed ? 16 : 14); }

		@Override public Dimension getPreferredSize() { return new Dimension(209, heightForWidth(209)); }

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = AdventureUi.prepare(g);
			int w = getWidth(), h = getHeight();
			int ih = boxed ? 38 : 35;
			if (boxed && img != null) {
				g2.setColor(new Color(0x181610));
				g2.fillRoundRect(5, (h - 38) / 2, 38, 38, 6, 6);
				g2.setColor(new Color(0x887041));
				g2.drawRoundRect(5, (h - 38) / 2, 38, 38, 6, 6);
				if (img != null) AdventureUi.contain(g2, img, 7, (h - 38) / 2 + 2, 34, 34);
			} else if (img != null) AdventureUi.contain(g2, img, 5, (h - ih) / 2, 33, 35);
			int x = 5 + iconW() + 6, tw = textW(w), y = (h - textHeight(w)) / 2;
			FontMetrics t = g2.getFontMetrics(Style.ROW.font(uiContext)), s = g2.getFontMetrics(Style.TINY.font(uiContext));
			g2.setFont(Style.ROW.font(uiContext));
			g2.setColor(TITLE);
			for (String l : TextWrap.wrap(title, t, tw)) { g2.drawString(l, x, y + t.getAscent()); y += t.getHeight(); }
			g2.setFont(Style.TINY.font(uiContext));
			g2.setColor(SMALL);
			y += 3;
			for (String l : TextWrap.wrap(line1, s, tw)) { g2.drawString(l, x, y + s.getAscent()); y += s.getHeight(); }
			y += 3;
			for (String l : TextWrap.wrap(line2, s, tw)) { g2.drawString(l, x, y + s.getAscent()); y += s.getHeight(); }
			g2.setFont(Style.HEAD.font(uiContext));
			FontMetrics c = g2.getFontMetrics();
			g2.setColor(CHEVRON);
			g2.drawString("›", w - 5 - c.stringWidth("›"), (h + c.getAscent()) / 2 - 2);
			g2.setColor(new Color(0x76, 0x60, 0x41, 0x65));
			g2.fillRect(0, h - 1, w, 1);
			AdventureUi.focusRing(g2, this);
			g2.dispose();
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {
				@Override public AccessibleRole getAccessibleRole() { return AccessibleRole.PUSH_BUTTON; }
				@Override public String getAccessibleName() { return title + ", " + line1 + ", " + line2 + (img == null ? " (image unavailable)" : ""); }
			};
			return accessibleContext;
		}
	}

	/** Frozen {@code .ff-line}: label left, bold value right (max 58%), bottom rule. */
	/** Approved art by name when the R02 look is attached, else the frozen asset key (or null). */
	private BufferedImage art(String name, String fallbackKey) {
		com.feralenterprises.raccoon.ui.r02.R02Look look = com.feralenterprises.raccoon.ui.r02.R02Look.of(uiContext);
		BufferedImage b = look == null ? null : look.skin.image(name);
		return b != null || fallbackKey == null ? b : context.assets().art(fallbackKey);
	}

	/** An icon in a framed well beside a bold title and a muted line (journal-card lead). */
	private final class Lead extends JComponent implements HeightForWidth {
		private static final int WELL = 34;
		private final BufferedImage icon;
		private final String title, line;

		Lead(BufferedImage icon, String title, String line, String name) {
			this.icon = icon;
			this.title = title;
			this.line = line;
			setName(name);
		}

		/** Without an icon the lead is text only (Current login, owner choice 2 Dec 2026). */
		private int textX() { return icon == null ? 2 : 2 + WELL + 8; }
		private int textW(int w) { return Math.max(1, w - textX() - 4); }

		@Override public int heightForWidth(int width) {
			FontMetrics t = getFontMetrics(Style.ROW.font(uiContext)), l = getFontMetrics(Style.SMALL.font(uiContext));
			int h = (title == null ? 0 : TextWrap.wrap(title, t, textW(width)).size() * t.getHeight())
				+ (line == null ? 0 : TextWrap.wrap(line, l, textW(width)).size() * l.getHeight());
			return (icon == null ? h : Math.max(WELL, h)) + 8;
		}

		@Override public Dimension getPreferredSize() { return new Dimension(209, heightForWidth(209)); }

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = AdventureUi.prepare(g);
			int w = getWidth(), top = 4;
			if (icon != null) { // the well: brass edge, dark radial centre
				g2.setPaint(new java.awt.RadialGradientPaint(new java.awt.geom.Point2D.Double(2 + WELL / 2.0, top + WELL / 2.0), WELL / 2f,
					new float[] {0f, 1f}, new Color[] {new Color(0x3a3226), new Color(0x15120d)}));
				g2.fillRoundRect(2, top, WELL, WELL, 8, 8);
				g2.setColor(new Color(0x8a7555));
				g2.drawRoundRect(2, top, WELL - 1, WELL - 1, 8, 8);
				AdventureUi.contain(g2, icon, 5, top + 3, WELL - 6, WELL - 6);
			}
			FontMetrics t = g2.getFontMetrics(Style.ROW.font(uiContext)), l = g2.getFontMetrics(Style.SMALL.font(uiContext));
			int x = textX(), tw = textW(w);
			int h = (title == null ? 0 : TextWrap.wrap(title, t, tw).size() * t.getHeight()) + (line == null ? 0 : TextWrap.wrap(line, l, tw).size() * l.getHeight());
			int y = top + (icon == null ? 0 : Math.max(0, (WELL - h) / 2));
			if (title != null) {
				g2.setFont(Style.ROW.font(uiContext));
				for (String s : TextWrap.wrap(title, t, tw)) { g2.setColor(new Color(0, 0, 0, 170)); g2.drawString(s, x, y + t.getAscent() + 1); g2.setColor(LINE_VALUE); g2.drawString(s, x, y + t.getAscent()); y += t.getHeight(); }
			}
			if (line != null) {
				g2.setFont(Style.SMALL.font(uiContext));
				g2.setColor(LINE_LABEL);
				for (String s : TextWrap.wrap(line, l, tw)) { g2.drawString(s, x, y + l.getAscent()); y += l.getHeight(); }
			}
			g2.dispose();
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {
				@Override public AccessibleRole getAccessibleRole() { return AccessibleRole.LABEL; }
				@Override public String getAccessibleName() { return (title == null ? "" : title + (line == null ? "" : ", ")) + (line == null ? "" : line); }
			};
			return accessibleContext;
		}
	}

	/** One number tile: label, a short display value (null: not tracked yet) and the full value for assistive tech. */
	private static final class Tile {
		final String label, shown, full;
		Tile(String label, String shown, String full) { this.label = label; this.shown = shown; this.full = full == null ? "Not tracked yet" : full; }
	}

	/** Number tiles, two per row; an odd last tile spans the row. Uppercase label over a large value. */
	private final class Tiles extends JComponent implements HeightForWidth {
		private static final int GAP = 5;
		private final List<Tile> tiles;

		Tiles(List<Tile> tiles) {
			this.tiles = tiles;
			setName("files-tiles");
			StringBuilder tip = new StringBuilder("<html>");
			for (Tile t : tiles) tip.append(t.label).append(": ").append(t.full).append("<br>");
			setToolTipText(tip.append("</html>").toString());
		}

		private Font valueFont() { return Style.GOAL.font(uiContext); }
		private Font dimFont() {
		Font font = Style.SMALL.font(uiContext);
		return font.deriveFont(font.getStyle() | Font.ITALIC);
	}
		private int tileH() {
			return 5 + getFontMetrics(Style.TINY.font(uiContext)).getHeight() + getFontMetrics(valueFont()).getHeight() + 5;
		}

		@Override public int heightForWidth(int width) { int rows = (tiles.size() + 1) / 2; return 2 + rows * tileH() + (rows - 1) * GAP + 4; }
		@Override public Dimension getPreferredSize() { return new Dimension(209, heightForWidth(209)); }

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = AdventureUi.prepare(g);
			int w = getWidth(), cw = (w - GAP) / 2, th = tileH();
			FontMetrics lm = g2.getFontMetrics(Style.TINY.font(uiContext)), vm = g2.getFontMetrics(valueFont()), dm = g2.getFontMetrics(dimFont());
			for (int i = 0; i < tiles.size(); i++) {
				Tile t = tiles.get(i);
				boolean span = i == tiles.size() - 1 && tiles.size() % 2 == 1;
				int x = span || i % 2 == 0 ? 0 : cw + GAP, y = 2 + (i / 2) * (th + GAP), tw = span ? w : cw;
				g2.setColor(new Color(0, 0, 0, 72));
				g2.fillRoundRect(x, y, tw, th, 7, 7);
				g2.setColor(new Color(176, 140, 83, 90));
				g2.drawRoundRect(x, y, tw - 1, th - 1, 7, 7);
				g2.setFont(Style.TINY.font(uiContext));
				g2.setColor(new Color(0xb8a988));
				g2.drawString(clip(t.label.toUpperCase(Locale.ROOT), lm, tw - 12), x + 6, y + 5 + lm.getAscent());
				int vy = y + 5 + lm.getHeight();
				if (t.shown == null) {
					g2.setFont(dimFont());
					g2.setColor(new Color(0x9d927c));
					g2.drawString("Not tracked yet", x + 6, vy + (vm.getHeight() - dm.getHeight()) / 2 + dm.getAscent());
				} else {
					g2.setFont(valueFont());
					g2.setColor(new Color(0xf3e5c9));
					g2.drawString(clip(t.shown, vm, tw - 12), x + 6, vy + vm.getAscent());
				}
			}
			g2.dispose();
		}

		private String clip(String s, FontMetrics fm, int width) {
			if (fm.stringWidth(s) <= width) return s;
			int n = s.length();
			while (n > 0 && fm.stringWidth(s.substring(0, n) + "…") > width) n--;
			return s.substring(0, n) + "…";
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {
				@Override public AccessibleRole getAccessibleRole() { return AccessibleRole.LABEL; }
				@Override public String getAccessibleName() {
					StringBuilder b = new StringBuilder();
					for (Tile t : tiles) b.append(b.length() == 0 ? "" : ", ").append(t.label).append(": ").append(t.full);
					return b.toString();
				}
			};
			return accessibleContext;
		}
	}

	private final class Line extends JComponent implements HeightForWidth {
		private final String label, value;

		Line(String label, String value) {
			this.label = label;
			this.value = value;
			setName("files-line-" + label.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-"));
		}

		private int valueW(int width) { return Math.min(Math.round((width - 12) * 0.58f), getFontMetrics(Style.ROW.font(uiContext)).stringWidth(value)); }

		@Override public int heightForWidth(int width) {
			FontMetrics l = getFontMetrics(Style.SMALL.font(uiContext)), v = getFontMetrics(Style.ROW.font(uiContext));
			int vw = Math.max(1, valueW(width));
			return 10 + Math.max(TextWrap.wrap(label, l, Math.max(1, width - 12 - vw - 8)).size() * l.getHeight(), TextWrap.wrap(value, v, vw).size() * v.getHeight());
		}

		@Override public Dimension getPreferredSize() { return new Dimension(209, heightForWidth(209)); }

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = AdventureUi.prepare(g);
			int w = getWidth(), vw = Math.max(1, valueW(w));
			FontMetrics l = g2.getFontMetrics(Style.SMALL.font(uiContext)), v = g2.getFontMetrics(Style.ROW.font(uiContext));
			g2.setFont(Style.SMALL.font(uiContext));
			g2.setColor(LINE_LABEL);
			int y = 5;
			for (String s : TextWrap.wrap(label, l, Math.max(1, w - 12 - vw - 8))) { g2.drawString(s, 6, y + l.getAscent()); y += l.getHeight(); }
			g2.setFont(Style.ROW.font(uiContext));
			g2.setColor(LINE_VALUE);
			y = 5;
			for (String s : TextWrap.wrap(value, v, vw)) { g2.drawString(s, w - 6 - v.stringWidth(s), y + v.getAscent()); y += v.getHeight(); }
			g2.setColor(RULE);
			g2.fillRect(0, getHeight() - 1, w, 1);
			g2.dispose();
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {
				@Override public AccessibleRole getAccessibleRole() { return AccessibleRole.LABEL; }
				@Override public String getAccessibleName() { return label + ": " + value; }
			};
			return accessibleContext;
		}
	}

	/** Frozen {@code .ff-metrics}: two centred cells, 16px bold value over 10px label. */
	private final class Metrics extends JComponent implements HeightForWidth {
		private final String[] values, labels;

		Metrics(String v1, String l1, String v2, String l2) {
			values = new String[] {v1, v2};
			labels = new String[] {l1, l2};
			setName("files-metrics");
		}

		private Font valueFont() { Font f = Style.HEAD.font(uiContext); return f.deriveFont(f.getSize2D() * 16f / 13f); }

		@Override public int heightForWidth(int width) {
			int cw = Math.max(1, (width - 1) / 2 - 10);
			FontMetrics v = getFontMetrics(valueFont()), l = getFontMetrics(Style.TINY.font(uiContext));
			int h = 0;
			for (int i = 0; i < 2; i++) h = Math.max(h, TextWrap.wrap(values[i], v, cw).size() * v.getHeight() + TextWrap.wrap(labels[i], l, cw).size() * l.getHeight());
			return h + 14;
		}

		@Override public Dimension getPreferredSize() { return new Dimension(209, heightForWidth(209)); }

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = AdventureUi.prepare(g);
			int w = getWidth(), h = getHeight(), cw = (w - 1) / 2;
			g2.setColor(new Color(0x77, 0x61, 0x3e, 0x77));
			g2.fillRect(0, 0, w, h);
			for (int i = 0; i < 2; i++) {
				int x0 = i == 0 ? 0 : cw + 1, x1 = i == 0 ? cw : w;
				g2.setColor(new Color(0x27231c));
				g2.fillRect(x0, 0, x1 - x0, h);
				int y = 7, inner = Math.max(1, x1 - x0 - 10);
				FontMetrics v = g2.getFontMetrics(valueFont()), l = g2.getFontMetrics(Style.TINY.font(uiContext));
				g2.setFont(valueFont());
				g2.setColor(METRIC);
				for (String s : TextWrap.wrap(values[i], v, inner)) { g2.drawString(s, x0 + (x1 - x0 - v.stringWidth(s)) / 2, y + v.getAscent()); y += v.getHeight(); }
				g2.setFont(Style.TINY.font(uiContext));
				g2.setColor(METRIC_LABEL);
				for (String s : TextWrap.wrap(labels[i], l, inner)) { g2.drawString(s, x0 + (x1 - x0 - l.stringWidth(s)) / 2, y + l.getAscent()); y += l.getHeight(); }
			}
			g2.dispose();
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {
				@Override public AccessibleRole getAccessibleRole() { return AccessibleRole.LABEL; }
				@Override public String getAccessibleName() { return labels[0] + ": " + values[0] + ", " + labels[1] + ": " + values[1]; }
			};
			return accessibleContext;
		}
	}

	/** Frozen {@code .ff-items}: three columns of item tiles (quantity, sprite, name). */
	private final class Items extends JPanel implements HeightForWidth {
		private final List<Item> items;
        private final Map<Integer, String> resolvedNames = new java.util.HashMap<>();

		Items(List<Item> items) {
			super(null);
			this.items = items;
			setOpaque(false);
			setName("files-items");
            for (Item item : items) if (item.name.equals("Item " + item.id))
                context.assets().resolveItemName(item.id, name -> {
                    resolvedNames.put(item.id, name);
                    revalidate();
                    repaint();
                });
		}

        private String displayName(Item item) {
            return resolvedNames.getOrDefault(item.id,
                item.name.equals("Item " + item.id) ? "Unknown item (" + item.id + ")" : item.name);
        }

		private int cellH(int cw) {
			FontMetrics q = getFontMetrics(Style.ROW.font(uiContext)), n = getFontMetrics(Style.TINY.font(uiContext));
			int h = 0;
			for (Item i : items) h = Math.max(h, q.getHeight() + 30 + TextWrap.wrap(displayName(i), n, Math.max(1, cw - 6)).size() * n.getHeight() + 6);
			return h;
		}

		@Override public int heightForWidth(int width) {
			int cw = (width - 10 - 6) / 3, rows = (items.size() + 2) / 3;
			return 10 + rows * cellH(cw) + Math.max(0, rows - 1) * 3;
		}

		@Override public Dimension getPreferredSize() { return new Dimension(209, heightForWidth(209)); }

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = AdventureUi.prepare(g);
			int cw = (getWidth() - 10 - 6) / 3, ch = cellH(cw);
			FontMetrics q = g2.getFontMetrics(Style.ROW.font(uiContext)), n = g2.getFontMetrics(Style.TINY.font(uiContext));
			for (int i = 0; i < items.size(); i++) {
				Item it = items.get(i);
				int x = 5 + (i % 3) * (cw + 3), y = 5 + (i / 3) * (ch + 3);
				g2.setColor(new Color(0x181610));
				g2.fillRoundRect(x, y, cw, ch, 6, 6);
				g2.setColor(new Color(0x6e5b3c));
				g2.drawRoundRect(x, y, cw - 1, ch - 1, 6, 6);
				String qty = FilesModel.number(it.quantity);
				g2.setFont(Style.ROW.font(uiContext));
				g2.setColor(new Color(0xf2ce79));
				g2.drawString(qty, x + (cw - q.stringWidth(qty)) / 2, y + 3 + q.getAscent());
				BufferedImage img = itemImage(it.id);
				if (img != null) AdventureUi.contain(g2, img, x + (cw - 30) / 2, y + 3 + q.getHeight() + 1, 30, 28);
				g2.setFont(Style.TINY.font(uiContext));
				g2.setColor(EMPTY);
				int ty = y + 3 + q.getHeight() + 30;
				for (String s : TextWrap.wrap(displayName(it), n, Math.max(1, cw - 6))) { g2.drawString(s, x + (cw - n.stringWidth(s)) / 2, ty + n.getAscent()); ty += n.getHeight(); }
			}
			g2.dispose();
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = new AccessibleJPanel() {
				@Override public String getAccessibleName() {
					StringBuilder b = new StringBuilder("Observed loot: ");
					for (Item i : items) b.append(displayName(i)).append(" ×").append(FilesModel.number(i.quantity)).append("; ");
					return b.toString();
				}
			};
			return accessibleContext;
		}
	}

	/** Frozen {@code .ff-fold summary}: disclosure for earlier observations. */
	private final class Fold extends JComponent implements HeightForWidth {
		private final String text;
		private final java.util.function.Consumer<Boolean> toggle;
		boolean open;

		Fold(String text, java.util.function.Consumer<Boolean> toggle) {
			this.text = text;
			this.toggle = toggle;
			setName("files-earlier-toggle");
			AdventureUi.activator(this, () -> { open = !open; toggle.accept(open); repaint(); });
		}

		@Override public int heightForWidth(int width) {
			FontMetrics fm = getFontMetrics(Style.SMALL.font(uiContext));
			return 16 + TextWrap.wrap(text, fm, Math.max(1, width - 30)).size() * fm.getHeight();
		}

		@Override public Dimension getPreferredSize() { return new Dimension(209, heightForWidth(209)); }

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = AdventureUi.prepare(g);
			g2.setFont(Style.SMALL.font(uiContext));
			FontMetrics fm = g2.getFontMetrics();
			g2.setColor(FOLD);
			int y = 8;
			for (String l : TextWrap.wrap(text, fm, Math.max(1, getWidth() - 30))) { g2.drawString(l, 6, y + fm.getAscent()); y += fm.getHeight(); }
			g2.drawString(open ? "⌄" : "›", getWidth() - 12, (getHeight() + fm.getAscent()) / 2 - 1);
			if (open) {
				g2.setColor(new Color(0x78, 0x63, 0x41, 0x66));
				g2.fillRect(0, getHeight() - 1, getWidth(), 1);
			}
			AdventureUi.focusRing(g2, this);
			g2.dispose();
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {
				@Override public AccessibleRole getAccessibleRole() { return AccessibleRole.TOGGLE_BUTTON; }
				@Override public String getAccessibleName() { return text; }
				@Override public AccessibleStateSet getAccessibleStateSet() {
					AccessibleStateSet s = super.getAccessibleStateSet();
					s.add(open ? AccessibleState.EXPANDED : AccessibleState.COLLAPSED);
					return s;
				}
			};
			return accessibleContext;
		}
	}

	/** Frozen {@code .ff-filter}: search and category side by side (shared components). */
	private final class FilterRow extends JPanel implements HeightForWidth {
		FilterRow() {
			super(null);
			setOpaque(false);
			setName("files-filter-row");
			add(search);
			add(filter);
		}

		@Override public int heightForWidth(int width) { return Math.max(search.heightForWidth(width), filter.heightForWidth(width)); }

		@Override public Dimension getPreferredSize() { return new Dimension(211, heightForWidth(211)); }

		@Override public void doLayout() {
			int fw = Math.max(filter.getMinimumSize().width, Math.round(getWidth() * 0.42f)), h = getHeight();
			search.setBounds(0, 0, Math.max(1, getWidth() - fw - 4), h);
			filter.setBounds(getWidth() - fw, 0, fw, h);
		}
	}

	/** Frozen {@code .ff-action}: bronze full-width button, 11px bold. */
	private final class FfAction extends JButton implements HeightForWidth {
		FfAction(String text) {
			super(text);
			setOpaque(false);
			setContentAreaFilled(false);
			setBorderPainted(false);
			setFocusPainted(false);
		}

		@Override public int heightForWidth(int width) {
			FontMetrics fm = getFontMetrics(Style.ROW.font(uiContext));
			return 14 + TextWrap.wrap(getText(), fm, Math.max(1, width - 8)).size() * fm.getHeight();
		}

		@Override public Dimension getPreferredSize() { return new Dimension(199, heightForWidth(199)); }

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = AdventureUi.prepare(g);
			int w = getWidth(), h = getHeight();
			g2.setPaint(new GradientPaint(0, 0, new Color(0x59462d), 0, h, new Color(0x32281c)));
			g2.fillRoundRect(0, 0, w - 1, h - 1, 6, 6);
			g2.setColor(new Color(0x9b7e4d));
			g2.drawRoundRect(0, 0, w - 1, h - 1, 6, 6);
			g2.setFont(Style.ROW.font(uiContext));
			FontMetrics fm = g2.getFontMetrics();
			g2.setColor(new Color(0xf0dab0));
			int y = 7;
			for (String l : TextWrap.wrap(getText(), fm, Math.max(1, w - 8))) { g2.drawString(l, (w - fm.stringWidth(l)) / 2, y + fm.getAscent()); y += fm.getHeight(); }
			if (isFocusOwner()) {
				g2.setColor(AdventureUi.FOCUS);
				g2.setStroke(new BasicStroke(2f));
				g2.drawRoundRect(1, 1, w - 3, h - 3, 6, 6);
			}
			g2.dispose();
		}
	}
}
