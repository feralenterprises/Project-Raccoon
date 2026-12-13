package com.feralenterprises.raccoon.playtest.r02.panel.outfit;

import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.host.BankTagRetention;
import com.feralenterprises.raccoon.playtest.r02.host.BankTagRetention.Decision;
import com.feralenterprises.raccoon.playtest.r02.host.BankTagRetention.Episode;
import com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation;
import com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation.PlanInput;
import com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation.State;
import com.feralenterprises.raccoon.playtest.r02.panel.outfit.CombatCatalog.Slot;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Cell;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Plan;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Combat recovery checkpoint 3, CI-runnable (no Lane Inputs archive): the Outfitter's Best in Bank slot rules. Only a
 * planner cell verified OWNED with an item becomes a sprite; NOT_OWNED and UNKNOWN stay "?"; EMPTY stays known empty;
 * only VERIFIED and PROVISIONAL plans are recommendable; the default advisor plans nothing.
 */
public final class BestInBankSlotsTests {
	private static int checks;

	public static void main(String[] args) {
		List<Cell> gear = new ArrayList<>();
		gear.add(new Cell(Cell.Kind.OWNED, 9185, 1, 9185, "Rune crossbow", ""));
		gear.add(new Cell(Cell.Kind.NOT_OWNED, 0, 0, 11785, "Armadyl crossbow", ""));
		gear.add(new Cell(Cell.Kind.UNKNOWN, 0, 0, 12926, "Toxic blowpipe", ""));
		gear.add(new Cell(Cell.Kind.EMPTY, 0, 0, 0, "", ""));
		gear.add(new Cell(Cell.Kind.OWNED, 892, 50, 892, "Rune arrow", ""));
		List<Slot> slots = OutfitPanel.slots(gear, 11);
		check("11 slots, padded with unknown", slots.size() == 11 && slots.get(10).state == Slot.State.UNKNOWN);
		check("an owned cell is a sprite slot of the observed item", slots.get(0).state == Slot.State.SUPPLIED && slots.get(0).id == 9185);
		check("a not-owned planned item is never a sprite", slots.get(1).state == Slot.State.UNKNOWN && slots.get(1).id == 0);
		check("an unknown planned item is never a sprite", slots.get(2).state == Slot.State.UNKNOWN);
		check("a planner-empty slot is known empty", slots.get(3).state == Slot.State.EMPTY);
		check("an owned cell keeps its observed quantity", slots.get(4).quantity == 50);
		check("28 inventory slots", OutfitPanel.slots(List.of(), 28).size() == 28);
		boolean threw = false;
		try { new Cell(Cell.Kind.OWNED, 0, 1, 0, "", ""); } catch (IllegalArgumentException e) { threw = true; }
		check("an owned cell requires an item", threw);
		for (Plan.Validity v : Plan.Validity.values()) {
			List<Cell> g = new ArrayList<>(), inv = new ArrayList<>();
			for (int i = 0; i < 11; i++) g.add(new Cell(Cell.Kind.UNKNOWN, 0, 0, 0, "", ""));
			for (int i = 0; i < 28; i++) inv.add(new Cell(Cell.Kind.UNKNOWN, 0, 0, 0, "", ""));
			Plan p = new Plan(v, "", "", "", g, inv, List.of(), List.of(), List.of());
			check(v + " recommendable only when verified or provisional",
				p.recommendable() == (v == Plan.Validity.VERIFIED || v == Plan.Validity.PROVISIONAL));
		}
		threw = false;
		try { new Plan(Plan.Validity.VERIFIED, "", "", "", List.of(), List.of(), List.of(), List.of(), List.of()); } catch (IllegalArgumentException e) { threw = true; }
		check("a plan has 11 gear and 28 inventory cells", threw);
		check("the default advisor supports nothing", !CombatAdvisor.NONE.supports("Vorkath", "ranged"));
		outfitPreferences();
		statuses();
		fence();
		requestGenerations();
		retentionPublications();
		retentionDecisions();
		retentionTimeouts();
		System.out.println("BestInBankSlotsTests: " + checks + " passed, 0 failed");
	}

