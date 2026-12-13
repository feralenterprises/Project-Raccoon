package com.feralenterprises.raccoon.playtest.r02.intelligence;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.runelite.api.Client;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;

/** Server diary count and completion variables checked against RuneLite 1.13.8. */
final class DiaryTiers {
	static final class Tier {
		final String key;
		final int count;
		final int complete;

		Tier(String key, int count, int complete) {
			this.key = key;
			this.count = count;
			this.complete = complete;
		}
	}

	private static final Set<Integer> LEGACY_COMPLETION = Set.of(
		VarbitID.ATJUN_EASY_DONE, VarbitID.ATJUN_MED_DONE, VarbitID.ATJUN_HARD_DONE);

	static final List<Tier> ALL = List.of(
		new Tier("Ardougne Easy", VarbitID.ARDOUGNE_EASY_COUNT, VarbitID.ARDOUGNE_DIARY_EASY_COMPLETE),
		new Tier("Ardougne Medium", VarbitID.ARDOUGNE_MED_COUNT, VarbitID.ARDOUGNE_DIARY_MEDIUM_COMPLETE),
		new Tier("Ardougne Hard", VarbitID.ARDOUGNE_HARD_COUNT, VarbitID.ARDOUGNE_DIARY_HARD_COMPLETE),
		new Tier("Ardougne Elite", VarbitID.ARDOUGNE_ELITE_COUNT, VarbitID.ARDOUGNE_DIARY_ELITE_COMPLETE),
		new Tier("Desert Easy", VarbitID.DESERT_EASY_COUNT, VarbitID.DESERT_DIARY_EASY_COMPLETE),
		new Tier("Desert Medium", VarbitID.DESERT_MED_COUNT, VarbitID.DESERT_DIARY_MEDIUM_COMPLETE),
		new Tier("Desert Hard", VarbitID.DESERT_HARD_COUNT, VarbitID.DESERT_DIARY_HARD_COMPLETE),
		new Tier("Desert Elite", VarbitID.DESERT_ELITE_COUNT, VarbitID.DESERT_DIARY_ELITE_COMPLETE),
		new Tier("Falador Easy", VarbitID.FALADOR_EASY_COUNT, VarbitID.FALADOR_DIARY_EASY_COMPLETE),
		new Tier("Falador Medium", VarbitID.FALADOR_MED_COUNT, VarbitID.FALADOR_DIARY_MEDIUM_COMPLETE),
		new Tier("Falador Hard", VarbitID.FALADOR_HARD_COUNT, VarbitID.FALADOR_DIARY_HARD_COMPLETE),
		new Tier("Falador Elite", VarbitID.FALADOR_ELITE_COUNT, VarbitID.FALADOR_DIARY_ELITE_COMPLETE),
		new Tier("Fremennik Easy", VarbitID.FREMENNIK_EASY_COUNT, VarbitID.FREMENNIK_DIARY_EASY_COMPLETE),
		new Tier("Fremennik Medium", VarbitID.FREMENNIK_MED_COUNT, VarbitID.FREMENNIK_DIARY_MEDIUM_COMPLETE),
		new Tier("Fremennik Hard", VarbitID.FREMENNIK_HARD_COUNT, VarbitID.FREMENNIK_DIARY_HARD_COMPLETE),
		new Tier("Fremennik Elite", VarbitID.FREMENNIK_ELITE_COUNT, VarbitID.FREMENNIK_DIARY_ELITE_COMPLETE),
		new Tier("Kandarin Easy", VarbitID.KANDARIN_EASY_COUNT, VarbitID.KANDARIN_DIARY_EASY_COMPLETE),
		new Tier("Kandarin Medium", VarbitID.KANDARIN_MED_COUNT, VarbitID.KANDARIN_DIARY_MEDIUM_COMPLETE),
		new Tier("Kandarin Hard", VarbitID.KANDARIN_HARD_COUNT, VarbitID.KANDARIN_DIARY_HARD_COMPLETE),
		new Tier("Kandarin Elite", VarbitID.KANDARIN_ELITE_COUNT, VarbitID.KANDARIN_DIARY_ELITE_COMPLETE),
		new Tier("Karamja Easy", VarbitID.KARAMJA_EASY_COUNT, VarbitID.ATJUN_EASY_DONE),
		new Tier("Karamja Medium", VarbitID.KARAMJA_MED_COUNT, VarbitID.ATJUN_MED_DONE),
		new Tier("Karamja Hard", VarbitID.KARAMJA_HARD_COUNT, VarbitID.ATJUN_HARD_DONE),
		new Tier("Karamja Elite", VarbitID.KARAMJA_ELITE_COUNT, VarbitID.KARAMJA_DIARY_ELITE_COMPLETE),
		new Tier("Kourend & Kebos Easy", VarbitID.KOUREND_EASY_COUNT, VarbitID.KOUREND_DIARY_EASY_COMPLETE),
		new Tier("Kourend & Kebos Medium", VarbitID.KOUREND_MED_COUNT, VarbitID.KOUREND_DIARY_MEDIUM_COMPLETE),
		new Tier("Kourend & Kebos Hard", VarbitID.KOUREND_HARD_COUNT, VarbitID.KOUREND_DIARY_HARD_COMPLETE),
		new Tier("Kourend & Kebos Elite", VarbitID.KOUREND_ELITE_COUNT, VarbitID.KOUREND_DIARY_ELITE_COMPLETE),
		new Tier("Lumbridge & Draynor Easy", VarbitID.LUMBRIDGE_EASY_COUNT, VarbitID.LUMBRIDGE_DIARY_EASY_COMPLETE),
		new Tier("Lumbridge & Draynor Medium", VarbitID.LUMBRIDGE_MED_COUNT, VarbitID.LUMBRIDGE_DIARY_MEDIUM_COMPLETE),
		new Tier("Lumbridge & Draynor Hard", VarbitID.LUMBRIDGE_HARD_COUNT, VarbitID.LUMBRIDGE_DIARY_HARD_COMPLETE),
		new Tier("Lumbridge & Draynor Elite", VarbitID.LUMBRIDGE_ELITE_COUNT, VarbitID.LUMBRIDGE_DIARY_ELITE_COMPLETE),
		new Tier("Morytania Easy", VarbitID.MORYTANIA_EASY_COUNT, VarbitID.MORYTANIA_DIARY_EASY_COMPLETE),
		new Tier("Morytania Medium", VarbitID.MORYTANIA_MED_COUNT, VarbitID.MORYTANIA_DIARY_MEDIUM_COMPLETE),
		new Tier("Morytania Hard", VarbitID.MORYTANIA_HARD_COUNT, VarbitID.MORYTANIA_DIARY_HARD_COMPLETE),
		new Tier("Morytania Elite", VarbitID.MORYTANIA_ELITE_COUNT, VarbitID.MORYTANIA_DIARY_ELITE_COMPLETE),
		new Tier("Varrock Easy", VarbitID.VARROCK_EASY_COUNT, VarbitID.VARROCK_DIARY_EASY_COMPLETE),
		new Tier("Varrock Medium", VarbitID.VARROCK_MED_COUNT, VarbitID.VARROCK_DIARY_MEDIUM_COMPLETE),
		new Tier("Varrock Hard", VarbitID.VARROCK_HARD_COUNT, VarbitID.VARROCK_DIARY_HARD_COMPLETE),
		new Tier("Varrock Elite", VarbitID.VARROCK_ELITE_COUNT, VarbitID.VARROCK_DIARY_ELITE_COMPLETE),
		new Tier("Wilderness Easy", VarbitID.WILDERNESS_EASY_COUNT, VarbitID.WILDERNESS_DIARY_EASY_COMPLETE),
		new Tier("Wilderness Medium", VarbitID.WILDERNESS_MED_COUNT, VarbitID.WILDERNESS_DIARY_MEDIUM_COMPLETE),
		new Tier("Wilderness Hard", VarbitID.WILDERNESS_HARD_COUNT, VarbitID.WILDERNESS_DIARY_HARD_COMPLETE),
		new Tier("Wilderness Elite", VarbitID.WILDERNESS_ELITE_COUNT, VarbitID.WILDERNESS_DIARY_ELITE_COMPLETE),
		new Tier("Western Provinces Easy", VarbitID.WESTERN_EASY_COUNT, VarbitID.WESTERN_DIARY_EASY_COMPLETE),
		new Tier("Western Provinces Medium", VarbitID.WESTERN_MED_COUNT, VarbitID.WESTERN_DIARY_MEDIUM_COMPLETE),
		new Tier("Western Provinces Hard", VarbitID.WESTERN_HARD_COUNT, VarbitID.WESTERN_DIARY_HARD_COMPLETE),
		new Tier("Western Provinces Elite", VarbitID.WESTERN_ELITE_COUNT, VarbitID.WESTERN_DIARY_ELITE_COMPLETE)
	);

