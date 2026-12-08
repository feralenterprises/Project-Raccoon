package com.feralenterprises.raccoon.playtest.r02.combat;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.ArchiveRecord;
import com.feralenterprises.raccoon.playtest.r02.fixture.EncounterDef;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import com.feralenterprises.raccoon.playtest.r02.host.AccountStore;
import com.feralenterprises.raccoon.playtest.r02.host.RuneLiteLootArchive;
import gg.feral.burrow.core.CompletedSessionHistory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

public final class SessionRecoveryTest {
    private static final String A = "live-000000000001", B = "live-000000000002";

    @Test public void sessionsFollowTheAccountAndSurviveRestart() throws Exception {
        Path dir = Files.createTempDirectory("r02-session");
        AtomicLong time = new AtomicLong(1000);
        try {
            AccountStore store = new AccountStore(dir, (event, detail) -> { });
            try {
                SessionRecorder recorder = recorder(store, time);
                recorder.login(A);
                recorder.xp("Magic", 137);
                recorder.gameCounts(A, Map.of("zulrah", 10L));
                recorder.gameCounts(A, Map.of("zulrah", 11L));
                recorder.gameCounts(A, Map.of("zulrah", 10L));
                recorder.gameCounts(A, Map.of("zulrah", 11L));
                recorder.gameCounts(B, Map.of("zulrah", 12L));
                recorder.loot("NPC", "Zulrah", 1, Map.of(12934, 120), Map.of(12934, "Zulrah's scales"));
                recorder.loot("NPC", "Zulrah", 1, Map.of(12934, 120), Map.of(12934, "Zulrah's scales"));
                recorder.supplyAction(1, "Eat", 385, Map.of(385, 2));
                recorder.observeSupplies(2, Map.of(385, 1), false);
                recorder.supplyAction(2, "Eat", 385, Map.of(385, 1));
                recorder.observeSupplies(3, Map.of(), true);
                time.set(3000);
                recorder.tick("Zulrah");
                check(snapshot(recorder, B).currentLogin().isEmpty(), "current login must stay account-scoped");
                check(snapshot(recorder, A).currentLogin().orElseThrow().xp().value() == 137, "observed XP");
                recorder.finish(CompletedSessionHistory.CONFIRMED_LOGOUT);
                recorder.finish(CompletedSessionHistory.CONFIRMED_LOGOUT);
                recorder.login(B);
                recorder.tick(null);
                store.flush();
                check(snapshot(recorder, B).archive().isEmpty(), "account B has no account A history");
            } finally { store.close(); }

            AccountStore restarted = new AccountStore(dir, (event, detail) -> { });
            try {
                SessionRecorder recorder = recorder(restarted, time);
                recorder.login(A);
                restarted.flush();
                List<ArchiveRecord> archive = snapshot(recorder, A).archive();
                check(archive.size() == 1, "repeated terminal callback writes a single record");
                ArchiveRecord record = archive.get(0);
                check(record.elapsedTime().value().equals(Duration.ofSeconds(2)), "elapsed time");
                check(record.bossKills().equals(Map.of("zulrah", 1L)), "only consecutive authenticated increments");
                check(record.bossLootEncounters().equals(Map.of("zulrah", 2L)), "loot completions stay separate from kills");
                check(record.loot().equals(Map.of(12934, 240L)), "identical live drops are separate events");
                check("zulrah".equals(record.encounterKey()), "single boss with verified kills and scoped loot links to Chronicle");
                check(record.suppliesLedger().value().equals(Map.of(385, 1L)), "bank movement is not a consumed supply");
            } finally { restarted.close(); }
        } finally { deleteTree(dir); }
    }

