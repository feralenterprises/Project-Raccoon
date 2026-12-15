package com.feralenterprises.raccoon.playtest.r02.combat;

import com.feralenterprises.raccoon.playtest.r02.panel.outfit.CombatCatalog;
import com.feralenterprises.raccoon.playtest.r02.runelite.BankTabIcons;
import gg.feral.burrow.core.activity.Bosses;
import java.util.*;

/**
 * QUAL-060: notable-drop sprites, supported drop probabilities and the native bank tab icon for every catalogue
 * encounter. Source verification: an item ID is what RuneLite's item cache draws; the sprite itself appears in client.
 */
public final class ChronicleMatrix {
	static void line(String feature, String key, String result, String note) {
		System.out.println("MATRIX|" + feature + "|" + key + "|" + result + "|" + note.replace('|', '/'));
	}

	private static Bosses.Spec spec0(String key) { return Bosses.all().get(key); }

	public static void main(String[] args) throws Exception {
		CombatCatalog catalog = CombatCatalog.bundled();
		int fails = 0;
		for (CombatCatalog.Encounter e : catalog.encounters()) {
			List<String> missing = new ArrayList<>();
			for (CombatCatalog.Reward r : e.rewards) if (r.spriteId == null || r.spriteId <= 0) missing.add(r.name);
			if (e.rewards.isEmpty()) line("drop-sprites", e.key, "FAIL", "no notable drops archived");
			else line("drop-sprites", e.key, missing.isEmpty() ? "PASS" : "FAIL",
				e.rewards.size() + " drops with item sprites, painted live" + (missing.isEmpty() ? "" : "; missing " + missing));
			if (e.rewards.isEmpty() || !missing.isEmpty()) fails++;

			List<String> supported = new ArrayList<>();
			for (CombatCatalog.Reward r : e.rewards) {
				if (r.id == null) continue;
				var odds = BurrowDropOdds.byKills(e.key, r.id, 100);
				if (odds.isPresent()) {
					String text = odds.get().byKc;
					if (!text.contains("by 100 eligible KC")) { line("drop-odds", e.key, "FAIL", r.name + ": " + text); fails++; }
					supported.add(r.name + " " + text);
				}
			}
			line("drop-odds", e.key, supported.isEmpty() ? "NOT APPLICABLE" : "PASS",
				supported.isEmpty() ? "outside the reviewed probability scope" : String.join("; ", supported));

			// Loot paired with a kill line is saved under the encounter's own name (BurrowActivityFeed); Chronicle finds it
			// by that exact name, so the boss identity must carry the catalogue name.
			boolean named = spec0(e.key) != null && spec0(e.key).name.equals(e.name);
			line("loot", e.key, named ? "PASS" : "FAIL", named ? "paired loot saved as '" + e.name + "' (simulated pairing)"
				: "boss identity name differs from catalogue name '" + e.name + "'");
			if (!named) fails++;
			int icon = BankTabIcons.forEncounter(e.key);
			Bosses.Spec spec = Bosses.all().get(e.key);
			boolean ok = icon != BankTabIcons.DEFAULT && spec != null && spec.iconItemId == icon;
			line("bank-icon", e.key, ok ? "PASS" : "FAIL", "item " + icon + (spec == null ? "" : " · activity icon " + spec.iconItemId));
			if (!ok) fails++;
		}
		System.out.println("ChronicleMatrix: " + fails + " fails");
		if (fails > 0) throw new AssertionError(fails + " chronicle failures");
	}
}
