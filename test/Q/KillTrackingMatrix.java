package com.feralenterprises.raccoon.playtest.r02.intelligence;

import com.feralenterprises.raccoon.playtest.r02.assembly.FrozenDataset;
import com.feralenterprises.raccoon.playtest.r02.fixture.EncounterDef;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import com.feralenterprises.raccoon.playtest.r02.panel.outfit.CombatCatalog;
import gg.feral.burrow.core.activity.Bosses;
import java.util.*;

/**
 * QUAL-060: the game's own kill, chest and personal-best lines reach each encounter's Chronicle count, for every
 * catalogue encounter. Uses the production registry construction and RuneLite's pinned Hiscores catalogue.
 * SIMULATED chat text built from each encounter's game names; not a live client.
 */
public final class KillTrackingMatrix {
	static void line(String feature, String key, String result, String note) {
		System.out.println("MATRIX|" + feature + "|" + key + "|" + result + "|" + note.replace('|', '/'));
	}

	private static String identity(String s) {
		return s.strip().toLowerCase(Locale.ROOT).replaceFirst("^the ", "").replaceAll("[^a-z0-9]", "");
	}

	private static String title(String lower) {
		StringBuilder out = new StringBuilder();
		for (String w : lower.split(" ")) {
			if (out.length() > 0) out.append(' ');
			out.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
		}
		return out.toString();
	}

	public static void main(String[] args) throws Exception {
		CombatCatalog catalog = CombatCatalog.bundled();
		List<EncounterDef> defs = new ArrayList<>();
		// As BundledSidebar.Catalogs.load builds the production registry.
		for (CombatCatalog.Encounter row : catalog.encounters())
			defs.add(new EncounterDef(row.key, row.name, row.category, row.rank == 0 ? null : row.difficulty,
				row.key.equals("dagannoth-kings") ? FrozenDataset.DAGANNOTH_KC_KEYS : List.of(row.key)));
		Registry registry = new Registry(List.of(), defs);
		Map<String, String> reviewed = NativeAccountIntelligence.reviewedKills(registry);
		int fails = 0;
		for (CombatCatalog.Encounter e : catalog.encounters()) {
			Bosses.Spec spec = Bosses.all().get(e.key);
			if (spec == null) { line("kc", e.key, "FAIL", "no boss identity"); fails++; continue; }
			if (spec.lootOnly) {
				line("kc", e.key, "NOT APPLICABLE", "the game keeps no kill count for this demi-boss; trips count its own loot");
				line("pb", e.key, "NOT APPLICABLE", "no timed kill");
				continue;
			}
			EncounterDef def = registry.encounter(e.key).orElseThrow();
			List<String> names = e.key.equals("dagannoth-kings") ? List.of("dagannoth rex", "dagannoth prime", "dagannoth supreme") : spec.gameNames;
			boolean all = true;
			StringJoiner seen = new StringJoiner(", ");
			for (String name : names) {
				String unit = "Chests".equals(spec.unit) ? "chest" : "kill";
				Map<String, Object> counts = NativeLogReaders.chatKc("Your " + title(name) + " " + unit + " count is: <col=ff0000>1,234</col>.");
				String row = counts.isEmpty() ? null : counts.keySet().iterator().next();
				String mapped = row == null ? null : reviewed.get(row);
				boolean ok = mapped != null && def.kcKeys().contains(mapped) && Long.valueOf(1234).equals(counts.get(row));
				all &= ok;
				seen.add(name + "→" + (mapped == null ? "unmapped" : mapped));
			}
			line("kc", e.key, all ? "PASS" : "FAIL", seen.toString());
			if (!all) fails++;
			long pb = NativeLogReaders.chatPersonalBest("Fight duration: <col=ff0000>1:23.40</col>. Personal best: 1:01.20.");
			long fresh = NativeLogReaders.chatPersonalBest("Fight duration: <col=ff0000>0:58.80</col> (new personal best).");
			// Chronicle attributes page:<name>:pb-ms by exact name (ChroniclePanel.exactName).
			String kcName = NativeLogReaders.chatKcName("Your " + title(names.get(0)) + " kill count is: 3.");
			boolean named = kcName != null && (identity(kcName).equals(identity(e.name)) || identity(kcName).equals(identity(e.key)));
			if (e.key.equals("dagannoth-kings")) line("pb", e.key, "NOT APPLICABLE", "three separately counted kings; no shared timed kill");
			else if (e.key.equals("barrows")) line("pb", e.key, "NOT APPLICABLE", "chest count, no timed kill");
			else {
				boolean ok = pb == 61_200 && fresh == 58_800 && named;
				line("pb", e.key, ok ? "PASS" : "FAIL", "duration line → " + pb + " ms; new best → " + fresh + " ms; page name '" + kcName + "'");
				if (!ok) fails++;
			}
		}
		System.out.println("KillTrackingMatrix: " + fails + " fails");
		if (fails > 0) throw new AssertionError(fails + " kill-tracking failures");
	}
}
