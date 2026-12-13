package com.feralenterprises.raccoon.playtest.r02.pathfinder.goals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * One fact sheet per quest, merged from every source (owner response 2026-12-06: deduplicate equivalent facts,
 * requirements, rewards and unlocks across sources; keep provenance).
 *
 * <p>Every source is first put into the same canonical shape ({@code pathfinder.reference-map/1}): a curated reference
 * map (OSRS Wiki primary, held for redistribution clearance) and the Quest Helper extract (BSD-2-Clause, bundled). Then
 * one generic merge matches equivalent entries: items by overlapping item ids (else by name), fights by enemy name,
 * experience by skill, item rewards by item id, unlocks by wording. A matched entry is kept once with both sources;
 * where values differ, the primary source's value is used and the difference is recorded under {@code conflicts}, never
 * hidden. Entries only one source states are kept and marked {@code singleSource} when that source is a cross-check.
 *
 * <p>Preparation only: items, recommendations, fights, rewards. Nothing here describes steps inside a quest.
 */
public final class FactSheets {
	public static final String SCHEMA = "pathfinder.reference-map/1";
	static final String QUEST_HELPER = "quest-helper", WIKI = "osrs-wiki";
	private static final Set<String> STOP = new HashSet<>(Arrays.asList("the", "and", "for", "with", "use", "ability", "access",
		"able", "new", "can", "now", "your", "you", "from", "into", "a", "an", "of", "to", "in", "on", "at", "be"));

	private FactSheets() { }

	// ------------------------------------------------------------------ Quest Helper extract -> canonical sheet

	/** The helper's items, recommendations, combat requirements and rewards for one quest, as a canonical sheet. */
	@SuppressWarnings("unchecked")
	static Map<String, Object> fromGraph(Knowledge.Node n, String commit) {
		Map<String, Object> sheet = new LinkedHashMap<>();
		sheet.put("schema", SCHEMA);
		sheet.put("source", QUEST_HELPER);
		sheet.put("goal", map("id", n.id, "name", n.name));
		List<Object> items = new ArrayList<>(), general = new ArrayList<>(), recs = new ArrayList<>(), recGeneral = new ArrayList<>();
		for (Object o : list(n.extras.get("items"))) flattenItems((Map<String, Object>) o, commit, items, general);
		for (Object o : list(n.extras.get("recommended"))) flattenItems((Map<String, Object>) o, commit, recs, recGeneral);
		recs.addAll(recGeneral);
		sheet.put("itemsToBring", map("items", items, "general", general));
		sheet.put("recommendations", map("items", recs));
		List<Object> gates = new ArrayList<>();
		for (Object o : list(n.extras.get("combat"))) {
			Map<String, Object> c = (Map<String, Object>) o;
			Map<String, Object> g = map("enemy", c.get("enemy"), "level", c.get("level"), "text", c.get("text"));
			if (c.get("levelMax") != null) g.put("levelMax", c.get("levelMax"));
			g.put("evidence", Collections.singletonList(qh(c.get("source"), commit)));
			gates.add(g);
		}
		if (!gates.isEmpty()) sheet.put("combatPrep", map("hardGates", gates));
		Map<String, Object> rw = (Map<String, Object>) n.extras.get("rewards");
		if (rw != null) {
			Map<String, Object> out = new LinkedHashMap<>();
			Map<String, Object> qp = (Map<String, Object>) rw.get("questPoints");
			if (qp != null) out.put("questPoints", map("value", qp.get("value"), "evidence", Collections.singletonList(qh(qp.get("source"), commit))));
			List<Object> xp = new ArrayList<>();
			for (Object o : list(rw.get("experience"))) {
				Map<String, Object> x = (Map<String, Object>) o;
				xp.add(map("skill", x.get("skill"), "xp", x.get("xp"), "evidence", Collections.singletonList(qh(x.get("source"), commit))));
			}
			out.put("experience", xp);
			List<Object> its = new ArrayList<>();
			for (Object o : list(rw.get("items"))) {
				Map<String, Object> x = (Map<String, Object>) o;
				its.add(map("name", x.get("name"), "itemId", x.get("itemId"), "quantity", x.get("quantity"),
					"evidence", Collections.singletonList(qh(x.get("source"), commit))));
			}
			out.put("items", its);
			List<Object> un = new ArrayList<>();
			for (Object o : list(rw.get("unlocks"))) {
				Map<String, Object> x = (Map<String, Object>) o;
				un.add(map("text", x.get("text"), "evidence", Collections.singletonList(qh(x.get("source"), commit))));
			}
			out.put("unlocks", un);
			sheet.put("rewards", out);
		}
		return sheet;
	}

