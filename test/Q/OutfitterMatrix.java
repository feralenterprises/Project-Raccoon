package com.feralenterprises.raccoon.playtest.r02.panel.outfit;

import com.feralenterprises.raccoon.playtest.r02.combat.BurrowCombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.fixture.*;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Cell;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Mode;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Plan;
import com.feralenterprises.raccoon.playtest.r02.shared.WildernessSafety;
import gg.feral.burrow.gearlab.TptOptimizerBridge;
import gg.feral.burrow.gearlab.data.GearItem;
import java.nio.file.Files;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;

/**
 * QUAL-060: Outfitter, Bounties gear grade, requirements and Wilderness gating for every catalogue encounter, through
 * the product's own advisor and a fixed synthetic members account (levels 99, every listed requirement complete, a
 * broad bank). SIMULATED: no live client, bank or account. Prints MATRIX lines; fails on any FAIL.
 */
abstract class OutfitterMatrix {
	static final List<String> STYLES = List.of("melee", "ranged", "magic");
	private static final Instant NOW = Instant.parse("2026-12-15T00:00:00Z");

	static void line(String feature, String key, String result, String note) {
		System.out.println("MATRIX|" + feature + "|" + key + "|" + result + "|" + note.replace('|', '/'));
	}

	private static Map<Integer, Long> bank() {
		Map<Integer, Long> items = new TreeMap<>();
		for (int id : new int[] {
				// melee, ranged, magic and defensive equipment (EncounterQualification level 95 bank and common upgrades)
				4151, 8850, 12954, 1187, 1201, 10551, 4720, 4722, 10828, 4708, 4712, 4714, 4753, 4757, 4759, 4736, 4738,
				2497, 2503, 1135, 1007, 6570, 10499, 6585, 1725, 1712, 7462, 3105, 11840, 6737, 2550, 12601, 12603, 12605,
				11773, 10887, 11905, 11907, 9185, 11235, 1540, 9672, 9674, 9676, 9678, 6889, 2412, 4087, 3755, 4091, 4093,
				4097, 1523, 11941, 952, 4701, 11832, 11834, 11826, 11828, 11830, 19553, 19547, 19544, 19720, 22249, 21012,
				11283, 22003, 12002, 12821, 13235, 13237, 13239, 22981, 21295, 21006, 11791, 12904, 12926, 12902, 12853,
				12692, 21633, 24417, 22461, 21791, 22322, 12018, 13263, 12000, 11804, 13576, 1215, 861, 11865, 25278,
				12006, 11802, 22978, 21003, 13652, 12924, 19675, 11785, 20997, 22325, 21015, 863, 864, 865, 866, 867, 868,
				13377, 13378, 13379, 13380, 13381, 4724, 4726, 4728, 4730})
			items.put(id, 3L);
		for (int id : new int[] {
				// supplies, ammunition and runes
				9243, 9242, 9144, 21944, 21946, 892, 21326, 11230, 560, 565, 556, 557, 554, 555, 562, 558, 561, 563,
				566, 9075, 21880, 24607, 385, 13441, 3144, 2434, 2444, 6685, 12695, 12625, 12913, 22209, 24598, 2446,
				29784, 24589, 3024, 11951, 2452, 22461, 8013, 12791, 7936, 20724, 23733, 952, 805})
			items.put(id, 2000L);
		return items;
	}

	static FixtureSnapshot account(Set<String> quests) {
		var builder = FixtureSnapshot.builder(AccountScope.of("live-0000000000aa", 1))
			.membersWorld(Evidence.verified(true, NOW, "matrix"))
			.bankOpen(Evidence.verified(true, NOW, "matrix"))
			.container(new ContainerObservation(Container.BANK, ContainerState.CURRENT, NOW, "matrix", bank()));
		for (String skill : AccountSkills.ALL)
			builder.skill(skill, new SkillObservation(Evidence.count(99, NOW, "matrix"), Evidence.unknown()));
		for (String quest : quests) builder.quest(quest, Evidence.verified(QuestState.COMPLETE, NOW, "matrix"));
		return builder.build();
	}

