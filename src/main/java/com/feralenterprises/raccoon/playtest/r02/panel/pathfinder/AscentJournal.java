package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;

import static com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.AscentKit.*;

import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.AscentModel.Filter;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.AscentModel.Node;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.AscentModel.Record;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.AscentModel.St;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.AscentModel.Track;
import java.awt.Color;
import java.awt.Font;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import javax.swing.JComponent;

/**
 * Journal pages of the Ascent: the expedition overview, a waypoint or training track, and the searchable ledger. Plain
 * builders over the model; every action goes back through {@link Actions}. Pathfinder prepares the journey and never
 * shows quest steps: there are no walkthroughs here.
 */
final class AscentJournal {
	interface Actions {
		void go(String id, String from);
		void show(String id);
		void focus(String id);
		void unfocus();
		void lead(String id);
		void preview(String skill, int level);
		void scout(boolean all);
		void tab(AscentState.Tab tab);
		void back(String from);
		void jump(String anchor);
		void filter(Filter f);
		void openRoad();
		void spoilers(boolean on);
		BufferedImage sprite(String key);
		BufferedImage item(int id);
	}

	private final AscentModel m;
	private final AscentState s;
	private final Actions a;
	private final int charted;
	/** Named sections for the at-a-glance jumps. */
	final Map<String, JComponent> anchors = new LinkedHashMap<>();

	AscentJournal(AscentModel m, AscentState s, int charted, Actions a) { this.m = m; this.s = s; this.a = a; this.charted = charted; }

	private static final Font H2 = serif(Font.BOLD, 25f), BODY = sans(Font.PLAIN, 13.5f), SMALL = sans(Font.PLAIN, 12f), LEDE_I = serif(Font.ITALIC, 14f);
	private static final Color EYEBROW = new Color(0x6b3f17);

	private String lead() { return s.lead(m.goalId); }

	// ---------------------------------------------------------------- icons

	private Supplier<BufferedImage> iconFor(String id) {
		Track t = m.track(id);
		if (t != null) return () -> a.sprite("SKILL_" + t.skill);
		Node n = m.node(id);
		if (n == null) return null;
		switch (n.kind) {
			case "SKILL": return () -> a.sprite("SKILL_" + n.str("skill"));
			case "SPELLBOOK": return () -> a.sprite("SKILL_MAGIC");
			case "CHECK": case "CHOICE": return null;
			case "FIGHT": return () -> a.sprite("SKILL_ATTACK");
			case "ITEM": case "GEAR": case "REWARD": {
				int item = firstItem(n);
				if (item > 0) return () -> a.item(item);
				return () -> a.sprite("QUEST_TAB");
			}
			default: return () -> a.sprite("QUEST_TAB");
		}
	}

	private static int firstItem(Node n) {
		Object ids = n.detail.get("itemIds");
		if (ids instanceof List && !((List<?>) ids).isEmpty() && ((List<?>) ids).get(0) instanceof Number) return ((Number) ((List<?>) ids).get(0)).intValue();
		if (n.detail.get("itemId") instanceof Number) return ((Number) n.detail.get("itemId")).intValue();
		return 0;
	}

	private static String fallback(Node n) { return n == null ? null : "CHECK".equals(n.kind) ? "?" : "CHOICE".equals(n.kind) ? "⑂" : null; }

	// ---------------------------------------------------------------- helpers

	private static Para eyebrow(String t) { return new Para(t.toUpperCase(Locale.ROOT), sans(Font.BOLD, 10.5f), EYEBROW); }

	private static String hours(long minutes) {
		if (minutes <= 0) return "";
		if (minutes < 60) return "under 1 h";
		double h = minutes / 60.0;
		return "~" + (h < 10 ? String.format(Locale.ROOT, "%.1f", h).replace(".0", "") : String.valueOf(Math.round(h))) + " h";
	}

	private Row waypointRow(String id, String from) {
		Node n = m.node(id);
		List<Tag> tags = new ArrayList<>();
		if (id.equals(m.suggestion)) tags.add(Tag.suggested());
		if (id.equals(lead())) tags.add(Tag.lead());
		return new Row(glyph(n.st(), n.preview), iconFor(id), fallback(n), false, n.label, tags, m.statusText(n), null, () -> a.go(id, from));
	}

	private Row trackRow(Track t, String from) {
		List<Tag> tags = new ArrayList<>();
		if (t.id.equals(m.suggestion)) tags.add(Tag.suggested());
		if (t.id.equals(lead())) tags.add(Tag.lead());
		String sub = "Gates " + t.gatedOpen.size() + (t.gatedOpen.size() == 1 ? " open waypoint" : " open waypoints") + (t.minutes > 0 ? " · best case " + hours(t.minutes) : "");
		return new Row(t.done ? Glyph.DONE : t.locked() ? Glyph.BLOCKED : Glyph.READY, iconFor(t.id), null, true,
			title(t.skill) + " " + t.shown + " → " + t.target, tags, sub, null, () -> a.go(t.id, from));
	}

