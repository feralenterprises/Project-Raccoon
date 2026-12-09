package com.feralenterprises.raccoon.playtest.r02.panel.outfit;

import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatEvidence;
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
		final long id;

		Request(String planKey, Object evidence, long id) {
			this.planKey = planKey;
			this.evidence = evidence;
			this.id = id;
		}

		boolean matches(String key, Object currentEvidence) {
			return planKey.equals(key) && Objects.equals(evidence, currentEvidence);
		}
	}

	private CombatAdvisor.Plan plan;
	private String planKey;
	private Object evidence;
	private String signature = "";
	private long nextRequest;
	private Request latest, accepted;
	/**
	 * BIB-001.2: the last plan retired by a content-only change (bank or carried items), display only. Solis review of
	 * #32: kept only while eligibility and authority are unchanged ({@link CombatEvidence#authority}); retired by any
	 * other change, another boss/style/mode request, an explicit clear and an accepted delivery.
	 */
	private CombatAdvisor.Plan previous;
	private String previousKey;
	private Object previousAuthority;

	Request request(String planKey, Object evidence) {
		if (previous != null && !planKey.equals(previousKey)) forgetPrevious(); // never resurrected by switching back
		return latest = new Request(Objects.requireNonNull(planKey), evidence, ++nextRequest);
	}

	void retireRequest() { latest = null; }

	long requestId(String key, Object currentEvidence) {
		if (latest != null && latest.matches(key, currentEvidence)) return latest.id;
		return accepted != null && accepted.matches(key, currentEvidence) ? accepted.id : 0;
	}

	void forgetPrevious() { previous = null; previousKey = null; previousAuthority = null; }

	/** Accept a delivery; null = refused (stale boss/style or evidence), TRUE = the shown plan changed, FALSE = same. */
	Boolean deliver(Request r, CombatAdvisor.Plan p, String currentPlanKey, Object currentEvidence) {
		if (r != latest || !r.matches(currentPlanKey, currentEvidence)) return null;
		latest = null;
		accepted = r;
		String sig = signature(p);
		boolean changed = plan == null || !r.planKey.equals(planKey) || !sig.equals(signature);
		plan = p;
		planKey = r.planKey;
		evidence = r.evidence;
		signature = sig;
		forgetPrevious(); // the accepted result replaces it
		return changed;
	}

	/** The plan, only while it is for this boss/style and this evidence. */
	CombatAdvisor.Plan current(String currentPlanKey, Object currentEvidence) {
		return plan != null && currentPlanKey.equals(planKey) && Objects.equals(evidence, currentEvidence) ? plan : null;
	}

	/** Drops a plan whose evidence is no longer current; true when one was dropped. */
	boolean invalidate(Object currentEvidence) {
		Object now = CombatEvidence.authority(currentEvidence);
		if (previous != null && (now == null || !now.equals(previousAuthority))) forgetPrevious();
		if (plan == null || Objects.equals(evidence, currentEvidence)) return false;
		Object was = CombatEvidence.authority(evidence);
		CombatAdvisor.Plan wasPlan = plan;
		String wasKey = planKey;
		clear();
		if (was != null && was.equals(now)) { previous = wasPlan; previousKey = wasKey; previousAuthority = was; }
		return true;
	}

	/**
	 * Native "prolonged Preparing": while a new plan is prepared, the previous result for the same account, login,
	 * boss and style, for display as updating only (never {@link #current}, so never saved or pre-potted).
	 */
	CombatAdvisor.Plan updating(String currentPlanKey, Object currentEvidence) {
		if (plan != null || previous == null || !currentPlanKey.equals(previousKey)) return null;
		Object now = CombatEvidence.authority(currentEvidence);
		return now != null && now.equals(previousAuthority) ? previous : null;
	}

	boolean holds() { return plan != null; }

	void clear() {
		plan = null;
		planKey = null;
		evidence = null;
		signature = "";
		accepted = null;
		retireRequest();
		forgetPrevious();
	}

	/** Everything the page shows from a plan: validity, words, cells and the pre-pot routine. */
	static String signature(CombatAdvisor.Plan p) {
		List<Object> out = new ArrayList<>();
		out.add(p.validity); out.add(p.status); out.add(p.headline); out.add(p.trust); out.add(p.method); out.add(p.readiness);
		out.add(p.blockers); out.add(p.checks); out.add(p.shortages); out.add(p.switches); out.add(p.swapSets.stream().map(set -> List.of(set.style, set.label, set.equipment))
			.collect(java.util.stream.Collectors.toList()));
		for (CombatAdvisor.Cell c : p.gear) out.add(c.kind + ":" + c.itemId + "x" + c.quantity + ":" + c.plannedId + ":" + c.name + ":" + c.note);
		for (CombatAdvisor.Cell c : p.inventory) out.add(c.warning + ":" + c.kind + ":" + c.itemId + "x" + c.quantity + ":" + c.plannedId + ":" + c.name + ":" + c.note);
		if (p.prePot != null) {
			for (CombatAdvisor.PrePot.Step s : p.prePot.steps) out.add(s.order + "|" + s.label + "|" + s.stock + "|" + s.detail + "|" + s.itemId);
			out.add(p.prePot.warnings);
		} else out.add("no-prepot");
		return out.toString();
	}
}
