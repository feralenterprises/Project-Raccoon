package com.feralenterprises.raccoon.playtest.r02.panel.xpstash;

import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.SkillObservation;
import com.feralenterprises.raccoon.playtest.r02.panel.xpstash.XpData.Recipe;
import com.feralenterprises.raccoon.playtest.r02.panel.xpstash.XpData.Secondary;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.LongUnaryOperator;

/**
 * Port of the frozen R02 XP Stash engine ({@code C/reference-xp.js}, a projection of Burrow's Banked Experience):
 * input groups, level-gated method choice, linked-output cascade in topological order, optional secondary limits and
 * Prayer/Sailing/outfit modifiers. Account evidence comes only from the scope's shared snapshot: exact XP is used only
 * when observed (a verified level never invents exact XP); resource quantities only from observed containers.
 */
public final class XpEngine {
	/** Page-local options (frozen {@code defaults()}); reset with the page on a scope change. */
	public static final class Options {
		public String skill = "Fletching", search = "";
		public boolean cascade = true, respect = true, limit = false, secondaries = false, catalog = false;
		public final Map<String, Boolean> sources = new LinkedHashMap<>();
		public int boost = 0;
		public final Map<String, String> choices = new HashMap<>(), modifiers = new HashMap<>();
		public final Set<String> ignored = new HashSet<>();
		public final Map<String, Set<Integer>> pieces = new HashMap<>();

		public Options() {
			sources.put("bank", true);
			sources.put("vault", true);
			sources.put("inventory", false);
			sources.put("bag", false);
			// PAR-11: Burrow's Banked Experience reads potion storage by default (grabFromPotionStorage).
			sources.put("potions", true);
		}
	}

	/** A secondary requirement line. */
	public static final class Need {
		final String label;
		final long wanted;
		final Long available;

		public String label() { return label; }
		public long wanted() { return wanted; }
		/** Left for this method after earlier methods took their share; null when no source was observed. */
		public Long available() { return available; }

		Need(String label, long wanted, Long available) {
			this.label = label;
			this.wanted = wanted;
			this.available = available;
		}
	}

	/** One input group's computed state. */
	public static final class Entry {
		final String key;
		final Recipe items;
		final List<Recipe> all, eligible;
		final Recipe chosen;
		final long original;
		final boolean ignored;
		long piped, runs;
		/** PAR-11: primary stock still free when this method's turn came (original minus what earlier methods used). */
		long stock = -1;
		double xp;
		final List<Need> needs = new ArrayList<>();

		public String key() { return key; }
		/** The selected method's catalogue key, or null when no method is eligible. */
		public String method() { return chosen == null ? null : chosen.key; }
		public long runs() { return runs; }
		public double xp() { return xp; }
		public long stock() { return original; }
		public long free() { return stock; }
		public List<Need> needs() { return java.util.Collections.unmodifiableList(needs); }

		Entry(String key, List<Recipe> all, List<Recipe> eligible, Recipe chosen, long original, boolean ignored) {
			this.key = key;
			this.items = all.get(0);
			this.all = all;
			this.eligible = eligible;
			this.chosen = chosen;
			this.original = original;
			this.ignored = ignored;
		}
	}

	/** A calculation result. */
	public static final class Result {
		final List<Entry> entries;
		final boolean known, complete, cyclic, bankCurrent;
		/** PAR-11: level gates were requested but no verified level was observed, so they could not be applied. */
		boolean levelUnknown;
		/** PAR-11: every item's stock after all selected methods took their share (observed plus generated, never negative). */
		Map<Integer, Long> leftover = Map.of();
		final Long currentXp;
		final Integer currentLevel;
		final Double total, projectedXp;

		Result(List<Entry> entries, boolean known, boolean complete, boolean cyclic, boolean bankCurrent, Long currentXp, Integer currentLevel,
			Double total, Double projectedXp) {
			this.entries = entries;
			this.known = known;
			this.complete = complete;
			this.cyclic = cyclic;
			this.bankCurrent = bankCurrent;
			this.currentXp = currentXp;
			this.currentLevel = currentLevel;
			this.total = total;
			this.projectedXp = projectedXp;
		}

