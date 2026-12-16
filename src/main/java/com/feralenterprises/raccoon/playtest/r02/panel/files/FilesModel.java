package com.feralenterprises.raccoon.playtest.r02.panel.files;

import com.feralenterprises.raccoon.playtest.r02.fixture.ActivityObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ArchiveRecord;
import com.feralenterprises.raccoon.playtest.r02.shared.BossAcquisitions;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import com.feralenterprises.raccoon.playtest.r02.panel.home.LaneInputs;
import com.feralenterprises.raccoon.playtest.r02.panel.home.MiniJson;
import java.io.IOException;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Feral Files' view of one snapshot, following the frozen R02 {@code ffRender}. Every count, time, XP and item comes
 * from the shared {@code ArchiveRecord}s of this scope. Live records supply their own title and kind, with registered
 * encounter titles for combat. The verified {@code shared/saved-records.json} supplies demo presentation (title, kind,
 * icon) and, when its count and unit agree exactly with the shared record, the demo note and notable item. Trip counts never stand in for account-wide KC (C-10); a Barrows record counts chests
 * and one claiming another unit has no count (C-11). Unknown is unavailable, never zero.
 */
final class FilesModel {
	enum Archive { LOGOUT, UNKNOWN, EMPTY, POPULATED }

	static final String[] FILTERS = {"All", "Combat", "Skilling", "Progress"};
	// Owner live audit 2026-12-12: session times were UTC with no label beside local-time Settings; labelled like Bank Memory.
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM · HH:mm z", Locale.UK).withZone(java.time.ZoneId.systemDefault());

	/** Presentation for saved records, keyed {@code account/id}. Display only; never evidence. */
	static final class Presentation {
		private final Map<String, Map<String, Object>> byKey = new HashMap<>();

		@SuppressWarnings("unchecked")
		Presentation(LaneInputs lane) throws IOException {
			this((Map<String, Object>) lane.json("shared/saved-records.json"));
		}

		@SuppressWarnings("unchecked")
		Presentation(Map<String, Object> saved) {
			for (Map.Entry<String, Object> account : saved.entrySet())
				for (Object rec : (List<?>) account.getValue())
					byKey.put(account.getKey() + "/" + MiniJson.str(rec, "id"), (Map<String, Object>) rec);
		}

		Map<String, Object> get(String account, String id) { return account == null ? null : byKey.get(account + "/" + id); }
	}

	static final class Item {
		final int id;
		final String name;
		final long quantity;

		Item(int id, String name, long quantity) {
			this.id = id;
			this.name = name;
			this.quantity = quantity;
		}
	}

	/** One saved record as Feral Files shows it. */
	static final class Rec {
		final String id, title, kind, icon, date, encounterKey, activityKey, countLabel, rowMetric, rowTime, note;
		/** Count in the record's own unit; null when unknown or contradicted. */
		final Long count, activeMinutes, xp;
		final java.time.Duration active, elapsed;
		final Map<String, Long> bosses, activities, xpBySkill;
		final List<Item> supplies;
		/** Observed loot; empty means not observed (the shared record cannot distinguish an empty verified ledger). */
		final List<Item> loot;
		final Item notable;

