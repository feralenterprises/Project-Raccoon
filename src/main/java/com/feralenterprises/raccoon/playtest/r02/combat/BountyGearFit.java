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
		var ref = TieredOutfitterCatalog.find(boss, plan.method, TieredOutfitterCatalog.Tier.RECOMMENDED);
		if (ref == null || ref.authority() == TieredOutfitterCatalog.Authority.TPT_ENGINE_ONLY) return Fit.UNKNOWN;
		var gear = ref.profile().gear();
		if (gear.size() != 11 || gear.get(4) == null || gear.get(4).id() <= 0) return Fit.UNKNOWN;
		Bonuses own = new Bonuses(), wiki = new Bonuses();
		int known = 0, expected = 0;
		for (int i = 0; i < 11; i++) {
			int id = gear.get(i) == null ? 0 : gear.get(i).id();
			Cell cell = plan.gear.get(i);
			int held = cell.kind == Cell.Kind.OWNED ? cell.itemId : 0;
			GearItem a = held > 0 ? TptOptimizerBridge.catalogEntryFor(held) : null;
			GearItem b = id > 0 ? TptOptimizerBridge.catalogEntryFor(id) : null;
			if (i == 4 && (a == null || b == null)) return Fit.UNKNOWN;
			if (id > 0) expected++;
			if (b != null) known++;
			if (a != null) own.add(a, i == 4);
			if (b != null) wiki.add(b, i == 4);
			if (held > 0 && a == null && id != held) return Fit.UNKNOWN;
		}
		if (known < 4 || known * 4 < expected * 3) return Fit.UNKNOWN;
		return band(own.power(style) / wiki.power(style), own.defence / wiki.defence);
	}

	// Tuning bands, deliberately broad. An armour upgrade cannot compensate for inadequate offence.
	static Fit band(double offence, double defence) {
		if (offence < .80) return Fit.BELOW;
		if (defence < .55) return Fit.LOW_DEFENCE;
		if (offence >= 1.30 && defence >= .90) return Fit.ABOVE;
		return Fit.CLOSE;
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
