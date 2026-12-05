package com.feralenterprises.raccoon.playtest.r02.panel.outfit;

import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Cell;
import java.util.ArrayList;
import java.util.List;

/** Blockers, readiness and shortages stay visible; the evidence line and every distinct check fold into Plan details. */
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
		check("visible: the equipment blocker first, then the shortage", s.visible.equals(List.of(
			"Blocked: Weapon", "Short: Ranging potion(4): lower dose")));
		check("folded: the evidence line first", s.folded.get(0).equals(plan.trust));
		check("folded: every distinct check, none dropped (7 of 8; one exact duplicate)", s.checks == 7 && s.folded.size() == 8
			&& s.folded.subList(1, 8).stream().allMatch(line -> line.startsWith("Check: ")));
		check("blockers and shortages stay out of the fold", s.folded.stream().noneMatch(line -> line.startsWith("Blocked: ") || line.startsWith("Short: ")));
		check("fold title counts the checks", "Plan details · 7 checks".equals(s.foldTitle()));
		String venom = "Venom protection: no usable owned Anti-venom or stronger protection observed";
		CombatAdvisor.Plan unready = new CombatAdvisor.Plan(CombatAdvisor.Plan.Validity.VERIFIED,
			CombatAdvisor.Plan.Status.NOT_READY, "Not ready", "", "Ranged", gear, inv, List.of(), List.of(venom),
			List.of(), List.of("Venom protection not observed"), null);
		OutfitPanel.PrepSections u = OutfitPanel.PrepSections.of(unready);
		check("readiness stays visible: venom preparation and its stock shortage", u.visible.equals(List.of(
			"Prepare: " + venom, "Short: Venom protection not observed")));
		check("a not-ready plan without evidence or checks folds nothing", u.folded.isEmpty() && "Plan details".equals(u.foldTitle()));
		CombatAdvisor.Plan both = new CombatAdvisor.Plan(CombatAdvisor.Plan.Validity.VERIFIED,
			CombatAdvisor.Plan.Status.NOT_READY, "Not ready", "", "Ranged", gear, inv, List.of("Weapon", "Weapon"), List.of(venom),
			List.of("Spellbook"), List.of(), null);
		OutfitPanel.PrepSections b = OutfitPanel.PrepSections.of(both);
		check("blockers precede readiness, duplicates collapse, one check folds", b.visible.equals(List.of("Blocked: Weapon", "Prepare: " + venom))
			&& b.folded.equals(List.of("Check: Spellbook")) && "Plan details · 1 check".equals(b.foldTitle()));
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
