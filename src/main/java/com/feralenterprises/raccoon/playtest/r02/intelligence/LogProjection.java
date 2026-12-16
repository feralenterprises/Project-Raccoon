package com.feralenterprises.raccoon.playtest.r02.intelligence;

import com.feralenterprises.raccoon.playtest.r02.fixture.CaptureState;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.Ownership;
import com.feralenterprises.raccoon.playtest.r02.intelligence.AccountObservation.Source;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** PAR-02.04: preserve native identities, map only explicitly reviewed kill and pet identities. */
public final class LogProjection {
	private LogProjection() { }

	/** The caller supplies reviewed exact identities from the frozen catalogue; absent mappings stay unprojected.
	 * Only kill/boss namespaces may populate legacy KC, whose consumers label the metric as kills. */
	public static boolean project(AccountObservationLedger ledger, FixtureSnapshot.Builder builder,
			Map<String, String> reviewedKills, Map<Integer, String> reviewedPets) {
		if (!ledger.scope().equals(builder.scope()) || !builder.scope().live()) return false;
		Map<String, List<Evidence<Long>>> kills = new HashMap<>();
		Map<String, Evidence<Boolean>> pets = new HashMap<>();
		Map<String, Evidence<?>> collection = new HashMap<>(), counts = new HashMap<>();
		for (Map.Entry<String, Evidence<?>> entry : ledger.rows(Source.OFFICIAL_KC).entrySet()) {
			String key = entry.getKey();
			int split = key.indexOf(':');
			if (split <= 0 || split == key.length() - 1) continue;
			String metric = key.substring(0, split);
			if (!Set.of("boss", "slayer", "kill", "completion", "chest").contains(metric)) continue;
			Evidence<Long> row = longCount(entry.getValue());
			if (!row.hasValue() || row.value() < 0) continue;
			builder.nativeCount(key, row);
			counts.put(key, row);
			String mapped = reviewedKills.get(key);
			// A reviewed chest identity (Barrows) is that encounter's own count; ACT-BOSS-01.
			if (mapped != null && !mapped.isBlank() && ("boss".equals(metric) || "kill".equals(metric) || "chest".equals(metric))
					&& row.value() <= Integer.MAX_VALUE) {
				// A conflict at the newest observation time cannot be decided by iteration order.
				kills.computeIfAbsent(mapped, ignored -> new ArrayList<>()).add(row);
			}
		}
		// Hiscores is a separate, potentially delayed source: a later calibrated lifetime count can advance a matching encounter.
		// A delayed lower value cannot undo an observed kill. A conflict among current native observations stays unknown.
		Map<String, List<Evidence<Long>>> calibration = new HashMap<>();
		for (Map.Entry<String, Evidence<?>> entry : ledger.rows(Source.HISCORE_KC).entrySet()) {
			String key = entry.getKey();
			String mapped = reviewedKills.get(key);
			Evidence<Long> row = longCount(entry.getValue());
			if (!row.hasValue() || row.value() > Integer.MAX_VALUE) continue;
			if (NativeAccountIntelligence.activityMetric(key)) {
				builder.nativeCount("hiscore:" + key, row);
				counts.put("hiscore:" + key, row);
				if (!"chest:barrows chests".equals(key) || mapped == null) continue;
			} else if (mapped == null || !key.startsWith("boss:")) continue;
			calibration.computeIfAbsent(mapped, ignored -> new ArrayList<>()).add(row);
			counts.put("hiscore:" + key, row);
		}
		Set<String> all = new java.util.HashSet<>(kills.keySet());
		all.addAll(calibration.keySet());
		for (String key : all) {
			Evidence<Long> nativeRow = kills.containsKey(key) ? newestCount(kills.get(key)) : Evidence.unknown();
			Evidence<Long> baseline = calibration.containsKey(key) ? newestCount(calibration.get(key)) : Evidence.unknown();
			if (kills.containsKey(key) && !nativeRow.hasValue()) continue;
			Evidence<Long> row = nativeRow;
			if (baseline.hasValue() && (!row.hasValue() || (baseline.status() != EvidenceStatus.STALE || row.status() == EvidenceStatus.STALE)
					&& baseline.observedAt() != null && row.observedAt() != null && baseline.observedAt().isAfter(row.observedAt()) && baseline.value() >= row.value())) row = baseline;
			if (!row.hasValue()) continue;
			int value = row.value().intValue();
			builder.officialKc(key, row.status() == EvidenceStatus.STALE
				? Evidence.stale(value, row.observedAt(), row.source())
				: Evidence.count(value, row.observedAt(), row.source()));
		}

		// Manual entries are self-reported, never promoted to official KC.
		for (Map.Entry<String, Evidence<?>> entry : ledger.rows(Source.MANUAL_KC).entrySet()) {
			Evidence<Integer> row = QuestDiaryProjection.typed(entry.getValue(), Integer.class);
			if (row.hasValue() && row.value() >= 0) builder.manualKc(entry.getKey(), row);
		}

		Map<String, Evidence<?>> full = ledger.rows(Source.COLLECTION_LOG_FULL);
		Evidence<Integer> obtained = QuestDiaryProjection.typed(full.get("full:obtained"), Integer.class);
		Evidence<Integer> listed = QuestDiaryProjection.typed(full.get("full:listed"), Integer.class);
		boolean wholeLog = projectWholeLog(full, obtained, listed, builder, collection, reviewedPets, pets);
		Evidence<String> receipt = QuestDiaryProjection.typed(ledger.rows(Source.COLLECTION_LOG_SYNC).get("attempt"), String.class);
		if (receipt.hasValue() && receipt.status() != EvidenceStatus.STALE) builder.collectionSync(receipt);
		for (Map.Entry<String, Evidence<?>> entry : ledger.rows(Source.COLLECTION_LOG).entrySet()) {
			String key = entry.getKey();
			if (key.startsWith("item:")) {
				int id;
				try { id = Integer.parseInt(key.substring(5)); } catch (NumberFormatException invalid) { continue; }
				Evidence<Boolean> row = QuestDiaryProjection.typed(entry.getValue(), Boolean.class);
				if (id <= 0 || !key.equals("item:" + id) || !row.hasValue() || !row.value()) continue;
				builder.obtainedCollectionItem(id, row);
				collection.put(key, row);
				String pet = reviewedPets.get(id);
				if (pet != null && !pet.isBlank()) pets.merge(pet, row, LogProjection::newer);
			} else if (key.startsWith("quantity:")) {
				int id = itemId(key.substring("quantity:".length()));
				Evidence<Integer> row = QuestDiaryProjection.typed(entry.getValue(), Integer.class);
				if (id > 0 && row.hasValue() && row.value() > 0) builder.collectionQuantity(id, row);
			} else if (key.startsWith("page:") && key.endsWith(":pb-ms")) {
				Evidence<Long> row = longCount(entry.getValue());
				if (row.hasValue() && row.value() > 0) builder.nativeCount(key, row);
			} else if (key.startsWith("name:") && key.length() > 5) {
				Evidence<String> row = QuestDiaryProjection.typed(entry.getValue(), String.class);
				if (!row.hasValue() || row.value().isBlank()) continue;
				builder.collectionUnlockName(key, row);
				collection.put(key, row);
			} else if(key.startsWith("page:")&&key.contains(":item:")) {
				int split=key.lastIndexOf(":item:");
				int id;
				try{id=Integer.parseInt(key.substring(split+6));}catch(NumberFormatException bad){continue;}
				Evidence<Boolean> row=QuestDiaryProjection.typed(entry.getValue(),Boolean.class);
				if(id>0&&row.hasValue())builder.collectionPageItem(key.substring(5,split),id,row);
			} else if (key.startsWith("page:") && (key.endsWith(":obtained") || key.endsWith(":listed"))) {
				Evidence<Integer> row = QuestDiaryProjection.typed(entry.getValue(), Integer.class);
				if (!row.hasValue() || row.value() < 0) continue;
				builder.collectionPageCount(key, row);
				collection.put(key, row);
			}
		}
		pets.forEach((key, row) -> {
			if (row.hasValue()) builder.ownership(key, row.status() == EvidenceStatus.STALE
				? Evidence.stale(Ownership.OBTAINED, row.observedAt(), row.source())
				: Evidence.verified(Ownership.OBTAINED, row.observedAt(), row.source()));
		});
		builder.capture("kills", capture(counts));
		if (wholeLog && obtained.status() != EvidenceStatus.STALE)
			builder.capture("collection", Evidence.verified(CaptureState.VERIFIED, obtained.observedAt(), obtained.source()));
		else if (wholeLog)
			builder.capture("collection", Evidence.stale(CaptureState.VERIFIED, obtained.observedAt(), obtained.source()));
		else builder.capture("collection", capture(collection));
		return true;
	}