	/** An AND group lists each member; an OR group of tracked items becomes one item any of whose ids counts. */
	@SuppressWarnings("unchecked")
	private static void flattenItems(Map<String, Object> r, String commit, List<Object> items, List<Object> general) {
		String kind = (String) r.get("kind");
		Object ev = Collections.singletonList(qh(r.get("source"), commit));
		if ("all".equals(kind)) {
			for (Object o : list(r.get("of"))) flattenItems((Map<String, Object>) o, commit, items, general);
			return;
		}
		if ("any".equals(kind)) {
			List<Integer> ids = new ArrayList<>();
			List<String> names = new ArrayList<>();
			long qty = Long.MAX_VALUE;
			boolean tracked = true, consumed = false;
			for (Object o : list(r.get("of"))) {
				Map<String, Object> m = (Map<String, Object>) o;
				if (!"item".equals(m.get("kind")) || list(m.get("itemIds")).isEmpty()) { tracked = false; break; }
				for (Object i : list(m.get("itemIds"))) if (!ids.contains(((Number) i).intValue())) ids.add(((Number) i).intValue());
				names.add(String.valueOf(m.get("name")));
				qty = Math.min(qty, ((Number) m.getOrDefault("quantity", 1L)).longValue());
				consumed |= !Boolean.FALSE.equals(m.get("consumed"));
			}
			String name = r.get("name") != null ? String.valueOf(r.get("name")) : String.join(" or ", names);
			if (tracked && !ids.isEmpty()) {
				Map<String, Object> it = map("name", name, "itemIds", ids, "quantity", qty, "consumed", consumed, "anyOf", names, "evidence", ev);
				it.put("whereToGet", new ArrayList<>());
				items.add(it);
			} else general.add(map("name", name, "why", "One of several things, not a single tracked item", "evidence", ev));
			return;
		}
		if (!"item".equals(kind)) return; // not an item (e.g. a free inventory slot): not preparation to bring
		List<Object> ids = list(r.get("itemIds"));
		if (ids.isEmpty()) {
			general.add(map("name", r.get("name"), "why", "Not a single tracked item", "evidence", ev));
			return;
		}
		List<Integer> iids = new ArrayList<>();
		for (Object i : ids) iids.add(((Number) i).intValue());
		Map<String, Object> it = map("name", r.get("name"), "itemIds", iids, "quantity", ((Number) r.getOrDefault("quantity", 1L)).longValue(),
			"consumed", !Boolean.FALSE.equals(r.get("consumed")), "evidence", ev);
		it.put("whereToGet", new ArrayList<>());
		items.add(it);
	}

	private static Map<String, Object> qh(Object source, String commit) {
		@SuppressWarnings("unchecked") Map<String, Object> s = source instanceof Map ? (Map<String, Object>) source : Collections.emptyMap();
		Map<String, Object> e = map("source", QUEST_HELPER, "file", s.get("file"), "line", s.get("line"), "commit", commit);
		e.put("rights", "U");
		return e;
	}

	// ------------------------------------------------------------------ canonical shape for curated sheets

