package com.feralenterprises.raccoon.playtest.r02.panel.outfit;

import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Cell;
import java.util.ArrayList;
import java.util.List;

/**
 * NATIVE-AUDIT-002 F-09 (AFK-110), CI-runnable: the Best in Bank preparation shows what stops or changes a trip at once and
 * folds the evidence line and the checks into "Plan details". Owner native at 8a14db6: about 12 paragraphs (the evidence
 * line, a Balanced note, encounter access, spellbook and three worn/inventory checks) preceded Equipment.
 */
public final class OutfitCompactTests {
	private static int checks;

	public static void main(String[] args) {
		List<Cell> gear = new ArrayList<>(), inv = new ArrayList<>();
		for (int i = 0; i < 11; i++) gear.add(new Cell(Cell.Kind.UNKNOWN, 0, 0, 0, "", ""));
		for (int i = 0; i < 28; i++) inv.add(new Cell(Cell.Kind.UNKNOWN, 0, 0, 0, "", ""));
		List<String> checksIn = List.of("Balanced: the same damage as DPS ...", "Encounter access: verify the brittle-key rooftop unlock",
			"Encounter access: active gargoyles / grotesque guardians task unobserved", "Verify spellbook, loaded weapon charges and the supply budget",
			"Worn and inventory containers were not observed; only bank stock is available.",
			"Melee: Worn/inventory: not included in this plan", "Ranged: Worn/inventory: not included in this plan",
			"Worn and inventory containers were not observed; only bank stock is available.");
		CombatAdvisor.Plan plan = new CombatAdvisor.Plan(CombatAdvisor.Plan.Validity.PROVISIONAL, "Recommended · Provisional · 6 checks",
			"AS OF BANK CLOSE · 944 bank types ...", "Melee", gear, inv, List.of("Weapon"), checksIn, List.of("Ranging potion(4): lower dose"));
		OutfitPanel.PrepSections s = OutfitPanel.PrepSections.of(plan);
		check("visible: the blocker and the shortage", s.visible.equals(List.of("Blocked: Weapon", "Short: Ranging potion(4): lower dose")));
		check("folded: the evidence line first", s.folded.get(0).startsWith("AS OF BANK CLOSE"));
		check("folded: every distinct check, none dropped (7 of 8; one exact duplicate)", s.checks == 7 && s.folded.size() == 8);
		check("fold title counts the checks", "Plan details · 7 checks".equals(s.foldTitle()));
		check("visible lines are few (the owner saw ~12 paragraphs before Equipment)", s.visible.size() <= 3);
		CombatAdvisor.Plan clean = new CombatAdvisor.Plan(CombatAdvisor.Plan.Validity.VERIFIED, "Recommended · Kit ready", "", "Melee", gear, inv,
			List.of(), List.of(), List.of());
		OutfitPanel.PrepSections c = OutfitPanel.PrepSections.of(clean);
		check("a clean plan: nothing visible, nothing folded", c.visible.isEmpty() && c.folded.isEmpty() && "Plan details".equals(c.foldTitle()));
		System.out.println("OutfitCompactTests: " + checks + " passed, 0 failed");
	}

	private static void check(String what, boolean ok) {
		if (!ok) throw new AssertionError("FAILED: " + what);
		checks++;
	}
}
