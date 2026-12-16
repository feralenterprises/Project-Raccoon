package com.feralenterprises.raccoon.playtest.r02.pathfinder.goals;

import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.Coverage;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.QuestState;
import com.feralenterprises.raccoon.playtest.r02.fixture.SkillObservation;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Builds the planner's {@link Account} from the shared account snapshot, the same evidence Home, XP Stash and Quests
 * read. Nothing is inferred: only VERIFIED quest and diary rows become states (STALE and UNKNOWN stay unknown), a skill
 * level counts when observed (levels never go down, so a stale level is still a safe lower bound), and containers keep
 * their completeness so a historical or partial bank can never prove that an item is missing.
 */
public final class SnapshotAccount {
	private static final String[] SKILLS = {"ATTACK", "DEFENCE", "STRENGTH", "HITPOINTS", "RANGED", "PRAYER", "MAGIC",
		"COOKING", "WOODCUTTING", "FLETCHING", "FISHING", "FIREMAKING", "CRAFTING", "SMITHING", "MINING", "HERBLORE",
		"AGILITY", "THIEVING", "SLAYER", "FARMING", "RUNECRAFT", "HUNTER", "CONSTRUCTION", "SAILING"};
	private static final Map<String, String> REGIONS = Map.ofEntries(
		Map.entry("ARDOUGNE", "Ardougne"), Map.entry("DESERT", "Desert"), Map.entry("FALADOR", "Falador"),
		Map.entry("FREMENNIK", "Fremennik"), Map.entry("KANDARIN", "Kandarin"), Map.entry("KARAMJA", "Karamja"),
		Map.entry("KOUREND", "Kourend & Kebos"), Map.entry("LUMBRIDGE", "Lumbridge & Draynor"),
		Map.entry("MORYTANIA", "Morytania"), Map.entry("VARROCK", "Varrock"), Map.entry("WESTERN", "Western Provinces"),
		Map.entry("WILDERNESS", "Wilderness"));

	private SnapshotAccount() { }

	/** The snapshot's diary key ("Ardougne Easy") for a Quest Helper diary id ("ARDOUGNE_EASY"), or null. */
	public static String diaryKey(String diaryId) {
		int cut = diaryId.lastIndexOf('_');
		if (cut < 0) return null;
		String region = REGIONS.get(diaryId.substring(0, cut));
		if (region == null) return null;
		String tier = diaryId.substring(cut + 1);
		return region + " " + tier.charAt(0) + tier.substring(1).toLowerCase(Locale.ROOT);
	}

	public static Account of(FixtureSnapshot s, Knowledge k, Instant now) {
		return new Account(evidence(s, k, now));
	}

