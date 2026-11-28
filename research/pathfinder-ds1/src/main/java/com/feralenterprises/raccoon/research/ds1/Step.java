package com.feralenterprises.raccoon.research.ds1;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** One recommendation: what to do, why it matters, what is missing and how to get it. */
public final class Step {
	public enum Phase { QUEST_POINTS, SUPPLIES, SKILLS, FUNDING, PREPARATION, DRAGON_SLAYER }
	public enum Kind { OBSERVE, QUEST, ACQUIRE, TRAIN, EARN, PREPARE, QUEST_STAGE }
	/** MANDATORY = the quest requires it; ROUTE = needed by the acquisition route chosen; RECOMMENDED / OPTIONAL = never blocks. */
	public enum Requirement { MANDATORY, ROUTE, RECOMMENDED, OPTIONAL }
	/** PLANNED = will be satisfied by earlier steps in this plan, nothing extra to do. */
	public enum Status { DONE, PLANNED, READY, BLOCKED, UNKNOWN }
	public enum Confidence { VERIFIED, STALE, UNKNOWN, PROJECTED }

	public static final class Alternative {
		public final String id;
		public final String label;
		public final boolean available;
		public final String because;

		Alternative(String id, String label, boolean available, String because) {
			this.id = id;
			this.label = label;
			this.available = available;
			this.because = because;
		}

		Map<String, Object> toJson() {
			Map<String, Object> m = new LinkedHashMap<>();
			m.put("id", id);
			m.put("label", label);
			m.put("availableNow", available);
			if (because != null) m.put("because", because);
			return m;
		}
	}

	public final String id;
	public final Phase phase;
	public final Kind kind;
	public final Requirement requirement;
	public final Status status;
	public final Confidence confidence;
	public final String title;
	public final String why;
	public final List<String> missing;
	public final List<String> how;
	public final List<Alternative> alternatives;
	public final List<String> dependsOn;
	public final List<String> sources;
	public final Map<String, Object> effects;

	private Step(Builder b) {
		id = b.id; phase = b.phase; kind = b.kind; requirement = b.requirement; status = b.status;
		confidence = b.confidence; title = b.title; why = b.why;
		missing = List.copyOf(b.missing); how = List.copyOf(b.how); alternatives = List.copyOf(b.alternatives);
		dependsOn = List.copyOf(b.dependsOn); sources = List.copyOf(b.sources);
		effects = b.effects;
		if (id == null || title == null || why == null || why.isBlank()) throw new IllegalStateException("step needs id, title and why: " + id);
		if ((status == Status.BLOCKED) && missing.isEmpty()) throw new IllegalStateException("blocked step must say what is missing: " + id);
		if (status == Status.READY && how.isEmpty() && kind != Kind.QUEST_STAGE) throw new IllegalStateException("ready step must say how: " + id);
	}

	public boolean actionable() { return status == Status.READY; }

	Map<String, Object> toJson() {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("id", id);
		m.put("phase", phase.name());
		m.put("kind", kind.name());
		m.put("requirement", requirement.name());
		m.put("status", status.name());
		m.put("confidence", confidence.name());
		m.put("title", title);
		m.put("why", why);
		m.put("missing", new ArrayList<Object>(missing));
		m.put("how", new ArrayList<Object>(how));
		List<Object> alts = new ArrayList<>();
		for (Alternative a : alternatives) alts.add(a.toJson());
		m.put("alternatives", alts);
		m.put("dependsOn", new ArrayList<Object>(dependsOn));
		m.put("sources", new ArrayList<Object>(sources));
		m.put("modelledEffects", effects);
		return m;
	}

	static Builder builder(String id, Phase phase, Kind kind) { return new Builder(id, phase, kind); }

	static final class Builder {
		final String id; final Phase phase; final Kind kind;
		Requirement requirement = Requirement.MANDATORY;
		Status status = Status.READY;
		Confidence confidence = Confidence.VERIFIED;
		String title; String why;
		final List<String> missing = new ArrayList<>();
		final List<String> how = new ArrayList<>();
		final List<Alternative> alternatives = new ArrayList<>();
		final List<String> dependsOn = new ArrayList<>();
		final List<String> sources = new ArrayList<>();
		Map<String, Object> effects = new LinkedHashMap<>();

		Builder(String id, Phase phase, Kind kind) { this.id = id; this.phase = phase; this.kind = kind; }
		Builder req(Requirement r) { requirement = r; return this; }
		Builder status(Status s) { status = s; return this; }
		Builder confidence(Confidence c) { confidence = c; return this; }
		Builder title(String t) { title = t; return this; }
		Builder why(String w) { why = w; return this; }
		Builder missing(String s) { if (s != null && !missing.contains(s)) missing.add(s); return this; }
		Builder how(String s) { if (s != null && !how.contains(s)) how.add(s); return this; }
		Builder alt(String id, String label, boolean available, String because) { alternatives.add(new Alternative(id, label, available, because)); return this; }
		Builder dependsOn(String s) { if (s != null && !dependsOn.contains(s)) dependsOn.add(s); return this; }
		Builder source(String s) { if (s != null && !sources.contains(s)) sources.add(s); return this; }
		Builder effect(String k, Object v) { effects.put(k, v); return this; }
		Step build() { return new Step(this); }
	}
}