	private static String title(String s) { return AscentModel.title(s); }

	/** A start requirement row, with shared, alternative and cloud tags. */
	private Row reqRow(Node r) {
		St st = r.st();
		Glyph gl = glyph(st, r.preview);
		if ("SKILL".equals(r.kind)) {
			Track t = m.tracks.get(r.str("skill"));
			List<Tag> tags = new ArrayList<>();
			if (t != null && t.locked() && st != St.DONE) tags.add(Tag.plain("locked"));
			String sub = st == St.DONE ? (r.preview ? "Met in preview only" : "Met")
				: (t == null || !t.haveKnown ? "Level not observed yet" : "You have " + t.shown) + (r.detail.get("bestCaseMinutes") instanceof Number ? " · planner best case " + hours(((Number) r.detail.get("bestCaseMinutes")).longValue()) : "");
			return new Row(gl, iconFor(r.id), null, true, r.num("level") + " " + title(r.str("skill")), tags, sub, null, () -> a.go(AscentModel.TRACK + r.str("skill"), s.from));
		}
		if ("QUEST_POINTS".equals(r.kind))
			return new Row(gl, () -> a.sprite("QUEST_TAB"), null, false, r.label, null, r.str("text") != null ? r.str("text") : r.sub, null, null);
		if ("CHOICE".equals(r.kind))
			return new Row(gl, null, "⑂", false, r.label, Collections.singletonList(Tag.alt("either path")), st == St.DONE ? "Satisfied" : "Any one option satisfies this", null, () -> a.go(r.id, s.from));
		List<Tag> tags = new ArrayList<>();
		int shared = m.sharedBy(r.id);
		if (shared > 1) tags.add(Tag.shared(shared));
		int leg = m.legOf(r.id);
		if (st != St.DONE && leg > charted) tags.add(Tag.cloud());
		boolean onMap = AscentModel.WAYPOINT.contains(r.kind);
		String sub = st == St.DONE ? (r.preview ? "Done in preview only" : "Completed") : m.statusText(r) + (leg > 0 ? " · Leg " + roman(leg) : "");
		return new Row(gl, iconFor(r.id), fallback(r), false, r.label, tags, sub, null, onMap ? () -> a.go(r.id, s.from) : null);
	}

	private static String roman(int leg) { return AscentModel.ROMAN[Math.min(leg + 1, AscentModel.ROMAN.length - 1)]; }

	private Row itemRow(Node n) {
		if ("GEAR".equals(n.kind)) return new Row(Glyph.OPTIONAL, iconFor(n.id), null, true, n.label, null, "Your choice · not tracked", null, null);
		St st = n.st();
		String right = st == St.DONE ? "Have" : st == St.UNKNOWN ? "Unverified" : n.sub == null ? "Need" : n.sub;
		List<Tag> tags = new ArrayList<>();
		int v = AscentModel.variants(n);
		if (v > 1) tags.add(Tag.alt("any of " + v));
		Object f = n.detail.get("for");
		int fors = 0;
		if (f instanceof List) for (Object o : (List<?>) f) if (m.closure.contains(String.valueOf(o))) fors++;
		if (fors > 1) tags.add(Tag.shared(fors));
		String sub = (Boolean.FALSE.equals(n.detail.get("consumed")) ? "Kept" : "Used up") + (right.length() > 16 ? " · " + right : "");
		return new Row(glyph(st, n.preview), iconFor(n.id), null, true, n.label, tags, sub, right.length() > 16 ? null : right, null);
	}

	private Strip buttons(List<Cell> cells) { return new Strip(Strip.Style.BUTTONS, cells); }

	private static Cell btn(String text, Runnable r) { return new Cell(text, null, r, false, null); }

	// ---------------------------------------------------------------- expedition

