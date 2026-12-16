package com.feralenterprises.raccoon.playtest.r02.shared;

import com.feralenterprises.raccoon.playtest.r02.fixture.ArchiveRecord;
import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.EncounterDef;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Optional;
import java.util.OptionalLong;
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

    /** Quantities retain their custody. Imported lifetime windows may include the same TPT sessions. */
    public static final class Progress {
        public final RareDropTable.Drop drop;
        public final long recorded, imported, currentSession, physical;
        public final Evidence<Boolean> log;
        public final Evidence<Integer> logQuantity;
        public final Optional<DropOdds.Result> historical;

        private Progress(RareDropTable.Drop drop, long recorded, long imported, long currentSession, long physical,
                Evidence<Boolean> log, Evidence<Integer> logQuantity, Optional<DropOdds.Result> historical) {
            this.drop = drop;
            this.recorded = recorded;
            this.imported = imported;
            this.currentSession = currentSession;
            this.physical = physical;
            this.log = log;
            this.logQuantity = logQuantity;
            this.historical = historical;
        }

        /** A conservative lower bound, including overlap between saved and current receipts during a refresh. */
        public OptionalLong observed() {
            long lower = Math.max(recorded, Math.max(imported, currentSession));
            return lower > 0 ? OptionalLong.of(lower) : OptionalLong.empty();
        }

        public String recordedLabel() {
            if (observed().isPresent()) return "Drop recorded ×" + observed().getAsLong();
            if (logQuantity.hasValue() && logQuantity.value() > 0) return "Log quantity ×" + logQuantity.value();
            return "Obtained quantity unknown";
        }

        public String logLabel() {
            if (!log.hasValue() || (!log.value() && log.status() == com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus.STALE))
                return "Log unknown";
            if (!log.value()) return "Log missing";
            return "Log obtained" + (logQuantity.hasValue() && logQuantity.value() > 0 ? " ×" + logQuantity.value() : "");
        }
    }

    public static List<RareDropTable.Encounter> tables(String name) {
        RareDropTable.Encounter exact = RareDropTable.encounter(name)
            .orElseGet(() -> RareDropTable.nonOutfitterEncounter(name).orElse(null));
        if (exact != null) return List.of(exact);
        var matched = BY_BOSS.get(normalize(name));
        if (matched != null) return matched;
        return RareDropTable.all().stream().filter(table -> normalize(table.encounter()).equals(normalize(name)))
            .collect(Collectors.toList());
    }

    public static String activeBoss(RouteContext context) {
        ActivityFeed.View view = context.activityFeed().view();
        return view != null && view.account.equals(context.snapshot().scope().account())
            && view.activityId.startsWith("boss:") ? view.activityId.substring("boss:".length()) : null;
    }

    public static List<Progress> liveDrops(RouteContext context) {
        String key = activeBoss(context);
        return key == null ? List.of() : progress(context, key).stream().filter(row -> row.currentSession > 0)
            .collect(Collectors.toList());
    }

    public static List<Progress> progress(RouteContext context, String key) {
        var snapshot = context.snapshot();
        if (!snapshot.scope().signedIn()) return List.of();
        var encounter = context.registry().encounter(key).orElse(null);
        if (encounter == null) return List.of();
        List<RareDropTable.Encounter> tables = tables(encounter.name());
        if (tables.isEmpty()) return List.of();
        Map<Integer, Long> trips = new TreeMap<>(), logins = new TreeMap<>();
        // Login history can contain recorded trips. Retain the stronger item-specific lower bound,
        // including older acquisitions present only in the login archive.
        for (ArchiveRecord record : snapshot.archive()) {
            Map<Integer, Long> totals = record.activityKey() == null ? logins : trips;
            record.lootBySource().forEach((label, items) -> {
                if (matchesLabel(encounter, label)) items.forEach((id, quantity) -> totals.merge(id, quantity, Long::sum));
            });
        }

        ActivityFeed.View view = context.activityFeed().view();
        Map<Integer, Long> current = view != null && snapshot.scope().account().equals(view.account)
            && view.activityId.equals("boss:" + key) ? view.bossLoot : Map.of();
        Map<Integer, RareDropTable.Drop> drops = new LinkedHashMap<>();
        for (var table : tables) for (var drop : table.drops()) drops.putIfAbsent(drop.itemId(), drop);
        List<Progress> rows = new ArrayList<>();
        for (var drop : drops.values()) {
            Set<Integer> variants = RareDropTable.equivalentIds(drop.itemId());
            long imported = snapshot.importedLoot().stream()
                .filter(row -> matches(encounter, row.type(), row.name()))
                .mapToLong(row -> quantity(row.items(), variants)).max().orElse(0);
            long physical = 0;
            for (Container container : List.of(Container.BANK, Container.INVENTORY, Container.EQUIPMENT)) {
                var contents = snapshot.container(container);
                if (contents != null && contents.state() == ContainerState.CURRENT)
                    physical += quantity(contents.items(), variants);
            }
            Evidence<Boolean> log = snapshot.collectionItemStatus(drop.itemId());
            if (!log.hasValue() || !log.value()) {
                for (int variant : variants) {
                    var status = snapshot.collectionItemStatus(variant);
                    if (status.hasValue() && status.value()) { log = status; break; }
                }
            }
            rows.add(new Progress(drop, Math.max(quantity(trips, variants), quantity(logins, variants)), imported, quantity(current, variants), physical,
                log, snapshot.collectionQuantity(drop.itemId()), DropOdds.forAccount(context, key, drop.itemId())));
        }
        return List.copyOf(rows);
    }

    public static boolean matches(EncounterDef encounter, String type, String source) {
        if (!"NPC".equals(type) && !"EVENT".equals(type)) return false;
        var spec = Bosses.byGameName(source);
        if (spec != null && encounter.key().equals(spec.key)) return true;
        String name = normalize(source);
        return name.equals(normalize(encounter.name())) || name.equals(normalize(encounter.key()))
            || ("barrows".equals(encounter.key()) && "barrowschests".equals(name));
    }

    private static boolean matchesLabel(EncounterDef encounter, String label) {
        int split = label.indexOf(" / ");
        return split > 0 && matches(encounter, label.substring(0, split), label.substring(split + 3));
    }

    private static long quantity(Map<Integer, Long> items, Set<Integer> variants) {
        return variants.stream().mapToLong(id -> items.getOrDefault(id, 0L)).sum();
    }

    public static List<Drop> observed(ArchiveRecord record, String bossName) {
        Map<Integer, Drop> observed = new TreeMap<>();
        for (var source : record.lootBySource().entrySet()) {
            String label = source.getKey();
            if (!label.startsWith("NPC / ") && !label.startsWith("EVENT / ")) continue;
            String sourceName = label.substring(label.indexOf(" / ") + 3);
            var spec = Bosses.byGameName(sourceName);
            String boss = spec == null ? sourceName : spec.name;
            if (bossName != null && !normalize(boss).equals(normalize(bossName))) continue;
            for (var encounter : tables(boss)) {
                for (var drop : encounter.drops()) {
                    long quantity = quantity(source.getValue(), RareDropTable.equivalentIds(drop.itemId()));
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
        return name.strip().toLowerCase(Locale.ROOT).replaceFirst("^the ", "").replaceAll("[^a-z0-9]+", "");
    }
}
