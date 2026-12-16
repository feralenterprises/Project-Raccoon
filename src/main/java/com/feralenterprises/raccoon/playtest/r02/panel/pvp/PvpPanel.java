package com.feralenterprises.raccoon.playtest.r02.panel.pvp;

import com.feralenterprises.raccoon.playtest.r02.panel.pvp.PvpUi.Style;
import com.feralenterprises.raccoon.playtest.r02.shared.PvpFeed;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteContext;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.FightOutcome;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.FightRecord;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.FightRecorder;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.PvpMode;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.PvpSnapshot;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.RiskPreview;
import com.feralenterprises.raccoon.ui.layout.StackPanel;
import com.feralenterprises.raccoon.ui.lifecycle.Disposable;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.swing.border.EmptyBorder;

/**
 * PVP-001: the PvP page. A hero with the character's area and skull state; Risk Preview (before you cross the ditch);
 * Last Encounter with its Death Recap (when you come back); recent fights. Shows only the signed-in character's own
 * state and facts; it never names, describes or tracks another player and never says what should have been clicked.
 */
final class PvpPanel extends StackPanel implements Disposable {
	private static final long serialVersionUID = 1L;
	private final transient RouteContext context;
	private final transient UiContext ui;
	private final transient PvpFeed feed;
	private final transient Runnable stopFeed;
	private final transient Runnable textScaleChanged = this::render;
	private String selectedId;
	private boolean timelineOpen, disposed;

	PvpPanel(RouteContext context) {
		super(8);
		this.context = context;
		this.ui = context.ui();
		this.feed = context.pvpFeed();
		setName("pvp");
		setOpaque(false);
		setBorder(new EmptyBorder(0, 0, 8, 0));
		stopFeed = feed.onChange(() -> { if (!disposed) render(); });
		ui.addChangeListener(textScaleChanged);
		render();
	}

	@Override public void dispose() {
		disposed = true;
		stopFeed.run();
		ui.removeChangeListener(textScaleChanged);
	}

	String selectedFightId() { return selectedId; }

	void render() {
		removeAll();
		PvpSnapshot s = feed.view();
		if (feed == PvpFeed.NONE || !s.signedIn) {
			add(new PvpUi.Hero(ui, "Own character only", "PvP", "Risk Preview · Last Encounter · Death Recap", false, false));
			add(new PvpUi.Section(ui, "pvp-signed-out", "Waiting for your character", null, PvpUi.METAL).with(
				new PvpUi.Line(ui, "pvp-signed-out-text", context.preview()
					? "PvP records your own fights while you play signed in. The offline review has none."
					: "Log in to see what you're risking and how your last fight went.", Style.BODY, PvpUi.TEXT)));
		} else {
			add(hero(s));
			add(riskSection(s));
			add(encounterSection(s));
			if (s.fights.size() >= 2) add(recentSection(s));
			add(new PvpUi.Line(ui, "pvp-privacy", "Only your own character is recorded. Nothing about other players is shown or stored.",
				Style.TINY, PvpUi.FAINT, 4));
		}
		revalidate();
		repaint();
	}

	// ---------------------------------------------------------------- hero

	private PvpUi.Hero hero(PvpSnapshot s) {
		String kicker;
		if (s.currentArea == null) kicker = "Outside PvP areas";
		else if (s.currentArea == PvpMode.WILDERNESS && s.wildernessLevel != null) kicker = "Wilderness · level " + s.wildernessLevel;
		else kicker = s.currentArea.label;
		String state = s.risk.available && s.risk.state.startsWith("Now: ") ? s.risk.state.substring(5) : "Reading your character…";
		state = state.isEmpty() ? state : Character.toUpperCase(state.charAt(0)) + state.substring(1);
		return new PvpUi.Hero(ui, kicker, "PvP", state, s.fightActive, s.currentArea != null && s.currentArea.itemsAtRisk());
	}

	// ---------------------------------------------------------------- Risk Preview

