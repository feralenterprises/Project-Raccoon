package com.feralenterprises.raccoon.playtest.r02.panel.activity;

import com.feralenterprises.raccoon.playtest.r02.objective.Objective.Requirement;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveProgress;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveText;
import java.util.ArrayList;
import java.util.List;

/**
 * OBJ-001: how Current Activity shows persistent objectives the current activity contributes to. Compact: the
 * remaining requirement, this session's contribution (never mixed with cumulative), and an estimate only when the
 * objective service has trustworthy rate evidence. Management lives in Feral Files; nothing here stores anything.
 */
final class ObjectiveSections {
	private ObjectiveSections() { }

	static List<ActivityModel.Line> lines(ObjectiveProgress p) {
		List<ActivityModel.Line> out = new ArrayList<>();
		if (p.objective.goal != null) {
			out.add(new ActivityModel.Line("Goal", ObjectiveText.status(p)));
			return out;
		}
		Requirement r = p.objective.requirements.get(0);
		if (p.complete()) {
			out.add(new ActivityModel.Line("Verified", ObjectiveText.status(p)));
			return out;
		}
		if (r.kind == Requirement.Kind.ITEMS) {
			// Compact: the grey base pieces a recolour consumes are one line here; Feral Files lists them one by one.
			long greyMore = 0;
			boolean grey = false, greyUnknown = false;
			for (ObjectiveProgress.Outstanding o : p.outstanding) {
				if (o.key.startsWith("grey-")) {
					grey = true;
					if (o.remaining() == null) greyUnknown = true; else greyMore += o.remaining();
					continue;
				}
				Long left = o.remaining();
				out.add(new ActivityModel.Line(o.label, left == null ? ObjectiveText.number(o.needed) + " needed" : left == 0 ? "Enough held" : ObjectiveText.number(left) + " more"));
			}
			if (grey) out.add(new ActivityModel.Line("Grey graceful pieces", greyUnknown ? null : greyMore == 0 ? "Enough held" : ObjectiveText.number(greyMore) + " more"));
			if (p.outstanding.isEmpty() && p.met < p.total) out.add(new ActivityModel.Line("Still to confirm", (p.total - p.met) + " pieces"));
		} else {
			ObjectiveProgress.Line l = p.lines.get(0);
			out.add(new ActivityModel.Line("XP left", l.have == null ? null : ObjectiveText.number(Math.max(0, l.need - l.have)) + " XP"));
		}
		if (p.session != null) {
			String value = r.kind == Requirement.Kind.SKILL_XP ? "+" + ObjectiveText.number(p.session.agilityXp) + " XP"
				: "+" + ObjectiveText.number(p.session.treasure) + " treasure";
			out.add(new ActivityModel.Line(ObjectiveText.sessionLabel(p), value));
		}
		if (p.cumulative.sessions > 0 && r.kind == Requirement.Kind.SKILL_XP)
			out.add(new ActivityModel.Line("Counted sessions", "+" + ObjectiveText.number(p.cumulative.agilityXp) + " XP"));
		if (r.kind == Requirement.Kind.SKILL_XP) out.add(new ActivityModel.Line("Time left", p.etaSeconds == null ? null : ObjectiveText.eta(p)));
		return out;
	}

	/** Why the estimate is missing, shown once under the section. */
	static String note(List<ObjectiveProgress> entries) {
		for (ObjectiveProgress p : entries)
			if (p.objective.requirements.get(0).kind == Requirement.Kind.SKILL_XP && p.etaSeconds == null && !p.complete() && p.etaReason != null)
				return p.etaReason + ". Manage objectives in Feral Files.";
		return "Manage objectives in Feral Files.";
	}
}
