package com.feralenterprises.raccoon.playtest.r02.bandit;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountSkills;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.QuestState;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.PathfinderData;
import com.feralenterprises.raccoon.playtest.r02.panel.xpstash.BanditXp;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class QuestReasoning {
	private static final Pattern LEVEL = Pattern.compile("^([A-Za-z]+) ([1-9][0-9]{0,2})$");

	private final PathfinderData catalog;

	QuestReasoning(PathfinderData catalog) { this.catalog = catalog; }

	String explain(FixtureSnapshot snapshot, PathfinderData.Quest quest, boolean useSupplies,
		BanditXp xp) {
		Evidence<QuestState> observed = snapshot.quest(quest.name);
		if (Bandit.current(observed) && observed.value() == QuestState.COMPLETE)
			return quest.name + " is already complete according to " + observed.source() + ".";
		List<String> actions = new ArrayList<>(), unread = new ArrayList<>(), blockers = new ArrayList<>();
		if (!Bandit.current(observed)) unread.add(quest.name + " status (" + Bandit.state(observed) + ")");
		visit(snapshot, quest, new HashSet<>(), new HashSet<>(), actions, unread, blockers);
		List<Gap> skills = new ArrayList<>();
		if (quest.skills != null) {
			for (String requirement : quest.skills.split(",")) {
				Matcher match = LEVEL.matcher(requirement.strip());
				if (!match.matches() || !AccountSkills.ALL.contains(Bandit.normalize(match.group(1)))) {
					unread.add("unparsed skill requirement");
					continue;
				}
				String skill = Bandit.normalize(match.group(1));
				int target = Integer.parseInt(match.group(2));
				var level = snapshot.skill(skill).level();
				if (!Bandit.current(level)) unread.add(match.group(1) + " " + target + " (" + Bandit.state(level) + ")");
				else if (level.value() < target) skills.add(new Gap(skill, match.group(1), level.value(), target));
			}
		}
		skills.sort(Comparator.comparingInt(gap -> gap.target - gap.current));
		String result = "For " + quest.name + ", ";
		Gap banked = useSupplies ? skills.stream().filter(gap -> xp.supports(gap.skill)).findFirst().orElse(null) : null;
		if (banked != null) {
			result += "start by checking banked training for " + banked.label + " (" + banked.current + "/" + banked.target + "). "
				+ xp.explain(snapshot, banked.skill, banked.target);
		} else if (!actions.isEmpty()) {
			result += "one next quest to review is " + actions.get(0) + ". Its listed quest prerequisites are verified complete. Check its other requirements before starting.";
		} else if (!skills.isEmpty()) {
			Gap gap = skills.get(0);
			result += gap.label + " is " + gap.current + " of " + gap.target + ". That's the smallest verified level gap in this catalogue entry.";
		} else if (blockers.isEmpty() && unread.isEmpty() && quest.curated) {
			result += observed.value() == QuestState.IN_PROGRESS
				? "you can review the next stage of your in-progress quest. The supplied prerequisites shown here are met."
				: "the supplied prerequisite checks are met. Review Pathfinder for any requirements outside this data before starting.";
		} else {
			result += "I don't have enough evidence to recommend starting yet.";
		}
		if (!blockers.isEmpty()) result += " Unfinished prerequisite quests include " + sample(blockers) + ".";
		if (!skills.isEmpty()) {
			List<String> names = new ArrayList<>();
			for (Gap gap : skills) names.add(gap.label + " " + gap.current + "/" + gap.target);
			result += " Verified skill gaps: " + sample(names) + ".";
		}
		if (!unread.isEmpty()) result += " I'd verify " + sample(unread) + ".";
		if (!quest.curated) result += " Pathfinder has limited reviewed requirement coverage for this quest.";
		return result;
	}

	private boolean visit(FixtureSnapshot snapshot, PathfinderData.Quest quest, Set<String> path, Set<String> done,
		List<String> actions, List<String> unread, List<String> blockers) {
		String id = quest.slug;
		if (!path.add(id)) {
			unread.add("the cyclic catalogue link for " + quest.name);
			return false;
		}
		boolean clear = true;
		for (String dependency : quest.deps) {
			var proof = snapshot.quest(dependency);
			if (Bandit.current(proof) && proof.value() == QuestState.COMPLETE) continue;
			clear = false;
			PathfinderData.Quest linked = catalog.questBySlug(PathfinderData.slug(dependency));
			if (done.add(PathfinderData.slug(dependency))) {
				boolean checked = linked != null && visit(snapshot, linked, path, done, actions, unread, blockers);
				if (!Bandit.current(proof)) unread.add(dependency + " (" + Bandit.state(proof) + ")");
				else {
					blockers.add(dependency);
					if (checked && linked.curated) actions.add(dependency);
				}
			}
		}
		path.remove(id);
		return clear;
	}

	private static String sample(List<String> names) {
		int limit = Math.min(4, names.size());
		return String.join(", ", names.subList(0, limit)) + (names.size() > limit ? " and " + (names.size() - limit) + " more" : "");
	}

	private static final class Gap {
		final String skill, label;
		final int current, target;
		Gap(String skill, String label, int current, int target) {
			this.skill = skill;
			this.label = label;
			this.current = current;
			this.target = target;
		}
	}
}
