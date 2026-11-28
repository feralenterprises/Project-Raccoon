package com.feralenterprises.raccoon.research.ds1;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The planner's answer for one account snapshot (schema pathfinder.ds1.plan/1). */
public final class Plan {
	public enum Status { COMPLETE, IN_PROGRESS, READY_TO_START, PREPARING, NEEDS_OBSERVATION }

	public final String accountLabel;
	public final String catalogVersion;
	public final Status status;
	public final String headline;
	public final List<Step> steps;
	public final Map<String, Object> summary;
	public final List<String> unknowns;
	public final List<String> limitations;

	Plan(String accountLabel, String catalogVersion, Status status, String headline, List<Step> steps,
	     Map<String, Object> summary, List<String> unknowns, List<String> limitations) {
		this.accountLabel = accountLabel;
		this.catalogVersion = catalogVersion;
		this.status = status;
		this.headline = headline;
		this.steps = List.copyOf(steps);
		this.summary = summary;
		this.unknowns = List.copyOf(unknowns);
		this.limitations = List.copyOf(limitations);
	}

	/** First READY step; if none, the first UNKNOWN step (something to observe); otherwise null. */
	public Step next() {
		for (Step s : steps) if (s.status == Step.Status.READY && s.requirement != Step.Requirement.OPTIONAL
			&& s.requirement != Step.Requirement.RECOMMENDED) return s;
		for (Step s : steps) if (s.status == Step.Status.UNKNOWN) return s;
		for (Step s : steps) if (s.status == Step.Status.READY) return s;
		return null;
	}

	public Step step(String id) {
		for (Step s : steps) if (s.id.equals(id)) return s;
		return null;
	}

	public List<Step> byPhase(Step.Phase p) {
		List<Step> out = new ArrayList<>();
		for (Step s : steps) if (s.phase == p) out.add(s);
		return out;
	}

	public Map<String, Object> toJson() {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("schema", "pathfinder.ds1.plan/1");
		m.put("catalogVersion", catalogVersion);
		m.put("account", accountLabel);
		m.put("status", status.name());
		m.put("headline", headline);
		Step n = next();
		m.put("nextStepId", n == null ? null : n.id);
		m.put("summary", summary);
		List<Object> st = new ArrayList<>();
		for (Step s : steps) st.add(s.toJson());
		m.put("steps", st);
		m.put("unknowns", new ArrayList<Object>(unknowns));
		m.put("limitations", new ArrayList<Object>(limitations));
		return m;
	}

	/** Plain-text walkthrough for people. */
	public String render() {
		StringBuilder b = new StringBuilder();
		b.append("Account: ").append(accountLabel).append('\n');
		b.append("Status: ").append(status).append(" - ").append(headline).append('\n');
		Step n = next();
		b.append("Next: ").append(n == null ? "nothing" : n.title).append("\n\n");
		Step.Phase cur = null;
		for (Step s : steps) {
			if (s.phase != cur) { cur = s.phase; b.append("== ").append(cur).append(" ==\n"); }
			b.append(String.format("[%-7s] %-11s %s%n", s.status, s.requirement, s.title));
			b.append("          why: ").append(s.why).append('\n');
			for (String x : s.missing) b.append("          missing: ").append(x).append('\n');
			for (String x : s.how) b.append("          how: ").append(x).append('\n');
			for (Step.Alternative a : s.alternatives)
				b.append("          or: ").append(a.label).append(a.available ? "" : " (not available now")
					.append(a.available || a.because == null ? "" : ": " + a.because).append(a.available ? "" : ")").append('\n');
		}
		if (!unknowns.isEmpty()) { b.append("\nUnknown:\n"); for (String u : unknowns) b.append("  - ").append(u).append('\n'); }
		return b.toString();
	}
}