    @Test public void loginAndArchiveCountEachAcceptedXpObservationOnce() throws Exception {
        Path dir = Files.createTempDirectory("r02-session-xp");
        AccountStore store = new AccountStore(dir, (event, detail) -> { });
        try {
            BurrowActivityFeed feed = new BurrowActivityFeed((event, detail) -> { });
            feed.attachHistory(store, new Registry(List.of(), List.of()), () -> { });
            feed.login(A, 10);
            feed.xp(10, "first", "Agility", 3, 80_508_793);
            feed.xp(10, "first", "Agility", 3, 80_508_793);
            feed.xp(9, "stale", "Agility", 100, 80_508_893);
            feed.tick(11, false, null, -1, -1, 0, -1, Map.of());

            FixtureSnapshot.Builder live = FixtureSnapshot.builder(AccountScope.of(A, 1));
            feed.projectHistory(A, live);
            check(live.build().currentLogin().orElseThrow().xpBySkill().equals(Map.of("Agility", 3L)),
                "the login projection contains only accepted observation deltas");

            feed.logout();
            feed.login(A, 12);
            store.flush();
            FixtureSnapshot.Builder restored = FixtureSnapshot.builder(AccountScope.of(A, 1));
            feed.projectHistory(A, restored);
            check(restored.build().archive().get(0).xpBySkill().equals(Map.of("Agility", 3L)),
                "persisted XP agrees with the observed login delta");
            feed.close();
        } finally {
            store.close();
            deleteTree(dir);
        }
    }

    @Test public void raeunGoalCheckpointUsesTheCorroboratedLiveAndTerminalTotals() throws Exception {
        Path dir = Files.createTempDirectory("r02-goals");
        AccountStore store = new AccountStore(dir, (event, detail) -> { });
        try {
            BurrowActivityFeedTest.Glue game = new BurrowActivityFeedTest.Glue();
            game.feed.attachHistory(store, new Registry(List.of(), List.of()), () -> { });
            game.login(A);
            game.to(1);
            game.feed.raeunInteraction(game.tick, 63570);
            game.to(2);
            game.feed.xp(game.tick, "start", "Agility", 175, 100175);
            game.to(3);
            game.feed.raeunInteraction(game.tick, 63481);
            game.to(4);
            game.feed.xp(game.tick, "chest", "Thieving", 150, 50150);
            Map<Integer, Integer> carried = Map.of(35033, 2, 995, 1000);
            game.feed.inventory(game.tick, carried, Map.of());
            game.feed.inventory(game.tick, carried, Map.of());
            game.to(5);
            game.feed.raeunInteraction(game.tick, 63583);
            game.to(50);
            game.feed.xp(game.tick, "finish", "Agility", 948, 101123);
            game.feed.raeunLapReceipt(game.tick, "receipt", "Lap duration: 1:58.20");
            game.to(51);
            FixtureSnapshot.Builder builder = FixtureSnapshot.builder(AccountScope.of(A, 1));
            game.feed.projectHistory(A, builder);
            ArchiveRecord login = builder.build().currentLogin().orElseThrow();
            check(login.goalCounters().raeunLaps == 1 && login.goalCounters().sunkenTreasure == 2,
                "one confirmed lap and two earned treasure units reach the live account checkpoint");
            game.feed.pause(game.tick);
            game.feed.resume(game.tick);
            game.to(54);
            builder = FixtureSnapshot.builder(AccountScope.of(A, 2));
            game.feed.projectHistory(A, builder);
            ArchiveRecord afterHop = builder.build().currentLogin().orElseThrow();
            check(afterHop.id().equals(login.id()) && afterHop.goalCounters().sunkenTreasure == 2,
                "hop retains the same login and does not count a repeated or preexisting inventory stack");
            game.feed.logout();
            game.login(A);
            store.flush();
            builder = FixtureSnapshot.builder(AccountScope.of(A, 3));
            game.feed.projectHistory(A, builder);
            ArchiveRecord finished = builder.build().archive().stream().filter(row -> row.id().equals(login.id())).findFirst().orElseThrow();
            check(finished.goalCounters().raeunLaps == 1 && finished.goalCounters().sunkenTreasure == 2,
                "terminal checkpoint agrees with the verified course and shares its login's stable identity");
            game.feed.close();
        } finally {
            store.close();
            deleteTree(dir);
        }
    }

