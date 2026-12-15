package com.feralenterprises.raccoon.playtest.r02.panel.bounties;

import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Fit;

/** BNT-002: wording separates sufficient from near-optimal; history never makes short gear adequate. */
public final class BountyAdviceTest {
	private static void require(boolean ok, String message) {
		if (!ok) throw new AssertionError(message);
	}

	public static void main(String[] args) {
		require(BountyAdvice.adequate(Fit.SUFFICIENT) && BountyAdvice.adequate(Fit.NEAR_OPTIMAL), "entry and above usable");
		require(!BountyAdvice.adequate(Fit.BELOW) && !BountyAdvice.adequate(Fit.LOW_DEFENCE) && !BountyAdvice.adequate(Fit.UNKNOWN),
			"short or unknown gear is not adequate");
		require(!BountyAdvice.gearLabel(Fit.SUFFICIENT).equals(BountyAdvice.gearLabel(Fit.NEAR_OPTIMAL)), "distinct wording");
		require(BountyAdvice.gearLabel(Fit.SUFFICIENT).startsWith("Sufficient"), "sufficient wording");
		require(BountiesPanel.fitRank(Fit.NEAR_OPTIMAL) < BountiesPanel.fitRank(Fit.SUFFICIENT)
			&& BountiesPanel.fitRank(Fit.SUFFICIENT) < BountiesPanel.fitRank(Fit.UNKNOWN), "ordering");
		System.out.println("BountyAdviceTest passed");
	}
}
