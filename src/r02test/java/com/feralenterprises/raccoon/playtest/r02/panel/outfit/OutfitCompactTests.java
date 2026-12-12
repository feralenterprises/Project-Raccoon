package com.feralenterprises.raccoon.playtest.r02.panel.outfit;

import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Cell;
import java.util.ArrayList;
import java.util.List;

/** The primary action stays concise and the full preparation evidence is available inside Plan details. */
public final class OutfitCompactTests {
	private static int checks;

	public static void main(String[] args) {
		// Owner live audit 2026-12-12: the Wiki view shows an archived kit's style, never a Best in Bank-only style.
		java.util.Set<String> vorkath = new java.util.LinkedHashSet<>(List.of("ranged"));
		check("Wiki view: a style with no archived kit falls back to the archived default",
			OutfitPanel.wikiStyle("magic", "ranged", vorkath).equals("ranged") && OutfitPanel.wikiStyle("ranged", "ranged", vorkath).equals("ranged")
			&& OutfitPanel.wikiStyle("magic", "melee", vorkath).equals("ranged") && OutfitPanel.wikiStyle("magic", "ranged", java.util.Set.of()).equals("magic"));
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
		check("equipment blocker is the primary action", "Review equipment blocker".equals(s.action));
		check("folded: headline, evidence, blocker and shortage", s.folded.subList(0, 4).equals(List.of(
			"Recommended · Provisional", plan.trust, "Blocked: Weapon", "Short: Ranging potion(4): lower dose")));
		check("folded: every distinct check, none dropped (7 of 8; one exact duplicate)", s.checks == 7 && s.folded.size() == 11);
		check("fold title counts the checks", "Plan details · 7 checks".equals(s.foldTitle()));
		String venom = "Venom protection: no usable owned Anti-venom or stronger protection observed";
		CombatAdvisor.Plan unready = new CombatAdvisor.Plan(CombatAdvisor.Plan.Validity.VERIFIED,
			CombatAdvisor.Plan.Status.NOT_READY, "Not ready", "", "Ranged", gear, inv, List.of(), List.of(venom),
			List.of(), List.of("Venom protection not observed"), null);
		OutfitPanel.PrepSections u = OutfitPanel.PrepSections.of(unready);
		check("venom action opens the detailed readiness and stock evidence", "Check venom protection".equals(u.action)
			&& u.folded.equals(List.of("Not ready", "Prepare: " + venom, "Short: Venom protection not observed")));
		CombatAdvisor.Plan clean = new CombatAdvisor.Plan(CombatAdvisor.Plan.Validity.VERIFIED, "Recommended · Kit ready", "", "Melee", gear, inv,
			List.of(), List.of(), List.of());
		OutfitPanel.PrepSections c = OutfitPanel.PrepSections.of(clean);
		check("a clean plan has no action", c.action == null && c.folded.equals(List.of(clean.headline)) && "Plan details".equals(c.foldTitle()));
		System.out.println("OutfitCompactTests: " + checks + " passed, 0 failed");
	}

	private static void check(String what, boolean ok) {
		if (!ok) throw new AssertionError("FAILED: " + what);
		checks++;
	}
}
