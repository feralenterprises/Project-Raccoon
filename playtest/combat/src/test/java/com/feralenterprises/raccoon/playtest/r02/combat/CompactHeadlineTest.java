package com.feralenterprises.raccoon.playtest.r02.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** NATIVE-AUDIT-002 F-09: Raccoon's status before Burrow's headline, no word twice (owner native: "Recommended · PROVISIONAL · VERIFY 6 · Recommended"). */
class CompactHeadlineTest {
	@Test void ownerWitness() {
		assertEquals("Recommended · Provisional · 6 checks", BurrowCombatAdvisor.compactHeadline("Recommended", "PROVISIONAL · VERIFY 6 · Recommended"));
	}
	@Test void oneCheck() {
		assertEquals("Viable alternative · Provisional · 1 check · Recommended", BurrowCombatAdvisor.compactHeadline("Viable alternative", "PROVISIONAL · VERIFY 1 · Recommended"));
	}
	@Test void readyKitsAndFallbackTiersKeepTheirMeaning() {
		assertEquals("Recommended · Kit ready · 2 optional slots empty", BurrowCombatAdvisor.compactHeadline("Recommended", "KIT READY · Recommended · 2 optional slots empty"));
		assertEquals("Recommended · Supplies short · Budget fallback (selected Recommended)",
			BurrowCombatAdvisor.compactHeadline("Recommended", "KIT SUPPLIES SHORT · Budget fallback (selected Recommended)"));
	}
	@Test void unknownTextIsKept() {
		assertEquals("Insufficient evidence · world type not yet observed", BurrowCombatAdvisor.compactHeadline("Insufficient evidence", "world type not yet observed"));
		assertEquals("Recommended", BurrowCombatAdvisor.compactHeadline("Recommended", ""));
	}
}