	/** A curated sheet in canonical form: legacy recommendation and reward layouts become the common lists. */
	@SuppressWarnings("unchecked")
	static Map<String, Object> canonical(Map<String, Object> sheet) {
		Map<String, Object> c = deepCopy(sheet);
		Map<String, Object> recs = (Map<String, Object>) c.get("recommendations");
		if (recs != null && recs.get("items") == null) {
			List<Object> items = new ArrayList<>();
			for (Object o : list(recs.get("wiki"))) {
				Map<String, Object> m = new LinkedHashMap<>((Map<String, Object>) o);
				m.put("evidence", evidenceList(m.get("evidence"), m.remove("crossCheck")));
				items.add(m);
			}
			Map<String, Object> cco = (Map<String, Object>) recs.get("crossCheckOnly");
			for (Object o : list(cco == null ? null : cco.get("items"))) {
				Map<String, Object> m = new LinkedHashMap<>((Map<String, Object>) o);
				m.put("evidence", evidenceList(m.get("evidence"), null));
				m.put("singleSource", true);
				items.add(m);
			}
			recs.put("items", items);
			recs.remove("wiki");
			recs.remove("crossCheckOnly");
		}
		Map<String, Object> rw = (Map<String, Object>) c.get("rewards");
		if (rw != null && rw.get("experience") instanceof Map) rw.put("experience", new ArrayList<>(Collections.singletonList(rw.get("experience"))));
		Map<String, Object> cp = (Map<String, Object>) c.get("combatPrep");
		if (cp != null) for (Object o : list(cp.get("hardGates"))) {
			Map<String, Object> g = (Map<String, Object>) o;
			if (g.get("evidence") == null && cp.get("hardGateEvidence") != null) g.put("evidence", evidenceList(cp.get("hardGateEvidence"), null));
		}
		Map<String, Object> items = (Map<String, Object>) c.get("itemsToBring");
		if (items != null) for (Object o : list(items.get("items"))) {
			Map<String, Object> m = (Map<String, Object>) o;
			m.put("evidence", evidenceList(m.get("evidence"), null));
		}
		return c;
	}

	// ------------------------------------------------------------------ merge

	/**
	 * Merges a primary sheet (a curated reference map) with a secondary one (the Quest Helper extract), or returns the
	 * primary in canonical form when there is no secondary. Prerequisites, timing, advice and scope come from the primary.
	 */
	@SuppressWarnings("unchecked")
	public static Map<String, Object> merge(Map<String, Object> primarySheet, Map<String, Object> secondarySheet) {
		Map<String, Object> p = canonical(primarySheet);
		if (secondarySheet == null) {
			List<Object> log = new ArrayList<>();
			foldEquivalents(p, log);
			if (!log.isEmpty()) p.put("deduplicated", log);
			return p;
		}
		Map<String, Object> s = secondarySheet;
		String ps = sourceOf(p), ss = sourceOf(s);
		Map<String, Object> out = p;
		out.put("merged", Arrays.asList(ps, ss));
		List<Object> dedupLog = new ArrayList<>();

		Map<String, Object> pItems = obj(out, "itemsToBring"), sItems = obj(s, "itemsToBring");
		if (pItems == null) { pItems = new LinkedHashMap<>(); out.put("itemsToBring", pItems); }
		pItems.put("items", mergeItems(list(pItems.get("items")), list(sItems == null ? null : sItems.get("items")), ps, ss, dedupLog, "item"));
		pItems.put("general", mergeByName(list(pItems.get("general")), list(sItems == null ? null : sItems.get("general")), ps, ss, dedupLog));

		Map<String, Object> pRec = obj(out, "recommendations"), sRec = obj(s, "recommendations");
		if (pRec == null) { pRec = new LinkedHashMap<>(); out.put("recommendations", pRec); }
		pRec.put("items", mergeItems(list(pRec.get("items")), list(sRec == null ? null : sRec.get("items")), ps, ss, dedupLog, "recommendation"));

		Map<String, Object> pCp = obj(out, "combatPrep"), sCp = obj(s, "combatPrep");
		if (sCp != null) {
			if (pCp == null) { pCp = new LinkedHashMap<>(); out.put("combatPrep", pCp); }
			pCp.put("hardGates", mergeGates(list(pCp.get("hardGates")), list(sCp.get("hardGates")), ps, ss, dedupLog));
		}

		Map<String, Object> pRw = obj(out, "rewards"), sRw = obj(s, "rewards");
		if (sRw != null) {
			if (pRw == null) { pRw = new LinkedHashMap<>(); out.put("rewards", pRw); }
			Map<String, Object> pqp = obj(pRw, "questPoints"), sqp = obj(sRw, "questPoints");
			if (pqp == null && sqp != null) pRw.put("questPoints", tag(new LinkedHashMap<>(sqp), ss, ps));
			else if (pqp != null) {
				tag(pqp, ps, ps);
				if (sqp != null) agree(pqp, sqp, ss, "value", dedupLog, "quest points");
			}
			pRw.put("experience", mergeXp(list(pRw.get("experience")), list(sRw.get("experience")), ps, ss, dedupLog));
			pRw.put("items", mergeRewardItems(list(pRw.get("items")), list(sRw.get("items")), ps, ss, dedupLog));
			pRw.put("unlocks", mergeUnlocks(list(pRw.get("unlocks")), list(sRw.get("unlocks")), ps, ss, dedupLog));
		}
		foldEquivalents(out, dedupLog);
		out.put("deduplicated", dedupLog);
		return out;
	}

