package com.feralenterprises.raccoon.playtest.r02.pathfinder.goals;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What the planner may know about one account. Absent evidence stays absent: an unlisted skill is unknown, an unlisted
 * quest is unknown unless {@code questsComplete} says the list covers every quest, and a missing bank is unknown, never
 * empty. Quest and diary keys are Quest Helper identifiers (e.g. {@code SONG_OF_THE_ELVES}, {@code ARDOUGNE_EASY}).
 */
public final class Account {
	public final String name;
	/** Real (unboosted) levels; absent means unknown. */
	public final Map<String, Integer> levels;
	/** Exact XP where observed; absent means only the level (if any) is known. */
	public final Map<String, Long> xp;
	/** FINISHED, IN_PROGRESS or NOT_STARTED. */
	public final Map<String, String> quests;
	public final boolean questsComplete;
	/** Quest ids that stay unknown even when the list is otherwise complete (entries the client does not list). */
	public final java.util.Set<String> questsUnknown;
	/** Completed diary tiers (true) or known incomplete (false). */
	public final Map<String, Boolean> diaries;
	public final boolean diariesComplete;
	/** Bank item id to quantity, or null when no bank evidence exists. */
	public final Map<Integer, Long> bank;
	/** Carried inventory and equipment, or null when unknown. */
	public final Map<Integer, Long> carried;
	/** True only when the bank and carried observations are complete and current, so a shortfall is real. */
	public final boolean bankComplete, carriedComplete;
	private final boolean runePouchUnread;
	final Map<String, Double> trainableBySkill;
	/** Human-readable age or state of the bank evidence (e.g. "saved 2 h ago"), or null. */
	public final String bankNote;
	public final Boolean members;
	/** Quest points the client itself reported, or null; preferred over summing quest rewards. */
	public final Integer questPointsObserved;
	public final Integer combatLevel;
	/** Skills whose level comes from saved (stale) evidence: a lower bound, not the current level. */
	public final java.util.Set<String> levelsStale;
	/** Verified account type (REGULAR, IRONMAN, ULTIMATE, HARDCORE, GROUP, ...), or null when unknown. */
	public final String accountType;
	/** Verified active spellbook (NORMAL, ANCIENT, LUNAR, ARCEUUS), or null until central evidence provides it. */
	public final String spellbook;
	/**
	 * A saved bank's original capture time (UTC, ISO-8601) and its host-qualified origin, for timed historical evidence
	 * (pathfinder.numeric/2). The origin is set only when central evidence qualifies the capture; without it the saved
	 * bank is never sent to the numeric authority (unqualified evidence is omitted, never sent).
	 */
	public final String bankCapturedAt, bankOrigin;

	@SuppressWarnings("unchecked")
	public Account(Map<String, Object> m) {
		name = m.get("name") == null ? "Account" : (String) m.get("name");
		Map<String, Integer> lv = new LinkedHashMap<>();
		Map<String, Long> x = new LinkedHashMap<>();
		Object skills = m.get("skills");
		if (skills != null) for (Map.Entry<String, Object> e : ((Map<String, Object>) skills).entrySet()) {
			Map<String, Object> s = (Map<String, Object>) e.getValue();
			if (s.get("level") != null) lv.put(e.getKey(), ((Long) s.get("level")).intValue());
			if (s.get("xp") != null) x.put(e.getKey(), (Long) s.get("xp"));
		}
		levels = Collections.unmodifiableMap(lv);
		java.util.Set<String> st = new java.util.TreeSet<>();
		if (skills != null) for (Map.Entry<String, Object> e : ((Map<String, Object>) skills).entrySet())
			if (Boolean.TRUE.equals(((Map<String, Object>) e.getValue()).get("levelStale"))) st.add(e.getKey());
		levelsStale = Collections.unmodifiableSet(st);
		xp = Collections.unmodifiableMap(x);
		Map<String, String> q = new LinkedHashMap<>();
		if (m.get("quests") != null) for (Map.Entry<String, Object> e : ((Map<String, Object>) m.get("quests")).entrySet())
			q.put(e.getKey(), (String) e.getValue());
		quests = Collections.unmodifiableMap(q);
		questsComplete = Boolean.TRUE.equals(m.get("questsComplete"));
		java.util.Set<String> unk = new java.util.TreeSet<>();
		if (m.get("questsUnknown") != null) for (Object o : (List<?>) m.get("questsUnknown")) unk.add((String) o);
		questsUnknown = Collections.unmodifiableSet(unk);
		Map<String, Boolean> d = new LinkedHashMap<>();
		if (m.get("diaries") != null) for (Map.Entry<String, Object> e : ((Map<String, Object>) m.get("diaries")).entrySet())
			d.put(e.getKey(), (Boolean) e.getValue());
		diaries = Collections.unmodifiableMap(d);
		diariesComplete = Boolean.TRUE.equals(m.get("diariesComplete"));
		bank = items(m.get("bank"));
		carried = items(m.get("carried"));
		bankComplete = bank != null && !Boolean.FALSE.equals(m.get("bankComplete"));
		carriedComplete = carried != null && !Boolean.FALSE.equals(m.get("carriedComplete"));
		bankNote = (String) m.get("bankNote");
		runePouchUnread = Boolean.TRUE.equals(m.get("runePouchUnread"));
		Map<String, Double> trainable = new java.util.LinkedHashMap<>();
        if (m.get("trainableBySkill") instanceof Map<?, ?>) {
            ((Map<?, ?>) m.get("trainableBySkill")).forEach((key, amount) -> {
                if (key instanceof String && amount instanceof Number) {
                    double xp = ((Number) amount).doubleValue();
                    if (Double.isFinite(xp) && xp > 0) trainable.put((String) key, xp);
                }
            });
        }
        trainableBySkill = Map.copyOf(trainable);
		members = (Boolean) m.get("members");
		questPointsObserved = m.get("questPoints") == null ? null : ((Long) m.get("questPoints")).intValue();
		combatLevel = m.get("combatLevel") == null ? null : ((Long) m.get("combatLevel")).intValue();
		accountType = (String) m.get("accountType");
		spellbook = (String) m.get("spellbook");
		bankCapturedAt = (String) m.get("bankCapturedAt");
		bankOrigin = (String) m.get("bankOrigin");
	}