	private static void outfitPreferences() {
		var values = new java.util.HashMap<String, String>();
		var a = com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope.of("live-aaaaaaaaaaaa", 1);
		var b = com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope.of("live-bbbbbbbbbbbb", 1);
		var logout = com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope.signedOut(2);
		var prefs = new com.feralenterprises.raccoon.playtest.r02.shared.OutfitPreferences(values::get, values::put);
		var known = List.of("vorkath", "zulrah", "scurrius");
		var candidates = List.of("zulrah", "scurrius");
		check("missing selection uses supplied random pool", prefs.restoreOrChoose(a, known, candidates, n -> 1).equals("scurrius"));
		prefs.remember(a, "zulrah");
		var restarted = new com.feralenterprises.raccoon.playtest.r02.shared.OutfitPreferences(values::get, values::put);
		check("last boss survives restart", restarted.restoreOrChoose(a, known, candidates, n -> 1).equals("zulrah"));
		check("another account gets its own fallback", restarted.restoreOrChoose(b, known, candidates, n -> 1).equals("scurrius"));
		restarted.remember(logout, "vorkath");
		check("logout never stores or restores account selection", values.size() == 1 && restarted.restoreOrChoose(logout, known, candidates, n -> 1).equals("scurrius"));
		values.put(a.account(), "removed-boss");
		check("removed boss falls back to random", restarted.restoreOrChoose(a, known, candidates, n -> 0).equals("zulrah"));
	}

	// ------------------------------------------------------------------ Solis review of #17: evidence fencing

	static final java.time.Instant T = java.time.Instant.parse("2026-11-29T18:00:00Z");

	/** A live snapshot: bank, inventory, worn items and levels (all 70) with Woodcutting experience {@code wcXp}. */
	static com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot live(String key, Map<Integer, Long> bank,
			Map<Integer, Long> inv, int attack, long wcXp) {
		com.feralenterprises.raccoon.playtest.r02.host.LiveObservation.Builder b =
			com.feralenterprises.raccoon.playtest.r02.host.LiveObservation.builder(key, T).displayName("Feralologist");
		for (String k : com.feralenterprises.raccoon.playtest.r02.fixture.AccountSkills.ALL)
			b.skill(k.toUpperCase(java.util.Locale.ROOT), k.equals("attack") ? attack : 70, k.equals("woodcutting") ? wcXp : 737_627L);
		b.equipment(new java.util.LinkedHashMap<>()).inventory(inv).bank(bank, T);
		return com.feralenterprises.raccoon.playtest.r02.host.LiveSnapshots.build(b.build(),
			com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope.of(key, 1), 1, 1);
	}

	static Plan plan(String trust, String prePotDetail) {
		List<Cell> g = new ArrayList<>(), inv = new ArrayList<>();
		for (int i = 0; i < 11; i++) g.add(i == 4 ? new Cell(Cell.Kind.OWNED, 9185, 1, 9185, "Rune crossbow", "") : new Cell(Cell.Kind.EMPTY, 0, 0, 0, "", ""));
		for (int i = 0; i < 28; i++) inv.add(new Cell(Cell.Kind.UNKNOWN, 0, 0, 0, "", ""));
		CombatAdvisor.PrePot pp = new CombatAdvisor.PrePot(List.of(new CombatAdvisor.PrePot.Step(1, "Ranging potion", "Owned", prePotDetail, 2444)), List.of());
		return new Plan(Plan.Validity.PROVISIONAL, "PROVISIONAL", trust, "Ranged", g, inv, List.of(), List.of("check"), List.of(), pp);
	}