	Page expedition() {
		Page p = new Page(6);
		Node g = m.goal;
		if (g == null) { p.add(new Para("This destination has no plan yet.", BODY, INK2)); return p; }
		String[] nm = AscentModel.splitGoal(g.label);
		String diff = g.str("difficulty"), mem = g.str("membership");
		String metadata = String.join(" · ", java.util.stream.Stream.of(diff == null ? null : title(diff),
			mem == null ? null : ("P2P".equals(mem) ? "Members" : "Free"), g.num("questPoints") > 0 ? g.num("questPoints") + " QP" : null)
			.filter(java.util.Objects::nonNull).collect(java.util.stream.Collectors.toList()));
		if (!metadata.isEmpty()) p.add(eyebrow(metadata));
		p.add(new Para(nm[0], H2, new Color(0x1d1209), 1.15f));
		if (!nm[1].isEmpty()) p.add(new Para(nm[1], LEDE_I, INK2));
		if (m.summitReached()) {
			p.add(new Pills(Collections.singletonList(Pills.done("✓ Summit reached"))));
			p.add(new Para("This account has completed the destination. Every requirement on the way is part of the road behind.", BODY, INK2));
			List<Node> rw = m.rewards(g);
			if (!rw.isEmpty()) {
				p.add(new Heading("Spoils earned", String.valueOf(rw.size())));
				for (Node r : rw) p.add(new Row(Glyph.DONE, iconFor(r.id), null, false, r.label, null, null, null, null));
			}
			p.add(buttons(Arrays.asList(btn("Walk the road behind", a::openRoad), btn("Open the ledger", () -> a.tab(AscentState.Tab.LEDGER)))));
			return p;
		}
		AscentModel.Stats rs = m.reqStats(g);
		p.add(new Meter(rs.total == 0 ? 0 : (double) rs.met / rs.total, false));
		p.add(new Para(rs.met + " of " + rs.total + " start requirements met · " + (m.summitLegs <= 0 ? "ready to start" + (g.preview ? " (preview)" : "")
			: m.summitLegs + (m.summitLegs > 1 ? " legs" : " leg") + " between camp and the summit") + (m.anyPreview ? " · ◆ includes previews" : ""), BODY, INK2));
		if (m.suggestion != null) {
			Frame f = new Frame(new Color(0x9a4a26));
			f.add(new Para("A GOOD FIRST STEP", sans(Font.BOLD, 10.5f), CRIMSON));
			Track t = m.track(m.suggestion);
			String toward;
			if (t != null) {
				List<String> names = new ArrayList<>();
				for (String x : t.gatedOpen) { if (names.size() == 2) break; names.add(m.name(x)); }
				toward = names.isEmpty() ? "" : " · opens the way to " + String.join(", ", names);
			} else {
				List<String> up = m.leadsTo(m.suggestion);
				toward = up.isEmpty() ? "" : " · opens the way to " + m.name(up.get(0));
			}
			f.add(new Row(Glyph.READY, iconFor(m.suggestion), fallback(m.node(m.suggestion)), t != null,
				t != null ? "Train " + title(t.skill) + " to " + t.target : m.node(m.suggestion).label, null,
				"First within-reach step on the planner's route for this account" + toward, null, () -> a.go(m.suggestion, "ov")));
			f.add(new Para("A suggestion, not an order. Everything within reach is equally valid.", SMALL, INK2));
			p.add(f);
		}
		leadCard(p);
		List<String> reach = m.legs.isEmpty() ? Collections.emptyList() : m.legs.get(0);
		List<Track> trainable = m.trainableNow();
		p.add(new Heading("Within reach now", reach.size() + (reach.size() == 1 ? " waypoint · " : " waypoints · ") + trainable.size() + (trainable.size() == 1 ? " skill" : " skills") + " · any order"));
		if (reach.isEmpty() && trainable.isEmpty()) p.add(new Para("Nothing is open right now; check the items that need verifying below.", BODY, INK3));
		for (int i = 0; i < Math.min(10, reach.size()); i++) p.add(waypointRow(reach.get(i), "ov"));
		if (reach.size() > 10) p.add(buttons(Collections.singletonList(btn("…and " + (reach.size() - 10) + " more within reach, in the Ledger",
			() -> { s.query = ""; a.filter(Filter.REACH); a.tab(AscentState.Tab.LEDGER); }))));
		for (Track t : trainable) p.add(trackRow(t, "ov"));
		List<Node> hold = m.holdingBack();
		if (!hold.isEmpty()) {
			p.add(new Heading("Holding you back", hold.size() + " of the summit's requirements"));
			for (Node r : hold) {
				if ("SKILL".equals(r.kind)) { p.add(reqRow(r)); continue; }
				List<String> miss = new ArrayList<>();
				for (String q : r.requires) { Node qn = m.node(q); if (qn != null && qn.st() != St.DONE) miss.add(m.name(q)); }
				String sub = "Needs " + String.join(", ", miss.subList(0, Math.min(3, miss.size()))) + (miss.size() > 3 ? " +" + (miss.size() - 3) : "");
				p.add(new Row(Glyph.BLOCKED, iconFor(r.id), null, false, r.label, null, sub, "Leg " + roman(m.legOf(r.id)), () -> a.go(r.id, "ov")));
			}
		}
		List<Node> unk = m.needsChecking();
		boolean fights = !m.fights(g).isEmpty();
		if (!unk.isEmpty() || fights) {
			p.add(new Heading("Needs checking", "unknown stays unknown"));
			for (Node n : unk) p.add(new Row(Glyph.UNKNOWN, iconFor(n.id), fallback(n), false, n.label, null, m.statusText(n), null, () -> a.go(n.id, "ov")));
			if (fights) p.add(new Row(Glyph.UNKNOWN, () -> a.sprite("SKILL_ATTACK"), null, false, "Combat readiness", null,
				(m.combatLevel != null ? "Combat " + m.combatLevel + " · " : "") + (Boolean.TRUE.equals(m.evidence.get("carriedComplete")) ? "gear not assessed" : "gear not read"), null, () -> a.go(m.goalId, "ov")));
		}
		List<Node> items = m.supplies(g, false);
		if (!items.isEmpty()) {
			int have = 0, unv = 0;
			for (Node it : items) { if (it.st() == St.DONE) have++; else if (it.st() == St.UNKNOWN) unv++; }
			p.add(new Heading("Provisions for the summit", "not start requirements"));
			p.add(new Row(Glyph.OPTIONAL, () -> a.sprite("QUEST_TAB"), null, true, have + " in hand · " + (items.size() - have - unv) + " to gather" + (unv > 0 ? " · " + unv + " unverified" : ""),
				null, Boolean.TRUE.equals(m.evidence.get("bank")) ? "From your bank evidence" : "Bank not seen yet. Nothing is assumed owned or missing.", null,
				() -> { a.go(m.goalId, "ov"); a.jump("bring"); }));
		}
		p.add(buttons(Arrays.asList(btn("Destination details", () -> a.go(m.goalId, "ov")), btn("Search the ledger", () -> a.tab(AscentState.Tab.LEDGER)))));
		return p;
	}

