package com.feralenterprises.raccoon.playtest.r02.panel.home;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountSkills;
import com.feralenterprises.raccoon.playtest.r02.fixture.ArchiveRecord;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveTemplates;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Read-only account progress from the current snapshot and login recorder. */
final class HomeProgress {
	private HomeProgress() { }

	static final class Row {
		final String id, title, summary, detail, skill;
		final int itemId;
		final Double levelFraction;

		Row(String id, String title, String summary, String detail, int itemId, String skill) {
			this(id, title, summary, detail, itemId, skill, null);
		}

		Row(String id, String title, String summary, String detail, int itemId, String skill, Double levelFraction) {
			this.levelFraction = levelFraction;
			this.id = "home-" + id;
			this.title = title;
			this.summary = summary;
			this.detail = detail;
			this.itemId = itemId;
			this.skill = skill;
		}
	}

	static List<Row> rows(FixtureSnapshot snapshot, Registry registry) {
		if (!snapshot.scope().live()) return List.of();
		List<Row> rows = new ArrayList<>();
		snapshot.currentLogin().ifPresent(login -> addLogin(rows, login, registry));
		addSlayer(rows, snapshot);
		addAccount(rows, snapshot);
		addMilestone(rows, snapshot);
		return rows;
	}

	private static void addLogin(List<Row> rows, ArchiveRecord login, Registry registry) {
		List<String> headline = new ArrayList<>();
		List<String> detail = new ArrayList<>();
		if (current(login.xp()) && login.xp().value() > 0) {
			headline.add(HomeModel.fmt(login.xp().value()) + " XP");
			largest(login.xpBySkill()).forEach(entry ->
				detail.add(HomeModel.titleCase(entry.getKey()) + " +" + HomeModel.fmt(entry.getValue()) + " XP"));
		}
		long kills = login.bossKills().values().stream().filter(count -> count > 0).mapToLong(Long::longValue).sum();
		if (kills > 0) {
			headline.add(HomeModel.fmt(kills) + (kills == 1 ? " boss kill" : " boss kills"));
			largest(login.bossKills()).forEach(entry ->
				detail.add(HomeModel.name(registry, entry.getKey()) + " ×" + HomeModel.fmt(entry.getValue())));
		}
		ArchiveRecord.GoalCounters course = login.goalCounters();
		if (course != null && course.raeunObserved && course.raeunLaps > 0)
			detail.add(HomeModel.fmt(course.raeunLaps) + " Ræun laps");
		if (course != null && course.raeunObserved && course.sunkenTreasure > 0)
			detail.add(HomeModel.fmt(course.sunkenTreasure) + " sunken treasure");
		if (headline.isEmpty() && !detail.isEmpty()) headline.add(detail.remove(0));
		if (!headline.isEmpty()) rows.add(new Row("login-progress", "This login", String.join(" · ", headline),
			detail.isEmpty() ? null : String.join(" · ", detail), 0, kills > 0 ? "attack" : null));
	}

	private static List<Map.Entry<String, Long>> largest(Map<String, Long> values) {
		return values.entrySet().stream().filter(row -> row.getValue() > 0)
			.sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
			.limit(3).collect(java.util.stream.Collectors.toList());
	}

	private static void addSlayer(List<Row> rows, FixtureSnapshot snapshot) {
		FixtureSnapshot.SlayerAssignment task = snapshot.slayer();
		if (!current(task.active()) || !Boolean.TRUE.equals(task.active().value()) || !current(task.target())) return;
		String remaining = current(task.remaining()) ? HomeModel.fmt(task.remaining().value()) + " left" : "Remaining count unverified";
		// Owner live audit 2026-12-12: an assignment with no area read is no detail, never an empty expansion.
		String detail = current(task.area()) && task.area().value() != null && !task.area().value().isBlank() ? task.area().value() : null;
		rows.add(new Row("slayer-task", "Slayer · " + task.target().value(), remaining, detail, 0, "slayer"));
	}

	private static void addAccount(List<Row> rows, FixtureSnapshot snapshot) {
		List<String> summary = new ArrayList<>();
		List<String> detail = new ArrayList<>();
		if (current(snapshot.questPoints())) summary.add(HomeModel.fmt(snapshot.questPoints().value()) + " quest points");
		Integer total = HomeModel.totalLevel(snapshot);
		if (total != null) summary.add(HomeModel.fmt(total) + " total level");
		Integer combat = HomeModel.combatLevel(snapshot);
		if (combat != null) detail.add("Combat level " + combat);
		long achievements = snapshot.combatAchievements().values().stream()
			.filter(task -> current(task.completed()) && Boolean.TRUE.equals(task.completed().value())).count();
		if (achievements > 0) detail.add(HomeModel.fmt(achievements) + " combat achievements verified");
		Set<Integer> logged = new LinkedHashSet<>();
		snapshot.collectionPages().values().forEach(page -> page.forEach((id, status) -> {
			if (current(status) && Boolean.TRUE.equals(status.value())) logged.add(id);
		}));
		if (!logged.isEmpty()) detail.add(HomeModel.fmt(logged.size()) + " unique Collection Log items verified");
		if (summary.isEmpty() && !detail.isEmpty()) summary.add(detail.remove(0));
		if (!summary.isEmpty()) rows.add(new Row("account-progress", "Account progress", String.join(" · ", summary),
			detail.isEmpty() ? null : String.join(" · ", detail), 0, null));
	}

	private static void addMilestone(List<Row> rows, FixtureSnapshot snapshot) {
		Map<String, Long> trained = new LinkedHashMap<>();
		snapshot.currentLogin().ifPresent(login -> {
			if (current(login.xp())) login.xpBySkill().forEach((skill, xp) -> trained.merge(skill.toLowerCase(Locale.ROOT), xp, Long::sum));
		});
		if (trained.isEmpty()) return;
		List<String> skills = new ArrayList<>(AccountSkills.ALL);
		skills.sort(Comparator.<String>comparingLong(skill -> trained.getOrDefault(skill, 0L)).reversed()
			.thenComparing(Comparator.naturalOrder()));
		for (String skill : skills) {
			var observation = snapshot.skill(skill);
			if (!current(observation.level()) || !current(observation.exactXp())) continue;
			int level = observation.level().value();
			if (level < 1 || level >= 99 || observation.exactXp().value() < ObjectiveTemplates.xpForLevel(level)) continue;
			long needed = ObjectiveTemplates.xpForLevel(level + 1) - observation.exactXp().value();
			if (needed <= 0 || trained.getOrDefault(skill, 0L) <= 0) continue;
			String title = HomeModel.titleCase(skill);
			long span = ObjectiveTemplates.xpForLevel(level + 1) - ObjectiveTemplates.xpForLevel(level);
			double fraction = 1.0 - needed / (double) span;
			rows.add(new Row("skill-milestone", title + " " + level + "  (" + (int) Math.floor(100 * fraction) + "%)",
				HomeModel.fmt(needed) + " XP to level " + (level + 1), "Current level " + level, 0, skill, fraction));
			break;
		}
	}

	private static boolean current(Evidence<?> evidence) {
		return evidence.hasValue() && HomeReminders.current(evidence);
	}
}
