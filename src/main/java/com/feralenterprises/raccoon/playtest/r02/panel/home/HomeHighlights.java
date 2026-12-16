package com.feralenterprises.raccoon.playtest.r02.panel.home;

import com.feralenterprises.raccoon.playtest.r02.fixture.ArchiveRecord;
import com.feralenterprises.raccoon.playtest.r02.fixture.ArchiveRecord.CourseTiming;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveProgress;
import com.feralenterprises.raccoon.ui.shell.RouteRequest;
import gg.feral.burrow.core.RareDropTable;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Presents milestones backed by completed objectives and the signed-in account's saved history. */
final class HomeHighlights {
	private static final Duration WEEK = Duration.ofDays(7);
	private static final String RAEUN = "prison_of_raeun";

	static final class Win {
		final String title, detail, id;
		final RouteRequest.Param link;

		Win(String title, String detail, String id, RouteRequest.Param link) {
			this.title = title;
			this.detail = detail;
			this.id = id;
			this.link = link;
		}
	}

	static final class Improvement {
		final int percent;
		final String evidence;

		Improvement(int percent, String evidence) {
			this.percent = percent;
			this.evidence = evidence;
		}
	}

	private static final class Sample {
		int sessions;
		double millis;
		double laps;

		void add(CourseTiming timing) {
			sessions++;
			millis += timing.millis;
			laps += timing.laps;
		}

		boolean sufficient() { return sessions >= 2 && laps >= 5; }
		double average() { return millis / laps; }
	}

	private HomeHighlights() { }

	private static boolean inWeek(Instant at, Instant now) {
		return at != null && !at.isAfter(now) && at.isAfter(now.minus(WEEK));
	}

	static List<ArchiveRecord> history(FixtureSnapshot snapshot) {
		return snapshot.scope().live() && snapshot.archiveAvailable().hasValue()
			&& Boolean.TRUE.equals(snapshot.archiveAvailable().value()) ? snapshot.archive() : List.of();
	}

	static Win win(List<ObjectiveProgress> goals, List<ArchiveRecord> history, Registry registry, Instant now) {
		// Preserve the established weekly selection. Authored numeric goals can fill an empty spotlight.
		Win established = goalWin(goals, now, false);
		if (established != null) return established;

		Win best = null;
		int rank = 0;
		Instant bestAt = null;
		for (ArchiveRecord record : history) {
			if (record.count().status() != EvidenceStatus.VERIFIED) continue;
			Instant at = record.count().observedAt();
			if (!inWeek(at, now)) continue;
			int count = record.count().value();
			String title;
			if (RAEUN.equals(record.activityKey()) && count > 0) {
				title = HomeModel.fmt(count) + (count == 1 ? " lap" : " laps") + " at Prison of Ræun";
			} else if (record.encounterKey() != null && record.bossKills().getOrDefault(record.encounterKey(), 0L) > 0) {
				long kills = record.bossKills().get(record.encounterKey());
				title = HomeModel.fmt(kills) + " " + HomeModel.name(registry, record.encounterKey())
					+ (kills == 1 ? " kill" : " kills");
				count = (int) Math.min(kills, Integer.MAX_VALUE);
			} else continue;
			String drop = observedDrop(record);
			int priority = drop != null ? 3 : count >= 10 ? 2 : 1;
			if (priority > rank || priority == rank && (at.isAfter(bestAt)
					|| at.equals(bestAt) && record.id().compareTo(best.id) < 0)) {
				String detail = "Saved session · " + at.toString().substring(0, 10);
				best = new Win(drop == null ? title : drop, drop == null ? detail : title + " · " + detail,
					record.id(), RouteRequest.Param.SESSION);
				bestAt = at;
				rank = priority;
			}
		}
		if (best != null) return best;
		Win authored = goalWin(goals, now, true);
		if (authored != null) return authored;
		return history.stream().filter(record -> record.xp().status() == EvidenceStatus.VERIFIED
				&& record.xp().value() > 0 && inWeek(record.xp().observedAt(), now))
			.max(Comparator.<ArchiveRecord>comparingLong(record -> record.xp().value())
				.thenComparing(ArchiveRecord::id))
			.map(record -> new Win(HomeModel.fmt(record.xp().value()) + " XP gained", record.title(),
				record.id(), RouteRequest.Param.SESSION)).orElse(null);
	}

	/** An exact NPC or event receipt can establish a drop independently of Collection Log ownership. */
	static String observedDrop(ArchiveRecord record) {
		String result = null;
		for (var source : record.lootBySource().entrySet()) {
			String label = source.getKey();
			if (!label.startsWith("NPC / ") && !label.startsWith("EVENT / ")) continue;
			String boss = label.substring(label.indexOf(" / ") + 3);
			for (var encounter : RareDropTable.encounters(boss)) {
				for (var drop : encounter.drops()) {
					boolean seen = RareDropTable.equivalentIds(drop.itemId()).stream()
						.anyMatch(id -> source.getValue().getOrDefault(id, 0L) > 0);
					if (seen && (result == null || drop.name().compareTo(result) < 0)) result = drop.name();
				}
			}
		}
		return result;
	}

	private static Win goalWin(List<ObjectiveProgress> goals, Instant now, boolean authored) {
		ObjectiveProgress goal = goals.stream()
			.filter(g -> (g.objective.goal != null) == authored && g.complete() && inWeek(g.completedAt, now))
			.min(Comparator.comparing((ObjectiveProgress g) -> g.completedAt).thenComparing(g -> g.objective.id)).orElse(null);
		return goal == null ? null : new Win(goal.objective.title, "Saved objective completion", goal.objective.id, RouteRequest.Param.OBJECTIVE);
	}

	static Improvement improvement(List<ArchiveRecord> history, Instant now) {
		Map<CourseTiming.Style, Sample> recent = new EnumMap<>(CourseTiming.Style.class);
		Map<CourseTiming.Style, Sample> earlier = new EnumMap<>(CourseTiming.Style.class);
		Set<String> seen = new HashSet<>();
		Instant cutoff = now.minus(Duration.ofDays(28));
		for (ArchiveRecord record : history) {
			CourseTiming timing = record.courseTiming();
			Instant start = record.started();
			if (timing == null || !RAEUN.equals(record.activityKey()) || start.isAfter(now)
					|| !start.isAfter(cutoff) || !seen.add(record.id())) continue;
			Map<CourseTiming.Style, Sample> group = inWeek(start, now) ? recent : earlier;
			group.computeIfAbsent(timing.style, ignored -> new Sample()).add(timing);
		}
		Improvement best = null;
		for (CourseTiming.Style style : CourseTiming.Style.values()) {
			Sample before = earlier.get(style), after = recent.get(style);
			if (before == null || after == null || !before.sufficient() || !after.sufficient()) continue;
			int percent = (int) Math.round(100 * (1 - after.average() / before.average()));
			if (percent < 10 || best != null && percent <= best.percent) continue;
			String mode = style == CourseTiming.Style.FAST ? "fast/advanced traversals" : "slow gaps";
			best = new Improvement(percent, String.format(Locale.US,
				"Saved Ræun game receipts (%s). Past 7 days %.1fs/lap across %.0f laps (%d sessions). "
					+ "Prior 21 days %.1fs/lap across %.0f laps (%d sessions).",
				mode, after.average() / 1000, after.laps, after.sessions, before.average() / 1000, before.laps, before.sessions));
		}
		return best;
	}
}