	private void leadCard(Page p) {
		String id = lead();
		if (id == null || !m.exists(id)) return;
		Track t = m.track(id);
		Node n = m.node(id);
		boolean done = t != null ? t.done && !t.preview : n.st() == St.DONE && !n.preview;
		String nm = t != null ? "Train " + title(t.skill) + " to " + t.target : n.label;
		String st = t != null ? (t.done ? (t.preview ? "Met in preview" : "Met") : t.locked() ? "Locked" : "Trainable now · " + t.shown + " → " + t.target) : m.statusText(n);
		List<String> fs = t == null && n.st() == St.BLOCKED ? m.firstSteps(id) : Collections.emptyList();
		Frame f = new Frame(REACH2);
		f.add(new Para("⌖ YOUR LEAD", sans(Font.BOLD, 10.5f), new Color(0x1d4a2e)));
		f.add(new Row(Glyph.LEAD, iconFor(id), fallback(n), t != null, nm, null,
			done ? "Completed. Choose a new lead whenever you like." : st + (fs.isEmpty() ? "" : " · begin with " + m.name(fs.get(0))), null, () -> a.go(id, "ov")));
		f.add(new Para("Your own bearing for this account. The planner's suggestion is unchanged.", SMALL, INK2));
		f.add(buttons(Collections.singletonList(btn("Clear my lead", () -> a.lead(null)))));
		p.add(f);
	}

	// ---------------------------------------------------------------- waypoint

	private void backLink(Page p) {
		if ("lg".equals(s.from)) p.add(buttons(Collections.singletonList(btn("← Back to the ledger", () -> a.back("lg")))));
		else p.add(buttons(Collections.singletonList(btn("← Back to the plan", () -> a.back("ov")))));
	}

	private Cell leadCell(String id, boolean done) {
		if (done || id.equals(m.goalId)) return null;
		String cur = lead();
		if (id.equals(cur)) return new Cell("⌖ Clear my lead", null, () -> a.lead(null), false, new Color(0xbcd9b8));
		return new Cell(cur == null ? "⌖ Mark as my lead" : "⌖ Make this my lead instead", null, () -> a.lead(id), false, new Color(0xbcd9b8));
	}

	private Cell focusCell(String id, boolean done) {
		if (done || id.equals(m.goalId)) return null;
		if (s.focus != null && s.focus.id.equals(id)) return new Cell("↩ Return to full chart", null, a::unfocus, false, LEATHER3);
		return new Cell("◎ Focus this branch", null, () -> a.focus(id), false, LEATHER3);
	}