	private PvpUi.Section riskSection(PvpSnapshot s) {
		RiskPreview.Result r = s.risk;
		boolean practice = s.currentArea != null && s.currentArea.practice();
		String tag = practice ? "Practice" : r.available && r.carried.startsWith("Carrying ~") ? r.carried.substring(9).replace(" (GE)", "") : null;
		PvpUi.Section c = new PvpUi.Section(ui, "pvp-risk", "Risk Preview", tag, PvpUi.EMBER);
		if (!r.available) {
			for (String n : r.notes) c.with(new PvpUi.Line(ui, "pvp-risk-note", n, Style.SMALL, PvpUi.MUTED));
			return c;
		}
		if (practice) {
			c.with(new PvpUi.Line(ui, "pvp-risk-practice", r.notes.isEmpty() ? "Nothing is at risk here." : r.notes.get(0), Style.BODY, PvpUi.KEPT));
			return c;
		}
		if (r.lines.isEmpty()) {
			c.with(new PvpUi.Line(ui, "pvp-risk-empty", r.carried, Style.BODY, PvpUi.TEXT));
			return c;
		}
		c.with(new PvpUi.ScenarioBoard(ui, r.lines));
		RiskPreview.Line now = null;
		for (RiskPreview.Line l : r.lines) if (l.current) now = l;
		if (now != null && !now.keptIds.isEmpty()) c.with(new PvpUi.ItemStrip(ui, "pvp-risk-keeps", "You keep right now", now.keptIds, now.kept, now.keptCounts, this::icon));
		String hardcore = hardcoreNote();
		if (hardcore != null) c.with(new PvpUi.Line(ui, "pvp-risk-hardcore", hardcore, Style.SMALL, PvpUi.EMBER));
		c.with(new PvpUi.Rule(ui));
		for (String n : r.notes) c.with(new PvpUi.Line(ui, "pvp-risk-note", n, Style.TINY, PvpUi.FAINT));
		return c;
	}

	/** The game cache's own item sprite (live: RuneLite's ItemManager through the host), repainting when it loads. */
	private java.awt.image.BufferedImage icon(int itemId, Runnable loaded) {
		java.awt.image.BufferedImage img = null;
		try { if (context.snapshot().scope().live()) img = ui.assets().itemIcon(itemId, 1, loaded); } catch (RuntimeException unavailable) { img = null; }
		if (img == null) img = context.assets().item(itemId);
		return img;
	}

	/** Hardcore accounts: a PvP death is never safe. Only from the verified account type; unknown says nothing. */
	private String hardcoreNote() {
		try {
			com.feralenterprises.raccoon.playtest.r02.fixture.Evidence<com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.AccountType> t =
				context.snapshot().accountType();
			if (t == null || t.status() != com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus.VERIFIED || t.value() == null) return null;
			switch (t.value()) {
				case HARDCORE_GROUP: return "Hardcore Group Ironman: a PvP death costs the group one shared life, even against a groupmate.";
				case HARDCORE: return "Hardcore Ironman: a PvP death ends Hardcore status.";
				default: return null;
			}
		} catch (RuntimeException unavailable) { return null; }
	}

	// ---------------------------------------------------------------- Last Encounter + Death Recap