	/**
	 * Cross-category equivalence: a text-only experience reward that names an item reward ("3 ancient lamps, 100,000 XP
	 * each…" and "3 × Ancient lamp") is one fact seen two ways. It is folded into the item reward: the wording is kept
	 * as the item's description, its sources and evidence are added, and the fold is logged. Nothing is dropped silently.
	 */
	@SuppressWarnings("unchecked")
	static void foldEquivalents(Map<String, Object> sheet, List<Object> log) {
		Map<String, Object> rw = obj(sheet, "rewards");
		if (rw == null) return;
		List<Object> xp = list(rw.get("experience")), items = list(rw.get("items"));
		if (xp.isEmpty() || items.isEmpty()) return;
		List<Object> keep = new ArrayList<>();
		for (Object o : xp) {
			Map<String, Object> x = (Map<String, Object>) o;
			Map<String, Object> target = null;
			if (x.get("skill") == null && x.get("text") != null) {
				Set<String> text = tokens(String.valueOf(x.get("text")));
				for (Object io : items) {
					Map<String, Object> it = (Map<String, Object>) io;
					Set<String> name = tokens(String.valueOf(it.get("name")).replaceAll("\\(.*\\)", ""));
					if (!name.isEmpty() && text.containsAll(name)) { target = it; break; }
				}
			}
			if (target == null) { keep.add(x); continue; }
			fold(target, x, "experience");
			target.put("text", x.get("text"));
			log.add("experience '" + x.get("text") + "' = item reward " + target.get("name"));
		}
		rw.put("experience", keep);
		// An unlock that is just an item reward's name ("The Arkan Blade" / item "Arkan blade") is the same fact.
		List<Object> keepUnlocks = new ArrayList<>();
		for (Object o : list(rw.get("unlocks"))) {
			Map<String, Object> u = (Map<String, Object>) o;
			Map<String, Object> target = null;
			Set<String> ut = tokens(String.valueOf(u.get("text")));
			for (Object io : list(rw.get("items"))) {
				Map<String, Object> it = (Map<String, Object>) io;
				if (!ut.isEmpty() && ut.equals(tokens(String.valueOf(it.get("name")).replaceAll("\\(.*?\\)", " ")))) { target = it; break; }
			}
			if (target == null) { keepUnlocks.add(u); continue; }
			fold(target, u, "unlock");
			log.add("unlock '" + u.get("text") + "' = item reward " + target.get("name"));
		}
		rw.put("unlocks", keepUnlocks);
	}

	@SuppressWarnings("unchecked")
	private static void fold(Map<String, Object> target, Map<String, Object> x, String category) {
		List<Object> sources = target.get("sources") instanceof List ? (List<Object>) target.get("sources") : new ArrayList<>();
		for (Object src : list(x.get("sources"))) if (!sources.contains(src)) sources.add(src);
		target.put("sources", sources);
		List<Object> ev = evidenceList(target.get("evidence"), null);
		for (Object e : evidenceList(x.get("evidence"), null)) if (!ev.contains(e)) ev.add(e);
		target.put("evidence", ev);
		List<Object> folded = target.get("foldedFrom") instanceof List ? (List<Object>) target.get("foldedFrom") : new ArrayList<>();
		folded.add(map("category", category, "text", x.get("text"), "sources", x.get("sources")));
		target.put("foldedFrom", folded);
	}

	@SuppressWarnings("unchecked")
	private static List<Object> mergeItems(List<Object> pl, List<Object> sl, String ps, String ss, List<Object> log, String what) {
		List<Object> out = new ArrayList<>();
		Set<Integer> used = new HashSet<>();
		for (Object o : pl) out.add(tag((Map<String, Object>) o, ps, ps));
		for (int i = 0; i < sl.size(); i++) {
			Map<String, Object> se = (Map<String, Object>) sl.get(i);
			Map<String, Object> match = null;
			for (Object o : out) {
				Map<String, Object> pe = (Map<String, Object>) o;
				if (ps.equals(firstSource(pe)) && sameItem(pe, se)) { match = pe; break; }
			}
			if (match == null) { out.add(tag(new LinkedHashMap<>(se), ss, ps)); continue; }
			used.add(i);
			agree(match, se, ss, "quantity", log, what + " " + match.get("name"));
			agree(match, se, ss, "consumed", log, null);
			List<Integer> ids = ints(match.get("itemIds"));
			List<Integer> extra = new ArrayList<>();
			for (Integer id : ints(se.get("itemIds"))) if (!ids.contains(id)) { ids.add(id); extra.add(id); }
			match.put("itemIds", ids);
			if (!extra.isEmpty()) match.put("idsOnlyFrom", map(ss, extra));
		}
		return out;
	}