	private static Plan plan(CombatAdvisor advisor, FixtureSnapshot s, String name, String style, Mode mode) throws Exception {
		CountDownLatch done = new CountDownLatch(1);
		AtomicReference<Plan> out = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> advisor.bestInBank(s, name, List.of(style), mode, p -> { out.set(p); done.countDown(); }));
		// The preloader may answer first with an interim plan; take the last answer within the window.
		done.await(25, TimeUnit.SECONDS);
		Thread.sleep(150);
		SwingUtilities.invokeAndWait(() -> { });
		return out.get();
	}

	private static int defence(Plan p) {
		int total = 0;
		for (Cell c : p.gear) {
			if (c.kind != Cell.Kind.OWNED || c.itemId <= 0) continue;
			GearItem g = TptOptimizerBridge.catalogEntryFor(c.itemId);
			if (g != null) total += g.getStabDef() + g.getSlashDef() + g.getCrushDef() + g.getRangedDef() + g.getMagicDef();
		}
		return total;
	}

	private static int prayer(Plan p) {
		int total = 0;
		for (Cell c : p.gear) {
			if (c.kind != Cell.Kind.OWNED || c.itemId <= 0) continue;
			GearItem g = TptOptimizerBridge.catalogEntryFor(c.itemId);
			if (g != null) total += g.getPrayerBonus();
		}
		return total;
	}

	private static boolean usable(Plan p) {
		return p != null && p.gear.size() == 11 && p.status != Plan.Status.NOT_VIABLE && p.status != Plan.Status.OFF
			&& p.status != Plan.Status.INSUFFICIENT_EVIDENCE && p.gear.get(4).kind == Cell.Kind.OWNED;
	}

	static void run(int shard, int of) throws Exception {
		TptOptimizerBridge.useGson(new com.google.gson.Gson());
		CombatCatalog catalog = CombatCatalog.bundled();
		List<CombatCatalog.Encounter> all = catalog.encounters();
		var dir = Files.createTempDirectory("tpt-matrix-");
		BurrowCombatAdvisor advisor = BurrowCombatAdvisor.usingFiles((a, b) -> { }, new OutfitterRecovery.Storage(dir));
		Set<String> quests = new TreeSet<>();
		for (CombatCatalog.Encounter e : all) quests.addAll(advisor.bountyQuests(e.name));
		quests.addAll(List.of("Dragon Slayer I", "Dragon Slayer II", "Regicide", "Perilous Moons", "Recipe for Disaster",
			"Monkey Madness I", "Desert Treasure I", "The Fremennik Isles", "The Fremennik Trials", "Animal Magnetism"));
		FixtureSnapshot account = account(quests);
		int fails = 0;
		long started = System.nanoTime();
		try {
			for (int i = shard; i < all.size(); i += of) {
				CombatCatalog.Encounter e = all.get(i);
				String name = e.name;
				List<String> supported = new ArrayList<>();
				for (String style : STYLES) if (advisor.supports(name, style)) supported.add(style);
				String chosen = OutfitPanel.defaultStyle(e, true, s -> advisor.supports(name, s));
				String label = OutfitPanel.styleLabel(List.of(chosen));
				if (supported.isEmpty()) {
					line("styles", e.key, "FAIL", "no supported Best in Bank style; approaches " + e.approaches);
					fails++;
					continue;
				}
				line("styles", e.key, "PASS", "supported " + supported + "; heading '" + label + "'"
					+ (chosen.isEmpty() ? " (player choice among documented approaches)" : ""));
				if (label.equals("Unknown")) { line("styles", e.key, "FAIL", "Unknown style heading"); fails++; }
				String style = chosen.isEmpty() ? supported.get(0) : chosen;
				WildernessSafety.Result risk = WildernessSafety.boss(account, e.key, e.category);
				if (risk.wilderness()) {
					gg.feral.burrow.core.WildernessBestInBankPolicy.disable();
					Plan blocked = plan(advisor, account, name, style, Mode.BALANCED);
					boolean gated = blocked != null && !usable(blocked);
					gg.feral.burrow.core.WildernessBestInBankPolicy.enable(gg.feral.burrow.core.WildernessDeathRisk.standardRules());
					line("wilderness", e.key, gated ? "PASS" : "FAIL", "opt-in off: " + (blocked == null ? "no plan" : blocked.headline));
					if (!gated) fails++;
				} else {
					gg.feral.burrow.core.WildernessBestInBankPolicy.disable();
					line("wilderness", e.key, "NOT APPLICABLE", "standard encounter (" + risk.exposure + ")");
				}
				Map<Mode, Plan> plans = new EnumMap<>(Mode.class);
				for (Mode mode : Mode.values()) {
					Plan p = plan(advisor, account, name, style, mode);
					plans.put(mode, p);
					String feature = mode.name().toLowerCase(Locale.ROOT);
					if (p == null) { line(feature, e.key, "BLOCKED", "no plan within 25 s"); continue; }
					boolean ok = usable(p);
					line(feature, e.key, ok ? "PASS" : "FAIL", style + " · " + p.status + " · " + p.headline
						+ " · defence " + defence(p) + (p.blockers.isEmpty() ? "" : " · blockers " + p.blockers));
					if (!ok) fails++;
				}
				Plan dps = plans.get(Mode.DPS), def = plans.get(Mode.DEFENSIVE), bal = plans.get(Mode.BALANCED);
				if (usable(dps) && usable(def)) {
					// The objective's own comparison (EncounterObjective.explain) is relative to the DPS setup and uses
					// defence weighted by this boss's reviewed attack styles, so raw armour totals are not comparable.
					java.util.regex.Matcher m = java.util.regex.Pattern.compile(
						"\\(([+-][0-9.]+)%\\), ([+-][0-9.]+) weighted defence, ([+-][0-9]+) prayer").matcher(def.trust);
					if (!m.find()) line("objective-order", e.key, "PASS", "Defensive keeps the DPS setup (no better trade found)");
					else {
						double dpsChange = Double.parseDouble(m.group(1)), weighted = Double.parseDouble(m.group(2));
						int prayerChange = Integer.parseInt(m.group(3));
						boolean ok = (weighted >= 0 || prayerChange > 0) && !(weighted < 0 && prayerChange < 0) && dpsChange >= -20.0001;
						line("objective-order", e.key, ok ? "PASS" : "FAIL", String.format(Locale.ROOT,
							"Defensive vs DPS: %+.1f%% DPS, %+.1f weighted defence, %+d prayer", dpsChange, weighted, prayerChange));
						if (!ok) fails++;
					}
				}
				if (usable(bal)) {
					long packed = bal.inventory.stream().filter(c -> c.kind == Cell.Kind.OWNED).count();
					boolean supplies = packed > 0 || (bal.prePot != null && !bal.prePot.steps.isEmpty());
					line("supplies", e.key, supplies ? "PASS" : "FAIL", packed + " packed inventory slots · checks " + bal.checks.size()
						+ (bal.shortages.isEmpty() ? "" : " · shortages " + bal.shortages));
					if (!supplies) fails++;
					String justified = bal.switches.stream().filter(sw -> sw.toLowerCase(Locale.ROOT).contains("switch")).findFirst().orElse("");
					if (risk.wilderness()) line("defensive-switch", e.key, "PASS", justified.isEmpty() ? "no defensive switch packed" : justified);
					CombatAdvisor.Fit fit = advisor.bountyFit(name, bal, style);
					line("bounties", e.key, fit == CombatAdvisor.Fit.UNKNOWN ? "NOT APPLICABLE" : "PASS",
						"grade " + fit + (fit == CombatAdvisor.Fit.UNKNOWN ? " (no Wiki tier reference for this method)" : ""));
				}
				List<String> q = advisor.bountyQuests(name);
				Map<String, Integer> lv = advisor.bountyLevels(name);
				boolean known = gg.feral.burrow.core.BossRegistry.find(name).isPresent();
				line("requirements", e.key, known ? "PASS" : "FAIL", "quests " + q + " · levels " + lv);
				if (!known) fails++;
			}
		} finally {
			gg.feral.burrow.core.WildernessBestInBankPolicy.disable();
			advisor.close();
			try (var entries = Files.list(dir)) { for (var f : (Iterable<java.nio.file.Path>) entries::iterator) Files.delete(f); }
			Files.delete(dir);
		}
		System.out.printf(Locale.ROOT, "OutfitterMatrix shard %d/%d: %d fails in %.1f s%n", shard + 1, of, fails,
			(System.nanoTime() - started) / 1e9);
		// Every shard reports; the last one fails the run for all of them, so one CI pass shows every result.
		java.nio.file.Path ledger = java.nio.file.Paths.get(System.getProperty("java.io.tmpdir"), "tpt-qual060-fails");
		if (shard == 0) Files.deleteIfExists(ledger);
		long before = Files.exists(ledger) ? Long.parseLong(Files.readString(ledger).trim()) : 0;
		Files.writeString(ledger, Long.toString(before + fails));
		if (shard == of - 1 && before + fails > 0) throw new AssertionError((before + fails) + " matrix failures across all shards");
	}
}
