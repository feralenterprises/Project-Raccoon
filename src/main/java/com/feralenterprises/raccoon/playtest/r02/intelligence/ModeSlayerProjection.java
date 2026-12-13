package com.feralenterprises.raccoon.playtest.r02.intelligence;

import com.feralenterprises.raccoon.playtest.r02.fixture.CaptureState;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.AccountType;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.SlayerAssignment;
import com.feralenterprises.raccoon.playtest.r02.intelligence.AccountObservation.Source;
import java.util.Map;

/** PAR-02.03: scope-fenced projection of observed mode and one coherent Slayer assignment. */
public final class ModeSlayerProjection {
	private ModeSlayerProjection() { }

	public static boolean project(AccountObservationLedger ledger, FixtureSnapshot.Builder builder) {
		if (!ledger.scope().equals(builder.scope()) || !builder.scope().live()) return false;
		Evidence<RuneLiteAccountObserver.AccountType> mode = QuestDiaryProjection.typed(
			ledger.rows(Source.ACCOUNT_TYPE).get("type"), RuneLiteAccountObserver.AccountType.class);
		if (mode.hasValue()) {
			AccountType value = AccountType.valueOf(mode.value().name());
			builder.accountType(mode.status() == EvidenceStatus.STALE
				? Evidence.stale(value, mode.observedAt(), mode.source())
				: Evidence.verified(value, mode.observedAt(), mode.source()));
			builder.capture("mode", capture(mode, true));
		} else builder.capture("mode", Evidence.unavailable());
		// The active spellbook: only a current reading is published (it is never restored from history).
		Evidence<String> book = QuestDiaryProjection.typed(ledger.rows(Source.SPELLBOOK).get("book"), String.class);
		if (book.hasValue() && book.status() == EvidenceStatus.VERIFIED) builder.spellbook(book);

		Map<String, Evidence<?>> rows = ledger.rows(Source.SLAYER);
		Evidence<Boolean> active = QuestDiaryProjection.typed(rows.get("active"), Boolean.class);
		Evidence<Integer> remaining = matched(rows, "remaining", Integer.class, active);
		if (!active.hasValue() || !remaining.hasValue() || remaining.value() < 0
				|| active.value() != (remaining.value() > 0)) {
			builder.slayer(SlayerAssignment.unknown());
			builder.capture("slayer", Evidence.unavailable());
			return true;
		}
		Evidence<Integer> original = Evidence.unknown(), master = Evidence.unknown();
		Evidence<String> target = Evidence.unknown(), area = Evidence.unknown();
		if (active.value()) {
			original = matched(rows, "original", Integer.class, active);
			if (original.hasValue() && original.value() < remaining.value()) original = Evidence.unknown();
			master = matched(rows, "master", Integer.class, active);
			if (master.hasValue() && master.value() < 0) master = Evidence.unknown();
			target = matched(rows, "target", String.class, active);
			if (target.hasValue() && target.value().isBlank()) target = Evidence.unknown();
			area = matched(rows, "area", String.class, active);
		}
		builder.slayer(new SlayerAssignment(active, remaining, original, master, target, area));
		builder.capture("slayer", capture(active, !active.value()
			|| (original.hasValue() && master.hasValue() && target.hasValue() && area.hasValue())));
		return true;
	}

	private static <T> Evidence<T> matched(Map<String, Evidence<?>> rows, String key, Class<T> type,
			Evidence<Boolean> active) {
		Evidence<T> value = QuestDiaryProjection.typed(rows.get(key), type);
		if (!active.hasValue() || !value.hasValue() || !active.observedAt().equals(value.observedAt())
				|| !active.source().equals(value.source())
				|| (active.status() == EvidenceStatus.STALE) != (value.status() == EvidenceStatus.STALE))
			return Evidence.unknown();
		return value;
	}

	private static Evidence<CaptureState> capture(Evidence<?> evidence, boolean complete) {
		CaptureState state = complete ? CaptureState.VERIFIED : CaptureState.PARTIAL;
		return evidence.status() == EvidenceStatus.STALE
			? Evidence.stale(state, evidence.observedAt(), evidence.source())
			: Evidence.verified(state, evidence.observedAt(), evidence.source());
	}
}
