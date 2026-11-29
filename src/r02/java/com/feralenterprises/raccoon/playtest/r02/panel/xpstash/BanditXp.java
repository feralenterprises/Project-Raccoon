package com.feralenterprises.raccoon.playtest.r02.panel.xpstash;

import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.SkillObservation;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** Read-only projection of XP Stash for Bandit's bank-only questions. */
public final class BanditXp {
	private final XpData data;

	public BanditXp(XpData data) { this.data = data; }

	public boolean supports(String skill) {
		return data.skills.stream().anyMatch(label -> label.equalsIgnoreCase(skill));
	}

	public String explain(FixtureSnapshot snapshot, String skill, Integer target) {
		String label = data.skills.stream().filter(s -> s.equalsIgnoreCase(skill)).findFirst().orElse(null);
		if (label == null) return "XP Stash has no supplied training methods for " + skill + ".";
		var level = snapshot.skill(skill).level();
		var xp = snapshot.skill(skill).exactXp();
		if (target != null && current(level.status()) && level.value() >= target)
			return "Your current " + label + " level already meets level " + target + ".";
		if (snapshot.container(Container.BANK).state() != ContainerState.CURRENT)
			return "XP Stash needs a complete current bank to estimate " + label + " with secondary ingredients.";
		if (level.status() != EvidenceStatus.VERIFIED && !current(xp.status()))
			return "I need a current " + label + " level or exact XP to check method eligibility.";
		var input = FixtureSnapshot.builder(snapshot.scope())
			.container(snapshot.container(Container.BANK))
			.skill(skill, new SkillObservation(level,
				current(xp.status()) ? xp : Evidence.unknown())).build();
		var options = new XpEngine.Options();
		options.skill = label;
		options.sources.put("vault", false);
		options.limit = true;
		var result = new XpEngine(data).calculate(input, options);
		if (result.cyclic || result.total == null) return "XP Stash could not resolve a reliable " + label + " projection.";
		if (target != null && result.currentLevel != null && result.currentLevel >= target)
			return "Your current " + label + " level already meets level " + target + ".";
		List<String> methods = result.entries.stream().filter(e -> e.chosen != null && e.runs > 0)
			.sorted(Comparator.comparingDouble((XpEngine.Entry e) -> e.xp).reversed())
			.limit(3).map(e -> e.chosen.name + " × " + e.runs).collect(Collectors.toList());
		String answer = "XP Stash estimates " + number(result.total) + " " + label + " XP from your current bank under its default method choices, with secondary ingredients limited.";
		if (!methods.isEmpty()) answer += " Largest contributions: " + String.join(", ", methods) + ".";
		if (target == null) return answer;
		if (!current(xp.status())) return answer + " Exact current XP is needed to tell whether you reach level " + target + ".";
		double remaining = XpEngine.threshold(target) - result.projectedXp;
		return answer + (remaining <= 0 ? " That reaches level " + target + "."
			: " You would still need about " + number(Math.ceil(remaining)) + " XP for level " + target + ".");
	}

	private static boolean current(EvidenceStatus status) {
		return status == EvidenceStatus.VERIFIED || status == EvidenceStatus.VERIFIED_ZERO;
	}

	private static String number(double value) { return String.format(Locale.ROOT, "%,.0f", value); }
}
