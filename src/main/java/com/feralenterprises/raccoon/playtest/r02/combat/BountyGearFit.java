package com.feralenterprises.raccoon.playtest.r02.combat;

import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Cell;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Fit;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Plan;
import gg.feral.burrow.core.TieredOutfitterCatalog;
import gg.feral.burrow.gearlab.TptOptimizerBridge;
import gg.feral.burrow.gearlab.data.GearItem;

/** Cheap equipment comparison. The optimizer has already checked the owned weapon against the boss. */
final class BountyGearFit {
	private BountyGearFit() { }

	static Fit compare(String boss, Plan plan, String style) {
		if (plan.gear.size() != 11 || plan.gear.get(4).kind != Cell.Kind.OWNED || plan.method == null) return Fit.UNKNOWN;
		Bonuses own = owned(plan);
		if (own == null) return Fit.UNKNOWN;
		Bonuses recommended = reference(boss, plan, TieredOutfitterCatalog.Tier.RECOMMENDED);
		if (recommended == null) return Fit.UNKNOWN;
		Bonuses entry = reference(boss, plan, TieredOutfitterCatalog.Tier.ENTRY);
		Bonuses optimal = reference(boss, plan, TieredOutfitterCatalog.Tier.OPTIMAL);
		return grade(ratio(own, entry, style), ratio(own, recommended, style), ratio(own, optimal, style));
	}

	/** Offence and defence relative to one reference; null when that tier has no usable reference. */
	private static double[] ratio(Bonuses own, Bonuses reference, String style) {
		return reference == null ? null : new double[] {own.power(style) / reference.power(style), own.defence / reference.defence};
	}

	private static Bonuses owned(Plan plan) {
		Bonuses own = new Bonuses();
		for (int i = 0; i < 11; i++) {
			Cell cell = plan.gear.get(i);
			int held = cell.kind == Cell.Kind.OWNED ? cell.itemId : 0;
			GearItem a = held > 0 ? TptOptimizerBridge.catalogEntryFor(held) : null;
			if (i == 4 && a == null) return null;
			if (held > 0 && a == null) return null;
			if (a != null) own.add(a, i == 4);
		}
		return own;
	}

	private static Bonuses reference(String boss, Plan plan, TieredOutfitterCatalog.Tier tier) {
		var ref = TieredOutfitterCatalog.find(boss, plan.method, tier);
		if (ref == null || ref.authority() == TieredOutfitterCatalog.Authority.TPT_ENGINE_ONLY) return null;
		var gear = ref.profile().gear();
		if (gear.size() != 11 || gear.get(4) == null || gear.get(4).id() <= 0) return null;
		Bonuses wiki = new Bonuses();
		int known = 0, expected = 0;
		for (int i = 0; i < 11; i++) {
			int id = gear.get(i) == null ? 0 : gear.get(i).id();
			GearItem b = id > 0 ? TptOptimizerBridge.catalogEntryFor(id) : null;
			if (i == 4 && b == null) return null;
			if (id > 0) expected++;
			if (b != null) { known++; wiki.add(b, i == 4); }
		}
		return known < 4 || known * 4 < expected * 3 ? null : wiki;
	}

	/**
	 * Tuning bands, deliberately broad. An armour upgrade cannot compensate for inadequate offence. Sufficient gear
	 * is judged against the Wiki Entry tier when one exists (the old single 80%-of-Recommended rule rejected entry
	 * setups the Wiki itself lists); near-optimal against the Optimal tier. Each array is {offence, defence}.
	 */
	static Fit grade(double[] entry, double[] recommended, double[] optimal) {
		if (recommended == null) return Fit.UNKNOWN;
		if (entry != null) {
			if (entry[0] < .90) return Fit.BELOW;
			if (entry[1] < .70) return Fit.LOW_DEFENCE;
		} else {
			if (recommended[0] < .80) return Fit.BELOW;
			if (recommended[1] < .55) return Fit.LOW_DEFENCE;
		}
		if (recommended[0] >= 1.30 && recommended[1] >= .90) return Fit.ABOVE;
		if (optimal != null && optimal[0] >= .95 && optimal[1] >= .85) return Fit.NEAR_OPTIMAL;
		if (recommended[0] >= .80 && recommended[1] >= .55) return Fit.CLOSE;
		return Fit.SUFFICIENT;
	}

	private static final class Bonuses {
		double stab, slash, crush, ranged, magic, strength, rangedStrength, magicDamage, speed, defence = 100;
		void add(GearItem item, boolean weapon) {
			stab += item.getStabBonus(); slash += item.getSlashBonus(); crush += item.getCrushBonus();
			ranged += item.getRangedBonus(); magic += item.getMagicBonus();
			strength += item.getMeleeStr(); rangedStrength += item.getRangedStr(); magicDamage += item.getMagicStr();
			defence += (item.getStabDef()+item.getSlashDef()+item.getCrushDef()+item.getMagicDef()+item.getRangedDef()) / 5.0;
			if (weapon) speed = item.getAttackSpeed();
		}

		// Compare the opening style, not prices or identical item IDs. Soften accuracy and speed
		// differences because special effects, target resistance and switches are outside this estimate.
		double power(String style) {
			double accuracy = Math.max(stab, Math.max(slash, crush)), damage = 64 + strength;
			if ("ranged".equals(style)) { accuracy = ranged; damage = 64 + rangedStrength; }
			if ("magic".equals(style)) { accuracy = magic; damage = 100 + magicDamage; }
			return Math.max(1, damage) * Math.sqrt(Math.max(1, 64 + accuracy) / (speed > 0 ? speed : 4));
		}
	}
}