	@SuppressWarnings("unchecked")
	private static List<Object> mergeByName(List<Object> pl, List<Object> sl, String ps, String ss, List<Object> log) {
		List<Object> out = new ArrayList<>();
		for (Object o : pl) out.add(tag((Map<String, Object>) o, ps, ps));
		for (Object o : sl) {
			Map<String, Object> se = (Map<String, Object>) o;
			Map<String, Object> match = null;
			for (Object q : out) if (similar(String.valueOf(((Map<String, Object>) q).get("name")), String.valueOf(se.get("name")))) { match = (Map<String, Object>) q; break; }
			if (match == null) out.add(tag(new LinkedHashMap<>(se), ss, ps));
			else agree(match, se, ss, null, log, "general " + match.get("name"));
		}
		return out;
	}

	@SuppressWarnings("unchecked")
	private static List<Object> mergeGates(List<Object> pl, List<Object> sl, String ps, String ss, List<Object> log) {
		List<Object> out = new ArrayList<>();
		for (Object o : pl) {
			Map<String, Object> g = tag((Map<String, Object>) o, ps, ps);
			g.remove("crossCheckLevel");
			g.remove("levelConflict");
			out.add(g);
		}
		for (Object o : sl) {
			Map<String, Object> se = (Map<String, Object>) o;
			Map<String, Object> match = null;
			for (Object q : out) if (enemyKey(((Map<String, Object>) q).get("enemy")).equals(enemyKey(se.get("enemy")))) { match = (Map<String, Object>) q; break; }
			if (match == null) { out.add(tag(new LinkedHashMap<>(se), ss, ps)); continue; }
			agree(match, se, ss, "level", log, "fight " + match.get("enemy"));
		}
		for (Object o : out) {
			Map<String, Object> g = (Map<String, Object>) o;
			g.put("levelConflict", g.get("conflicts") != null && ((List<Object>) g.get("conflicts")).stream().anyMatch(c -> "level".equals(((Map<String, Object>) c).get("field"))));
		}
		return out;
	}

	@SuppressWarnings("unchecked")
	private static List<Object> mergeXp(List<Object> pl, List<Object> sl, String ps, String ss, List<Object> log) {
		List<Object> out = new ArrayList<>();
		for (Object o : pl) out.add(tag((Map<String, Object>) o, ps, ps));
		for (Object o : sl) {
			Map<String, Object> se = (Map<String, Object>) o;
			Map<String, Object> match = null;
			for (Object q : out) {
				Map<String, Object> pe = (Map<String, Object>) q;
				if (pe.get("skill") != null && pe.get("skill").equals(se.get("skill"))) { match = pe; break; }
			}
			if (match == null) {
				// A curated text entry (e.g. lamps a player assigns) and per-skill amounts are different facts: keep both.
				out.add(tag(new LinkedHashMap<>(se), ss, ps));
				continue;
			}
			agree(match, se, ss, "xp", log, "experience " + match.get("skill"));
		}
		return out;
	}

	@SuppressWarnings("unchecked")
	private static List<Object> mergeRewardItems(List<Object> pl, List<Object> sl, String ps, String ss, List<Object> log) {
		List<Object> out = new ArrayList<>();
		for (Object o : pl) out.add(tag((Map<String, Object>) o, ps, ps));
		for (Object o : sl) {
			Map<String, Object> se = (Map<String, Object>) o;
			Map<String, Object> match = null;
			for (Object q : out) {
				Map<String, Object> pe = (Map<String, Object>) q;
				boolean byId = pe.get("itemId") != null && pe.get("itemId").equals(se.get("itemId"));
				if (byId || (pe.get("itemId") == null || se.get("itemId") == null) && sameItemName(String.valueOf(pe.get("name")), String.valueOf(se.get("name")))) { match = pe; break; }
			}
			if (match == null) { out.add(tag(new LinkedHashMap<>(se), ss, ps)); continue; }
			agree(match, se, ss, "quantity", log, "reward " + match.get("name"));
		}
		return out;
	}