	/** BIB-001: equipment quality and readiness are separate; the Wiki kit is not a style ceiling. */
	private static void statuses() {
		List<Cell> g = new ArrayList<>(), inv = new ArrayList<>();
		for (int i = 0; i < 11; i++) g.add(i == 4 ? new Cell(Cell.Kind.OWNED, 4151, 1, 4151, "Abyssal whip", "") : new Cell(Cell.Kind.EMPTY, 0, 0, 0, "", ""));
		for (int i = 0; i < 28; i++) inv.add(new Cell(Cell.Kind.EMPTY, 0, 0, 0, "", ""));
		for (Plan.Status s : Plan.Status.values()) {
			Plan readinessOnly = new Plan(Plan.Validity.INVALID, s, "", "", "", g, inv, List.of(), List.of("Switch Ring of recoil not observed"), List.of(), List.of(), null);
			Plan equipmentProblem = new Plan(Plan.Validity.INVALID, s, "", "", "", g, inv, List.of("CORE Weapon: no owned setup computed"), List.of(), List.of(), List.of(), null);
			boolean shows = s == Plan.Status.RECOMMENDED || s == Plan.Status.VIABLE_ALTERNATIVE || s == Plan.Status.NOT_READY;
			check(s + ": readiness alone " + (shows ? "keeps" : "never shows") + " the owned equipment", readinessOnly.showsEquipment() == shows);
			check(s + ": an equipment problem shows no kit unless recommended", equipmentProblem.showsEquipment() == (s == Plan.Status.RECOMMENDED || s == Plan.Status.VIABLE_ALTERNATIVE));
		}
		check("legacy plans keep their meaning: INVALID is not ready", new Plan(Plan.Validity.INVALID, "", "", "", g, inv, List.of(), List.of(), List.of()).status == Plan.Status.NOT_READY);
		check("legacy plans: UNKNOWN is insufficient evidence", new Plan(Plan.Validity.UNKNOWN, "", "", "", g, inv, List.of(), List.of(), List.of()).status == Plan.Status.INSUFFICIENT_EVIDENCE);
		check("a style with an archived Wiki kit is offered", OutfitPanel.styleEnabled(true, false));
		check("Best in Bank offers a style the planner supports without a Wiki kit", OutfitPanel.styleEnabled(false, true));
		check("a style with neither stays disabled", !OutfitPanel.styleEnabled(false, false));
		Map<Integer, Long> bank = new java.util.LinkedHashMap<>(); bank.put(4151, 1L);
		Object unknown = com.feralenterprises.raccoon.playtest.r02.shared.CombatEvidence.key(world("live-aaaaaaaaaaaa", bank, null));
		Object members = com.feralenterprises.raccoon.playtest.r02.shared.CombatEvidence.key(world("live-aaaaaaaaaaaa", bank, true));
		Object free = com.feralenterprises.raccoon.playtest.r02.shared.CombatEvidence.key(world("live-aaaaaaaaaaaa", bank, false));
		check("evidence: the world's membership is a relevant change (members vs free)", !members.equals(free));
		check("evidence: an unobserved world differs from an observed one", !unknown.equals(members) && !unknown.equals(free));
		check("the snapshot never assumes membership", world("live-aaaaaaaaaaaa", bank, null).membersWorld().status() == com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus.UNKNOWN);
	}

	static com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot world(String key, Map<Integer, Long> bank, Boolean members) {
		com.feralenterprises.raccoon.playtest.r02.host.LiveObservation.Builder b =
			com.feralenterprises.raccoon.playtest.r02.host.LiveObservation.builder(key, T).displayName("Feralologist");
		for (String k : com.feralenterprises.raccoon.playtest.r02.fixture.AccountSkills.ALL) b.skill(k.toUpperCase(java.util.Locale.ROOT), 70, 737_627L);
		b.equipment(new java.util.LinkedHashMap<>()).inventory(new java.util.LinkedHashMap<>()).bank(bank, T).membersWorld(members);
		return com.feralenterprises.raccoon.playtest.r02.host.LiveSnapshots.build(b.build(),
			com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope.of(key, 1), 1, 1);
	}

