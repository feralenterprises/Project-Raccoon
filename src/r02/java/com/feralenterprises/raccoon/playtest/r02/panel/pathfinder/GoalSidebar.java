package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;

import com.feralenterprises.raccoon.ui.component.Card;
import com.feralenterprises.raccoon.ui.component.ProgressBar;
import com.feralenterprises.raccoon.ui.component.RButton;
import com.feralenterprises.raccoon.ui.component.TextBlock;
import com.feralenterprises.raccoon.ui.component.Tone;
import com.feralenterprises.raccoon.ui.layout.StackPanel;
import com.feralenterprises.raccoon.ui.model.DataState;
import com.feralenterprises.raccoon.ui.model.Evidence;
import com.feralenterprises.raccoon.ui.model.ProgressView;
import com.feralenterprises.raccoon.ui.theme.FontRole;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.GraphicsEnvironment;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Compact Pathfinder goal summary for the ~225 px sidebar: the chosen goal, progress, evidence coverage, the next
 * actionable step and what else is available now, with Change goal and Open Pathfinder Map. The full branching tree
 * lives in {@link PathfinderGoalMap}. Rebuilt by its owner whenever the {@link GoalSession} changes.
 */
final class GoalSidebar extends StackPanel {
	private final UiContext uiContext;
	private final GoalSession goals;
	private final Consumer<String> openGoalMap;

	GoalSidebar(UiContext ui, GoalSession goals, Consumer<String> openGoalMap) {
		super(7);
		this.uiContext = ui;
		this.goals = goals;
		this.openGoalMap = openGoalMap;
		setName("pf-goal-sidebar");
		setOpaque(false);
		build();
	}

	private TextBlock text(String name, FontRole role, Tone tone, String t) {
		TextBlock b = new TextBlock(uiContext, t, role, tone);
		b.setName(name);
		return b;
	}

	private RButton button(String name, String label, Runnable run) {
		RButton b = new RButton(uiContext, label);
		b.setName(name);
		b.addActionListener(e -> run.run());
		return b;
	}

	/**
	 * Compact goal summary for the sidebar: the chosen goal, progress, the next actionable step and what follows, with
	 * Change goal and Open Pathfinder Map. The full branching tree lives in the map window.
	 */
	/** Passed to the map opener to show the numbered journey instead of a map node. */
	static final String JOURNEY = "@journey";

