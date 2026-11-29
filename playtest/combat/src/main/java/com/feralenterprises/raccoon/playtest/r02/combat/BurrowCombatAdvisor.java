package com.feralenterprises.raccoon.playtest.r02.combat;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountSkills;
import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem;
import com.feralenterprises.raccoon.playtest.r02.fixture.SkillObservation;
import com.feralenterprises.raccoon.playtest.r02.host.AccountStore;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor;
import gg.feral.burrow.core.AccountContext;
import gg.feral.burrow.core.BankEvidence;
import gg.feral.burrow.core.BestBankPlanner;
import gg.feral.burrow.core.BestBankPreloader;
import gg.feral.burrow.core.BossRegistry;
import gg.feral.burrow.core.ItemFacts;
import gg.feral.burrow.core.TieredOutfitterCatalog;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;

/**
 * PLAY: Best in Bank for R02's Outfitter, computed by Burrow's own engine (Feral Gear Lab through
 * {@link BestBankPlanner}, prepared on {@link BestBankPreloader}'s single low-priority worker; never the EDT, never a
 * RuneLite API). The evidence is the snapshot's own: the gated bank (a live stable read, or the account record's saved
 * bank as Burrow's read-only HISTORICAL_ARCHIVE), worn items and inventory (unknown when not observed), verified real
 * levels and RuneLite item names. Quests are not observed in this build, so quest requirements stay unknown (VERIFY),
 * never met. Wilderness bosses follow Burrow's policy: Best in Bank off, guide only. A result is delivered only while it
 * still describes the same account and evidence.
 */
public final class BurrowCombatAdvisor implements CombatAdvisor {
	private final BiConsumer<String, String> record;
	private final BestBankPreloader preloader = new BestBankPreloader(BestBankPreloader.knownProfiles());
	private final ItemFacts facts = ItemFacts.catalogDerived();
	private String evidenceAccount;
	private Object evidenceKey;
	private long evidenceGeneration = -1;

	public BurrowCombatAdvisor(BiConsumer<String, String> record) {
		this.record = Objects.requireNonNull(record);
		preloader.pauseForOutfitter(true); // compute on demand only: no background sweep over every boss
	}

	@Override
	public boolean supports(String encounter, String style) { return method(encounter, style) != null; }

	@Override
	public void bestInBank(FixtureSnapshot s, String encounter, String style, Consumer<Plan> ready) {
		if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("EDT only");
		String method = method(encounter, style);
		if (method == null || s == null || !s.scope().live()) return;
		if (!BossRegistry.bestBankAllowed(encounter)) {
			ready.accept(convert(BestBankPlanner.wildernessBlocked(encounter, method, Tier.RECOMMENDED), Collections.emptyMap()));
			return;
		}
		long generation = observe(s);
		String account = s.scope().account();
		Map<Integer, String> names = names(s);
		if (generation < 0) {
			ready.accept(convert(BestBankPlanner.unknown(encounter, method, Tier.RECOMMENDED), names));
			return;
		}
		preloader.request(new BestBankPreloader.Key(encounter, method, Tier.RECOMMENDED), prepared -> {
			Plan plan = prepared.plan() == null ? null : convert(prepared.plan(), names);
			if (plan == null) return;
			SwingUtilities.invokeLater(() -> {
				// Fenced: the same account and the same evidence generation the request was made for.
				if (account.equals(evidenceAccount) && preloader.generation() == prepared.generation()) ready.accept(plan);
			});
		});
	}

	/** Burrow's method for this encounter whose profile style matches R02's style (melee, ranged, magic), or null. */
	static String method(String encounter, String style) {
		if (encounter == null || style == null) return null;
		for (String m : TieredOutfitterCatalog.methods(encounter)) {
			if (TieredOutfitterCatalog.find(encounter, m, Tier.RECOMMENDED) == null) continue;
			if (TieredOutfitterCatalog.style(encounter, m).toLowerCase(Locale.ROOT).contains(style.toLowerCase(Locale.ROOT))) return m;
		}
		return null;
	}

	/** Feeds the snapshot's evidence to the preloader when it changed; the evidence generation, or -1 when unknown. */
	private long observe(FixtureSnapshot s) {
		ContainerObservation bank = s.container(Container.BANK);
		if (bank.state() != ContainerState.HISTORICAL && bank.state() != ContainerState.CURRENT) {
			if (evidenceKey != null) { preloader.clear(); evidenceKey = null; evidenceAccount = null; }
			return -1;
		}
		ContainerObservation inv = s.container(Container.INVENTORY), worn = s.container(Container.EQUIPMENT);
		boolean carried = inv.state() == ContainerState.CURRENT && worn.state() == ContainerState.CURRENT;
		Map<String, Integer> levels = levels(s);
		List<Object> key = java.util.Arrays.asList(s.scope().account(), bank.items(), bank.observedAt(), bank.source(),
			carried ? inv.items() : null, carried ? worn.items() : null, levels);
		if (key.equals(evidenceKey)) return evidenceGeneration;
		boolean saved = AccountStore.SAVED_SOURCE.equals(bank.source());
		BankEvidence evidence = new BankEvidence(ints(bank.items()), carried ? ints(inv.items()) : Collections.emptyMap(),
			carried ? ints(worn.items()) : Collections.emptyMap(),
			saved ? BankEvidence.Population.HISTORICAL_ARCHIVE : BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT,
			bank.observedAt().toEpochMilli(), false, false, carried ? System.currentTimeMillis() : 0L, carried);
		AccountContext context = new AccountContext(levels, Collections.emptyMap());
		if (!s.scope().account().equals(evidenceAccount)) preloader.clear();
		evidenceGeneration = preloader.observe(evidence, context, facts, names(s));
		evidenceKey = key;
		evidenceAccount = s.scope().account();
		record.accept("combat", "Best in Bank evidence: " + bank.items().size() + " bank types (" + (saved ? "saved" : "this session") + ")"
			+ (carried ? ", carried observed" : ", carried unknown") + ", " + levels.size() + " verified levels");
		return evidenceGeneration;
	}