		public Integer projectedLevel() { return projectedXp == null ? null : level(projectedXp); }
		public List<Entry> entries() { return java.util.Collections.unmodifiableList(entries); }
		public Double total() { return total; }
		public Double projectedXp() { return projectedXp; }
		public Long currentXp() { return currentXp; }
		public Integer currentLevel() { return currentLevel; }
		/** Every selected source was observed (relevant sources only). */
		public boolean complete() { return complete; }
		public boolean known() { return known; }
		public boolean levelUnknown() { return levelUnknown; }
		public Map<Integer, Long> leftover() { return leftover; }
	}

	private final XpData data;

	public XpEngine(XpData data) { this.data = data; }

	// ------------------------------------------------------------------ level table

	/** Frozen {@code threshold}: XP for a level. */
	static long threshold(int l) {
		long sum = 0;
		for (int i = 1; i <= l - 1; i++) sum += (long) Math.floor(i + 300 * Math.pow(2, i / 7.0));
		return (long) Math.floor(sum / 4.0);
	}

	static int level(double xp) {
		int i = 1;
		while (i < 99 && threshold(i + 1) <= xp) i++;
		return i;
	}

	// ------------------------------------------------------------------ evidence

	/** Observed items of a source, or null when unavailable (bank: current or last complete capture). */
	static Map<Integer, Long> source(FixtureSnapshot s, String key) {
		if (!s.scope().signedIn()) return null;
		Container c = container(key);
		ContainerObservation o = s.container(c);
		if (o == null) return null;
		if (o.state() == ContainerState.CURRENT || o.state() == ContainerState.HISTORICAL) return o.items();
		// Frozen read.bank.snapshot: an incomplete bank keeps only the earlier complete capture it retains (saved).
		if (c == Container.BANK && o.state() == ContainerState.INCOMPLETE && o.retained() != null) return o.retained().items();
		return null; // incomplete (nothing retained) or unavailable: no quantities may be claimed
	}

	static Container container(String key) {
		switch (key) {
			case "bank": return Container.BANK;
			case "vault": return Container.SEED_VAULT;
			case "inventory": return Container.INVENTORY;
			case "potions": return Container.POTION_STORAGE;
			default: return Container.LOOTING_BAG;
		}
	}

	/**
	 * PAR-11: whether a source can hold this skill's materials. The seed vault stores only Farming items and potion
	 * storage only potions and vials (Herblore), so an unobserved vault never makes a Firemaking estimate partial.
	 */
	static boolean relevant(String key, String skill) {
		if (key.equals("vault")) return skill.equals("Farming");
		if (key.equals("potions")) return skill.equals("Herblore");
		return true;
	}

	static boolean bankCurrent(FixtureSnapshot s) {
		ContainerObservation o = s.scope().signedIn() ? s.container(Container.BANK) : null;
		return o != null && o.state() == ContainerState.CURRENT;
	}

	static String sourceStatus(FixtureSnapshot s, String key) {
		if (source(s, key) == null) return "unavailable";
		return key.equals("bank") && !bankCurrent(s) ? "saved" : "observed";
	}

	// ------------------------------------------------------------------ modifiers

	double gain(Recipe r, Options o) {
		String mode = o.modifiers.get(r.skill);
		Set<Integer> pieces = o.pieces.getOrDefault(r.skill, new HashSet<>());
		double outfit = 0;
		if (pieces.size() == 4) outfit = data.outfitXp[4];
		else for (int p : pieces) outfit += data.outfitXp[p];
		double value = r.xp, consumption = 1;
		if ((r.skill.equals("Farming") || r.skill.equals("Construction") || r.skill.equals("Firemaking")) && !data.constructionBones.contains(r.key))
			value *= 1 + outfit;
		if (r.skill.equals("Sailing") && "lure".equals(mode) && data.salvage.contains(r.key)) value *= 1.025;
		if (r.skill.equals("Prayer")) {
			boolean bone = data.bones.contains(r.key), ash = data.ashes.contains(r.key);
			if (bone) {
				if ("sinister".equals(mode)) value *= 3;
				if ("gilded".equals(mode) || "wild".equals(mode)) value *= 3.5;
				if ("ecto".equals(mode) && !r.key.equals("STRYKEWYRM_BONES_BURY")) value *= 4;
				if ("wild".equals(mode)) consumption *= 0.5;
			}
			if (ash && "demonic".equals(mode)) value *= 3;
			if (!data.zealotsExcluded.contains(r.key)) consumption *= 1 - data.zealotsSave * pieces.size();
		}
		return Math.round(value / consumption * 100) / 100.0;
	}

