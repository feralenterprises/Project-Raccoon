package com.feralenterprises.raccoon.playtest.r02.panel.outfit;

import com.feralenterprises.raccoon.playtest.r02.shared.WildernessSafety.Exposure;
import com.feralenterprises.raccoon.playtest.r02.shared.WildernessSafety.Provenance;
import com.feralenterprises.raccoon.playtest.r02.shared.WildernessSafety.Result;
import com.feralenterprises.raccoon.ui.component.Card;
import com.feralenterprises.raccoon.ui.component.TextBlock;
import com.feralenterprises.raccoon.ui.component.Tone;
import com.feralenterprises.raccoon.ui.theme.FontRole;
import com.feralenterprises.raccoon.ui.theme.UiContext;

/** Shared Outfitter and Chronicle presentation of the Wilderness service result. */
public final class WildernessWarnings {
	private WildernessWarnings() { }

	private static String heading(Result result) {
		return result.exposure == Exposure.WILDERNESS_APPROACH
			? "Wilderness approach · PvP risk" : "Wilderness · PvP risk";
	}

	public static Card card(UiContext ui, Result result) {
		String detail;
		switch (result.exposure) {
			case WILDERNESS_APPROACH:
				detail = result.provenance == Provenance.PINNED_BURROW_BOSS_REGISTRY
					? "Usual routes cross PvP Wilderness. The King Black Dragon lair itself is outside the Wilderness."
					: "The approach crosses PvP Wilderness. Check the route before bringing valuable items.";
				break;
			case WILDERNESS_ACTIVITY:
				detail = "This activity takes place in PvP Wilderness.";
				break;
			case WILDERNESS_FIGHT:
				detail = "Players can attack you in the Wilderness. A quiet or instanced area does not guarantee protection.";
				break;
			default: throw new IllegalArgumentException("No Wilderness warning for " + result.exposure);
		}
		Card warning = new Card(ui, null).addAll(
			new TextBlock(ui, heading(result), FontRole.BODY, Tone.ACCENT),
			CombatUi.note(ui, detail),
			CombatUi.note(ui, "Death to a player can cost unprotected items. Check your skull, Protect Item, route and teleport limits before leaving."),
			CombatUi.note(ui, restriction(result)));
		warning.setName("wilderness-warning");
		return warning;
	}

	static String restriction(Result result) {
		switch (result.ownedPlanning) {
			case NEEDS_SCOPED_DEATH_EVIDENCE: return "Best in Bank is off. Items kept and risk are unverified for this account.";
			case ACTIVITY_REFERENCE_ONLY: return "Best in Bank is off for Wilderness activities. Use the reference guide.";
			case UNKNOWN_ENCOUNTER: return "Best in Bank is off until encounter risk is confirmed.";
			default: return "";
		}
	}
}
