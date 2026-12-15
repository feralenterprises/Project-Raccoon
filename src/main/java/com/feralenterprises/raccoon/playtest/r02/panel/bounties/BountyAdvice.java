package com.feralenterprises.raccoon.playtest.r02.panel.bounties;

import com.feralenterprises.raccoon.playtest.r02.fixture.*;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Fit;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Plan;
import com.feralenterprises.raccoon.playtest.r02.panel.outfit.BossingLadder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import static com.feralenterprises.raccoon.playtest.r02.panel.bounties.BountiesModel.*;

/** Permanent progress and trip preparation answer different questions. Never upgrade a provisional trip to Ready. */
final class BountyAdvice {
	final List<String> quests;
	final Map<String,Integer> levels;
	final String kcKey;

	BountyAdvice(BountiesData.Entry e, Registry registry, CombatAdvisor advisor, String boss) {
		quests = new ArrayList<>(advisor.bountyQuests(boss));
		if (e.gate != null && !quests.contains(e.gate)) quests.add(e.gate);
		levels = advisor.bountyLevels(boss);
		var definition = registry.encounter(e.outfitKey).orElse(null);
		kcKey = definition == null ? e.outfitKey : definition.kcKey();
	}

	private static Object value(Evidence<?> row) { return row.hasValue() ? row.value() : null; }

	// Observation timestamps can change every tick. Only semantic changes should repaint the board.
	void progress(FixtureSnapshot s, List<Object> into) {
		if (kcKey != null) {
			var count = s.officialKc(kcKey);
			into.add(count.status());
			into.add(value(count));
			into.add(value(s.manualKc(kcKey)));
		}
		for (String q : quests) {
			var row = s.quest(q);
			into.add(row.status());
			into.add(value(row));
		}
		for (String skill : levels.keySet()) {
			var level = s.skill(skill.toLowerCase(Locale.ROOT)).level();
			into.add(level.status());
			into.add(value(level));
		}
	}

	String history(FixtureSnapshot s) {
		if (kcKey == null) return "";
		var kc = s.officialKc(kcKey);
		if (kc.hasValue()) {
			if (kc.status() == EvidenceStatus.STALE) return kc.value() > 0 ? kc.value() + " saved KC" : "";
			return kc.value() == 0 ? "First kill" : kc.value() + " KC";
		}
		var manual = s.manualKc(kcKey);
		return manual.hasValue() && manual.value() > 0 ? manual.value() + " reported KC" : "";
	}

	boolean beaten(FixtureSnapshot s) {
		if (kcKey == null) return false;
		var kc = s.officialKc(kcKey);
		return kc.hasValue() && kc.value() > 0;
	}

	Result assess(FixtureSnapshot s, Result base, Plan plan, Fit fit) {
		var e = base.entry;
		boolean prior = beaten(s);
		String unknown = null;
		for (String q : quests) {
			var row = s.quest(q);
			if (row.hasValue() && row.value() == QuestState.COMPLETE) continue;
			if (row.status() == EvidenceStatus.VERIFIED) {
				if (row.value() == QuestState.IN_PROGRESS && (q.equals("Regicide") || q.equals("Perilous Moons"))) {
					if (!prior) unknown = q.equals("Regicide") ? "Check Port Tyras access" : "Check Moons access";
				} else return new Result(e, Readiness.LOCKED, "Complete " + q);
			} else if (!prior) unknown = "Quest not observed · " + q;
		}
		for (var req : levels.entrySet()) {
			var lv = s.skill(req.getKey().toLowerCase(Locale.ROOT)).level();
			if (lv.status() == EvidenceStatus.VERIFIED && lv.value() < req.getValue()) {
				if (req.getKey().equals("Farming") && lv.value() >= 60) unknown = "Check Farming boost";
				else return new Result(e, Readiness.LOCKED, req.getKey()+" "+lv.value()+" / "+req.getValue());
			} else if (lv.status() != EvidenceStatus.VERIFIED && !prior) unknown = "Need " + req.getValue() + " " + req.getKey();
		}
		if (unknown != null) return new Result(e, Readiness.UNKNOWN, unknown);
		if (plan == null && base.readiness == Readiness.LOCKED) return new Result(e, Readiness.UNKNOWN, "Access changed · Refresh gear");
		if (plan == null) return base;
		Result trip = liveStatus(e, plan);
		if (!plan.blockers.isEmpty() || !plan.readiness.isEmpty() || plan.status == Plan.Status.NOT_VIABLE
				|| plan.status == Plan.Status.OFF || plan.status == Plan.Status.INSUFFICIENT_EVIDENCE) return trip;
		// BNT-002: earlier kills are history, not current readiness. They soften the wording, never the verdict.
		String history = prior ? " · cleared before" : "";
		if (fit == Fit.BELOW) return new Result(e, Readiness.BELOW, "Offence below Wiki entry gear" + history);
		if (fit == Fit.LOW_DEFENCE) return new Result(e, Readiness.BELOW, "Defence below Wiki entry gear" + history);
		int tier = BossingLadder.position(e.outfitKey).tier;
		if (fit == Fit.ABOVE && tier == 1) return new Result(e, Readiness.OUTGROWN, "Well above recommended gear");
		boolean usable = adequate(fit);
		boolean optionalRun = e.outfitKey.equals("giant-mole") && !plan.shortages.isEmpty()
			&& plan.shortages.stream().allMatch(x -> x.startsWith("Energy potion(") || x.startsWith("Super energy("));
		if (optionalRun && (prior || usable))
			return new Result(e, prior ? Readiness.EXPERIENCED : Readiness.FIT, "Run potion optional");
		if (plan.verifiedReady() && prior) return new Result(e, Readiness.EXPERIENCED, "Verified setup · " + gearLabel(fit));
		if (plan.verifiedReady()) return trip;
		if (plan.provisionalReady() && (usable || prior)) {
			String tripGate = entryItem(e.outfitKey, prior);
			if (tripGate != null) return new Result(e, Readiness.PREPARE, tripGate);
			if (prior) return new Result(e, Readiness.EXPERIENCED, "Setup available · " + gearLabel(fit));
			return new Result(e, Readiness.FIT, gearLabel(fit));
		}
		if (!plan.shortages.isEmpty() && (usable || prior))
			return new Result(e, Readiness.PREPARE, "Trip target · " + plan.shortages.get(0));
		return trip;
	}

	/** Gear that clears at least the Wiki Entry tier for this method. */
	static boolean adequate(Fit fit) {
		return fit == Fit.SUFFICIENT || fit == Fit.CLOSE || fit == Fit.NEAR_OPTIMAL || fit == Fit.ABOVE;
	}

	/** Sufficient and near-optimal are different answers; say which one this is. */
	static String gearLabel(Fit fit) {
		switch (fit) {
			case SUFFICIENT: return "Sufficient · below recommended gear";
			case CLOSE: return "Close to recommended gear";
			case NEAR_OPTIMAL: return "Near-optimal gear";
			case ABOVE: return "Strong gear";
			default: return "Gear not compared";
		}
	}

	private static String entryItem(String key, boolean prior) {
		switch (key) {
			case "obor": return prior ? null : "First entry · giant key";
			case "bryophyta": return prior ? null : "First entry · mossy key";
			case "skotizo": return "Bring a dark totem";
			case "the-mimic": return "Check Mimic casket";
			case "hespori": return "Check Hespori patch";
			case "grotesque-guardians": return prior ? null : "Confirm rooftop unlock";
			default: return null;
		}
	}
}