	// ------------------------------------------------------------------ secondaries

	private static final class Spec {
		final int[] ids, weights;
		final LongUnaryOperator need;
		final String label;

		Spec(int[] ids, int[] weights, LongUnaryOperator need, String label) {
			this.ids = ids;
			this.weights = weights;
			this.need = need;
			this.label = label;
		}

		int weight(int i) { return weights == null ? 1 : weights[i]; }
	}

	private List<Spec> specs(Recipe r) {
		List<Spec> out = new ArrayList<>();
		if ("degrime".equals(r.specialType)) {
			out.add(new Spec(r.specialIds, null, n -> (long) Math.ceil(n / 27.0) * 2, data.displayId(r.specialIds[0])));
			return out;
		}
		if ("dose".equals(r.specialType)) {
			int[] w = new int[r.specialIds.length];
			for (int i = 0; i < w.length; i++) w[i] = i + 1;
			out.add(new Spec(r.specialIds, w, n -> n, data.displayId(r.specialIds[0]) + " doses"));
			return out;
		}
		if ("crush".equals(r.specialType)) {
			out.add(new Spec(r.specialIds, null, n -> n, data.displayId(r.specialIds[r.specialIds.length - 1])));
			return out;
		}
		for (Secondary s : r.secondaries) out.add(new Spec(new int[] {s.id}, null, n -> (long) Math.ceil(n * s.qty - 1e-9), data.displayId(s.id)));
		return out;
	}

	// ------------------------------------------------------------------ calculation

