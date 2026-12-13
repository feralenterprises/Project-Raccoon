package com.feralenterprises.raccoon.playtest.r02.panel.outfit;

import com.feralenterprises.raccoon.playtest.r02.shared.WildernessSafety.Exposure;
import com.feralenterprises.raccoon.playtest.r02.shared.WildernessSafety.Provenance;
import com.feralenterprises.raccoon.playtest.r02.shared.WildernessSafety.Result;
import com.feralenterprises.raccoon.ui.component.Card;
import com.feralenterprises.raccoon.ui.component.Expandable;
import com.feralenterprises.raccoon.ui.layout.StackPanel;
import com.feralenterprises.raccoon.ui.theme.UiContext;

/** Shared Outfitter and Chronicle presentation of the Wilderness service result. */
public final class WildernessWarnings {
	private WildernessWarnings() { }

	private static String heading(Result result) {
		return result.exposure == Exposure.WILDERNESS_APPROACH
			? "PvP risk on approach" : "Wilderness · PvP risk";
	}

	public static Card card(UiContext ui, Result result) {
		return card(ui, result, false, open -> { });
	}

	static Card card(UiContext ui, Result result, boolean expanded, java.util.function.Consumer<Boolean> onExpansion) {
		StackPanel notes = new StackPanel(2);
		if (result.exposure == Exposure.WILDERNESS_APPROACH) {
			notes.add(CombatUi.note(ui, result.provenance == Provenance.PINNED_BURROW_BOSS_REGISTRY
				? "The route crosses Wilderness. KBD’s lair is outside the Wilderness."
				: "Check the Wilderness approach before bringing valuable gear."));
		}
		notes.add(CombatUi.note(ui, "Check your skull, Protect Item and teleport limits. Bring only what you accept losing."));
		notes.add(CombatUi.note(ui, restriction(result)));
		Expandable disclosure = new Expandable(ui, heading(result), notes);
		disclosure.setName("wilderness-details");
		disclosure.setExpanded(expanded);
		disclosure.addExpansionListener(onExpansion);
		Card warning = new Card(ui, null).addAll(disclosure);
		warning.setName("wilderness-warning");
		return warning;
	}

	static String restriction(Result result) {
		switch (result.ownedPlanning) {
			case NEEDS_SCOPED_DEATH_EVIDENCE: return "Best in Bank is off. Turn on Wilderness Best in Bank in Settings, then open Items Kept on Death in game.";
			case ACTIVITY_REFERENCE_ONLY: return "Reference only. Best in Bank is off.";
			case UNKNOWN_ENCOUNTER: return "Best in Bank is off until encounter risk is confirmed.";
			default: return result.wilderness() ? "Best in Bank is on, within your Wilderness limits from Settings." : "";
		}
	}
}