	Page waypoint(String id) {
		Track t = m.track(id);
		if (t != null) return track(t);
		Page p = new Page(6);
		Node n = m.node(id);
		if (n == null) return expedition();
		St st = n.st();
		boolean goal = id.equals(m.goalId);
		String[] nm = goal ? AscentModel.splitGoal(n.label) : new String[]{n.label, ""};
		AscentModel.Stats rs = m.reqStats(n);
		int leg = m.legOf(id);
		List<Node> items = m.supplies(n, false), gear = m.supplies(n, true), rw = m.rewards(n), fights = m.fights(n);
		backLink(p);
		String kind = goal ? "Destination" : "MINIQUEST".equals(n.kind) ? "Miniquest" : "QUEST_START".equals(n.kind) ? "Quest start" : "CHECK".equals(n.kind) ? "In-game check"
			: "CHOICE".equals(n.kind) ? "Choice of paths" : "SPELLBOOK".equals(n.kind) ? "Spellbook" : "DIARY_TIER".equals(n.kind) ? "Achievement diary"
			: "DIARY_TASK".equals(n.kind) ? "Diary task" : "Quest";
		String diff = n.str("difficulty"), mem = n.str("membership");
		p.add(eyebrow(kind + (diff != null && !"MINIQUEST".equals(diff) ? " · " + title(diff) : "") + (mem != null && !"MINIQUEST".equals(mem) ? " · " + ("P2P".equals(mem) ? "Members" : "Free") : "")
			+ (n.num("questPoints") > 0 ? " · " + n.num("questPoints") + " QP" : "")));
		p.add(new Para(nm[0], H2, new Color(0x1d1209), 1.15f));
		if (!nm[1].isEmpty()) p.add(new Para(nm[1], LEDE_I, INK2));
		List<Pills.P> pills = new ArrayList<>();
		String sw = st == St.DONE ? "Completed" : st == St.READY ? "Within reach" : st == St.BLOCKED ? "Blocked" : "Unverified";
		pills.add(n.preview ? Pills.preview(sw + " · preview") : st == St.DONE ? Pills.done(sw) : st == St.READY ? Pills.ready(sw) : st == St.BLOCKED ? Pills.blocked(sw) : Pills.unknown(sw));
		if (st != St.DONE && leg > 0 && !goal) pills.add(Pills.opt("Leg " + roman(leg) + " · " + leg + (leg > 1 ? " legs" : " leg") + " above camp"));
		if (id.equals(m.suggestion)) pills.add(Pills.blocked("Suggested"));
		if (id.equals(lead())) pills.add(Pills.lead("⌖ Your lead"));
		p.add(new Pills(pills));
		List<Node> missing = new ArrayList<>();
		for (Node r : rs.reqs) if (r.st() != St.DONE) missing.add(r);
		if (st == St.DONE) p.add(new Note(Note.Kind.DONE, n.preview ? Glyph.PREVIEW : Glyph.DONE, null, n.preview ? "Counted as done in preview only. Real evidence has not confirmed it." : "Completed on this account."));
		else if (st == St.READY) p.add(new Note(Note.Kind.READY, Glyph.READY, "You can start this now" + ("QUEST_START".equals(n.kind) ? ", and only starting it is needed" : "") + (n.preview ? " (in preview)." : "."),
			items.isEmpty() ? "" : "Supplies below are for later, not to begin."));
		else if (st == St.UNKNOWN) p.add(new Note(Note.Kind.UNKNOWN, Glyph.UNKNOWN, null, "CHECK".equals(n.kind) ? "Pathfinder can't read this from account evidence. Check it in game."
			: "SPELLBOOK".equals(n.kind) ? "Spellbook not read yet. It stays unverified, never assumed." : "Unverified. Pathfinder will not treat it as met or missing."));
		else {
			List<String> mn = new ArrayList<>();
			for (int i = 0; i < Math.min(3, missing.size()); i++) mn.add(m.name(missing.get(i).id));
			p.add(new Note(Note.Kind.BLOCKED, Glyph.BLOCKED, "Not yet.", missing.size() + " of " + rs.total + (rs.total == 1 ? " start requirement" : " start requirements") + " still open"
				+ (mn.isEmpty() ? "." : ": " + String.join(", ", mn) + (missing.size() > 3 ? " and " + (missing.size() - 3) + " more." : "."))));
		}
		List<Cell> glance = new ArrayList<>();
		if (rs.total > 0) glance.add(new Cell(rs.met + "/" + rs.total, "start reqs met", () -> a.jump("start"), false, null));
		if (!items.isEmpty()) { int have = 0; for (Node it : items) if (it.st() == St.DONE) have++; glance.add(new Cell(have + "/" + items.size(), "supplies in hand", () -> a.jump("bring"), false, null)); }
		if (!fights.isEmpty()) glance.add(new Cell(String.valueOf(fights.size()), fights.size() == 1 ? "fight · unverified" : "fights · unverified", () -> a.jump("fights"), false, null));
		if (!rw.isEmpty()) glance.add(new Cell(String.valueOf(rw.size()), st == St.DONE ? "earned" : "unlocks", () -> a.jump("unlocks"), false, null));
		if (glance.size() > 1) p.add(new Strip(Strip.Style.GLANCE, glance));
		if (n.preview) p.add(new Note(Note.Kind.PREVIEW, Glyph.PREVIEW, null, "This state comes from a preview you set. The planner recalculated it from a hypothetical level; nothing has been verified."));
		if ("CHECK".equals(n.kind)) p.add(new Note(Note.Kind.SLATE, null, null, (n.str("note") == null ? "This cannot be read from account evidence. Check it in game." : n.str("note"))
			+ " Pathfinder will not treat it as met or missing until it is confirmed."));
		if ("SPELLBOOK".equals(n.kind) && n.str("note") != null) p.add(new Note(Note.Kind.SLATE, null, null, n.str("note")));
		if ("QUEST_START".equals(n.kind) && n.str("note") != null) p.add(new Note(Note.Kind.PLAIN, null, null, n.str("note")));
		if ("CHOICE".equals(n.kind)) {
			p.add(new Heading("Either path satisfies this", "alternatives"));
			Object os = n.detail.get("optionStatus");
			for (int i = 0; i < n.alternatives.size(); i++) {
				String label = i < n.alternativeLabels.size() ? n.alternativeLabels.get(i) : "Way " + (i + 1);
				St o = os instanceof List && i < ((List<?>) os).size() ? stOf(String.valueOf(((List<?>) os).get(i))) : St.UNKNOWN;
				List<String> names = new ArrayList<>();
				for (String r : n.alternatives.get(i)) names.add(m.name(r));
				p.add(new Row(glyph(o, false), null, "⑂", false, label, null, names.isEmpty() ? null : String.join(", ", names), null, null));
			}
			p.add(new Para("Pathfinder never picks one for you; every route stays open until one is met.", SMALL, INK3));
		}
		if (st == St.BLOCKED) {
			List<String> fs = m.firstSteps(id);
			int open = m.openBeneath(id);
			p.add(new Heading("Where to begin", fs.size() + " can start now · any order"));
			if (fs.isEmpty()) p.add(new Para("Nothing in this branch can start yet. Check the unverified requirements below.", BODY, INK3));
			for (int i = 0; i < Math.min(6, fs.size()); i++) {
				String x = fs.get(i);
				Track tt = m.track(x);
				if (tt != null) p.add(new Row(Glyph.READY, iconFor(x), null, true, "Train " + title(tt.skill) + " " + tt.shown + " → " + tt.target, null,
					"Trainable now" + (tt.minutes > 0 ? " · planner best case " + hours(tt.minutes) : ""), null, () -> a.go(x, s.from)));
				else p.add(waypointRow(x, s.from));
			}
			if (fs.size() > 6) p.add(new Para("…and " + (fs.size() - 6) + " more. Focus the branch to see them all.", SMALL, INK3));
			p.add(new Para(open + (open == 1 ? " open step sits" : " open steps sit") + " beneath this waypoint in total.", SMALL, INK3));
		}
		if (rs.total > 0) {
			Heading h = new Heading(goal ? "Start requirements" : "To start", rs.met + " of " + rs.total + " met");
			anchors.put("start", h);
			p.add(h);
			p.add(new Meter((double) rs.met / rs.total, false));
			List<Node> sorted = new ArrayList<>(rs.reqs);
			List<St> order = Arrays.asList(St.BLOCKED, St.READY, St.UNKNOWN, St.DONE);
			sorted.sort((x, y) -> order.indexOf(x.st()) - order.indexOf(y.st()));
			for (Node r : sorted) p.add(reqRow(r));
		} else if (AscentModel.WAYPOINT.contains(n.kind) && !"CHOICE".equals(n.kind) && !"CHECK".equals(n.kind) && !"SPELLBOOK".equals(n.kind)) {
			p.add(new Heading("To start", null));
			p.add(new Para("No start requirements recorded.", BODY, INK3));
		}
		if (!items.isEmpty()) {
			int have = 0, unv = 0;
			for (Node it : items) { if (it.st() == St.DONE) have++; else if (it.st() == St.UNKNOWN) unv++; }
			Heading h = new Heading("Bring along", "later supplies · not needed to start");
			anchors.put("bring", h);
			p.add(h);
			boolean bank = Boolean.TRUE.equals(m.evidence.get("bank"));
			p.add(new Para(have + " in hand · " + (items.size() - have - unv) + " to gather" + (unv > 0 ? " · " + unv + " unverified" : "")
				+ (bank ? "." : ". Bank not seen yet, so ownership is unknown, not missing."), BODY, INK2));
			for (Node it : items) p.add(itemRow(it));
		}
		if (!gear.isEmpty()) {
			p.add(new Heading("Optional preparation", "helps · never a gate"));
			for (Node gn : gear) p.add(itemRow(gn));
		}
		if (!fights.isEmpty()) {
			int mx = 0;
			for (Node f : fights) mx = Math.max(mx, f.num("level"));
			Heading h = new Heading("Encounters", fights.size() + (fights.size() == 1 ? " fight" : " fights") + " · readiness unverified");
			anchors.put("fights", h);
			p.add(h);
			p.add(new Para(fights.size() + (fights.size() == 1 ? " required fight" : " required fights") + (mx > 0 ? ", toughest level " + mx : "") + ". "
				+ (m.combatLevel != null ? "Your combat level is " + m.combatLevel + "; " : "") + "gear is not read, so readiness stays unverified.", BODY, INK2));
			if (s.spoilers) {
				for (Node f : fights) p.add(new Row(Glyph.UNKNOWN, () -> a.sprite("SKILL_ATTACK"), null, false, f.label, null, f.sub, null, null));
				p.add(buttons(Collections.singletonList(btn("Hide opponent names", () -> a.spoilers(false)))));
			} else p.add(buttons(Collections.singletonList(btn("Show opponent names (may spoil the story)", () -> a.spoilers(true)))));
		}
		if (!rw.isEmpty()) {
			Heading h = new Heading(st == St.DONE ? "Earned" : "Unlocks", String.valueOf(rw.size()));
			anchors.put("unlocks", h);
			p.add(h);
			for (Node r : rw) p.add(new Row(st == St.DONE ? Glyph.DONE : Glyph.OPTIONAL, iconFor(r.id), null, false, r.label, null, null, null, null));
		}
		if (!goal) {
			List<String> ch = m.leadsTo(id);
			if (!ch.isEmpty()) {
				p.add(new Heading("Why it's on your journey", null));
				List<String> names = new ArrayList<>();
				for (String c : ch) names.add(m.name(c));
				int others = Math.max(0, m.sharedBy(id) - 1);
				p.add(new Para((st == St.DONE ? "Counted toward " : "Leads toward ") + String.join(" → ", names)
					+ (others > 0 ? ", and " + others + (others == 1 ? " other waypoint needs it too." : " other waypoints need it too.") : "."), BODY, INK2));
				p.add(buttons(Collections.singletonList(btn("Go to " + m.name(ch.get(0)), () -> a.go(ch.get(0), s.from)))));
			}
		}
		List<Cell> acts = new ArrayList<>();
		acts.add(btn("Show on map", () -> a.show(id)));
		Cell fc = focusCell(id, st == St.DONE && !n.preview);
		if (fc != null) acts.add(fc);
		Cell lc = leadCell(id, st == St.DONE && !n.preview);
		if (lc != null) acts.add(lc);
		if (goal && charted < m.legs.size() - 1) acts.add(btn("Reveal the whole climb", () -> a.scout(true)));
		p.add(new Gap(4));
		p.add(buttons(acts));
		if (!goal && AscentModel.WAYPOINT.contains(n.kind))
			p.add(new Para("Pathfinder prepares the journey. It does not show quest steps, dialogue or puzzle solutions; use Quest Helper for those.", SMALL, INK3));
		return p;
	}