	/**
	 * PAR-11: the one banked-XP calculation for every consumer (Spoons' Stored Supplies now; Pathfinder and Bandit later).
	 * Reads only the Central Intelligence snapshot and the approved catalogue; returns typed values, never text.
	 */
	public Result calculate(FixtureSnapshot s, Options o) {
		SkillObservation skill = s.scope().signedIn() ? s.skill(o.skill.toLowerCase(Locale.ROOT)) : SkillObservation.unobserved();
		Long currentXp = skill.exactXp().hasValue() ? skill.exactXp().value() : null;
		EvidenceStatus ls = skill.level().status();
		Integer currentLevel = ls == EvidenceStatus.VERIFIED || ls == EvidenceStatus.VERIFIED_ZERO ? skill.level().value()
			: currentXp == null ? null : level(currentXp);

		List<Map<Integer, Long>> available = new ArrayList<>();
		Map<String, Map<Integer, Long>> read = new LinkedHashMap<>();
		for (Map.Entry<String, Boolean> e : o.sources.entrySet()) {
			if (!e.getValue() || !relevant(e.getKey(), o.skill)) continue;
			Map<Integer, Long> items = source(s, e.getKey());
			available.add(items);
			read.put(e.getKey(), items);
		}
		boolean known = available.stream().anyMatch(x -> x != null);
		boolean complete = !available.isEmpty() && available.stream().allMatch(x -> x != null);
		Map<Integer, Long> balances = new HashMap<>();
		// PAR-11: one balance per item. A bank captured earlier than the inventory read is merged by maximum per item
		// (Burrow BankEvidence.combined()): a withdrawal after the capture never proves a second copy.
		boolean bankSaved = read.get("bank") != null && !bankCurrent(s);
		for (Map.Entry<String, Map<Integer, Long>> src : read.entrySet()) {
			if (src.getValue() == null || src.getKey().equals("inventory") && bankSaved) continue;
			for (Map.Entry<Integer, Long> i : src.getValue().entrySet()) balances.merge(i.getKey(), i.getValue(), Long::sum);
		}
		if (bankSaved && read.get("inventory") != null) {
			Map<Integer, Long> bank = read.get("bank");
			for (Map.Entry<Integer, Long> i : read.get("inventory").entrySet()) {
				long banked = bank.getOrDefault(i.getKey(), 0L);
				balances.merge(i.getKey(), Math.max(0, i.getValue() - banked), Long::sum);
			}
		}
		// PAR-11: a single material ledger shared by primaries, secondaries and generated outputs. Methods take stock in
		// the existing processing order (outputs first, then catalogue order); nothing is counted by two methods.
		Map<Integer, Long> ledger = new HashMap<>(balances);

		List<Entry> entries = new ArrayList<>();
		for (Map.Entry<String, List<Recipe>> g : data.groupsFor(o.skill)) {
			List<Recipe> all = g.getValue();
			Recipe items = all.get(0);
			boolean levelKnown = o.respect && currentLevel != null;
			List<Recipe> eligible = new ArrayList<>();
			for (Recipe r : all) if (!levelKnown || r.level <= currentLevel + o.boost) eligible.add(r);
			String choice = o.choices.get(g.getKey());
			Recipe chosen = eligible.stream().filter(r -> r.key.equals(choice)).findFirst().orElse(eligible.isEmpty() ? null : eligible.get(0));
			long original = 0;
			for (int i = 0; i < items.ids.length; i++) original += balances.getOrDefault(items.ids[i], 0L) * (items.byDose ? i + 1 : 1);
			entries.add(new Entry(g.getKey(), all, eligible, chosen, original, o.ignored.contains(g.getKey())));
		}

		Map<Integer, Entry> selected = new HashMap<>();
		for (Entry e : entries) if (!e.ignored && e.chosen != null) for (int id : e.items.ids) selected.put(id, e);
		// PAR-11: an output that no selected method takes as its primary may still be another method's secondary.
		Map<Entry, List<Entry>> feeds = new IdentityHashMap<>();
		Map<Entry, Entry> targets = new IdentityHashMap<>();
		Map<Entry, Integer> indegree = new IdentityHashMap<>();
		for (Entry e : entries) indegree.put(e, 0);
		if (o.cascade) for (Entry e : entries) {
			Entry target = e.chosen == null || e.chosen.outputId == null ? null : selected.get(e.chosen.outputId);
			if (!e.ignored && target != null && target != e) {
				targets.put(e, target);
				indegree.put(target, indegree.get(target) + 1);
			} else if (!e.ignored && target == null && e.chosen != null && e.chosen.outputId != null) {
				for (Entry c : entries) {
					if (c == e || c.ignored || c.chosen == null || !usesSecondary(c.chosen, e.chosen.outputId)) continue;
					feeds.computeIfAbsent(e, k -> new ArrayList<>()).add(c);
					indegree.put(c, indegree.get(c) + 1);
				}
			}
		}
		List<Entry> ready = new ArrayList<>();
		for (Entry e : entries) if (indegree.get(e) == 0) ready.add(e);
		Set<Entry> done = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
		for (int i = 0; i < ready.size(); i++) {
			Entry e = ready.get(i);
			process(e, true, o, complete, known, ledger, targets, done);
			List<Entry> next = new ArrayList<>(feeds.getOrDefault(e, List.of()));
			Entry t = targets.get(e);
			if (t != null) next.add(t);
			for (Entry n : next) {
				indegree.put(n, indegree.get(n) - 1);
				if (indegree.get(n) == 0) ready.add(n);
			}
		}
		for (Entry e : entries) if (!done.contains(e)) process(e, false, o, complete, known, ledger, targets, done);
		boolean cyclic = ready.size() != entries.size();
		Double total = known ? entries.stream().mapToDouble(e -> e.xp).sum() : null;
		Double projected = total != null && currentXp != null ? Math.min(200_000_000d, currentXp + total) : null;
		Result result = new Result(entries, known, complete, cyclic, bankCurrent(s), currentXp, currentLevel, total, projected);
		result.levelUnknown = o.respect && currentLevel == null;
		result.leftover = Map.copyOf(ledger);
		return result;
	}

	private static boolean usesSecondary(Recipe r, int id) {
		for (Secondary s : r.secondaries) if (s.id == id) return true;
		return false;
	}

	/** Primary units held for this group in the ledger now (dose groups count doses). */
	private static long primaryStock(Recipe items, Map<Integer, Long> ledger) {
		long n = 0;
		for (int i = 0; i < items.ids.length; i++) n += ledger.getOrDefault(items.ids[i], 0L) * (items.byDose ? i + 1 : 1);
		return n;
	}