	private PvpUi.Section encounterSection(PvpSnapshot s) {
		FightRecord f = selected(s);
		String tag = f == null ? null : f.mode.practice() ? f.mode.label + " · practice" : f.mode.label;
		PvpUi.Section c = new PvpUi.Section(ui, "pvp-last-encounter", "Last Encounter", tag, f == null ? PvpUi.METAL : PvpUi.outcomeColor(f.outcome));
		if (s.fightActive) c.with(new PvpUi.Line(ui, "pvp-recording", "Recording a fight now. The summary appears here when it ends.", Style.SMALL, PvpUi.EMBER));
		if (f == null) {
			c.with(new PvpUi.Line(ui, "pvp-no-fight", "No PvP fight recorded yet. Fights in the Wilderness, on PvP worlds, in Last Man "
				+ "Standing and in PvP Arena are recorded automatically.", Style.SMALL, PvpUi.TEXT));
			if (!s.storageNote.isEmpty()) c.with(new PvpUi.Line(ui, "pvp-storage", s.storageNote, Style.TINY, PvpUi.FAINT));
			return c;
		}
		if (s.last() != null && !f.id.equals(s.last().id)) c.with(new PvpUi.Line(ui, "pvp-earlier", "Showing an earlier fight.", Style.TINY, PvpUi.GOLD));
		c.with(new PvpUi.OutcomeBadge(ui, f.outcome, outcomeText(f), where(f)));
		PvpUi.Grid2 tags = new PvpUi.Grid2("pvp-tags", 5);
		for (FightOutcome o : FightOutcome.TAGGABLE) {
			String account = s.account, id = f.id;
			PvpUi.Pill p = new PvpUi.Pill(ui, "pvp-tag-" + o.name().toLowerCase(Locale.ROOT), o.label, PvpUi.outcomeColor(o), f.outcome == o,
				() -> feed.retag(account, id, o));
			p.getAccessibleContext().setAccessibleName("Tag this fight as " + o.label + (f.outcome == o ? " (current)" : ""));
			tags.add(p);
		}
		c.with(tags, new PvpUi.Rule(ui), new PvpUi.DuelBar(ui, f.damageDealt, f.damageTaken));
		List<PvpUi.Facts.Fact> facts = new ArrayList<>();
		facts.add(new PvpUi.Facts.Fact(String.valueOf(f.hitsLanded), "Hits landed", null, PvpUi.DEALT));
		facts.add(new PvpUi.Facts.Fact(String.valueOf(f.hitsTaken), "Hits taken", null, PvpUi.mix(PvpUi.EMBER, PvpUi.HEAD, 0.2f)));
		facts.add(new PvpUi.Facts.Fact(String.valueOf(f.zeroHits), "Your hits of 0", "Landed, no damage", PvpUi.MUTED));
		facts.add(new PvpUi.Facts.Fact(String.valueOf(f.splashes), "Splashes", "Seen on your target", PvpUi.SPLASH));
		c.with(new PvpUi.Facts(ui, facts), new PvpUi.Line(ui, "pvp-supplies", suppliesText(f), Style.SMALL, PvpUi.TEXT),
			new PvpUi.Line(ui, "pvp-ended", "Ended: " + f.endReason.label + ".", Style.TINY, PvpUi.FAINT));
		if (f.deathRecap != null) recap(c, f.deathRecap);
		if (!f.timeline.isEmpty()) {
			c.with(new PvpUi.Toggle(ui, "pvp-timeline-toggle", (timelineOpen ? "Hide" : "Show") + " fight timeline (" + f.timeline.size() + ")",
				timelineOpen, () -> { timelineOpen = !timelineOpen; render(); }));
			if (timelineOpen) {
				StackPanel list = new StackPanel(1);
				list.setName("pvp-timeline");
				list.setOpaque(false);
				for (FightRecord.TimelineEntry e : f.timeline)
					list.add(new PvpUi.Moment(ui, String.format(Locale.ROOT, "%.1fs", e.tick * 0.6), e.text, PvpUi.kindColor(e.kind)));
				c.with(list);
			}
		}
		if (!s.storageNote.isEmpty()) c.with(new PvpUi.Line(ui, "pvp-storage", s.storageNote, Style.TINY, PvpUi.FAINT));
		return c;
	}