	/** Verified real levels only, by Burrow's skill names ("Attack", ...). */
	static Map<String, Integer> levels(FixtureSnapshot s) {
		Map<String, Integer> out = new LinkedHashMap<>();
		for (String k : AccountSkills.ALL) {
			SkillObservation o = s.skill(k);
			if (o == null || o.level().status() != EvidenceStatus.VERIFIED) continue;
			Integer v = o.level().value();
			if (v != null && v >= 1 && v <= 99) out.put(k.substring(0, 1).toUpperCase(Locale.ROOT) + k.substring(1), v);
		}
		return out;
	}

	private static Map<Integer, String> names(FixtureSnapshot s) {
		Map<Integer, String> out = new LinkedHashMap<>();
		for (Container c : new Container[] {Container.BANK, Container.INVENTORY, Container.EQUIPMENT})
			for (Integer id : s.container(c).items().keySet()) {
				ObservedItem o = s.observedItem(id);
				if (o != null && o.name() != null) out.put(id, o.name());
			}
		return out;
	}

	private static Map<Integer, Integer> ints(Map<Integer, Long> m) {
		Map<Integer, Integer> out = new LinkedHashMap<>();
		m.forEach((k, v) -> out.put(k, (int) Math.min(Integer.MAX_VALUE, v)));
		return out;
	}

	/** Burrow's plan as R02 cells. Only verified-owned items are OWNED; an unowned planned item is never shown as owned. */
	static Plan convert(BestBankPlanner.Plan p, Map<Integer, String> names) {
		Plan.Validity v = Plan.Validity.valueOf(p.validity().name());
		boolean show = v == Plan.Validity.VERIFIED || v == Plan.Validity.PROVISIONAL;
		List<Cell> gear = new ArrayList<>(11), inv = new ArrayList<>(28);
		for (BestBankPlanner.GearCell c : p.gear()) gear.add(gearCell(c, show, names));
		for (BestBankPlanner.SupplyCell c : p.inventory()) inv.add(supplyCell(c, show, names));
		return new Plan(v, p.headline(), p.trust(), p.method(), gear, inv, p.blockers(), p.checks(), p.shortages());
	}

	private static Cell gearCell(BestBankPlanner.GearCell c, boolean show, Map<Integer, String> names) {
		Item planned = c.planned(), shown = c.shown();
		int plannedId = planned == null ? 0 : planned.id();
		switch (c.status()) {
			case EMPTY: return new Cell(Cell.Kind.EMPTY, 0, 0, plannedId, "", c.note());
			case OWNED: case OWNED_VARIANT: case OWNED_SUBSTITUTE: case LOW_STOCK: case PARTIAL_STACK:
				if (show && shown != null && shown.id() > 0) return new Cell(Cell.Kind.OWNED, shown.id(), Math.max(1, shown.amount()), plannedId, name(shown, names), c.note());
				return new Cell(Cell.Kind.UNKNOWN, 0, 0, plannedId, planned == null ? "" : name(planned, names), c.note());
			case NOT_OBSERVED: case REQUIREMENT_UNKNOWN:
				return new Cell(Cell.Kind.UNKNOWN, 0, 0, plannedId, planned == null ? "" : name(planned, names), c.note());
			default: // LEVEL_UNMET, QUEST_UNMET, OPTIONAL_MISSING: planned but not usable or not owned
				return new Cell(Cell.Kind.NOT_OWNED, 0, 0, plannedId, planned == null ? "" : name(planned, names), c.note());
		}
	}

	private static Cell supplyCell(BestBankPlanner.SupplyCell c, boolean show, Map<Integer, String> names) {
		Item planned = c.planned(), shown = c.shown();
		int plannedId = planned == null ? 0 : planned.id();
		switch (c.status()) {
			case EMPTY: return new Cell(Cell.Kind.EMPTY, 0, 0, plannedId, "", c.note());
			case STOCKED: case LOWER_DOSE: case SWITCH_OWNED:
				if (show && shown != null && shown.id() > 0) return new Cell(Cell.Kind.OWNED, shown.id(), Math.max(1, shown.amount()), plannedId, name(shown, names), c.note());
				return new Cell(Cell.Kind.UNKNOWN, 0, 0, plannedId, planned == null ? "" : name(planned, names), c.note());
			case SHORT: case SWITCH_REQUIREMENT_UNMET:
				return new Cell(Cell.Kind.NOT_OWNED, 0, 0, plannedId, planned == null ? "" : name(planned, names), c.note());
			default:
				return new Cell(Cell.Kind.UNKNOWN, 0, 0, plannedId, planned == null ? "" : name(planned, names), c.note());
		}
	}

	private static String name(Item i, Map<Integer, String> names) {
		String n = names.get(i.id());
		return n != null ? n : i.name() == null ? "" : i.name();
	}
}