	private static void fence() {
		Map<Integer, Long> bank = new java.util.LinkedHashMap<>(), inv = new java.util.LinkedHashMap<>();
		bank.put(9185, 1L); bank.put(995, 1_000_000L); inv.put(385, 10L);
		String A = "live-aaaaaaaaaaaa";
		Object e1 = com.feralenterprises.raccoon.playtest.r02.shared.CombatEvidence.key(live(A, bank, inv, 70, 1000));
		Object xpOnly = com.feralenterprises.raccoon.playtest.r02.shared.CombatEvidence.key(live(A, bank, inv, 70, 1250));
		Map<Integer, Long> bank2 = new java.util.LinkedHashMap<>(bank); bank2.remove(9185); // same account: the crossbow left the bank
		Object bankChanged = com.feralenterprises.raccoon.playtest.r02.shared.CombatEvidence.key(live(A, bank2, inv, 70, 1000));
		Map<Integer, Long> inv2 = new java.util.LinkedHashMap<>(inv); inv2.put(385, 9L); // a shark eaten
		Object carriedChanged = com.feralenterprises.raccoon.playtest.r02.shared.CombatEvidence.key(live(A, bank, inv2, 70, 1000));
		Object levelChanged = com.feralenterprises.raccoon.playtest.r02.shared.CombatEvidence.key(live(A, bank, inv, 71, 1000));
		Object otherAccount = com.feralenterprises.raccoon.playtest.r02.shared.CombatEvidence.key(live("live-bbbbbbbbbbbb", bank, inv, 70, 1000));
		check("evidence: an XP drop alone is not a relevant change", e1.equals(xpOnly));
		check("evidence: a same-account bank mutation is relevant", !e1.equals(bankChanged));
		check("evidence: a carried-item change is relevant", !e1.equals(carriedChanged));
		check("evidence: a level change is relevant", !e1.equals(levelChanged));
		check("evidence: another account is relevant", !e1.equals(otherAccount));

		String key = "vorkath|ranged";
		BankPlanFence f = new BankPlanFence();
		// A queued callback for older evidence: requested at e1, delivered after the bank changed.
		BankPlanFence.Request queued = f.request(key, e1);
		check("queued callback for outdated evidence is refused", f.deliver(queued, plan("t", "d"), key, bankChanged) == null);
		check("and nothing is shown for the new evidence", f.current(key, bankChanged) == null);
		// Accepted for current evidence, kept across an XP drop, dropped on a same-account bank mutation.
		BankPlanFence.Request r = f.request(key, e1);
		check("a delivery for current evidence is accepted", Boolean.TRUE.equals(f.deliver(r, plan("t", "d"), key, e1)));
		check("an XP drop keeps the plan", !f.invalidate(xpOnly) && f.current(key, xpOnly) != null);
		check("a same-account bank mutation retires the plan", f.invalidate(bankChanged) && f.current(key, bankChanged) == null);
		// BANK -> CUSTOM -> mutation -> save: the save reads current(), which is empty once the evidence changed.
		BankPlanFence.Request r2 = f.request(key, e1);
		f.deliver(r2, plan("t", "d"), key, e1);
		String sameBossStyleInCustom = key;
		check("Custom sees the plan while the evidence holds", f.current(sameBossStyleInCustom, e1) != null);
		check("BANK->CUSTOM->mutation->save: nothing outdated to save", f.current(sameBossStyleInCustom, carriedChanged) == null);
		check("another boss or style never sees it", f.current("zulrah|magic", e1) == null);
		// Refresh decision compares everything shown, not only the headline and cells.
		BankPlanFence g = new BankPlanFence();
		g.deliver(g.request(key, e1), plan("trust one", "d"), key, e1);
		check("same plan again: no refresh", Boolean.FALSE.equals(g.deliver(g.request(key, e1), plan("trust one", "d"), key, e1)));
		check("trust wording changed: refresh", Boolean.TRUE.equals(g.deliver(g.request(key, e1), plan("trust two", "d"), key, e1)));
		check("pre-pot detail changed: refresh", Boolean.TRUE.equals(g.deliver(g.request(key, e1), plan("trust two", "other"), key, e1)));
	}