    @Test public void chronicleCompatibilityRequiresVerifiedCountAndScopedLoot() throws Exception {
        Path dir = Files.createTempDirectory("r02-session-chronicle");
        AccountStore store = new AccountStore(dir, (event, detail) -> { });
        try {
            SessionRecorder recorder = recorder(store, new AtomicLong(1000));
            recorder.login(A);
            recorder.loot("NPC", "Zulrah", 1, Map.of(12934, 120), Map.of());
            recorder.tick("Zulrah");
            ArchiveRecord lootOnly = snapshot(recorder, A).currentLogin().orElseThrow();
            check(lootOnly.encounterKey() == null && !lootOnly.count().hasValue(), "unknown counts must not enter legacy Chronicle rows");
            recorder.gameCounts(A, Map.of("zulrah", 10L));
            recorder.gameCounts(A, Map.of("zulrah", 11L));
            recorder.loot("NPC", "Goblin", 1, Map.of(995, 3), Map.of());
            recorder.finish(CompletedSessionHistory.CLIENT_CLOSED).get(10, java.util.concurrent.TimeUnit.SECONDS);
            recorder.login(A);
            store.flush();
            ArchiveRecord mixed = snapshot(recorder, A).archive().get(0);
            check(mixed.encounterKey() == null && mixed.bossKills().equals(Map.of("zulrah", 1L)),
                "mixed loot remains queryable but cannot be attributed to just one boss");
        } finally {
            store.close();
            deleteTree(dir);
        }
    }

    @Test public void oneImportedAggregatePerSourceAcrossReimports() throws Exception {
        Path dir = Files.createTempDirectory("r02-loot-import");
        try {
            String key = "drops_NPC_Zulrah";
            String row = "{\"type\":\"NPC\",\"name\":\"Zulrah\",\"kills\":2,\"drops\":[12934,100,12934,50]}";
            RuneLiteLootArchive.Preview preview = RuneLiteLootArchive.inspect(Map.of(key, row,
                "drops_NPC_Invalid", "{\"type\":\"NPC\",\"name\":\"Invalid\",\"kills\":1.5,\"drops\":[]}"));
            check(preview.rows().size() == 1 && preview.skipped() == 1, "valid shape and exact integer check");
            RuneLiteLootArchive.save(dir, A, preview);
            RuneLiteLootArchive.save(dir, A, preview);
            check(RuneLiteLootArchive.load(dir, B).isEmpty(), "no cross-account import");
            var rows = RuneLiteLootArchive.load(dir, A);
            check(rows.size() == 1 && rows.get(0).encounters() == 2 && rows.get(0).items().get(12934) == 150,
                "re-import replaces the source and preserves the aggregate quantities");
            RuneLiteLootArchive.save(dir, A, RuneLiteLootArchive.inspect(Map.of(key, row.replace("100", "200"))));
            check(RuneLiteLootArchive.load(dir, A).get(0).items().get(12934) == 250, "changed source replaces the old aggregate");
        } finally { deleteTree(dir); }
    }

    private static SessionRecorder recorder(AccountStore store, AtomicLong time) {
        Registry registry = new Registry(List.of(), List.of(new EncounterDef("zulrah", "Zulrah", "Boss", null, "zulrah")));
        return new SessionRecorder(store, registry, () -> { }, (event, detail) -> { }, time::get);
    }

    private static FixtureSnapshot snapshot(SessionRecorder recorder, String account) {
        FixtureSnapshot.Builder builder = FixtureSnapshot.builder(AccountScope.of(account, 1));
        recorder.project(account, builder);
        return builder.build();
    }

    private static void deleteTree(Path root) throws Exception {
        try (var files = Files.walk(root)) {
            for (Path file : files.sorted(Comparator.reverseOrder()).toArray(Path[]::new)) Files.deleteIfExists(file);
        }
    }

    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }
}
