package com.feralenterprises.raccoon.playtest.r02.panel.outfit;

import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Solis review of #17: the Outfitter's Best in Bank plan, held only together with the boss/style and the evidence it
 * was planned from (CombatEvidence.key). A plan is used (shown, or saved as a setup) only while both still match the
 * current snapshot; a delivery is accepted only when the evidence it was requested for is still current. EDT only.
 */
final class BankPlanFence {
	/** What a request was made for; a late delivery is judged against the state at delivery time. */
	static final class Request {
		final String planKey;
		final Object evidence;
		Request(String planKey, Object evidence) { this.planKey = planKey; this.evidence = evidence; }
	}

	private CombatAdvisor.Plan plan;
	private String planKey;
	private Object evidence;
	private String signature = "";
	/** BIB-001.2: the last plan retired by a relevant change, kept only for its own account and login (display only). */
	private CombatAdvisor.Plan previous;
	private String previousKey;
	private Object previousScope;

	Request request(String planKey, Object evidence) { return new Request(Objects.requireNonNull(planKey), evidence); }

	/** Accept a delivery; null = refused (stale boss/style or evidence), TRUE = the shown plan changed, FALSE = same. */
	Boolean deliver(Request r, CombatAdvisor.Plan p, String currentPlanKey, Object currentEvidence) {
		if (!r.planKey.equals(currentPlanKey) || !Objects.equals(r.evidence, currentEvidence)) return null;
		String sig = signature(p);
		boolean changed = plan == null || !r.planKey.equals(planKey) || !sig.equals(signature);
		plan = p;
		planKey = r.planKey;
		evidence = r.evidence;
		signature = sig;
		return changed;
	}

	/** The plan, only while it is for this boss/style and this evidence. */
	CombatAdvisor.Plan current(String currentPlanKey, Object currentEvidence) {
		return plan != null && currentPlanKey.equals(planKey) && Objects.equals(evidence, currentEvidence) ? plan : null;
	}

	/** Drops a plan whose evidence is no longer current; true when one was dropped. */
	boolean invalidate(Object currentEvidence) {
		if (previous != null && !Objects.equals(previousScope, scope(currentEvidence))) { previous = null; previousKey = null; previousScope = null; }
		if (plan == null || Objects.equals(evidence, currentEvidence)) return false;
		boolean sameLogin = Objects.equals(scope(evidence), scope(currentEvidence)) && scope(evidence) != null;
		CombatAdvisor.Plan was = plan;
		String wasKey = planKey;
		Object wasScope = scope(evidence);
		clear();
		if (sameLogin) { previous = was; previousKey = wasKey; previousScope = wasScope; }
		return true;
	}

	/**
	 * Native "prolonged Preparing": while a new plan is prepared, the previous result for the same account, login,
	 * boss and style, for display as updating only (never {@link #current}, so never saved or pre-potted).
	 */
	CombatAdvisor.Plan updating(String currentPlanKey, Object currentEvidence) {
		if (plan != null || previous == null || !currentPlanKey.equals(previousKey)) return null;
		Object s = scope(currentEvidence);
		return s != null && s.equals(previousScope) ? previous : null;
	}

	/** The evidence's account scope (CombatEvidence.key's first element), or null. */
	private static Object scope(Object ev) {
		return ev instanceof java.util.List && !((java.util.List<?>) ev).isEmpty() ? ((java.util.List<?>) ev).get(0) : null;
	}

	boolean holds() { return plan != null; }

	void clear() { plan = null; planKey = null; evidence = null; signature = ""; }

	/** Everything the page shows from a plan: validity, words, cells and the pre-pot routine. */
	static String signature(CombatAdvisor.Plan p) {
		List<Object> out = new ArrayList<>();
		out.add(p.validity); out.add(p.status); out.add(p.headline); out.add(p.trust); out.add(p.method); out.add(p.readiness);
		out.add(p.blockers); out.add(p.checks); out.add(p.shortages);
		for (CombatAdvisor.Cell c : p.gear) out.add(c.kind + ":" + c.itemId + "x" + c.quantity + ":" + c.plannedId + ":" + c.name + ":" + c.note);
		for (CombatAdvisor.Cell c : p.inventory) out.add(c.kind + ":" + c.itemId + "x" + c.quantity + ":" + c.plannedId + ":" + c.name + ":" + c.note);
		if (p.prePot != null) {
			for (CombatAdvisor.PrePot.Step s : p.prePot.steps) out.add(s.order + "|" + s.label + "|" + s.stock + "|" + s.detail + "|" + s.itemId);
			out.add(p.prePot.warnings);
		} else out.add("no-prepot");
		return out.toString();
	}
}
