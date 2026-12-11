package com.feralenterprises.raccoon.playtest.r02.panel.activity.living;

import com.feralenterprises.raccoon.playtest.r02.fixture.ArchiveRecord;
import com.feralenterprises.raccoon.playtest.r02.fixture.EncounterDef;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * The most recent boss encounter of the signed-in login, from evidence TPT already records and nothing else: the
 * session recorder's verified kill increments (consecutive official kill-count messages) with the exact time of the
 * last one, the official kill-count message itself (lifetime KC and when it was read), RuneLite Loot Tracker
 * completions, loot by source, and the login's supply ledger. Nothing is detected from location, animation, combat or
 * intent; an encounter is only "recent" because its last verified evidence is recent, and the page says exactly that.
 */
final class EncounterEvidence {
	/** Evidence newer than this is presented as the current encounter. Older evidence remains login history. */
	static final Duration RECENT = Duration.ofMinutes(10);
	private static final String CHAT_SOURCE = "Game chat count";

	/** A quantity of one item with its game name. */
	static final class Item {
		final int id;
		final String name;
		final long quantity;
		Item(int id, String name, long quantity) { this.id = id; this.name = name; this.quantity = quantity; }
	}

	final String key, name, kcKey;
	/** When the newest verified evidence for this encounter was read, and which kind it was. */
	final Instant last;
	final boolean lastWasKill;
	/** Verified kills this login (null: no count message seen this login; 0: baseline only, the first message). */
	final Long sessionKills;
	/** RuneLite Loot Tracker completions this login, or null. */
	final Long lootCompletions;
	/** Official lifetime KC (VERIFIED from game chat this login, STALE when saved, otherwise unknown). */
	final Evidence<Integer> lifetimeKc;
	final Instant loginStarted;
	final Duration loginElapsed;
	/** This boss's loot this login (largest first), and every supply the login used (not attributable to one boss). */
	final List<Item> loot, supplies;

	private EncounterEvidence(String key, String name, String kcKey, Instant last, boolean lastWasKill, Long sessionKills,
			Long lootCompletions, Evidence<Integer> lifetimeKc, Instant loginStarted, Duration loginElapsed, List<Item> loot, List<Item> supplies) {
		this.key = key; this.name = name; this.kcKey = kcKey; this.last = last; this.lastWasKill = lastWasKill;
		this.sessionKills = sessionKills; this.lootCompletions = lootCompletions; this.lifetimeKc = lifetimeKc;
		this.loginStarted = loginStarted; this.loginElapsed = loginElapsed; this.loot = List.copyOf(loot); this.supplies = List.copyOf(supplies);
	}

	boolean recent(Instant now) { return now != null && !last.isAfter(now.plusSeconds(5)) && Duration.between(last, now).compareTo(RECENT) <= 0; }

	Duration since(Instant now) {
		Duration d = Duration.between(last, now);
		return d.isNegative() ? Duration.ZERO : d;
	}

	/**
	 * The encounter with the newest verified evidence in the signed-in login, whatever its age (the caller decides
	 * whether it is recent). Empty when signed out, without a current-login record, or with no boss evidence.
	 */
	static Optional<EncounterEvidence> latest(FixtureSnapshot s, Registry registry) {
		if (s == null || registry == null || !s.scope().signedIn()) return Optional.empty();
		ArchiveRecord login = s.currentLogin().orElse(null);
		if (login == null) return Optional.empty();
		Instant started = login.started();
		List<EncounterEvidence> found = new ArrayList<>();
		for (EncounterDef def : registry.encounters()) {
			if (def.key().equals("barrows")) continue; // chest counts carry their own units
			String kc = def.kcKey();
			Instant killAt = null;
			Long kills = login.bossKills().get(def.key());
			ArchiveRecord.GoalCounters counters = login.goalCounters();
			if (kills != null && kills > 0 && counters != null) killAt = counters.exactMetricTime("kill:" + def.key());
			Evidence<Integer> lifetime = kc == null ? Evidence.unknown() : s.officialKc(kc);
			Instant kcAt = null;
			if (lifetime.status() == EvidenceStatus.VERIFIED || lifetime.status() == EvidenceStatus.VERIFIED_ZERO) {
				Instant at = lifetime.observedAt();
				if (at != null && !at.isBefore(started) && CHAT_SOURCE.equals(lifetime.source())) kcAt = at;
			}
			Instant last = killAt != null && (kcAt == null || !killAt.isBefore(kcAt)) ? killAt : kcAt;
			if (last == null) continue;
			Long sessionKills = kills != null ? kills : kcAt != null ? Long.valueOf(0) : null;
			Long completions = login.bossLootEncounters().get(def.key());
			found.add(new EncounterEvidence(def.key(), def.name(), kc, last, last.equals(killAt), sessionKills, completions, lifetime,
				started, login.elapsedTime().hasValue() ? login.elapsedTime().value() : null,
				loot(login, def), supplies(login)));
		}
		return found.stream().max(Comparator.comparing(e -> e.last));
	}

	private static List<Item> loot(ArchiveRecord login, EncounterDef def) {
		Map<Integer, Long> merged = new LinkedHashMap<>();
		String target = normalize(def.name());
		for (Map.Entry<String, Map<Integer, Long>> source : login.lootBySource().entrySet()) {
			int split = source.getKey().indexOf(" / ");
			if (split < 0) continue;
			String from = normalize(source.getKey().substring(split + 3));
			boolean match = from.equals(target) || def.kcKeys().stream().anyMatch(k -> normalize(k).equals(from));
			if (match) source.getValue().forEach((id, q) -> merged.merge(id, q, Long::sum));
		}
		return items(merged, login.itemNames());
	}

	private static List<Item> supplies(ArchiveRecord login) {
		return login.suppliesLedger().hasValue() ? items(login.suppliesLedger().value(), login.itemNames()) : List.of();
	}

	private static List<Item> items(Map<Integer, Long> quantities, Map<Integer, String> names) {
		List<Item> out = new ArrayList<>();
		quantities.forEach((id, q) -> { if (id > 0 && q > 0) out.add(new Item(id, names.getOrDefault(id, "Item " + id), q)); });
		out.sort(Comparator.comparingLong((Item i) -> -i.quantity).thenComparing(i -> i.name));
		return out;
	}

	static String normalize(String s) { return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", ""); }
}