	private void recap(PvpUi.Section c, FightRecord.DeathRecap r) {
		c.with(new PvpUi.Rule(ui), new PvpUi.Line(ui, "pvp-recap-heading", "DEATH RECAP", Style.KICKER, PvpUi.EMBER),
			new PvpUi.Line(ui, "pvp-recap-summary", r.summary, Style.ROW, PvpUi.HEAD));
		if (!r.trace.isEmpty()) c.with(new PvpUi.HpChart(ui, r.trace, r.moments, FightRecorder.RECAP_TICKS));
		StackPanel list = new StackPanel(1);
		list.setName("pvp-recap-moments");
		list.setOpaque(false);
		if (!r.moments.isEmpty()) {
			for (FightRecord.TimelineEntry m : r.moments)
				list.add(new PvpUi.Moment(ui, m.tick == 0 ? "At death" : String.format(Locale.ROOT, "-%.1fs", m.tick * 0.6), m.text, PvpUi.kindColor(m.kind)));
		} else {
			for (String line : r.lines) list.add(new PvpUi.Line(ui, "pvp-recap-line", line, Style.SMALL, PvpUi.MUTED));
		}
		c.with(list);
	}

	// ---------------------------------------------------------------- recent fights

	private PvpUi.Section recentSection(PvpSnapshot s) {
		PvpUi.Section c = new PvpUi.Section(ui, "pvp-recent", "Recent fights", s.fights.size() + " saved", PvpUi.METAL);
		FightRecord showing = selected(s);
		for (FightRecord f : s.fights) {
			String id = f.id;
			c.with(new PvpUi.FightRow(ui, "pvp-fight-" + f.id, f.mode.label + " · " + f.outcome.label, ago(f.endedAtMs),
				PvpUi.outcomeColor(f.outcome), f == showing, f.mode.practice(), () -> { selectedId = id; timelineOpen = false; render(); }));
		}
		return c;
	}

	private FightRecord selected(PvpSnapshot s) {
		if (selectedId != null) for (FightRecord f : s.fights) if (f.id.equals(selectedId)) return f;
		selectedId = null;
		return s.last();
	}

	// ---------------------------------------------------------------- wording

	private String where(FightRecord f) {
		List<String> parts = new ArrayList<>();
		parts.add(f.mode.label + (f.wildernessLevel != null ? " lvl " + f.wildernessLevel : ""));
		long sec = f.durationSeconds();
		parts.add(sec < 60 ? sec + "s" : (sec / 60) + "m " + (sec % 60) + "s");
		parts.add(ago(f.endedAtMs));
		return String.join(" · ", parts);
	}

	static String outcomeText(FightRecord f) {
		if (f.outcome == FightOutcome.UNTAGGED) return "Not tagged yet";
		if (!f.outcomeAuto) return f.outcome.label + " · your tag";
		return f.outcome == FightOutcome.WIN ? "Win · your target died" : f.outcome.label + " · detected";
	}

	static String dealtText(FightRecord f) {
		StringBuilder b = new StringBuilder("You dealt ").append(f.damageDealt).append(" damage in ").append(plural(f.hitsLanded, "hit"));
		if (f.zeroHits > 0) b.append(" · ").append(plural(f.zeroHits, "hit")).append(" of 0");
		if (f.splashes > 0) b.append(" · ").append(plural(f.splashes, "splash")).append(" seen on your target");
		return b.append('.').toString();
	}

	static String suppliesText(FightRecord f) {
		List<String> parts = new ArrayList<>();
		parts.add(f.foodEaten == null ? "food not read" : f.foodEaten + " food");
		parts.add(f.brewDosesUsed == null ? "brews not read" : plural(f.brewDosesUsed, "brew dose"));
		if (f.otherDosesUsed != null && f.otherDosesUsed > 0) parts.add(plural(f.otherDosesUsed, "other dose"));
		return "Used " + String.join(" · ", parts) + ".";
	}

	private static String plural(int n, String noun) {
		String many = noun.endsWith("sh") ? noun + "es" : noun + "s";
		return n + " " + (n == 1 ? noun : many);
	}

	private String ago(long at) {
		long minutes = Math.max(0, (context.clock().now().toEpochMilli() - at) / 60_000L);
		if (minutes < 1) return "just now";
		if (minutes < 60) return minutes + " min ago";
		long hours = minutes / 60;
		if (hours < 48) return hours + (hours == 1 ? " hour ago" : " hours ago");
		return (hours / 24) + " days ago";
	}
}