	private static boolean projectWholeLog(Map<String, Evidence<?>> rows, Evidence<Integer> obtained, Evidence<Integer> listed,
			FixtureSnapshot.Builder builder, Map<String, Evidence<?>> collection, Map<Integer, String> reviewedPets,
			Map<String, Evidence<Boolean>> pets) {
		if (!listed.hasValue() || !obtained.hasValue() || listed.value() <= 0 || obtained.value() > listed.value()
				|| !sameSample(listed, obtained)) return false;
		Map<Integer, Evidence<Boolean>> items = new HashMap<>();
		Map<String, Map<Integer, Evidence<Boolean>>> pages = new HashMap<>();
		for (Map.Entry<String, Evidence<?>> entry : rows.entrySet()) {
			String key = entry.getKey();
			int at = key.lastIndexOf("item:");
			if (at < 0 || !sameSample(listed, entry.getValue())) continue;
			Evidence<Boolean> item = QuestDiaryProjection.typed(entry.getValue(), Boolean.class);
			int id = itemId(key.substring(at + 5));
			if (!item.hasValue() || id <= 0) continue;
			if (at == 0) items.put(id, item);
			else if (key.startsWith("cache-page:"))
				pages.computeIfAbsent(key.substring(0, at), ignored -> new HashMap<>()).put(id, item);
		}
		if (items.size() != listed.value() || items.values().stream().filter(Evidence::value).count() != obtained.value())
			return false;
		for (Map.Entry<Integer, Evidence<Boolean>> entry : items.entrySet()) {
			int id = entry.getKey();
			Evidence<Boolean> item = entry.getValue();
			if (item.value()) {
				builder.obtainedCollectionItem(id, item);
				Evidence<Integer> quantity = QuestDiaryProjection.typed(rows.get("quantity:" + id), Integer.class);
				if (sameSample(listed, quantity) && quantity.value() > 0) builder.collectionQuantity(id, quantity);
				String pet = reviewedPets.get(id);
				if (pet != null && !pet.isBlank()) pets.merge(pet, item, LogProjection::newer);
			}
			builder.collectionItemStatus(id, item);
			collection.put("full:item:" + id, item);
		}
		pages.forEach((prefix, members) -> {
			Evidence<String> title = QuestDiaryProjection.typed(rows.get(prefix + "title"), String.class);
			Evidence<String> category = QuestDiaryProjection.typed(rows.get(prefix + "category"), String.class);
			Evidence<Integer> size = QuestDiaryProjection.typed(rows.get(prefix + "listed"), Integer.class);
			if (sameSample(listed, title) && sameSample(listed, category) && sameSample(listed, size)
					&& size.value() == members.size()
					&& members.entrySet().stream().allMatch(item -> item.getValue().equals(items.get(item.getKey())))) {
				builder.cataloguedCollectionPage(prefix, new FixtureSnapshot.CollectionPage(category.value(), title.value(), members));
			}
		});
		builder.collectionPageCount("full:obtained", obtained);
		builder.collectionPageCount("full:listed", listed);
		return true;
	}