	@SuppressWarnings("unchecked")
	private static List<Object> mergeUnlocks(List<Object> pl, List<Object> sl, String ps, String ss, List<Object> log) {
		List<Object> out = new ArrayList<>();
		for (Object o : pl) out.add(tag((Map<String, Object>) o, ps, ps));
		for (Object o : sl) {
			Map<String, Object> se = (Map<String, Object>) o;
			Map<String, Object> match = null;
			for (Object q : out) {
				Map<String, Object> pe = (Map<String, Object>) q;
				if (ps.equals(firstSource(pe)) && similar(String.valueOf(pe.get("text")), String.valueOf(se.get("text")))) { match = pe; break; }
			}
			if (match == null) { out.add(tag(new LinkedHashMap<>(se), ss, ps)); continue; }
			agree(match, se, ss, null, log, "unlock " + match.get("text"));
			match.put("matchedBy", "wording");
			// Wording matches are fuzzy: keep the other source's words so no fact text is ever lost by a merge.
			List<Object> also = match.get("alsoStatedAs") instanceof List ? (List<Object>) match.get("alsoStatedAs") : new ArrayList<>();
			if (!String.valueOf(se.get("text")).equals(String.valueOf(match.get("text")))) also.add(map("source", ss, "text", se.get("text")));
			if (!also.isEmpty()) match.put("alsoStatedAs", also);
		}
		return out;
	}

	// ------------------------------------------------------------------ helpers

	/** Marks an entry with its source; an entry only a cross-check source states is single-source. */
	@SuppressWarnings("unchecked")
	private static Map<String, Object> tag(Map<String, Object> e, String source, String primary) {
		List<Object> sources = e.get("sources") instanceof List ? (List<Object>) e.get("sources") : new ArrayList<>();
		if (!sources.contains(source)) sources.add(source);
		e.put("sources", sources);
		if (!source.equals(primary)) e.put("singleSource", true);
		e.put("evidence", evidenceList(e.get("evidence"), null));
		return e;
	}

	/** Records that a second source states the same fact; a differing value is kept as a conflict, never dropped. */
	@SuppressWarnings("unchecked")
	private static void agree(Map<String, Object> keep, Map<String, Object> other, String otherSource, String field, List<Object> log, String what) {
		List<Object> sources = (List<Object>) keep.get("sources");
		if (!sources.contains(otherSource)) sources.add(otherSource);
		keep.remove("singleSource");
		List<Object> ev = (List<Object>) keep.get("evidence");
		for (Object e : evidenceList(other.get("evidence"), null)) if (!ev.contains(e)) ev.add(e);
		if (field != null && other.get(field) != null && keep.get(field) != null && !sameValue(keep.get(field), other.get(field))) {
			List<Object> cs = keep.get("conflicts") instanceof List ? (List<Object>) keep.get("conflicts") : new ArrayList<>();
			Map<String, Object> values = new LinkedHashMap<>();
			values.put(String.valueOf(sources.get(0)), keep.get(field));
			values.put(otherSource, other.get(field));
			cs.add(map("field", field, "values", values, "used", sources.get(0)));
			keep.put("conflicts", cs);
		}
		if (what != null) log.add(what);
	}

	private static boolean sameValue(Object a, Object b) {
		if (a instanceof Number && b instanceof Number) return ((Number) a).longValue() == ((Number) b).longValue();
		return a.equals(b);
	}

	private static boolean sameItem(Map<String, Object> a, Map<String, Object> b) {
		List<Integer> ia = ints(a.get("itemIds")), ib = ints(b.get("itemIds"));
		if (!ia.isEmpty() && !ib.isEmpty()) {
			for (Integer i : ia) if (ib.contains(i)) return true;
			return false;
		}
		return sameItemName(String.valueOf(a.get("name")), String.valueOf(b.get("name")));
	}

	/** Item names match only with the same head word, notes in parentheses ignored ("Rubies (…)" is not "Emeralds (…)"). */
	static boolean sameItemName(String a, String b) {
		String x = a.replaceAll("\\(.*?\\)", " "), y = b.replaceAll("\\(.*?\\)", " ");
		Set<String> tx = tokens(x), ty = tokens(y);
		if (tx.isEmpty() || ty.isEmpty() || !tx.iterator().next().equals(ty.iterator().next())) return false;
		return similar(x, y);
	}

