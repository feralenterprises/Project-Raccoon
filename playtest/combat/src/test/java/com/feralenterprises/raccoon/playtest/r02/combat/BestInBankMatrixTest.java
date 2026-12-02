package com.feralenterprises.raccoon.playtest.r02.combat;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.host.LiveSnapshots;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Cell;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Mode;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Plan;
import gg.feral.burrow.core.BossRegistry;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

/**
 * BIB-001 regression matrix (Solis review of #33): every Best in Bank boss x Melee/Ranged/Magic x DPS/Balanced x three
 * account stages, through the real advisor, planner and Feral Gear Lab. Invariants, not snapshots of particular kits:
 * <ul>
 * <li>a plan is delivered; Mechanically not viable exactly when the engine's immunity rule says so;</li>
 * <li>no item outside the observed bank is ever shown as owned; a free world never shows a members item;</li>
 * <li>Balanced is labelled as an estimate and DPS is not; Balanced keeps the DPS weapon.</li>
 * </ul>
 */
public class BestInBankMatrixTest {
	enum Stage {
		/** Free world, mid levels, a bank with both F2P and members gear (the world gate must hold). */
		EARLY_FREE_WORLD(false, 45, 0),
		/** Members world, 70s, the same bank. */
		MID_MEMBERS(true, 70, 0),
		/** Members world, 92s, a large bank of catalogued gear. */
		LATE_MEMBERS(true, 92, 400);
		final boolean members;
		final int level, bankCap;
		Stage(boolean members, int level, int bankCap) { this.members = members; this.level = level; this.bankCap = bankCap; }
	}

	static Map<Integer, Long> bank(Stage s) {
		Map<Integer, Long> out = new LinkedHashMap<>();
		if (s.bankCap == 0) out.putAll(BestInBankRecoveryTest.bank());
		else BestInBankSchedulingTest.bigBank(s.bankCap).forEach((id, q) -> out.put(id, (long) q));
		return out;
	}

	static FixtureSnapshot snapshot(Stage s, Map<Integer, Long> bank) {
		String key = "live-aaaaaaaaaaaa";
		LiveObservation.Builder b = LiveObservation.builder(key, BestInBankRecoveryTest.T).displayName("Feralologist");
		for (String sk : BurrowCombatAdvisorTest.SKILLS) b.skill(sk, s.level, 1_000_000L);
		b.equipment(new LinkedHashMap<>()).inventory(new LinkedHashMap<>()).bank(bank, BestInBankRecoveryTest.T).membersWorld(s.members);
		for (Integer id : bank.keySet()) b.item(id, new ObservedItem("item " + id, null, null));
		return LiveSnapshots.build(b.build(), AccountScope.of(key, 1), 1, 1);
	}

	static Plan plan(BurrowCombatAdvisor adv, FixtureSnapshot s, String boss, String style, Mode mode) throws Exception {
		AtomicReference<Plan> out = new AtomicReference<>();
		CountDownLatch done = new CountDownLatch(1);
		SwingUtilities.invokeAndWait(() -> adv.bestInBank(s, boss, style, mode, p -> { out.set(p); done.countDown(); }));
		assertTrue(done.await(60, TimeUnit.SECONDS), boss + " " + style + " " + mode + ": a plan is delivered");
		return out.get();
	}

	static int weapon(Plan p) {
		Cell w = p.gear.get(BestInBankRecoveryTest.WEAPON);
		return w.kind == Cell.Kind.OWNED ? w.itemId : 0;
	}

	@Test
	public void everyBossStyleModeAndAccountStage() throws Exception {
		List<String> bosses = new ArrayList<>();
		for (BossRegistry.Entry e : BossRegistry.all()) if (BossRegistry.bestBankAllowed(e.id())) bosses.add(e.id());
		assertTrue(bosses.size() > 30, "the whole Best in Bank catalogue: " + bosses.size());
		Map<String, Integer> tally = new TreeMap<>();
		List<String> failures = new ArrayList<>();
		for (Stage stage : Stage.values()) {
			Map<Integer, Long> bank = bank(stage);
			FixtureSnapshot s = snapshot(stage, bank);
			BurrowCombatAdvisor adv = new BurrowCombatAdvisor((e, d) -> { });
			try {
				for (String boss : bosses) for (String style : new String[] {"melee", "ranged", "magic"}) {
					if (!adv.supports(boss, style)) { tally.merge(stage + " unsupported", 1, Integer::sum); continue; }
					Map<Mode, Plan> byMode = new LinkedHashMap<>();
					for (Mode mode : Mode.values()) {
						Plan p = plan(adv, s, boss, style, mode);
						assertNotNull(p.status);
						byMode.put(mode, p);
						String where = stage + " " + boss + " " + style + " " + mode;
						tally.merge(stage + " " + mode + " " + p.status, 1, Integer::sum);
						boolean immune = BurrowCombatAdvisor.notViable(boss, style) != null;
						if (immune != (p.status == Plan.Status.NOT_VIABLE)) failures.add(where + ": Mechanically not viable must match the engine's immunity rule (" + p.status + ")");
						for (List<Cell> cells : List.of(p.gear, p.inventory)) for (Cell c : cells) {
							if (c.kind != Cell.Kind.OWNED) continue;
							if (!bank.containsKey(c.itemId)) failures.add(where + ": " + c.itemId + " shown as owned but not in the bank");
							var item = gg.feral.burrow.gearlab.TptOptimizerBridge.catalogItem(c.itemId);
							if (!stage.members && item != null && item.isMembers() && cells == p.gear)
								failures.add(where + ": members item " + c.itemId + " on a free world");
						}
						boolean labelled = p.trust != null && p.trust.contains("Balanced"), defensive = p.trust != null && p.trust.contains("Defensive");
						boolean planned = p.status != Plan.Status.OFF && p.status != Plan.Status.INSUFFICIENT_EVIDENCE && p.status != Plan.Status.NOT_VIABLE;
						if (mode == Mode.DPS && (labelled || defensive)) failures.add(where + ": a DPS plan is labelled with another objective");
						if (mode == Mode.BALANCED && planned && (!labelled || defensive)) failures.add(where + ": a Balanced plan is not labelled Balanced");
						if (mode == Mode.DEFENSIVE && planned && (!defensive || labelled)) failures.add(where + ": a Defensive plan is not labelled Defensive");
					}
					Plan d = byMode.get(Mode.DPS), b = byMode.get(Mode.BALANCED);
					if (d.showsEquipment() && b.showsEquipment() && weapon(d) != weapon(b))
						failures.add(stage + " " + boss + " " + style + ": Balanced changed the DPS weapon " + weapon(d) + " -> " + weapon(b));
				}
			} finally { adv.close(); }
		}
		System.out.println("BestInBankMatrix " + tally);
		assertTrue(failures.isEmpty(), failures.size() + " matrix failures:\n" + String.join("\n", failures.subList(0, Math.min(40, failures.size()))));
	}
}
