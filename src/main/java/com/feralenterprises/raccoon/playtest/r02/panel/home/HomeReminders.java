package com.feralenterprises.raccoon.playtest.r02.panel.home;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountMaintenance;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountMaintenance.Benefit;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountMaintenance.Claim;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.QuestState;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class HomeReminders {
	static final class Row {
		final String title, text, detail;
		final int itemId, priority;

		Row(String title, String text, String detail, int itemId, int priority) {
			this.title = title;
			this.text = text;
			this.detail = detail;
			this.itemId = itemId;
			this.priority = priority;
		}
	}

	private static final String[] TIERS = {"Elite", "Hard", "Medium", "Easy"};

	private HomeReminders() { }

	static List<Row> rows(FixtureSnapshot s, Instant now) {
		if (!s.scope().live()) return List.of();
		List<Row> rows = new ArrayList<>();
		boolean membersWorld = !current(s.membersWorld()) || s.membersWorld().value();
		if (!membersWorld) return rows;

		AccountMaintenance maintenance = s.maintenance();
		if (complete(s.quest("Throne of Miscellania")) || current(maintenance.approval)) {
			boolean attention = current(maintenance.reducedYield) && maintenance.reducedYield.value()
				|| current(maintenance.approval) && maintenance.approval.value() < 100;
			String status = attention ? "Needs attention" : "Status unknown";
			String confidence = maintenance.kingdomEstimated ? "Estimated" : "Verified";
			if (current(maintenance.reducedYield) && current(maintenance.approval) && !attention)
				status = "Yield on track · Verified";
			else if (current(maintenance.approval) && attention)
				status = "Needs attention · " + confidence;
			else if (current(maintenance.approval)) status = "Checked · " + confidence;
			if (current(maintenance.approval) && current(maintenance.coffer))
				status = (maintenance.kingdomEstimated ? "Est. " : "") + maintenance.approval.value() + "% approval · "
					+ abbreviatedCoins(maintenance.coffer.value()) + " coins";
			String detail = "Coffer " + number(maintenance.coffer, " coins", maintenance.kingdomEstimated)
				+ ". Approval " + number(maintenance.approval, "%", maintenance.kingdomEstimated)
				+ ". " + (current(maintenance.reducedYield)
					? maintenance.reducedYield.value() ? "Reduced yield observed." : "No yield reduction observed."
					: "Resource yield impact unknown.");
			rows.add(new Row("Kingdom of Miscellania", status, detail, 995, attention ? 0 : 3));
		}

		addDiary(rows, s, now, "Varrock", Benefit.BATTLESTAVES, "Battlestaves", "Zaff sells these daily after the Varrock diary unlock.", 1391);
		addDiary(rows, s, now, "Kandarin", Benefit.FLAX, "Flax exchange", "Take noted flax to the flax keeper for the daily bow string exchange.", 1779);
		addDiary(rows, s, now, "Wilderness", Benefit.WILDERNESS_RUNES, "Wilderness runes",
			"Lundail offers runes daily in the Deep Wilderness Dungeon.", 554);
		if (complete(s.quest("Tears of Guthix")) || maintenance.claim(Benefit.TEARS_OF_GUTHIX) != null)
			rows.add(claim("Tears of Guthix", "Weekly", maintenance.claim(Benefit.TEARS_OF_GUTHIX),
				"After your first game, entry requires one quest point or 100,000 XP since you last played. Juna can confirm eligibility.",
				4704, now));

		if (complete(s.diary("Morytania Medium")) || complete(s.diary("Morytania Hard")) || complete(s.diary("Morytania Elite")))
			rows.add(new Row("Robin's bone exchange", "Daily perk unlocked", "Bring bones to Robin in Port Phasmatys for bonemeal and buckets of slime. Check with Robin for today's allowance.", 526, 4));
		boolean faladorElite = complete(s.diary("Falador Elite"));
		if (faladorElite || complete(s.diary("Falador Hard")))
			rows.add(new Row("Falador shield Prayer restore", "Daily perk unlocked",
				"Use Recharge Prayer on your shield. Use Check to see the remaining daily charges.", faladorElite ? 13120 : 13119, 4));
		if (complete(s.diary("Lumbridge & Draynor Elite")))
			rows.add(new Row("Explorer's ring alchemy", "Daily perk unlocked", "Explorer's ring 4 offers 30 daily High Alchemy casts without runes. Check the ring for remaining casts.", 13128, 4));
		if (complete(s.quest("The Hand in the Sand"))
				&& current(s.accountType()) && s.accountType().value() != FixtureSnapshot.AccountType.ULTIMATE) {
			boolean delivered = complete(s.diary("Ardougne Elite"));
			rows.add(new Row("Bert's sand", delivered ? "Daily bank delivery unlocked" : "Daily collection unlocked",
				delivered ? "Bert can deliver sand to your bank on login." : "Visit or contact Bert in Yanille to request your daily sand.", 1783, 4));
		}

		rows.sort(Comparator.comparingInt(row -> row.priority));
		return rows;
	}

	private static void addDiary(List<Row> rows, FixtureSnapshot s, Instant now, String region, Benefit benefit,
			String title, String detail, int itemId) {
		for (String tier : TIERS) {
			if (!complete(s.diary(region + " " + tier)) && s.maintenance().claim(benefit) == null) continue;
			rows.add(claim(title, "Daily", s.maintenance().claim(benefit), detail, itemId, now));
			return;
		}
	}

	private static Row claim(String title, String cadence, Claim claim, String detail, int itemId, Instant now) {
		if (claim == null || now.isBefore(claim.observedAt) || !now.isBefore(claim.validUntil)
				|| claim.nextCheck != null && !now.isBefore(claim.nextCheck) && claim.status != AccountMaintenance.Status.AVAILABLE)
			return new Row(title, cadence + " · Status unknown", detail, itemId, 3);

		String state;
		switch (claim.status) {
			case AVAILABLE: state = "Available"; break;
			case CLAIMED: state = "Claimed"; break;
			case INELIGIBLE: state = "Ineligible"; break;
			default: state = "On cooldown"; break;
		}
		String confidence;
		switch (claim.confidence) {
			case VERIFIED: confidence = "Verified"; break;
			case ESTIMATED: confidence = "Estimated"; break;
			case SAVED: confidence = "Last observed"; break;
			default: confidence = "Manually confirmed"; break;
		}
		if (claim.nextCheck != null && claim.nextCheck.isAfter(now)) {
			long minutes = Math.max(1, Duration.between(now, claim.nextCheck).toMinutes());
			detail += minutes < 60 ? " Check again in " + minutes + " min."
				: " Check again in " + (minutes / 60) + "h " + (minutes % 60) + "m.";
		}
		int priority = claim.status == AccountMaintenance.Status.AVAILABLE
			&& claim.confidence != AccountMaintenance.Confidence.ESTIMATED
            && claim.confidence != AccountMaintenance.Confidence.SAVED ? 1 : 2;
		return new Row(title, cadence + " · " + state + " · " + confidence, detail + " " + claim.evidence, itemId, priority);
	}

	private static boolean complete(Evidence<QuestState> e) {
		return current(e) && e.value() == QuestState.COMPLETE;
	}

	static boolean current(Evidence<?> e) {
		return e.status() == EvidenceStatus.VERIFIED || e.status() == EvidenceStatus.VERIFIED_ZERO;
	}

	private static String abbreviatedCoins(long coins) {
		if (coins < 1_000_000) return HomeModel.fmt(coins);
		return java.math.BigDecimal.valueOf(coins, 6).setScale(2, java.math.RoundingMode.DOWN).stripTrailingZeros().toPlainString() + "M";
	}

	private static String number(Evidence<? extends Number> e, String suffix, boolean estimated) {
		if (!e.hasValue()) return "unknown";
		String value = HomeModel.fmt(e.value().longValue()) + suffix;
		if (estimated) return "about " + value + " · estimated";
		return current(e) ? value + " · verified" : value + " · saved";
	}
}