		Rec(ArchiveRecord r, Registry registry, Map<String, Object> p, boolean live) {
			id = r.id();
			encounterKey = r.encounterKey();
			activityKey = r.activityKey();
			String key = encounterKey != null ? encounterKey : activityKey;
			String registeredKey = live ? (r.kind() == ArchiveRecord.Kind.COMBAT ? encounterKey : null) : key;
			String registeredTitle = registeredKey == null ? null : registry.encounter(registeredKey).map(e -> e.name()).orElse(null);
			title = registeredTitle != null ? registeredTitle : live ? r.title()
				: p != null && MiniJson.str(p, "title") != null ? MiniJson.str(p, "title") : titleCase(key);
			// Records saved before the combat-activity rule are shown with the same rule as new ones.
			kind = live ? sentence((r.kind() == ArchiveRecord.Kind.SKILLING && ArchiveRecord.COMBAT_ACTIVITIES.contains(r.title())
					? ArchiveRecord.Kind.COMBAT : r.kind()).name().toLowerCase(Locale.ROOT))
				: p != null && MiniJson.str(p, "kind") != null ? MiniJson.str(p, "kind") : encounterKey != null ? "Combat" : "Skilling";
			icon = p != null && MiniJson.str(p, "icon") != null ? MiniJson.str(p, "icon") : encounterKey != null ? encounterKey + ".png" : null;
			date = DATE.format(r.started());
			String unit = r.unitLabel() == null ? "" : r.unitLabel();
			Long c = r.count().hasValue() ? Long.valueOf(r.count().value()) : null; // unknown count stays unknown (a11)
			if ("barrows".equals(activityKey) && !"chests".equalsIgnoreCase(unit)) {
				c = null;
				unit = "chests";
			}
			count = c;
			countLabel = sentence(unit);
			rowMetric = count == null ? "" : count + " " + unit.toLowerCase(Locale.ROOT);
			active = r.active();
			activeMinutes = active == null ? null : active.toMinutes();
			elapsed = r.elapsedTime().hasValue() ? r.elapsedTime().value() : null;
			// Owner live audit 2026-12-12: the list said "Time unknown" while the record held a verified elapsed time.
			// Active time stays unknown when it was not measured; the elapsed time is shown as elapsed, never as active.
			rowTime = activeMinutes != null ? raeun()
				? activeMinutes + "m " + active.getSeconds() % 60 + "s active" : activeMinutes + "m active"
				: elapsed != null ? elapsedText(elapsed) + " elapsed" : "Time unknown";
			xp = r.xp().hasValue() ? r.xp().value() : null;
			xpBySkill = r.xpBySkill();
			bosses = r.bossLootEncounters();
			activities = r.activitySeconds();
			List<Item> used = new ArrayList<>();
			if (r.suppliesLedger().hasValue()) r.suppliesLedger().value().forEach((item, quantity) ->
				used.add(new Item(item, r.itemNames().getOrDefault(item, registry.itemName(item)), quantity)));
			supplies = List.copyOf(used);
			List<Item> items = new ArrayList<>();
			for (Map.Entry<Integer, Long> e : r.loot().entrySet()) items.add(new Item(e.getKey(), r.itemNames().getOrDefault(e.getKey(), registry.itemName(e.getKey())), e.getValue()));
			loot = Collections.unmodifiableList(items);
			boolean agrees = p != null && count != null && agrees(p, count, unit);
			note = live ? r.notes() : agrees ? MiniJson.str(p, "notes") : null;
			Item n = null;
			if (live) {
				var drop = BossAcquisitions.observed(r, null).stream().findFirst().orElse(null);
				if (drop != null) n = new Item(drop.id, drop.name, drop.quantity);
			} else if (agrees && p.get("notable") instanceof Number) {
				int nid = ((Number) p.get("notable")).intValue();
				n = loot.stream().filter(i -> i.id == nid).findFirst().orElse(null);
			}
			notable = n;
		}

		static String elapsedText(java.time.Duration d) {
			long minutes = d.toMinutes();
			return minutes >= 60 ? minutes / 60 + "h " + minutes % 60 + "m" : minutes + "m";
		}

		// A login wrapper is not an activity. Retain the record in the archive and label it from observed facts.
		boolean loginWrapper() { return "Login session".equalsIgnoreCase(title); }
		boolean meaningful() {
			return !loginWrapper() || (xp != null && xp > 0) || (count != null && count > 0)
				|| !loot.isEmpty() || !supplies.isEmpty() || !activities.isEmpty() || !bosses.isEmpty();
		}
		String journalTitle() {
			if (!loginWrapper()) return title;
			if (!bosses.isEmpty()) return "Combat session";
			if (!xpBySkill.isEmpty()) return xpBySkill.entrySet().stream().filter(e -> e.getValue() > 0)
				.sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
				.map(e -> sentence(e.getKey()) + " training").findFirst().orElse("Login summary");
			if (!loot.isEmpty()) return "Loot recorded";
			return "Login summary";
		}

		boolean combat() { return kind.equals("Combat"); }
		boolean raeun() { return "prison_of_raeun".equals(activityKey); }

		boolean matches(String query, String filter) {
			if (!filter.equals("All") && !filter.equals(kind)) return false;
			String q = query.trim().toLowerCase(Locale.ROOT);
			return q.isEmpty() || String.join(" ", title, journalTitle(), date, kind, rowMetric).toLowerCase(Locale.ROOT).contains(q);
		}

		/** The presentation record describes the same count and unit as the shared record. */
		@SuppressWarnings("unchecked")
		private static boolean agrees(Map<String, Object> p, long count, String unit) {
			Object m = p.get("metric");
			if (m instanceof Map) {
				Object v = ((Map<String, Object>) m).get("value"), u = ((Map<String, Object>) m).get("unit");
				return v instanceof Number && ((Number) v).longValue() == count && unit.equalsIgnoreCase(String.valueOf(u));
			}
			Object kills = p.get("kills"), metric = p.get("metricCount");
			if (unit.equalsIgnoreCase("kills")) return kills instanceof Number && ((Number) kills).longValue() == count;
			return metric instanceof Number && ((Number) metric).longValue() == count
				&& unit.equalsIgnoreCase(String.valueOf(p.get("metricLabel")));
		}
	}