	@SuppressWarnings("unchecked")
	private static Map<Integer, Long> items(Object o) {
		if (o == null) return null;
		Map<Integer, Long> r = new LinkedHashMap<>();
		for (Map.Entry<String, Object> e : ((Map<String, Object>) o).entrySet())
			r.merge(Integer.parseInt(e.getKey()), (Long) e.getValue(), Long::sum);
		return Collections.unmodifiableMap(r);
	}

	public static Account parse(String json) {
		@SuppressWarnings("unchecked")
		Map<String, Object> m = (Map<String, Object>) Json.parse(json);
		return new Account(m);
	}

	/** FINISHED, IN_PROGRESS, NOT_STARTED, or null when unknown. */
	public String questState(String id) {
		String s = quests.get(id);
		if (s != null) return s;
		return questsComplete && !questsUnknown.contains(id) ? "NOT_STARTED" : null;
	}

	/** True or false when known, null when unknown. */
	public Boolean diaryComplete(String id) {
		Boolean b = diaries.get(id);
		if (b != null) return b;
		return diariesComplete ? Boolean.FALSE : null;
	}

	/** Quest points the client reported; else the sum over finished quests when quest evidence is complete; else null. */
	public Integer questPoints(Knowledge k) {
		if (questPointsObserved != null) return questPointsObserved;
		if (!questsComplete || !questsUnknown.isEmpty()) return null;
		int qp = 0;
		for (Map.Entry<String, String> e : quests.entrySet()) {
			Knowledge.Node n = k.nodes.get(e.getKey());
			if (n != null && "FINISHED".equals(e.getValue())) qp += n.questPointReward;
		}
		return qp;
	}

	/**
	 * Quantity proven owned now: the bank counts only when it is current and complete, carried items only when inventory
	 * and equipment are both current. A saved or partial container proves nothing about now, so it adds nothing here.
	 */
	public long ownedNow(List<Integer> ids) {
		long n = 0;
		for (int id : requirementIds(ids)) {
			if (bank != null && bankComplete) n += bank.getOrDefault(id, 0L);
			if (carried != null && carriedComplete) n += carried.getOrDefault(id, 0L);
		}
		return n;
	}

	/** True when a shortfall is proven: both the bank and carried items are current and complete. */
	public boolean ownershipComplete() {
		return bank != null && bankComplete && carried != null && carriedComplete;
	}

	public boolean hasUnreadRuneStorage(List<Integer> ids) {
		return runePouchUnread && ids.stream().anyMatch(gg.feral.burrow.core.RunePouchEvidence::canStore);
	}

	/** Owned quantity across bank and carried items for any of the ids, or null when neither container is known. */
	public Long owned(List<Integer> ids) {
		if (bank == null && carried == null) return null;
		long n = 0;
		for (int id : requirementIds(ids)) {
			if (bank != null) n += bank.getOrDefault(id, 0L);
			if (carried != null) n += carried.getOrDefault(id, 0L);
		}
		return n;
	}
    private static java.util.Set<Integer> requirementIds(List<Integer> ids) {
        java.util.Set<Integer> variants = new java.util.LinkedHashSet<>(ids);
        for (int id : ids) variants.addAll(gg.feral.burrow.bib.MagicWeaponRules.family(id));
        return variants;
    }

}