	private static St stOf(String s) { return "DONE".equals(s) ? St.DONE : "READY".equals(s) ? St.READY : "BLOCKED".equals(s) ? St.BLOCKED : St.UNKNOWN; }

	private Page track(Track t) {
		Page p = new Page(6);
		backLink(p);
		boolean pvMet = t.done && t.preview;
		p.add(eyebrow("Training · one track for this journey"));
		p.add(new Para(title(t.skill), H2, new Color(0x1d1209), 1.15f));
		p.add(new Para(t.done ? (pvMet ? "Every level is met in preview." : "Every level this journey asks for is met.") : "Reach " + t.target + " for everything on this journey", LEDE_I, INK2));
		List<Pills.P> pills = new ArrayList<>();
		pills.add(t.done ? (pvMet ? Pills.preview("Met in preview") : Pills.done("Met")) : t.locked() ? Pills.blocked("Locked") : Pills.ready("Trainable now"));
		if (t.previewLevel > 0 && !pvMet) pills.add(Pills.preview("Preview level " + t.previewLevel));
		if (t.id.equals(m.suggestion)) pills.add(Pills.blocked("Suggested"));
		if (t.id.equals(lead())) pills.add(Pills.lead("⌖ Your lead"));
		p.add(new Pills(pills));
		String have = t.haveKnown ? String.valueOf(t.have) : "not observed";
		p.add(new Para("Your level: " + have + (t.previewLevel > 0 ? " (◆ preview " + t.previewLevel + ")" : "") + " · highest needed: " + t.target
			+ (t.minutes > 0 ? " · planner best case " + hours(t.minutes) : ""), BODY, INK));
		p.add(new Meter(t.target == 0 ? 1 : Math.min(1, (double) t.shown / t.target), true));
		if (t.previewLevel > 0) p.add(new Note(Note.Kind.PREVIEW, Glyph.PREVIEW, null, "Simulated. The real account is still at " + have
			+ ". The planner re-planned with " + title(t.skill) + " " + t.previewLevel + " so you can see what it would open. Nothing on the account changed."));
		if (t.locked()) {
			List<String> names = new ArrayList<>();
			for (String r : t.lockBy) names.add(m.name(r));
			p.add(new Note(Note.Kind.PLAIN, null, null, "Training is locked until " + String.join(", ", names) + " is complete."));
		}
		p.add(new Heading("Levels this journey asks for", "one track, not " + t.levels.size() + " waypoints"));
		List<AscentModel.Node> rev = new ArrayList<>(t.levels);
		Collections.reverse(rev);
		for (Node lv : rev) {
			List<String> fors = new ArrayList<>();
			Object f = lv.detail.get("for");
			if (f instanceof List) for (Object o : (List<?>) f) fors.add(m.name(String.valueOf(o)));
			boolean unnecessary = "UNNECESSARY".equals(lv.relevance) && lv.st() != St.DONE;
			p.add(new Row(unnecessary ? Glyph.OPTIONAL : glyph(lv.st(), lv.preview), iconFor(lv.id), null, true, String.valueOf(lv.num("level")), null,
				(fors.isEmpty() ? "Required on this journey" : String.join(", ", fors)) + (unnecessary ? " · no longer needed" : ""), null, null));
		}
		if (!t.gated.isEmpty()) {
			p.add(new Heading("Gates on the map", t.gatedOpen.size() + " open · " + (t.gated.size() - t.gatedOpen.size()) + " completed"));
			List<String> gs = new ArrayList<>(t.gated);
			gs.sort((x, y) -> Boolean.compare(m.node(x).st() == St.DONE, m.node(y).st() == St.DONE));
			for (String gid : gs) { Node gn = m.node(gid); p.add(new Row(glyph(gn.st(), gn.preview), iconFor(gid), fallback(gn), false, m.name(gid), null, gid.equals(m.goalId) ? "Destination" : m.statusText(gn), null, () -> a.go(gid, s.from))); }
		}
		List<Cell> acts = new ArrayList<>();
		acts.add(btn("Show on map", () -> a.show(t.id)));
		Cell fc = focusCell(t.id, t.done && !t.preview);
		if (fc != null) acts.add(fc);
		Cell lc = leadCell(t.id, t.done && !t.preview);
		if (lc != null) acts.add(lc);
		if (!t.done) acts.add(new Cell("◆ Preview at level " + t.target, null, () -> a.preview(t.skill, t.target), false, new Color(0xd6c6e6)));
		if (t.previewLevel > 0) acts.add(btn("Clear preview", () -> a.preview(t.skill, 0)));
		p.add(new Gap(4));
		p.add(buttons(acts));
		p.add(new Para("Previews ask the planner how the route would change once evidence confirms the level. They never change the real account and are forgotten when you sign out.", SMALL, INK3));
		return p;
	}

