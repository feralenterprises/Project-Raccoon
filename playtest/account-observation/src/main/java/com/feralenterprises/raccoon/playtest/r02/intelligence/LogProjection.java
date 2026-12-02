package com.feralenterprises.raccoon.playtest.r02.intelligence;

import com.feralenterprises.raccoon.playtest.r02.fixture.CaptureState;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.Ownership;
import com.feralenterprises.raccoon.playtest.r02.intelligence.AccountObservation.Source;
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
			if (mapped != null && !mapped.isBlank() && ("boss".equals(metric) || "kill".equals(metric))
					&& row.value() <= Integer.MAX_VALUE) {
				// A conflict at the newest observation time cannot be decided by iteration order.
				kills.computeIfAbsent(mapped, ignored -> new ArrayList<>()).add(row);
			}
		}
		// Hiscores is a separate, potentially delayed source: it never replaces a current in-game observation
		// or a higher saved absolute count. A conflict among current native observations stays unknown.
		Map<String, List<Evidence<Long>>> calibration = new HashMap<>();
		for (Map.Entry<String, Evidence<?>> entry : ledger.rows(Source.HISCORE_KC).entrySet()) {
			String mapped = reviewedKills.get(entry.getKey());
			Evidence<Long> row = longCount(entry.getValue());
			if (mapped == null || !entry.getKey().startsWith("boss:") || !row.hasValue() || row.value() > Integer.MAX_VALUE) continue;
			calibration.computeIfAbsent(mapped, ignored -> new ArrayList<>()).add(row);
			counts.put("hiscore:" + entry.getKey(), row);
		}
		Set<String> all = new java.util.HashSet<>(kills.keySet());
		all.addAll(calibration.keySet());
		for (String key : all) {
			Evidence<Long> nativeRow = kills.containsKey(key) ? newestCount(kills.get(key)) : Evidence.unknown();
			Evidence<Long> baseline = calibration.containsKey(key) ? newestCount(calibration.get(key)) : Evidence.unknown();
			if (kills.containsKey(key) && !nativeRow.hasValue()) continue;
			Evidence<Long> row = nativeRow;
			if (baseline.hasValue() && (!row.hasValue() || (row.status() == EvidenceStatus.STALE
					&& baseline.value() >= row.value()))) row = baseline;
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

		Map<String,Evidence<?>> full=ledger.rows(Source.COLLECTION_LOG_FULL);
		for (Map.Entry<String,Evidence<?>> entry:full.entrySet()) {
			String key=entry.getKey();
			if(key.startsWith("item:")) {
				int id;
				try{id=Integer.parseInt(key.substring(5));}catch(NumberFormatException bad){continue;}
				Evidence<Boolean> row=QuestDiaryProjection.typed(entry.getValue(),Boolean.class);
				if(id<=0||!row.hasValue())continue;
				builder.collectionItemStatus(id,row);collection.put("full:"+key,row);
				if(Boolean.TRUE.equals(row.value()))builder.obtainedCollectionItem(id,row);
			} else if(key.equals("full:obtained")||key.equals("full:listed")) {
				Evidence<Integer> row=QuestDiaryProjection.typed(entry.getValue(),Integer.class);
				if(row.hasValue())builder.collectionPageCount(key,row);
			}
		}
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
		Evidence<Integer> fullCount=QuestDiaryProjection.typed(full.get("full:obtained"),Integer.class);
		Evidence<Integer> fullTotal=QuestDiaryProjection.typed(full.get("full:listed"),Integer.class);
		if(ledger.state(Source.COLLECTION_LOG_FULL)==AccountObservation.State.VERIFIED&&fullCount.hasValue()&&fullTotal.hasValue()
			&&fullCount.status()!=EvidenceStatus.STALE&&fullTotal.status()!=EvidenceStatus.STALE)
			builder.capture("collection",Evidence.verified(CaptureState.VERIFIED,fullCount.observedAt(),fullCount.source()));
		else builder.capture("collection", capture(collection));
		return true;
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