	/** The planner's evidence as plain values: equal maps plan identically, so callers can skip re-planning. */
	public static Map<String, Object> evidence(FixtureSnapshot s, Knowledge k, Instant now) {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("name", s.scope().signedIn() ? s.scope().label() : "Signed out");
		Map<String, Object> skills = new LinkedHashMap<>();
		for (String skill : SKILLS) {
			SkillObservation o = s.skill(skill.toLowerCase(Locale.ROOT));
			Map<String, Object> e = new LinkedHashMap<>();
			if (o.level().hasValue()) e.put("level", (long) o.level().value());
			// A saved level is a lower bound (base levels never fall), not proof of the current level.
			if (o.level().hasValue() && o.level().status() != EvidenceStatus.VERIFIED) e.put("levelStale", true);
			if (o.exactXp().hasValue() && o.exactXp().status() == EvidenceStatus.VERIFIED) e.put("xp", o.exactXp().value());
			if (!e.isEmpty()) skills.put(skill, e);
		}
		m.put("skills", skills);
		Map<String, Object> quests = new LinkedHashMap<>();
		Map<String, Object> diaries = new LinkedHashMap<>();
		int diaryRows = 0, diaryTiers = 0;
		java.util.List<String> questsUnknown = new java.util.ArrayList<>();
		for (Knowledge.Node n : k.nodes.values()) {
			if (n.isQuest() || n.isMiniquest()) {
				QuestState q = s.verifiedQuest(n.name);
				// RuneLite lists every Recipe for Disaster part itself, under its own longer name.
				if (q == null && clientName(n.name) != null) q = s.verifiedQuest(clientName(n.name));
				if (q == null) {
					// Quest Helper splits some quests (Shield of Arrav gangs, Recipe for Disaster parts). The client lists
					// only the parent: a finished parent finishes every part and an unstarted parent leaves every part
					// unstarted; a parent in progress, or an entry with no client parent, stays unknown.
					QuestState parent = s.verifiedQuest(parentName(n.name));
					if (parent == QuestState.COMPLETE || parent == QuestState.NOT_STARTED) q = parent;
				}
				if (q != null) quests.put(n.id, q == QuestState.COMPLETE ? "FINISHED" : q == QuestState.IN_PROGRESS ? "IN_PROGRESS" : "NOT_STARTED");
				else questsUnknown.add(n.id);
			} else if (n.isDiary()) {
				diaryTiers++;
				String key = diaryKey(n.id);
				if (key == null || !s.scope().signedIn()) continue;
				Evidence<QuestState> d = s.diary(key);
				if (d.status() == EvidenceStatus.VERIFIED) {
					diaries.put(n.id, d.value() == QuestState.COMPLETE);
					diaryRows++;
				}
			}
		}
		m.put("quests", quests);
		Evidence<Coverage> cov = s.questCoverage();
		// Complete coverage applies only to quests the client listed: every knowledge entry must have a state, else the
		// remaining ones stay unknown instead of being assumed not started.
		m.put("questsComplete", s.scope().signedIn() && cov.status() == EvidenceStatus.VERIFIED && cov.value() == Coverage.COMPLETE);
		m.put("questsUnknown", questsUnknown);
		Evidence<Integer> qp = s.questPoints();
		if (s.scope().signedIn() && qp.status() == EvidenceStatus.VERIFIED) m.put("questPoints", (long) qp.value());
		m.put("diaries", diaries);
		Evidence<FixtureSnapshot.AccountType> type = s.accountType();
		if (s.scope().signedIn() && type.status() == EvidenceStatus.VERIFIED) m.put("accountType", type.value().name());
		Evidence<String> book = s.spellbook();
		if (s.scope().signedIn() && book.status() == EvidenceStatus.VERIFIED) m.put("spellbook", book.value());
		var membership = s.membersWorld();
		if (s.scope().signedIn() && membership.status() == EvidenceStatus.VERIFIED) m.put("members", membership.value());
		m.put("diariesComplete", diaryRows == diaryTiers);
		ContainerObservation bank = s.container(Container.BANK);
		if (bank != null && bank.state() != ContainerState.UNAVAILABLE && s.scope().signedIn()) {
			m.put("bank", items(bank));
			// A complete bank the client captured in this session is the account's current bank: items can't leave a
			// bank without opening it, which captures it again. Only a bank restored from an earlier session is old.
			boolean session = com.feralenterprises.raccoon.playtest.r02.host.LiveSnapshots.bankCapturedThisSession(bank);
			boolean restored = bank.state() == ContainerState.HISTORICAL && !session;
			m.put("bankComplete", bank.state() == ContainerState.CURRENT || session);
			// Owner live audit 2026-12-12: an open bank whose accepted read is current is not "seen N min ago".
			m.put("bankNote", bank.state() == ContainerState.CURRENT || session && s.bankCurrent() ? "open now"
				: session ? "seen " + age(bank.observedAt(), now) : restored ? "saved " + age(bank.observedAt(), now) : "partly seen");
			if (session) m.put("bankOrigin", "ACCEPTED_HOST_CAPTURE");
			// A bank restored from the account's own saved file keeps its original capture time and origin.
			if (restored && bank.observedAt() != null) {
				m.put("bankCapturedAt", bank.observedAt().toString());
				m.put("bankOrigin", "SAME_ACCOUNT_STORE_RESTORE");
			}
		}
		ContainerObservation inv = s.container(Container.INVENTORY);
		ContainerObservation eq = s.container(Container.EQUIPMENT);
		boolean invSeen = inv != null && inv.state() != ContainerState.UNAVAILABLE;
		boolean eqSeen = eq != null && eq.state() != ContainerState.UNAVAILABLE;
		if (s.scope().signedIn() && (invSeen || eqSeen)) {
			Map<String, Object> carried = new LinkedHashMap<>();
			if (invSeen) merge(carried, inv);
			if (eqSeen) merge(carried, eq);
			m.put("carried", carried);
			m.put("carriedComplete", invSeen && eqSeen && inv.state() == ContainerState.CURRENT && eq.state() == ContainerState.CURRENT);
		}
		if (s.scope().signedIn()
				&& (bank != null && s.runePouch().contentsUnread(
					bank.state() == ContainerState.INCOMPLETE && bank.retained() != null ? bank.retained().items() : bank.items(), false)
				|| invSeen && s.runePouch().contentsUnread(inv.items(), inv.state() == ContainerState.CURRENT))) {
			m.put("runePouchUnread", true);
		}
		return m;
	}

	private static Map<String, Object> items(ContainerObservation c) {
		Map<String, Object> out = new LinkedHashMap<>();
		merge(out, c);
		return out;
	}

	private static void merge(Map<String, Object> out, ContainerObservation c) {
		for (Map.Entry<Integer, Long> e : c.items().entrySet())
			out.merge(String.valueOf(e.getKey()), e.getValue(), (a, b) -> (Long) a + (Long) b);
	}

	/** "Recipe for Disaster" for "RFD - Evil Dave", "Shield of Arrav" for "Shield of Arrav - Phoenix Gang". */
	/**
	 * RuneLite's name for a quest Quest Helper names differently (pinned RuneLite Quest enum): the Recipe for Disaster
	 * parts. Null when the names already agree.
	 */
	static String clientName(String name) {
		if (!name.startsWith("RFD - ")) return null;
		String part = name.substring(6);
		if (part.equals("Start")) part = "Another Cook's Quest";
		else if (part.equals("Finale")) part = "Culinaromancer";
		return "Recipe for Disaster - " + part;
	}

	static String parentName(String name) {
		int cut = name.indexOf(" - ");
		if (cut < 0) return name;
		String head = name.substring(0, cut);
		return head.equals("RFD") ? "Recipe for Disaster" : head;
	}

	static String age(Instant at, Instant now) {
		if (at == null || now == null) return "earlier";
		long min = Math.max(0, Duration.between(at, now).toMinutes());
		if (min < 60) return min + " min ago";
		if (min < 48 * 60) return (min / 60) + " h ago";
		return (min / (60 * 24)) + " days ago";
	}
}