	static boolean similar(String a, String b) {
		Set<String> ta = tokens(a), tb = tokens(b);
		if (ta.isEmpty() || tb.isEmpty()) return false;
		Set<String> inter = new HashSet<>(ta);
		inter.retainAll(tb);
		Set<String> union = new HashSet<>(ta);
		union.addAll(tb);
		// Identical one-word names ("Food") match; otherwise at least two meaningful words must be shared, so that
		// "Access to Prifddinas" and "Ability to respawn at Prifddinas" stay two facts. Then either most words are
		// shared, or one wording contains the other ("Combat gear" / "Combat gear for melee, ranged and magic").
		if (ta.size() == 1 && tb.size() == 1) return ta.equals(tb);
		if (inter.size() < 2) return false;
		int small = Math.min(ta.size(), tb.size());
		return inter.size() * 2 >= union.size() || inter.size() == small;
	}

	private static Set<String> tokens(String s) {
		Set<String> out = new LinkedHashSet<>();
		for (String t : s.toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) {
			if (t.length() < 3 || STOP.contains(t)) continue;
			out.add(t.endsWith("s") && t.length() > 3 ? t.substring(0, t.length() - 1) : t);
		}
		return out;
	}

	private static String enemyKey(Object enemy) {
		return String.valueOf(enemy).toLowerCase(Locale.ROOT).replaceAll("^the\\s+", "").replaceAll("[^a-z0-9]+", " ").trim();
	}

	@SuppressWarnings("unchecked")
	private static String sourceOf(Map<String, Object> sheet) {
		if (sheet.get("source") instanceof String) return (String) sheet.get("source");
		Map<String, Object> up = (Map<String, Object>) sheet.get("upstream");
		if (up != null && up.get("osrsWiki") instanceof Map && "primary".equals(((Map<String, Object>) up.get("osrsWiki")).get("role"))) return WIKI;
		return "reference-map";
	}

	@SuppressWarnings("unchecked")
	private static String firstSource(Map<String, Object> e) {
		Object s = e.get("sources");
		return s instanceof List && !((List<Object>) s).isEmpty() ? String.valueOf(((List<Object>) s).get(0)) : null;
	}

	/** Evidence as a flat list of citations, whatever shape a source used ({primary, crossCheck}, a list, or one). */
	@SuppressWarnings("unchecked")
	static List<Object> evidenceList(Object ev, Object extra) {
		List<Object> out = new ArrayList<>();
		addEvidence(out, ev);
		addEvidence(out, extra);
		return out;
	}

	@SuppressWarnings("unchecked")
	private static void addEvidence(List<Object> out, Object ev) {
		if (ev == null) return;
		if (ev instanceof List) { for (Object e : (List<Object>) ev) addEvidence(out, e); return; }
		if (!(ev instanceof Map)) return;
		Map<String, Object> m = (Map<String, Object>) ev;
		if (m.containsKey("source")) { if (!out.contains(m)) out.add(m); return; }
		addEvidence(out, m.get("primary"));
		addEvidence(out, m.get("crossCheck"));
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> obj(Map<String, Object> m, String k) {
		return m == null ? null : (Map<String, Object>) m.get(k);
	}

	@SuppressWarnings("unchecked")
	private static List<Object> list(Object o) {
		return o instanceof List ? (List<Object>) o : Collections.emptyList();
	}

	private static List<Integer> ints(Object o) {
		List<Integer> out = new ArrayList<>();
		for (Object i : list(o)) out.add(((Number) i).intValue());
		return out;
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> deepCopy(Map<String, Object> m) {
		Map<String, Object> c = new LinkedHashMap<>();
		for (Map.Entry<String, Object> e : m.entrySet()) c.put(e.getKey(), copy(e.getValue()));
		return c;
	}

	@SuppressWarnings("unchecked")
	private static Object copy(Object v) {
		if (v instanceof Map) return deepCopy((Map<String, Object>) v);
		if (v instanceof Collection) { List<Object> l = new ArrayList<>(); for (Object o : (Collection<Object>) v) l.add(copy(o)); return l; }
		return v;
	}

	private static Map<String, Object> map(Object... kv) {
		Map<String, Object> m = new LinkedHashMap<>();
		for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
		return m;
	}
}