	private static final String ACCOUNT = "live-aaaaaaaaaaaa";
	private static final String OTHER_ACCOUNT = "live-bbbbbbbbbbbb";
	private static final String SELECTION = "vorkath|ranged|BALANCED|0";

	private static BankPreparation preparation(int item, String label) {
		List<Cell> gear = new ArrayList<>(java.util.Collections.nCopies(11, new Cell(Cell.Kind.EMPTY, 0, 0, 0, "", "")));
		gear.set(0, new Cell(Cell.Kind.OWNED, item, 1, item, "Owned item", ""));
		return BankPreparation.of(ACCOUNT, live(ACCOUNT, Map.of(), Map.of(), 70, 0).scope().epoch(), true, label, gear,
			java.util.Collections.nCopies(28, new Cell(Cell.Kind.EMPTY, 0, 0, 0, "", "")), null);
	}

	private static PlanInput input(long request, String account, int binding) {
		return new PlanInput(live(account, Map.of(), Map.of(), 70, 0).scope(), binding, request, SELECTION, List.of("evidence"), T, true);
	}

	private static void requestGenerations() {
		BankPlanFence fence = new BankPlanFence();
		BankPlanFence.Request first = fence.request(SELECTION, "stock A");
		BankPlanFence.Request other = fence.request("zulrah|magic|BALANCED|0", "stock B");
		BankPlanFence.Request latest = fence.request(SELECTION, "stock A");
		check("A to B to A gives distinct increasing tokens", first.id < other.id && other.id < latest.id);
		check("identical-key old A callback is rejected", fence.deliver(first, plan("old", ""), SELECTION, "stock A") == null);
		check("out-of-order B callback is rejected", fence.deliver(other, plan("old", ""), other.planKey, "stock B") == null);
		check("fresh A callback is accepted", Boolean.TRUE.equals(fence.deliver(latest, plan("new", ""), SELECTION, "stock A")));
		check("duplicate callback is rejected", fence.deliver(latest, plan("duplicate", ""), SELECTION, "stock A") == null);
		BankPlanFence.Request cancelled = fence.request(SELECTION, "stock A");
		fence.retireRequest();
		check("retirement rejects an outstanding same-key answer", fence.deliver(cancelled, plan("retired", ""), SELECTION, "stock A") == null);
		BankPlanFence.Request beforeRebind = fence.request(SELECTION, "stock A");
		fence.clear();
		check("binding retirement clears cached and in-flight authority", fence.current(SELECTION, "stock A") == null
			&& fence.deliver(beforeRebind, plan("old binding", ""), SELECTION, "stock A") == null);
	}

