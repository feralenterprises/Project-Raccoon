package com.feralenterprises.raccoon.playtest.r02.combat;

import com.feralenterprises.raccoon.playtest.r02.fixture.*;
import com.feralenterprises.raccoon.playtest.r02.host.RuneLiteLootArchive;
import com.feralenterprises.raccoon.playtest.r02.panel.outfit.CombatCatalog;
import com.feralenterprises.raccoon.playtest.r02.shared.*;
import gg.feral.burrow.core.RareDropTable;
import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.swing.SwingUtilities;

/** Production acquisition, archived imports and live boss receipt propagation with independent expectations. */
public final class UnifiedLootProgressTest {
    private static final Instant AT = Instant.parse("2026-12-15T00:00:00Z");
    private static final AccountScope A = AccountScope.of("live-0123456789ab", 1);
    private static final AccountScope B = AccountScope.of("live-fedcba987654", 2);
    private static final Registry REGISTRY = new Registry(List.of(), List.of(
        new EncounterDef("scurrius", "Scurrius", "", "", "scurrius"),
        new EncounterDef("brutus", "Brutus", "", "", "brutus"),
        new EncounterDef("zulrah", "Zulrah", "", "", "zulrah")));

    private static void check(boolean input, String reason) {
        if (!input) throw new AssertionError(reason);
    }

    private static RouteContext context(FixtureSnapshot snapshot, ActivityFeed feed) {
        CombatAdvisor odds = (CombatAdvisor) Proxy.newProxyInstance(CombatAdvisor.class.getClassLoader(),
            new Class<?>[] {CombatAdvisor.class}, (proxy, method, args) -> {
                if ("dropOdds".equals(method.getName())) return (DropOdds) BurrowDropOdds::byKills;
                throw new AssertionError("Unexpected advisor call: " + method.getName());
            });
        return (RouteContext) Proxy.newProxyInstance(RouteContext.class.getClassLoader(), new Class<?>[] {RouteContext.class},
            (proxy, method, args) -> {
                switch (method.getName()) {
                    case "snapshot": return snapshot;
                    case "registry": return REGISTRY;
                    case "activityFeed": return feed;
                    case "combatAdvisor": return odds;
                    default: throw new AssertionError("Unexpected context call: " + method.getName());
                }
            });
    }

    private static BossAcquisitions.Progress row(RouteContext context, String key, int id) {
        return BossAcquisitions.progress(context, key).stream().filter(r -> r.drop.itemId() == id).findFirst().orElseThrow();
    }

    private static ArchiveRecord record(String id, String boss, String name, Integer item, long quantity) {
        return new ArchiveRecord(id, boss, boss, name, ArchiveRecord.Kind.COMBAT,
            AT, Evidence.unknown(), Evidence.unknown(), Evidence.count(6, AT, "receipt"),
            Evidence.unknown(), "kills", Evidence.unknown(), Evidence.unknown(), Evidence.unknown(), "",
            Map.of(), Map.of(), Map.of("NPC / " + name, Map.of(item, quantity)), Map.of(), Map.of(), Map.of());
    }

