package com.feralenterprises.raccoon.playtest.r02.shared;

import com.feralenterprises.raccoon.playtest.r02.fixture.ArchiveRecord;
import gg.feral.burrow.core.RareDropTable;
import gg.feral.burrow.core.activity.Bosses;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** Notable equipment and pet drops witnessed by an encounter's own saved loot. */
public final class BossAcquisitions {
    private static final Map<String, List<RareDropTable.Encounter>> BY_BOSS = RareDropTable.all().stream()
        .collect(Collectors.groupingBy(encounter -> normalize(encounter.boss())));
    private static final Comparator<Drop> ORDER = Comparator.comparing((Drop drop) -> drop.name).thenComparingInt(drop -> drop.id);

    private BossAcquisitions() { }

    public static final class Drop {
        public final int id;
        public final String name;
        public final long quantity;

        Drop(int id, String name, long quantity) {
            this.id = id;
            this.name = name;
            this.quantity = quantity;
        }
    }

    public static List<Drop> observed(ArchiveRecord record, String bossName) {
        Map<Integer, Drop> observed = new TreeMap<>();
        for (var source : record.lootBySource().entrySet()) {
            String label = source.getKey();
            if (!label.startsWith("NPC / ") && !label.startsWith("EVENT / ")) continue;
            String sourceName = label.substring(label.indexOf(" / ") + 3);
            var spec = Bosses.byGameName(sourceName);
            String boss = normalize(spec == null ? sourceName : spec.name);
            if (bossName != null && !boss.equals(normalize(bossName))) continue;
            for (var encounter : BY_BOSS.getOrDefault(boss, List.of())) {
                for (var drop : encounter.drops()) {
                    Set<Integer> ids = RareDropTable.equivalentIds(drop.itemId());
                    long quantity = ids.stream().mapToLong(id -> source.getValue().getOrDefault(id, 0L)).sum();
                    if (quantity > 0) {
                        Drop value = new Drop(drop.itemId(), drop.name(), quantity);
                        observed.merge(value.id, value, (first, next) -> first.quantity >= next.quantity ? first : next);
                    }
                }
            }
        }
        return observed.values().stream().sorted(ORDER).collect(Collectors.toList());
    }

    private static String normalize(String name) {
        return name.strip().toLowerCase(Locale.ROOT);
    }
}