	/** Removes up to {@code units} from the ledger across {@code ids} (weighted), never below zero. */
	private static void debit(int[] ids, java.util.function.IntUnaryOperator weight, long units, Map<Integer, Long> ledger) {
		for (int i = 0; i < ids.length && units > 0; i++) {
			long bal = ledger.getOrDefault(ids[i], 0L);
			int w = weight.applyAsInt(i);
			long take = Math.min(bal, (long) Math.ceil(units / (double) w));
			ledger.put(ids[i], bal - take);
			units = Math.max(0, units - take * w);
		}
	}

	/**
	 * PAR-11: one method's share of the single ledger. Primary stock is what is left when the method's turn comes, plus
	 * outputs piped from earlier methods; consumed primaries and secondaries are debited (never below zero), so a later
	 * method cannot count them again. With "limit" on and complete evidence, runs are capped by the secondaries left;
	 * with it off, runs are not capped and any shortage is shown in the needs (a hypothetical estimate, as in Burrow).
	 * An output that no selected method takes as its primary is credited to the ledger for later secondary use (cascade).
	 */
	private void process(Entry e, boolean allowOutput, Options o, boolean complete, boolean known, Map<Integer, Long> ledger,
		Map<Entry, Entry> targets, Set<Entry> done) {
		Recipe r = e.chosen;
		if (r != null && !e.ignored) {
			long stock = primaryStock(e.items, ledger);
			e.stock = stock;
			long potential = Math.max(0, (long) Math.floor(stock + e.piped));
			long runs = potential;
			List<Spec> specs = specs(r);
			for (Spec spec : specs) {
				long avail = 0;
				for (int i = 0; i < spec.ids.length; i++) avail += ledger.getOrDefault(spec.ids[i], 0L) * spec.weight(i);
				if (o.limit && complete && spec.need.applyAsLong(runs) > avail) {
					long lo = 0, hi = runs;
					while (lo < hi) {
						long mid = (lo + hi + 1) / 2;
						if (spec.need.applyAsLong(mid) <= avail) lo = mid;
						else hi = mid - 1;
					}
					runs = lo;
				}
				e.needs.add(new Need(spec.label, spec.need.applyAsLong(potential), known ? avail : null));
			}
			debit(e.items.ids, i -> e.items.byDose ? i + 1 : 1, Math.min(runs, stock), ledger);
			for (Spec spec : specs) debit(spec.ids, spec::weight, spec.need.applyAsLong(runs), ledger);
			e.runs = runs;
			e.xp = runs * gain(r, o);
			Entry t = targets.get(e);
			long made = (long) (runs * r.outputQty);
			if (t != null && allowOutput) t.piped += made;
			else if (t == null && o.cascade && r.outputId != null && made > 0) ledger.merge(r.outputId, made, Long::sum);
		}
		done.add(e);
	}

	/** Frozen list filter: observed (or linked) resources, or the whole catalogue; search over names. */
	List<Entry> visible(Result res, Options o) {
		String q = o.search.trim().toLowerCase(Locale.ROOT);
		List<Entry> out = new ArrayList<>();
		for (Entry e : res.entries) {
			boolean available = e.original > 0 || e.piped > 0;
			if (!o.catalog && !available) continue;
			boolean match = q.isEmpty() || data.displayId(e.items.ids[0]).toLowerCase(Locale.ROOT).contains(q)
				|| e.all.stream().anyMatch(r -> r.name.toLowerCase(Locale.ROOT).contains(q));
			if (match) out.add(e);
		}
		return out;
	}

	/** Frozen projection warning, or null. */
	static String warning(Result r, Options o) {
		if (!r.known) return "Resource observations unavailable.";
		if (!r.complete) return "Estimate covers observed sources only.";
		if (!r.bankCurrent && Boolean.TRUE.equals(o.sources.get("bank"))) return "Bank quantities are from the last complete capture.";
		return null;
	}

	/** Frozen {@code money}: up to two decimals, grouped; null is Unavailable. */
	static String money(Number n) {
		if (n == null) return "Unavailable";
		java.text.DecimalFormat f = new java.text.DecimalFormat("#,##0.##", java.text.DecimalFormatSymbols.getInstance(Locale.US));
		f.setRoundingMode(java.math.RoundingMode.HALF_UP); // matches the frozen toLocaleString (half away from zero)
		return f.format(n.doubleValue());
	}
}