	private void build() {
		GoalMapModel gm = goals.model();
		Card card = new Card(uiContext, "Pathfinder Goal");
		card.setName("pf-pathfinder-goal");
		if (gm == null) {
			card.addAll(text("pf-pg-error", FontRole.SMALL, Tone.MUTED, goals.loadError() == null ? "Goal planning is unavailable." : goals.loadError()));
			add(card);
			return;
		}
		ProgressBar bar = new ProgressBar(uiContext, new ProgressView("Goal steps", gm.done, Math.max(1, gm.total), DataState.ACTIVE, Evidence.NONE),
			ProgressBar.Variant.PROGRESS);
		bar.setName("pf-pg-bar");
		bar.getAccessibleContext().setAccessibleDescription(gm.done + " of " + gm.total + " steps complete"
			+ (gm.unknown > 0 ? ", " + gm.unknown + " need evidence" : ""));
		RButton change = new RButton(uiContext, "Change goal ›");
		change.setName("pf-pg-change");
		change.addActionListener(e -> { if (!GraphicsEnvironment.isHeadless()) GoalPicker.show(change, goals, null); });
		boolean quests = Boolean.TRUE.equals(gm.evidence.get("questsComplete"));
		Object bankNote = gm.evidence.get("bankNote");
		String evidence = (quests ? "Quest list read" : "Quest list not fully read") + " · "
			+ (Boolean.TRUE.equals(gm.evidence.get("bank")) ? "bank " + (bankNote == null ? "read" : bankNote) : "bank not seen yet");
		card.addAll(text("pf-pg-title", FontRole.BODY, Tone.ACCENT, gm.goalLabel), bar,
			text("pf-pg-evidence", FontRole.SMALL, Tone.MUTED, evidence), change);
		add(card);
		Card ready = new Card(uiContext, "Readiness");
		ready.setName("pf-pg-readiness");
		java.util.List<String> now = new java.util.ArrayList<>();
		int[] rc = gm.readyCounts();
		if (rc[0] > 0) now.add(rc[0] + (rc[0] == 1 ? " quest" : " quests") + " to start");
		if (rc[1] > 0) now.add(rc[1] + (rc[1] == 1 ? " item" : " items") + " to gather");
		if (rc[2] > 0) now.add(rc[2] + (rc[2] == 1 ? " skill" : " skills") + " to train");
		ready.addAll(text("pf-pg-ready-now", FontRole.SMALL, Tone.TEXT, now.isEmpty() ? "Nothing can be done right now on this goal."
			: "Ready now: " + String.join(" · ", now)));
		long startable = 0, tiers = 0;
		for (Map.Entry<String, String> e : goals.readiness().entrySet()) {
			if (!"READY".equals(e.getValue())) continue;
			if (goals.isDiary(e.getKey())) tiers++; else startable++;
		}
		List<String> acct = new ArrayList<>();
		if (startable > 0) acct.add(startable + (startable == 1 ? " quest" : " quests") + " you can start");
		if (tiers > 0) acct.add(tiers + (tiers == 1 ? " diary tier" : " diary tiers") + " you can finish");
		if (!acct.isEmpty())
			ready.addAll(text("pf-pg-ready-account", FontRole.SMALL, Tone.MUTED, "Account-wide: " + String.join(" · ", acct)
				+ " now · see Change goal"));
		if (gm.trainingMinutes > 0) {
			double h = gm.trainingMinutes / 60.0;
			ready.addAll(text("pf-pg-ready-training", FontRole.SMALL, Tone.MUTED, "Training left: "
				+ (h < 1 ? "under 1 hour" : h < 10 ? String.format(java.util.Locale.ROOT, "about %.1f hours", h) : "about " + Math.round(h) + " hours")
				+ ", best case"));
		}
		if (gm.unknown > 0)
			ready.addAll(text("pf-pg-ready-unknown", FontRole.SMALL, Tone.MUTED, gm.unknown + (gm.unknown == 1 ? " step needs" : " steps need")
				+ " evidence" + (Boolean.TRUE.equals(gm.evidence.get("bank")) ? "" : " · open your bank once")));
		add(ready);
		Card next = new Card(uiContext, "Next Step");
		next.setName("pf-pg-next-card");
		GoalMapModel.MapNode cur = gm.current();
		if (cur == null) {
			GoalMapModel.MapNode goalNode = gm.goal();
			next.addAll(text("pf-pg-next-none", FontRole.SMALL, Tone.TEXT, goalNode != null && goalNode.status == GoalMapModel.Status.DONE
				? "Goal complete." : "Nothing is actionable yet: " + (goalNode == null ? "" : gm.nextAction(goalNode))));
		} else {
			RButton nb = new RButton(uiContext, cur.label + " ›");
			nb.setName("pf-pg-next");
			nb.addActionListener(e -> openGoalMap.accept(cur.id));
			next.addAll(nb, text("pf-pg-next-sub", FontRole.SMALL, Tone.MUTED, gm.nextAction(cur)));
		}
		int shown = 0;
		for (String id : gm.nextSteps) {
			GoalMapModel.MapNode n = gm.all.get(id);
			if (n == null || (cur != null && (n.id.equals(cur.id) || cur.requires.contains(n.id)))) continue;
			if (shown == 0) next.addAll(text("pf-pg-also", FontRole.SMALL, Tone.MUTED, "Also available now"));
			RButton b = new RButton(uiContext, n.label);
			b.setName("pf-pg-also-" + shown);
			String target = gm.nodes.containsKey(n.id) ? n.id : null;
			b.addActionListener(e -> openGoalMap.accept(target));
			next.addAll(b);
			if (++shown == 3) break;
		}
		add(next);
		add(button("pf-open-journey", "View Full Journey", () -> openGoalMap.accept(JOURNEY)));
		add(button("pf-open-goal-map", "Open Pathfinder Map", () -> openGoalMap.accept(null)));
	}
}