	// ---------------------------------------------------------------- ledger

	/** The ledger header; the search field is supplied by the window so typing never loses focus. */
	Page ledgerHead(JComponent search) {
		Page p = new Page(6);
		p.add(buttons(Collections.singletonList(btn("← Back to the plan", () -> a.back("ov")))));
		p.add(new Para("Every requirement", H2, new Color(0x1d1209), 1.15f));
		p.add(new Para("The full start-requirement tree for " + AscentModel.splitGoal(m.goalLabel)[0]
			+ " on this account, including what is still in cloud, plus supplies and history. Choose an entry to reveal it on the map.", BODY, INK2));
		p.add(search);
		return p;
	}

	/** Filter chips, the result count and the grouped results for the current query and filter. */
	List<JComponent> ledgerResults() {
		List<JComponent> out = new ArrayList<>();
		List<Record> all = m.ledger(charted);
		List<Cell> chips = new ArrayList<>();
		for (Filter f : Filter.values()) {
			int c = 0;
			for (Record r : all) if (AscentModel.matches(r, s.query) && AscentModel.matches(r, f)) c++;
			chips.add(new Cell(f.label, String.valueOf(c), () -> a.filter(f), s.filter == f, null));
		}
		out.add(new Strip(Strip.Style.CHIPS, chips));
		List<Record> list = new ArrayList<>();
		int cloud = 0;
		for (Record r : all) if (AscentModel.matches(r, s.query) && AscentModel.matches(r, s.filter)) { list.add(r); if (r.cloud) cloud++; }
		String q = s.query == null ? "" : s.query.trim();
		out.add(new Para("Showing " + list.size() + " of " + all.size() + " records" + (q.isEmpty() ? "" : " matching “" + q + "”")
			+ (cloud > 0 ? " · " + cloud + " in cloud, revealed when chosen" : ""), SMALL, INK3));
		if (list.isEmpty()) out.add(new Para("No records match. Try another word or the “All” filter.", BODY, INK3));
		Map<String, List<Record>> sections = new LinkedHashMap<>();
		list.sort((x, y) -> Integer.compare(x.order, y.order));
		for (Record r : list) sections.computeIfAbsent(r.section, k -> new ArrayList<>()).add(r);
		String fold = AscentModel.fold(q);
		Set<String> lead = lead() == null ? Collections.emptySet() : Collections.singleton(lead());
		for (Map.Entry<String, List<Record>> e : sections.entrySet()) {
			boolean anyCloud = false;
			for (Record r : e.getValue()) anyCloud |= r.cloud;
			out.add(new Heading(e.getKey(), e.getValue().size() + (anyCloud ? " · in cloud" : "")));
			for (Record r : e.getValue()) {
				List<Tag> tags = new ArrayList<>();
				if (lead.contains(r.id)) tags.add(Tag.lead());
				if (r.cloud) tags.add(Tag.cloud());
				Node n = m.node(r.id);
				boolean sq = !"wp".equals(r.type) && !"done".equals(r.type);
				Row row = new Row(r.type.equals("gear") ? Glyph.OPTIONAL : glyph(r.st, r.preview), iconFor(r.id), fallback(n), sq, r.label, tags, r.sub, null,
					() -> a.go(r.go, "lg"));
				row.mark = fold.isEmpty() ? null : fold;
				out.add(row);
			}
		}
		return out;
	}
}
