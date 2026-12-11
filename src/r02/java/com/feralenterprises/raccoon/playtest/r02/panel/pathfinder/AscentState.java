package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What the player is doing in the Ascent, shared by the sidebar and the atlas window so both always show the same
 * selection. One instance per account, kept by {@link GoalSession} in memory for this client run so a log-out, world
 * hop or page rebuild returns the player to the same climb; never written to disk and never shown to another account
 * or while signed out. Personal leads are keyed by account and goal the same way. Previews are hypothetical planner
 * inputs: never persisted, never shared.
 */
final class AscentState implements AscentLayout.Disclosure {
	enum Tab { EXPEDITION, WAYPOINT, LEDGER }

	/** Personal leads by "account|goal". In-process only. */
	private static final Map<String, String> LEADS = new ConcurrentHashMap<>();

	static final class Focus {
		final String id;
		final Set<String> set;
		final Integer charted;
		final Set<String> expanded;
		final boolean road;
		final String selected;
		final Tab tab;
		final double[] camera;
		Focus(String id, Set<String> set, Integer charted, Set<String> expanded, boolean road, String selected, Tab tab, double[] camera) {
			this.id = id; this.set = set; this.charted = charted; this.expanded = expanded; this.road = road; this.selected = selected;
			this.tab = tab; this.camera = camera;
		}
		Focus with(String newId, Set<String> newSet) { return new Focus(newId, newSet, charted, expanded, road, selected, tab, camera); }
	}

	private final String account;
	String selected, from;
	Tab tab = Tab.EXPEDITION;
	Integer charted;
	final Set<String> expanded = new HashSet<>();
	boolean road;
	Focus focus;
	String query = "";
	AscentModel.Filter filter = AscentModel.Filter.ALL;
	int ledgerScroll;
	boolean spoilers;
	/** Skill to previewed level (hypothetical; the account is never changed). */
	final Map<String, Integer> previews = new TreeMap<>();
	/** Last atlas view for {@link #viewGoal}: zoom, world centre x, world centre y. */
	double[] view;
	String viewGoal;

	AscentState(String account) { this.account = account; }

	/** A new destination starts its own climb: disclosure, selection and focus reset; leads and previews stay. */
	void goalChanged() {
		selected = null; from = null; tab = Tab.EXPEDITION; charted = null; expanded.clear(); road = false; focus = null;
		query = ""; filter = AscentModel.Filter.ALL; ledgerScroll = 0; view = null; viewGoal = null;
	}

	String lead(String goal) { return account == null || goal == null ? null : LEADS.get(account + "|" + goal); }

	void setLead(String goal, String id) {
		if (account == null || goal == null) return;
		if (id == null) LEADS.remove(account + "|" + goal); else LEADS.put(account + "|" + goal, id);
	}

	/** Test hook: forget every lead (leads are process-wide by design). */
	static void clearLeadsForTests() { LEADS.clear(); }

	@Override public int charted(int legs) {
		if (charted == null) charted = legs <= 3 ? legs - 1 : Math.min(1, legs - 1);
		return charted;
	}

	@Override public boolean expanded(String key) { return expanded.contains(key); }

	@Override public boolean roadOpen() { return road; }

	Set<String> expandedCopy() { return Collections.unmodifiableSet(new LinkedHashSet<>(expanded)); }
}