	private static void retentionPublications() {
		BankPreparation.Live board = new BankPreparation.Live();
		BankPreparation ready = preparation(9185, "Vorkath");
		ContainerObservation captured = live(ACCOUNT, Map.of(9185, 1L), Map.of(), 70, 0).container(Container.BANK);
		check("legacy in-session bank capture remains accepted for planning", captured.state() == ContainerState.HISTORICAL
			&& OutfitPanel.acceptedPlanningBank(captured));
		ContainerObservation restored = new ContainerObservation(Container.BANK, ContainerState.HISTORICAL, T,
			com.feralenterprises.raccoon.playtest.r02.host.AccountStore.SAVED_SOURCE, captured.items());
		check("restored and unavailable stock are not accepted as an in-session capture",
			!OutfitPanel.acceptedPlanningBank(restored) && !OutfitPanel.acceptedPlanningBank(ContainerObservation.unavailable(Container.BANK)));
		check("accepted owned slots are READY", OutfitPanel.preparationState(true, true, ready) == State.READY);
		check("eligible unfinished plan is PENDING", OutfitPanel.preparationState(true, false, null) == State.PENDING);
		check("missing or stale evidence is VERIFYING even with an earlier plan", OutfitPanel.preparationState(false, true, ready) == State.VERIFYING);
		check("qualified result with no equipment is RETRACTED", OutfitPanel.preparationState(true, true, null) == State.RETRACTED);

		board.bestInBank(State.PENDING, input(1, ACCOUNT, 1), null);
		BankPreparation.Publication pending = board.publication(ACCOUNT);
		check("pending is payload-free and legacy consumers see no offer", pending.state == State.PENDING && pending.preparation == null
			&& board.current(ACCOUNT) == null && board.publication(OTHER_ACCOUNT) == null);
		board.bestInBank(State.VERIFYING, input(2, ACCOUNT, 1), null);
		check("verifying is payload-free with original evidence time", board.publication(ACCOUNT).state == State.VERIFYING
			&& board.publication(ACCOUNT).input.observedAt.equals(T) && board.current(ACCOUNT) == null);
		board.bestInBank(State.READY, input(3, ACCOUNT, 1), ready);
		BankPreparation.Publication before = board.publication(ACCOUNT);
		long legacyVersion = board.current(ACCOUNT).version;
		check("ready legacy projection exposes only its signed-in account", board.current(ACCOUNT).preparation == ready
			&& board.current(OTHER_ACCOUNT) == null);
		board.bestInBank(State.READY, input(3, ACCOUNT, 1), ready);
		check("identical publication is deduplicated", board.publication(ACCOUNT) == before);
		board.bestInBank(State.READY, input(4, ACCOUNT, 1), ready);
		check("new request metadata advances publication but not legacy layout version",
			board.publication(ACCOUNT).revision > before.revision && board.current(ACCOUNT).version == legacyVersion);
		board.retract();
		check("true retraction has no old authority or payload", board.publication(ACCOUNT).state == State.RETRACTED
			&& board.current(ACCOUNT) == null);
		board.bestInBank(State.READY, input(5, ACCOUNT, 1), ready);
		check("a retract and reoffer between reads retires the first view", board.publication(ACCOUNT).authorizationEpoch > before.authorizationEpoch);
		long epoch = board.publication(ACCOUNT).authorizationEpoch;
		board.bestInBank(State.PENDING, input(6, OTHER_ACCOUNT, 1), null);
		board.bestInBank(State.READY, input(7, ACCOUNT, 1), ready);
		check("account A to B to A never restores the previous authorization", board.publication(ACCOUNT).authorizationEpoch > epoch);
		epoch = board.publication(ACCOUNT).authorizationEpoch;
		board.bestInBank(State.READY, input(8, ACCOUNT, 2), ready);
		check("same-account rebind retires the previous authorization", board.publication(ACCOUNT).authorizationEpoch > epoch);
		board.savedSetup(ready);
		check("saved setup keeps ready legacy semantics but has its own source", board.current(ACCOUNT).preparation == ready
			&& board.publication(ACCOUNT).source == BankPreparation.Source.SAVED_SETUP);
	}

