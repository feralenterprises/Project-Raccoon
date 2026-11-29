package com.feralenterprises.raccoon.playtest.r02.intelligence;

import com.feralenterprises.raccoon.playtest.r02.fixture.CaptureState;
import com.feralenterprises.raccoon.playtest.r02.fixture.Coverage;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.QuestState;
import com.feralenterprises.raccoon.playtest.r02.intelligence.AccountObservation.Source;
import com.feralenterprises.raccoon.playtest.r02.intelligence.AccountObservation.State;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.runelite.api.Quest;

/** PAR-02.02: single-consumer, scope-fenced projection. No client calls, disk IO or host activation. */
public final class QuestDiaryProjection {
	private QuestDiaryProjection() { }

	/** Adds evidence to a fresh snapshot builder for the ledger's exact account and epoch. */
	public static boolean project(AccountObservationLedger ledger, FixtureSnapshot.Builder builder) {
		if (!ledger.scope().equals(builder.scope()) || !builder.scope().live()) return false;
		Map<String, Evidence<?>> quests = ledger.rows(Source.QUESTS);
		List<Evidence<?>> questRows = new ArrayList<>();
		for (Quest quest : Quest.values()) {
			Evidence<QuestState> row = typed(quests.get(quest.getName()), QuestState.class);
			if (row.hasValue()) {
				builder.quest(quest.getName(), row);
				questRows.add(row);
			}
		}
		Evidence<Integer> qp = typed(quests.get(RuneLiteAccountObserver.QUEST_POINTS), Integer.class);
		if (qp.hasValue() && qp.value() >= 0 && qp.value() <= 500) builder.questPoints(qp);
		coverage(builder, true, questRows, Quest.values().length, ledger.state(Source.QUESTS));

		Map<String, Evidence<?>> diaries = ledger.rows(Source.DIARIES);
		List<Evidence<?>> diaryRows = new ArrayList<>();
		for (DiaryTiers.Tier tier : DiaryTiers.ALL) {
			Evidence<Boolean> done = typed(diaries.get(tier.key + ":complete"), Boolean.class);
			Evidence<Integer> count = typed(diaries.get(tier.key + ":tasks"), Integer.class);
			Evidence<QuestState> row = diary(done, count);
			if (row.hasValue()) {
				builder.diary(tier.key, row);
				diaryRows.add(row);
			}
		}
		coverage(builder, false, diaryRows, DiaryTiers.ALL.size(), ledger.state(Source.DIARIES));
		return true;
	}

	private static <T> Evidence<T> typed(Evidence<?> row, Class<T> type) {
		if (row == null || !row.hasValue() || !type.isInstance(row.value()) || row.observedAt() == null
				|| row.source() == null) return Evidence.unknown();
		T value = type.cast(row.value());
		if (row.status() == EvidenceStatus.STALE) return Evidence.stale(value, row.observedAt(), row.source());
		if (row.status() == EvidenceStatus.VERIFIED_ZERO && value instanceof Integer) {
			// Preserve the original typed evidence rather than upgrading zero to generic verified.
			@SuppressWarnings("unchecked") Evidence<T> zero = (Evidence<T>) row;
			return zero;
		}
		if (row.status() != EvidenceStatus.VERIFIED) return Evidence.unknown();
		return Evidence.verified(value, row.observedAt(), row.source());
	}

	private static Evidence<QuestState> diary(Evidence<Boolean> done, Evidence<Integer> count) {
		if (!done.hasValue()) return Evidence.unknown();
		QuestState state;
		if (done.value()) state = QuestState.COMPLETE;
		else {
			// False alone only establishes incomplete, not whether tasks have begun.
			if (!count.hasValue() || count.value() < 0 || !done.observedAt().equals(count.observedAt())
					|| !done.source().equals(count.source())
					|| (done.status() == EvidenceStatus.STALE) != (count.status() == EvidenceStatus.STALE))
				return Evidence.unknown();
			state = count.value() == 0 ? QuestState.NOT_STARTED : QuestState.IN_PROGRESS;
		}
		return done.status() == EvidenceStatus.STALE ? Evidence.stale(state, done.observedAt(), done.source())
			: Evidence.verified(state, done.observedAt(), done.source());
	}

	private static void coverage(FixtureSnapshot.Builder builder, boolean quest, List<Evidence<?>> rows,
			int expected, State sourceState) {
		String id = quest ? "quests" : "diaries";
		int current = 0;
		Instant latest = null, latestCurrent = null;
		for (Evidence<?> row : rows) {
			Instant at = row.observedAt();
			if (latest == null || at.isAfter(latest)) latest = at;
			if (row.status() != EvidenceStatus.STALE) {
				current++;
				if (latestCurrent == null || at.isAfter(latestCurrent)) latestCurrent = at;
			}
		}
		Evidence<Coverage> result = Evidence.unknown();
		if (current > 0) {
			boolean complete = current == expected && sourceState == State.VERIFIED;
			result = Evidence.verified(complete ? Coverage.COMPLETE : Coverage.PARTIAL, latestCurrent, "Game observation coverage");
			builder.capture(id, Evidence.verified(complete ? CaptureState.VERIFIED : CaptureState.PARTIAL,
				latestCurrent, "Game observation coverage"));
		} else if (latest != null) {
			result = Evidence.stale(Coverage.PARTIAL, latest, "Saved observation coverage");
			builder.capture(id, Evidence.stale(CaptureState.PARTIAL, latest, "Saved observation coverage"));
		} else {
			builder.capture(id, Evidence.unavailable());
		}
		if (quest) builder.questCoverage(result);
		else builder.diaryCoverage(result);
	}
}
