package com.feralenterprises.raccoon.playtest.r02.panel.home;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

/** Verified, spoiler-light reference cards. Rotation is independent of account identity. */
final class HomeTips {
	static final class Tip {
		final String title, answer;
		final int itemId;

		Tip(String title, String answer, int itemId) {
			this.title = title;
			this.answer = answer;
			this.itemId = itemId;
		}
	}

	private static final List<Tip> TIPS = List.of(
		// https://oldschool.runescape.wiki/w/Knight_(Falador_Party_Room)
		new Tip("Why do the Falador knights dance in the Party Room?",
			"They parody the Knights of Camelot scene in Monty Python and the Holy Grail.", 995),
		// https://oldschool.runescape.wiki/w/Food/Fast_foods
		new Tip("How does combo eating work?",
			"Within one game tick, click regular food, then a combo food such as cooked karambwan or halibut. "
				+ "For a triple eat, sip a Saradomin brew in between: food → brew → combo food. Food attack delays still add together.", 3144),
		// https://oldschool.runescape.wiki/w/Bob_Barter
		new Tip("Can Bob Barter decant noted potions?",
			"Members can take noted or unnoted potions to Bob at the Grand Exchange and choose the doses per vial.", 139)
	);

	private HomeTips() { }

	static Tip at(Instant now) {
		long day = LocalDate.ofInstant(now, ZoneOffset.UTC).toEpochDay();
		return TIPS.get(Math.floorMod(day, TIPS.size()));
	}
}