	/** The current-login card in Sessions: a replay is shown as a replay of a saved record (C-08). */
	static final class CurrentLogin {
		final String activity, countLabel;
		final Long xp, count, activeMinutes;
		final java.time.Duration elapsed;

		CurrentLogin(String activity, String countLabel, Long xp, Long count, Long activeMinutes, java.time.Duration elapsed) {
			this.activity = activity;
			this.countLabel = countLabel;
			this.xp = xp;
			this.count = count;
			this.activeMinutes = activeMinutes;
			this.elapsed = elapsed;
		}
	}

	final Archive archive;
	final String account, status;
	final List<Rec> records;
	final CurrentLogin current;
	private final FixtureSnapshot snapshot;

	private FilesModel(FixtureSnapshot s, Registry registry, Presentation p) {
		snapshot = s;
		account = s.scope().signedIn() ? s.scope().account() : null;
		Evidence<Boolean> available = s.archiveAvailable();
		if (account == null) archive = Archive.LOGOUT;
		else if (!available.hasValue() || !Boolean.TRUE.equals(available.value())) archive = Archive.UNKNOWN;
		else archive = s.archive().isEmpty() ? Archive.EMPTY : Archive.POPULATED;
		switch (archive) {
			case LOGOUT: status = "Not logged in"; break;
			case UNKNOWN: status = "Loading your sessions"; break;
			case EMPTY: status = "No sessions saved yet"; break;
			default: status = "Saved sessions";
		}
		List<Rec> rs = new ArrayList<>();
		boolean live = s.scope().live();
		if (archive == Archive.POPULATED)
			for (ArchiveRecord r : s.archive()) rs.add(new Rec(r, registry, live ? null : p.get(account, r.id()), live));
		records = archive == Archive.LOGOUT || archive == Archive.UNKNOWN ? null : Collections.unmodifiableList(rs);
		current = account == null ? null : current(s, rs);
	}

	static FilesModel of(FixtureSnapshot s, Registry registry, Presentation p) { return new FilesModel(s, registry, p); }

	private static CurrentLogin current(FixtureSnapshot s, List<Rec> records) {
		if (s.currentLogin().isPresent()) {
			ArchiveRecord live = s.currentLogin().get();
			return new CurrentLogin(live.title(), live.unitLabel(), live.xp().hasValue() ? live.xp().value() : null,
				live.count().hasValue() ? live.count().value().longValue() : null,
				live.active() == null ? null : live.active().toMinutes(),
				live.elapsedTime().hasValue() ? live.elapsedTime().value() : null);
		}
		ActivityObservation a = s.activity();
		if (a.mode() != ActivityObservation.Mode.REPLAY || a.replayRecordId() == null) return null;
		Rec r = records.stream().filter(x -> x.id.equals(a.replayRecordId())).findFirst().orElse(null);
		if (r == null) return null;
		return new CurrentLogin(r.title + " (saved replay)", r.countLabel, r.xp, r.count, r.activeMinutes, null);
	}

	/** Account-wide KC from the shared kill log, never from trip counts (C-10). */
	String accountKc(Rec r) {
		if (r.encounterKey == null) return null;
		Evidence<Integer> e = snapshot.officialKc(r.encounterKey);
		return e.status() == EvidenceStatus.VERIFIED || e.status() == EvidenceStatus.VERIFIED_ZERO ? number((long) e.value()) : null;
	}

	Rec record(String id) {
		return records == null || id == null ? null : records.stream().filter(r -> r.id.equals(id)).findFirst().orElse(null);
	}

	Rec latestSpoil() { return records == null ? null : records.stream().filter(r -> r.notable != null).findFirst().orElse(null); }

	List<Rec> matching(String query, String filter) {
		return records == null ? Collections.emptyList() : records.stream().filter(r -> r.matches(query, filter)).collect(Collectors.toList());
	}

	static String number(Long n) { return n == null ? "Unavailable" : String.format(Locale.US, "%,d", n); }

	/** A short tile value: 80,434,259 -> 80.4M, 12,345 -> 12.3K, below 10,000 in full. */
	static String compact(long n) {
		long a = Math.abs(n);
		if (a >= 1_000_000_000L) return trim(n / 1e9) + "B";
		if (a >= 1_000_000L) return trim(n / 1e6) + "M";
		if (a >= 10_000L) return trim(n / 1e3) + "K";
		return String.format(Locale.US, "%,d", n);
	}

	private static String trim(double v) {
		String s = String.format(Locale.US, "%.1f", Math.floor(v * 10) / 10);
		return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
	}

	static String sentence(String s) { return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1); }

	static String titleCase(String key) {
		if (key == null) return "Saved session";
		StringBuilder b = new StringBuilder();
		for (String w : key.split("[-_ ]+")) if (!w.isEmpty()) b.append(b.length() > 0 ? " " : "").append(sentence(w));
		return b.toString();
	}
}