    public static void main(String[] args) throws Exception {
        var source = RuneLiteLootArchive.inspect(Map.of("drops_NPC_Scurrius",
            "{\"type\":\"NPC\",\"name\":\"Scurrius\",\"kills\":174,\"drops\":[28798,4,2134,90,532,170]}"));
        byte[] saved = RuneLiteLootArchive.encode(source, null);
        var retained = RuneLiteLootArchive.decode(saved);
        check(RuneLiteLootArchive.encode(source, saved) == saved, "Repeat import changed the archive");
        check(RuneLiteLootArchive.lastUpdated(saved) != null, "Import timestamp did not persist");
        check(source.results(retained, true).contains("Duplicate records prevented: 1"), "Missing idempotency receipt");
        var rat = FixtureSnapshot.builder(A).officialKc("scurrius", Evidence.count(170, AT, "Game chat count"))
            .importedLoot(retained).archive(Evidence.verified(true, AT, "Session archive"), List.of(record("rat-trip", "scurrius", "Scurrius", 28798, 3),
                record("login", null, "Scurrius", 28798, 3))).build();
        var cow = FixtureSnapshot.builder(A).officialKc("brutus", Evidence.count(461, AT, "Game chat count"))
            .archive(Evidence.verified(true, AT, "Session archive"), List.of(record("cow-trip", "brutus", "Brutus", 33093, 1)))
            .container(new ContainerObservation(Container.BANK, ContainerState.CURRENT, AT, "Open bank", Map.of(33096, 1L)))
            .build();

        SwingUtilities.invokeAndWait(() -> {
            var ratContext = context(rat, ActivityFeed.NONE);
            var spine = row(ratContext, "scurrius", 28798);
            var pet = row(ratContext, "scurrius", 28801);
            check(rat.officialKc("scurrius").value() == 170 && retained.get(0).encounters() == 174, "Tracker became official KC");
            check(spine.recorded == 3 && spine.imported == 4 && spine.observed().orElseThrow() == 4, "Overlap inflated quantity");
            check("1/33".equals(spine.drop.rateText()) && spine.historical.isEmpty(), "Spine eligibility was assumed");
            check("1/3,000".equals(pet.drop.rateText()) && pet.drop.condition().contains("MVP/solo")
                && pet.historical.isEmpty() && pet.observed().isEmpty(), "MVP roll or lifetime absence invented");
            var slippers = row(context(cow, ActivityFeed.NONE), "brutus", 33093);
            check(slippers.observed().orElseThrow() == 1 && slippers.physical == 1 && !slippers.log.hasValue(),
                "Cow slippers custody and Collection Log were conflated");
            check(slippers.historical.orElseThrow().byKc.contains("95.4%"), "Brutus 461 eligible kills");
            var officialOnly = FixtureSnapshot.builder(A).collectionItemStatus(33093, Evidence.verified(true, AT, "Collection Log"))
                .collectionQuantity(33093, Evidence.count(3, AT, "Collection Log")).build();
            var logged = row(context(officialOnly, ActivityFeed.NONE), "brutus", 33093);
            check(logged.observed().isEmpty() && logged.log.value() && logged.logQuantity.value() == 3
                && logged.physical == 0 && logged.historical.isEmpty() && logged.drop.rateText().equals("1/150"),
                "Collection Log fed physical or observed acquisition counts");
        });

        var live = new BurrowActivityFeed((event, detail) -> { });
        live.login(A.account(), 0);
        live.chat(10, "kc-461", "Your Brutus kill count is: 461.");
        live.loot(11, "NPC", "Brutus", 1, Map.of(33096, 1), Map.of(33096, "Cow slippers"));
        SwingUtilities.invokeAndWait(() -> {
            var onActivity = context(cow, live);
            var current = row(onActivity, "brutus", 33093);
            check(current.currentSession == 1 && current.observed().orElseThrow() == 1, "Live receipt did not propagate");
            check(current.historical.orElseThrow().byKc.equals(DropOdds.forAccount(onActivity, "brutus", 33093).orElseThrow().byKc),
                "Activity and Chronicle odds disagree");
            var other = context(FixtureSnapshot.builder(B).build(), live);
            check(row(other, "brutus", 33093).currentSession == 0, "Another account received live loot");
            check(BossAcquisitions.progress(context(FixtureSnapshot.builder(AccountScope.signedOut(3)).build(), live),"brutus").isEmpty(),
                "Signed-out acquisition scope retained");
        });
        live.close();
        System.out.println("Unified loot acquired, log, possession, rates, and account isolation verified");
        coverage();
    }

    private static void coverage() throws Exception {
        var catalog = CombatCatalog.bundled();
        check(catalog.encounters().size() == 60, "Incomplete Chronicle encounter audit");
        for (var encounter : catalog.encounters()) {
            var tables = BossAcquisitions.tables(encounter.name);
            long modelled = encounter.rewards.stream().filter(reward -> reward.id != null
                && BurrowDropOdds.byKills(encounter.key, reward.id, 1).isPresent()).count();
            var ids = new java.util.HashSet<Integer>();
            tables.forEach(table -> table.drops().forEach(drop -> ids.addAll(RareDropTable.equivalentIds(drop.itemId()))));
            long catalogRates = encounter.rewards.stream().filter(item -> item.id != null && ids.contains(item.id)).count();
            var sources = tables.stream().map(table -> table.wikiUrl() + " (reviewed " + RareDropTable.readDate(table.boss()) + ")")
                .collect(java.util.stream.Collectors.joining("; "));
            var issues = new java.util.LinkedHashSet<String>();
            tables.forEach(table -> {
                if (!table.rateNote().isEmpty()) issues.add(table.rateNote());
                issues.addAll(table.notModelled());
                issues.addAll(table.gaps());
                table.drops().forEach(drop -> { if (drop.condition() != null) issues.add(drop.condition()); });
            });
            if (tables.isEmpty()) issues.add("No trusted rate rows linked");
            else if (modelled < encounter.rewards.size()) issues.add("Historical eligibility or probability model unavailable for some or all drops");
            System.out.printf(Locale.ROOT, "DROP-AUDIT|%s|%d|%d|%d|%s|%s%n", encounter.key,
                encounter.rewards.size(), catalogRates, modelled, sources, String.join("; ", issues));
        }
    }
}