	private static final Set<Integer> TRACKED = ALL.stream()
		.flatMap(tier -> Stream.of(tier.count, tier.complete)).collect(Collectors.toUnmodifiableSet());

	private DiaryTiers() { }

	static void desertHardTasks(Client client, Integer observedCount, Map<String, Object> rows, Set<String> unread) {
		Integer bits = null;
		if (observedCount != null && observedCount >= 0 && observedCount <= 10) {
			try {
				int first = client.getServerVarpValue(VarPlayerID.DESERT_ACHIEVEMENT_DIARY);
				int second = client.getServerVarpValue(VarPlayerID.DESERT_ACHIEVEMENT_DIARY2);
				int observed = (first >>> 24) | ((second & 3) << 8);
				if (Integer.bitCount(observed) == observedCount) bits = observed;
			} catch (RuntimeException unavailable) {
				// An unread word cannot be treated as an unfinished task.
			}
		}
		for (int task = 1; task <= 10; task++) {
			String key = "Desert Hard:task:" + task;
			if (bits == null) unread.add(key);
			else rows.put(key, (bits & (1 << (task - 1))) != 0);
		}
	}

	static Boolean completion(int varbit, int value) {
		int maximum = LEGACY_COMPLETION.contains(varbit) ? 2 : 1;
		return value < 0 || value > maximum ? null : value == maximum;
	}

	static boolean changed(int varbit) {
		return TRACKED.contains(varbit);
	}
}
