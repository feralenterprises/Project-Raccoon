package com.feralenterprises.raccoon.playtest.r02.combat;

import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Fit;

/** BNT-002: sufficient, close and near-optimal gear are graded against the Wiki tiers, not one 80% rule. */
public final class BountyFitTest {
	private static void require(boolean ok, String message) {
		if (!ok) throw new AssertionError(message);
	}

	private static double[] r(double offence, double defence) { return new double[] {offence, defence}; }

	public static void main(String[] args) {
		// Entry gear at 70% of Recommended offence was a "gear gap" under the old rule; the Wiki lists it as viable.
		require(BountyGearFit.grade(r(1.0, 1.0), r(.70, .80), r(.50, .60)) == Fit.SUFFICIENT, "entry setup is sufficient");
		require(BountyGearFit.grade(r(.85, 1.0), r(.70, .80), null) == Fit.BELOW, "below entry offence");
		require(BountyGearFit.grade(r(1.0, .60), r(.90, .60), null) == Fit.LOW_DEFENCE, "below entry defence");
		require(BountyGearFit.grade(r(1.4, 1.3), r(.95, .95), r(.80, .80)) == Fit.CLOSE, "close to recommended");
		require(BountyGearFit.grade(r(1.6, 1.4), r(1.10, 1.0), r(.97, .90)) == Fit.NEAR_OPTIMAL, "near optimal");
		require(BountyGearFit.grade(null, r(1.35, 1.0), r(.97, .95)) == Fit.ABOVE, "well above recommended");
		// Without an Entry tier the previous Recommended bands still apply.
		require(BountyGearFit.grade(null, r(.79, 1.0), null) == Fit.BELOW, "no entry: 80% of recommended");
		require(BountyGearFit.grade(null, r(.85, .50), null) == Fit.LOW_DEFENCE, "no entry: 55% defence");
		require(BountyGearFit.grade(null, r(.85, .70), null) == Fit.CLOSE, "no entry: close");
		require(BountyGearFit.grade(r(1, 1), null, null) == Fit.UNKNOWN, "no recommended reference");
		System.out.println("BountyFitTest passed");
	}
}