	private static int itemId(String suffix) {
		try { return Integer.parseInt(suffix); }
		catch (NumberFormatException invalid) { return -1; }
	}

	private static boolean sameSample(Evidence<?> anchor, Evidence<?> row) {
		Instant at = anchor.observedAt();
		return row != null && row.hasValue() && at != null && at.equals(row.observedAt())
			&& (anchor.status() == EvidenceStatus.STALE) == (row.status() == EvidenceStatus.STALE);
	}

	private static Evidence<Long> longCount(Evidence<?> row) {
		if (row == null || !row.hasValue() || !(row.value() instanceof Long) || row.observedAt() == null
				|| row.source() == null || (Long) row.value() < 0) return Evidence.unknown();
		long value = (Long) row.value();
		if (row.status() == EvidenceStatus.STALE) return Evidence.stale(value, row.observedAt(), row.source());
		if (row.status() == EvidenceStatus.VERIFIED || row.status() == EvidenceStatus.VERIFIED_ZERO)
			return Evidence.quantity(value, row.observedAt(), row.source());
		return Evidence.unknown();
	}

	/** First select the newest timestamp, then resolve conflicts only at that timestamp. */
	static Evidence<Long> newestCount(List<Evidence<Long>> candidates) {
		java.time.Instant latest = candidates.stream().map(Evidence::observedAt).max(java.time.Instant::compareTo).orElseThrow();
		return candidates.stream().filter(row -> latest.equals(row.observedAt()))
			.reduce(LogProjection::newer).orElseThrow();
	}

	private static <T> Evidence<T> newer(Evidence<T> a, Evidence<T> b) {
		if (!a.hasValue()) return a; // fail closed on ambiguous mappings
		if (!b.hasValue()) return b;
		int compare = a.observedAt().compareTo(b.observedAt());
		if (compare != 0) return compare > 0 ? a : b;
		if (!a.value().equals(b.value())) return Evidence.unknown();
		// Equal matching values: stale wins if either source cannot establish freshness.
		if (a.status() == EvidenceStatus.STALE) return a;
		if (b.status() == EvidenceStatus.STALE) return b;
		return a.source().compareTo(b.source()) <= 0 ? a : b;
	}

	private static Evidence<CaptureState> capture(Map<String, Evidence<?>> rows) {
		Evidence<?> current = null, historical = null;
		for (Evidence<?> row : rows.values()) {
			if (row.status() == EvidenceStatus.STALE) {
				if (historical == null || row.observedAt().isAfter(historical.observedAt())) historical = row;
			} else if (current == null || row.observedAt().isAfter(current.observedAt())) current = row;
		}
		if (current != null) return Evidence.verified(CaptureState.PARTIAL, current.observedAt(), "Game observation coverage");
		if (historical != null) return Evidence.stale(CaptureState.PARTIAL, historical.observedAt(), "Saved observation coverage");
		return Evidence.unavailable();
	}
}