	private static void retentionDecisions() {
		BankPreparation.Live board = new BankPreparation.Live();
		BankPreparation original = preparation(9185, "First layout");
		board.bestInBank(State.READY, input(1, ACCOUNT, 1), original);
		BankPreparation.Publication open = board.publication(ACCOUNT);
		Episode active = new Episode(open.authorizationEpoch, 0, open.revision);
		board.bestInBank(State.READY, input(2, ACCOUNT, 1), preparation(9185, "New label"));
		check("same slots adopt metadata without a redraw",
			active.evaluate(1, board.publication(ACCOUNT), true, true, original.outfit()).decision == Decision.MAINTAIN);
		board.bestInBank(State.READY, input(3, ACCOUNT, 1), preparation(12926, "New slots"));
		check("new verified slots replace in place",
			active.evaluate(1, board.publication(ACCOUNT), true, true, original.outfit()).decision == Decision.REPLACE);
		check("even READY holds when native bank qualification is missing",
			active.evaluate(1, board.publication(ACCOUNT), true, false, original.outfit()).decision == Decision.HOLD_UNVERIFIED);
		check("loss of owned opening wins over ready", active.evaluate(1, board.publication(ACCOUNT), false, true, original.outfit()).decision == Decision.CLOSE);
		board.bestInBank(State.PENDING, input(4, ACCOUNT, 1), null);
		check("eligible pending plan holds", active.evaluate(1, board.publication(ACCOUNT), true, true, original.outfit()).decision == Decision.HOLD_PENDING);
		board.retract();
		Episode retired = active.evaluate(1, board.publication(ACCOUNT), true, true, original.outfit()).next;
		board.bestInBank(State.READY, input(5, ACCOUNT, 1), original);
		check("retraction closes even when the same slots come back between reads",
			active.evaluate(2, board.publication(ACCOUNT), true, true, original.outfit()).decision == Decision.CLOSE);
		check("late readiness cannot reopen a closed view", retired.evaluate(2, board.publication(ACCOUNT), true, true, original.outfit()).decision == Decision.CLOSE);
		board.savedSetup(original);
		check("explicit mode switch closes owned Best in Bank retention",
			active.evaluate(2, board.publication(ACCOUNT), true, true, original.outfit()).decision == Decision.CLOSE);
	}

	private static void retentionTimeouts() {
		BankPreparation.Live board = new BankPreparation.Live();
		BankPreparation original = preparation(9185, "Installed");
		board.bestInBank(State.READY, input(1, ACCOUNT, 1), original);
		BankPreparation.Publication open = board.publication(ACCOUNT);
		Episode initial = new Episode(open.authorizationEpoch, 0, open.revision);
		Episode active = initial;
		for (int tick = 1; tick <= 59; tick++) {
			long request = tick + 1;
			boolean verifying = tick % 6 == 0;
			board.bestInBank(verifying ? State.VERIFYING : State.PENDING, input(request, ACCOUNT, 1), null);
			BankTagRetention.Step step = active.evaluate(tick, board.publication(ACCOUNT), true, !verifying, original.outfit());
			Decision expected = tick == 59 ? Decision.CLOSE : verifying ? Decision.HOLD_UNVERIFIED : Decision.HOLD_PENDING;
			check("distinct tick " + tick + " counts once across alternating states and new requests", step.decision == expected);
			active = step.next;
			for (int redraw = 0; redraw < 3; redraw++)
				active = active.evaluate(tick, board.publication(ACCOUNT), true, !verifying, original.outfit()).next;
		}

		active = initial;
		for (int tick = 1; tick <= 9; tick++) {
			board.bestInBank(State.VERIFYING, input(70 + tick, ACCOUNT, 1), null);
			BankTagRetention.Step step = active.evaluate(tick, board.publication(ACCOUNT), true, false, original.outfit());
			check("verification remains bounded through tick " + tick, step.decision == Decision.HOLD_UNVERIFIED);
			active = step.next;
		}
		check("duplicate READY does not reset the verification budget", active.evaluate(9, open, true, true, original.outfit())
			.adopted().evaluate(10, board.publication(ACCOUNT), true, false, original.outfit()).decision == Decision.CLOSE);
		board.bestInBank(State.READY, input(80, ACCOUNT, 1), original);
		Episode adopted = active.evaluate(9, board.publication(ACCOUNT), true, true, original.outfit()).adopted();
		check("unqualified READY cannot reset the budget",
			active.evaluate(10, board.publication(ACCOUNT), true, false, original.outfit()).adopted()
				.evaluate(10, board.publication(ACCOUNT), true, false, original.outfit()).decision == Decision.CLOSE);
		board.bestInBank(State.VERIFYING, input(81, ACCOUNT, 1), null);
		check("qualified latest READY adoption resets both budgets",
			adopted.evaluate(10, board.publication(ACCOUNT), true, false, original.outfit()).decision == Decision.HOLD_UNVERIFIED);
	}

	private static void check(String name, boolean ok) {
		if (!ok) throw new AssertionError(name);
		checks++;
	}
}
