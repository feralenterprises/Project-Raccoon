package com.feralenterprises.raccoon.playtest.r02.combat;

import com.feralenterprises.raccoon.playtest.r02.fixture.ArchiveRecord;
import com.feralenterprises.raccoon.playtest.r02.fixture.EncounterDef;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.ImportedLoot;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import com.feralenterprises.raccoon.playtest.r02.host.AccountStore;
import com.feralenterprises.raccoon.playtest.r02.host.RuneLiteLootArchive;
import gg.feral.burrow.core.CompletedSessionHistory;
import gg.feral.burrow.core.CompletedSessionHistory.Drop;
import gg.feral.burrow.core.CompletedSessionHistory.FeedState;
import gg.feral.burrow.core.CompletedSessionHistory.RaeunSession;
import gg.feral.burrow.core.CompletedSessionHistory.Summary;
import gg.feral.burrow.core.SupplyUseTracker;
import gg.feral.burrow.core.activity.CurrentActivitySnapshot;
import gg.feral.burrow.core.activity.CurrentActivityText;
import gg.feral.burrow.core.ActivityTotals;
import java.time.LocalDate;
import gg.feral.burrow.core.activity.RaeunAdapter;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.function.LongSupplier;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;

/** Burrow login ledger adapted to the existing account worker and immutable R02 snapshot. */
final class SessionRecorder {
    private static final String SOURCE = "Raccoon session ledger";
    private static final int ROW_LIMIT = 2048;
    private final AccountStore store;
    private final BurrowActivityFeed.SessionFiles files;
    private final Runnable refresh;
    private final BiConsumer<String, String> diagnostics;
    private final LongSupplier clock;
    private final Map<String, String> encounters = new LinkedHashMap<>();
    private final Map<String, String> encounterNames = new LinkedHashMap<>();
    private final AtomicBoolean posted = new AtomicBoolean();
    private final SupplyUseTracker supplies = new SupplyUseTracker();
    private volatile Login active;
    private CompletableFuture<Void> lastWrite = CompletableFuture.completedFuture(null);

    SessionRecorder(AccountStore store, Registry registry, Runnable refresh, BiConsumer<String, String> diagnostics,
            LongSupplier clock) {
        this(store, registry, refresh, diagnostics, clock, null);
    }

    SessionRecorder(AccountStore store, Registry registry, Runnable refresh, BiConsumer<String, String> diagnostics,
            LongSupplier clock, BurrowActivityFeed.SessionFiles files) {
        this.store = store;
        this.files = files;
        this.refresh = refresh;
        this.diagnostics = diagnostics;
        this.clock = clock;
        for (EncounterDef encounter : registry.encounters()) {
            // Chest, raid and minigame quantities carry their own units.
            if (encounter.key().equals("barrows")) continue;
            encounterNames.put(encounter.key(), encounter.name());
            encounters.put(normalize(encounter.name()), encounter.key());
            for (String key : encounter.kcKeys()) encounters.put(normalize(key), encounter.key());
        }
    }

    void login(String account) {
        if (!account.matches("live-[0-9a-f]{12}")) return;
        Login current = active;
        if (current != null && current.account.equals(account)) return;
        finish(CompletedSessionHistory.INTERRUPTED);
        Login opened = new Login(account, clock.getAsLong());
        active = opened;
        publish(opened);
        load(opened);
    }

    private void load(Login login) {
        if (login.loading || login.records != null) return;
        login.loading = submit(false, storage -> {
            try {
                CompletedSessionHistory history = storage.open(login.account);
                if (history.loadState() != CompletedSessionHistory.LoadState.RECOVERED_EMPTY) {
                    login.records = project(history.newestFirst());
                }
            } catch (IOException | RuntimeException failure) {
                note("read", failure);
            }
            try {
                login.totals = ActivityTotals.decode(storage.mergeActivity(login.account, null));
            } catch (IOException | RuntimeException failure) {
                note("activity totals read", failure);
            }
            try {
                login.imported = storage.readLoot(login.account);
                login.lootUpdated = storage.lootUpdated(login.account);
            } catch (IOException | RuntimeException failure) {
                note("loot import read", failure);
            }
            notifyRefresh();
        });
    }

    Instant lootUpdated(String account) {
        Login login = active;
        return login != null && login.account.equals(account) ? login.lootUpdated : null;
    }

    List<ImportedLoot> importedLoot(String account) {
        Login login = active;
        return login != null && login.account.equals(account) ? login.imported : List.of();
    }

    void preview(String account, Map<String, String> raw, Consumer<RuneLiteLootArchive.Preview> callback) {
        Login login = active;
        if (login == null || !login.account.equals(account) || !submit(false, storage -> {
            RuneLiteLootArchive.Preview preview;
            try { preview = RuneLiteLootArchive.inspect(raw); }
            catch (IllegalArgumentException invalid) { preview = null; }
            RuneLiteLootArchive.Preview captured = preview;
            SwingUtilities.invokeLater(() -> callback.accept(active == login ? captured : null));
        })) SwingUtilities.invokeLater(() -> callback.accept(null));
    }

    void importLoot(String account, RuneLiteLootArchive.Preview preview, java.util.function.BooleanSupplier current, Consumer<Boolean> callback) {
        Login login = active;
        if (login == null || !login.account.equals(account) || !submit(false, storage -> {
            boolean saved = false;
            if (active == login && current.getAsBoolean()) {
                try {
                    storage.writeLoot(account, preview);
                    login.imported = storage.readLoot(account);
                    login.lootUpdated = storage.lootUpdated(account);
                    saved = true;
                    notifyRefresh();
                } catch (IOException | RuntimeException failure) {
                    note("loot import write", failure);
                }
            }
            boolean result = saved;
            SwingUtilities.invokeLater(() -> callback.accept(active == login && result));
        })) SwingUtilities.invokeLater(() -> callback.accept(false));
    }

    CompletableFuture<Void> finish(String terminal) {
        Login ended = active;
        active = null;
        supplies.clear();
        if (ended == null) return lastWrite;
        notifyRefresh();
        if (ended.ticks == 0 && ended.xp.isEmpty() && ended.drops.isEmpty() && ended.supplies.isEmpty()
                && ended.verifiedKills.isEmpty() && ended.encounters.isEmpty()) return lastWrite;
        Summary summary = summary(ended, terminal);
        CompletableFuture<Void> receipt = new CompletableFuture<>();
        Consumer<BurrowActivityFeed.SessionFiles> write = storage -> {
            try {
                flushTotals(ended, storage, ended.terminalActivities, ended.terminalDate);
                storage.open(ended.account).commit(summary);
            } catch (IOException | RuntimeException failure) {
                note("write", failure);
            } finally {
                receipt.complete(null);
            }
        };
        if (submit(true, write) || submit(false, write)) lastWrite = receipt;
        else diagnostics.accept("sessions", "terminal write declined");
        return lastWrite;
    }

    private boolean submit(boolean terminal, Consumer<BurrowActivityFeed.SessionFiles> work) {
        if (files != null) {
            Runnable job = () -> work.accept(files);
            return terminal ? store.submitFinalStorageWork(job) : store.submitStorageWork(job);
        }
        Consumer<java.nio.file.Path> job = dir -> work.accept(new BurrowActivityFeed.SessionFiles() {
            @Override public CompletedSessionHistory open(String account) throws IOException {
                return CompletedSessionHistory.open(dir.resolve("sessions"), account);
            }
            @Override public List<ImportedLoot> readLoot(String account) throws IOException {
                return RuneLiteLootArchive.load(dir.resolve("sessions"), account);
            }
            @Override public void writeLoot(String account, RuneLiteLootArchive.Preview preview) throws IOException {
                RuneLiteLootArchive.save(dir.resolve("sessions"), account, preview);
            }
        });
        return terminal ? store.submitFinalIntelligenceWork(job) : store.submitIntelligenceWork(job);
    }

    void xp(String skill, long delta) {
        Login login = active;
        if (login != null && delta > 0) {
            login.xp.merge(skill, delta, Long::sum);
            goalChanged(login, "xp:" + skill.toLowerCase(Locale.ROOT));
        }
    }

    void tick(String activity) {
        Login login = active;
        if (login == null) return;
        login.ticks++;
        login.lastObserved = Math.max(login.lastObserved, clock.getAsLong());
        login.activity = activity;
        boolean periodic = login.ticks % 10 == 1;
        if (periodic) load(login);
        if (periodic || login.goalCountersChanged) publish(login);
    }

    void observeCourse(CurrentActivitySnapshot snapshot) {
        Login login = active;
        if (login == null || snapshot.course() == null) return;
        observeGoalCourse(login, snapshot);
        login.courseFirstSeen.putIfAbsent(snapshot.sessionId(), Math.max(login.lastObserved, clock.getAsLong()));
        if (login.courseFirstSeen.size() > 200) login.courseFirstSeen.remove(login.courseFirstSeen.keySet().iterator().next());
    }

    private void observeGoalCourse(Login login, CurrentActivitySnapshot snapshot) {
        long laps = snapshot.course().laps;
        long treasure = snapshot.lootQuantity(RaeunAdapter.SUNKEN_TREASURE);
        long[] prior = login.courseGoalCounters.computeIfAbsent(snapshot.sessionId(), id -> {
            login.goalCountersChanged = true;
            return new long[2];
        });
        if (laps > prior[0]) goalChanged(login, "raeun:laps");
        if (treasure > prior[1]) goalChanged(login, "raeun:treasure");
        login.goalLaps += Math.max(0, laps - prior[0]);
        login.goalTreasure += Math.max(0, treasure - prior[1]);
        prior[0] = Math.max(prior[0], laps);
        prior[1] = Math.max(prior[1], treasure);
    }

    void pause() {
        supplies.clear();
        Login login = active;
        if (login != null) login.countBaselines.clear();
    }

    /** Session-end local day follows the legacy CurrentActivityFeed. Never infer counts from XP or login duration. */
    void observedHistory(List<CurrentActivitySnapshot> records) {
        Login login = active;
        if (login == null || records.isEmpty() || records.get(0).sessionId().equals(login.queuedSession)) return;
        LocalDate day = LocalDate.now();
        if (submit(false, storage -> flushTotals(login, storage, records, day)))
            login.queuedSession = records.get(0).sessionId();
    }

    private void flushTotals(Login login, BurrowActivityFeed.SessionFiles storage,
            List<CurrentActivitySnapshot> records, LocalDate day) {
        if (records.isEmpty()) return;
        try {
            byte[] saved = storage.mergeActivity(login.account, previous -> {
                ActivityTotals merged = ActivityTotals.decode(previous);
                boolean changed = false;
                try {
                    for (CurrentActivitySnapshot ended : records) changed |= merged.record(ended, day);
                } catch (IOException failure) {
                    throw new java.io.UncheckedIOException(failure);
                }
                return changed ? merged.encode() : previous;
            });
            login.totals = ActivityTotals.decode(saved);
        } catch (IOException | RuntimeException failure) {
            login.totals = null;
            note("activity totals write", failure);
        }
    }

    CurrentActivityText.View withTotals(CurrentActivityText.View text, CurrentActivitySnapshot snapshot) {
        Login login = active;
        ActivityTotals totals = login == null ? null : login.totals;
        if (totals == null || !text.visible() || snapshot.inactive() || snapshot.sessionId().isEmpty()) return text;
        ActivityTotals.Totals live = totals.recorded(snapshot.sessionId()) ?
            ActivityTotals.Totals.EMPTY : ActivityTotals.of(snapshot);
        return CurrentActivityText.withTotals(text, snapshot,
            totals.day(snapshot.activityId(), LocalDate.now()).plus(live), totals.allTime(snapshot.activityId()).plus(live));
    }

    void activities(List<CurrentActivitySnapshot> records) {
        Login login = active;
        if (login == null) return;
        login.terminalDate = LocalDate.now();
        login.terminalActivities = List.copyOf(records);
        for (CurrentActivitySnapshot activity : records) {
            if (activity.activeSeconds() > 0)
                login.activities.merge(activity.displayName(), activity.activeSeconds(), Long::sum);
            if (activity.course() != null) {
                var course = activity.course();
                Map<String, Long> xp = attributedXp(activity);
                long firstSeen = login.courseFirstSeen.getOrDefault(activity.sessionId(), login.lastObserved);
                long treasure = activity.lootQuantity(RaeunAdapter.SUNKEN_TREASURE);
                observeGoalCourse(login, activity);
                login.raeunSessions.add(new RaeunSession(activity.sessionId(), firstSeen, activity.activeSeconds(),
                    course.bestLapMillis, course.laps, course.partialLaps, course.chestOpens, xp,
                    treasure, Map.of(
                        "clicks", (long) course.courseClicks, "completed", (long) course.completedTraversals,
                        "fast", (long) course.fastObstacles, "slow", (long) course.slowGaps,
                        "timedLaps", course.timedLaps, "timedMillis", course.timedLapMillis,
                        "elapsedSeconds", activity.elapsedSeconds())));
            }
        }
    }

    static Map<String, Long> attributedXp(CurrentActivitySnapshot activity) {
        Map<String, Long> xp = new LinkedHashMap<>();
        for (var skill : activity.xp().skills()) {
            if (skill.activityXp().present() && skill.activityXp().value() > 0)
                xp.put(skill.skill(), skill.activityXp().value());
        }
        return xp;
    }

    void bossKills(Map<String, Long> rows) {
        Login login = active;
        if (login == null) return;
        rows.forEach((boss, count) -> {
            if (count <= login.verifiedKills.getOrDefault(boss, 0L)) return;
            login.verifiedKills.put(boss, count);
            goalChanged(login, "kill:" + boss);
        });
    }

    void gameCounts(String account, Map<String, Long> rows) {
        Login login = active;
        if (login == null || !login.account.equals(account)) return;
        rows.forEach((source, value) -> {
            String name = normalize(source), boss = encounters.get(name);
            if (boss == null || value < 0 || gg.feral.burrow.core.activity.Bosses.all().containsKey(boss)) return;
            Long before = login.countBaselines.get(name);
            if (before != null && value <= before) return;
            login.countBaselines.put(name, value);
            if (before != null && value == before + 1) {
                login.verifiedKills.merge(boss, 1L, Long::sum);
                goalChanged(login, "kill:" + boss);
            }
        });
    }

    void supplyAction(long tick, String option, int itemId, Map<Integer, Integer> before) {
        Login login = active;
        if (login != null) supplies.action(login, option, itemId, before, tick);
    }

    boolean pendingSupplies() { return supplies.pending(); }

    void observeSupplies(long tick, Map<Integer, Integer> after, boolean bankOpen) {
        Login login = active;
        if (login == null) return;
        for (SupplyUseTracker.Use use : supplies.observe(login, after, tick, bankOpen)) {
            add(login.supplies, use.itemId(), use.name(), null, 1);
        }
    }

    void loot(String type, String source, int amount, Map<Integer, Integer> items, Map<Integer, String> names) {
        Login login = active;
        if (login == null || source == null || source.isBlank() || source.length() > 250 || amount <= 0) return;
        String boss = encounters.get(normalize(source));
        if (boss != null && ("NPC".equals(type) || "EVENT".equals(type))) {
            login.encounters.merge(boss, (long) amount, Long::sum);
        }
        String label = type + " / " + source;
        items.forEach((id, quantity) -> {
            if (id > 0 && quantity > 0) add(login.drops, id, names.getOrDefault(id, "Item " + id), label, quantity);
        });
    }

    private static void add(Map<String, Drop> ledger, int id, String name, String source, long quantity) {
        String key = id + "/" + source;
        Drop previous = ledger.get(key);
        if (ledger.size() >= ROW_LIMIT && previous == null) return;
        ledger.put(key, new Drop(id, name, source, previous == null ? quantity : previous.quantity() + quantity));
    }

    void project(String account, FixtureSnapshot.Builder builder) {
        Login login = active;
        if (login == null || !login.account.equals(account)) return;
        builder.currentLogin(login.current).importedLoot(login.imported);
        List<ArchiveRecord> records = login.records;
        if (records != null) builder.archive(Evidence.verified(true, Instant.ofEpochMilli(login.started), SOURCE), records);
    }

    private void goalChanged(Login login, String metric) {
        login.goalCountersChanged = true;
        login.goalTimes.put(metric, Instant.ofEpochMilli(Math.max(login.lastObserved, clock.getAsLong())));
    }

    private void publish(Login login) {
        login.current = project(summary(login, "LIVE"), login.activity).withGoalCounters(new ArchiveRecord.GoalCounters(
            login.goalLaps, login.goalTreasure, !login.courseGoalCounters.isEmpty(), Instant.ofEpochMilli(login.lastObserved), login.goalTimes));
        login.goalCountersChanged = false;
        notifyRefresh();
    }

    private void notifyRefresh() {
        if (!posted.compareAndSet(false, true)) return;
        SwingUtilities.invokeLater(() -> {
            posted.set(false);
            refresh.run();
        });
    }

    private Summary summary(Login login, String terminal) {
        long end = terminal.equals("LIVE") || terminal.equals(CompletedSessionHistory.INTERRUPTED)
            ? login.lastObserved : Math.max(login.lastObserved, clock.getAsLong());
        return new Summary(CompletedSessionHistory.SCHEMA, login.id, login.started, end, terminal,
            login.xp.isEmpty() ? FeedState.UNAVAILABLE : FeedState.OBSERVED, login.xp,
            login.verifiedKills.isEmpty() ? FeedState.UNAVAILABLE : FeedState.OBSERVED,
            login.verifiedKills, login.encounters, List.copyOf(login.drops.values()),
            login.supplies.isEmpty() ? FeedState.UNAVAILABLE : FeedState.OBSERVED, List.copyOf(login.supplies.values()),
            List.of(), new CompletedSessionHistory.Activity(true, login.ticks, Map.of(), Map.of(), List.of(), List.of(),
                login.activities, login.raeunSessions));
    }

    private List<ArchiveRecord> project(List<Summary> summaries) {
        List<ArchiveRecord> records = new ArrayList<>(summaries.size());
        for (Summary summary : summaries) {
            for (RaeunSession session : summary.activity().raeunSessions()) records.add(projectRaeun(session));
            long laps = 0, treasure = 0;
            for (RaeunSession course : summary.activity().raeunSessions()) {
                laps += course.laps;
                treasure += course.sunkenTreasure;
            }
            records.add(project(summary, null).withGoalCounters(new ArchiveRecord.GoalCounters(
                laps, treasure, !summary.activity().raeunSessions().isEmpty(), Instant.ofEpochMilli(summary.endMillis()))));
        }
        return List.copyOf(records);
    }

    private ArchiveRecord project(Summary summary, String activity) {
        Instant at = Instant.ofEpochMilli(summary.endMillis());
        Map<Integer, Long> loot = new LinkedHashMap<>(), used = new LinkedHashMap<>();
        Map<Integer, String> names = new LinkedHashMap<>();
        Map<String, Map<Integer, Long>> sources = new LinkedHashMap<>();
        for (Drop drop : summary.drops()) {
            loot.merge(drop.itemId(), drop.quantity(), Long::sum);
            names.put(drop.itemId(), drop.itemName());
            if (drop.boss() != null) sources.computeIfAbsent(drop.boss(), key -> new LinkedHashMap<>())
                .merge(drop.itemId(), drop.quantity(), Long::sum);
        }
        for (Drop use : summary.supplies()) {
            used.merge(use.itemId(), use.quantity(), Long::sum);
            names.putIfAbsent(use.itemId(), use.itemName());
        }
        Map<String, Long> bossCounts = summary.estimatedLootEncounters(), kills = summary.verifiedKcByBoss();
        java.util.Set<String> bossKeys = new java.util.LinkedHashSet<>(bossCounts.keySet());
        bossKeys.addAll(kills.keySet());
        long count = kills.values().stream().mapToLong(Long::longValue).sum();
        String encounter = chronicleEncounter(bossKeys, kills, sources);
        String potentialTitle = bossKeys.size() == 1 ? bossKeys.iterator().next() : null;
        String note = summary.terminal().equals(CompletedSessionHistory.INTERRUPTED) ? "Ended when account identity changed." : null;
        if (!bossCounts.isEmpty()) {
            String witness = "Boss loot completions recorded by RuneLite Loot Tracker.";
            note = note == null ? witness : note + " " + witness;
        }
        if (activity == null && !summary.activity().recordedActivities().isEmpty())
            activity = summary.activity().recordedActivities().entrySet().stream()
                .filter(row -> summary.activity().raeunSessions().isEmpty() || !"Prison of Ræun".equals(row.getKey()))
                .max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
        String title = activity != null ? activity : potentialTitle == null ? "Login session"
            : encounterNames.getOrDefault(potentialTitle, "Login session");
        return new ArchiveRecord(summary.loginId(), null, encounter, title,
            ArchiveRecord.kindOf(!bossKeys.isEmpty(), activity, !summary.activity().recordedActivities().isEmpty()),
            Instant.ofEpochMilli(summary.startMillis()),
            Evidence.unavailable(), Evidence.verified(Duration.ofMillis(summary.durationMillis()), at, SOURCE),
            count > 0 ? Evidence.count((int) Math.min(count, Integer.MAX_VALUE), at, "Game chat count increments") : Evidence.unavailable(),
            Evidence.unavailable(), encounter == null ? "Verified kills" : "Kills",
            summary.xpFeed() == FeedState.OBSERVED ? Evidence.verified(summary.totalXp(), at, SOURCE) : Evidence.unavailable(),
            loot.isEmpty() ? Evidence.unavailable() : Evidence.verified(loot, at, SOURCE),
            used.isEmpty() ? Evidence.unavailable() : Evidence.verified(used, at, SOURCE),
            note, summary.xpBySkill(), bossCounts, sources, names, kills, summary.activity().recordedActivities());
    }

    private ArchiveRecord projectRaeun(RaeunSession course) {
        Instant firstSeen = Instant.ofEpochMilli(course.firstSeenMillis);
        String source = "Ræun activity session";
        long xp = course.xp.values().stream().mapToLong(Long::longValue).sum();
        String note = String.format(Locale.US, "Chests opened %,d. Unfinished laps %,d.", course.chestOpens, course.unfinishedLaps);
        if (course.traversalStats.containsKey("completed")) {
            note += String.format(Locale.US, " Observed obstacle clicks %,d. XP-matched traversals %,d (%d fast/advanced, %d slow gaps).",
                course.traversalStats.get("clicks"), course.traversalStats.get("completed"),
                course.traversalStats.get("fast"), course.traversalStats.get("slow"));
        }
        long timed = course.traversalStats.getOrDefault("timedLaps", 0L);
        if (timed > 0 && course.traversalStats.containsKey("timedMillis")) {
            long average = course.traversalStats.get("timedMillis") / timed;
            note += String.format(Locale.US, " Average of %,d timed laps %,d:%02d.%02d.",
                timed, average / 60_000, average / 1_000 % 60, average / 10 % 100);
        }
        if (course.bestLapMillis >= 0) {
            long millis = course.bestLapMillis;
            note += String.format(Locale.US, " Fastest game receipt %,d:%02d.%02d.",
                millis / 60_000, millis / 1_000 % 60, millis / 10 % 100);
        }
        Map<Integer, Long> treasure = course.sunkenTreasure > 0 ? Map.of(RaeunAdapter.SUNKEN_TREASURE, course.sunkenTreasure) : Map.of();
        String chest = "Ræun reward chest";
        return new ArchiveRecord(course.id, RaeunAdapter.ID, null, "Prison of Ræun", ArchiveRecord.Kind.SKILLING,
            firstSeen, Evidence.verified(Duration.ofSeconds(course.activeSeconds), firstSeen, source),
            course.traversalStats.getOrDefault("elapsedSeconds", -1L) < 0 ? Evidence.unavailable()
                : Evidence.verified(Duration.ofSeconds(course.traversalStats.get("elapsedSeconds")), firstSeen, source),
            Evidence.count(course.laps, firstSeen, source), Evidence.unavailable(), "Laps",
            course.xp.isEmpty() ? Evidence.unavailable() : Evidence.verified(xp, firstSeen, source),
            treasure.isEmpty() ? Evidence.unavailable() : Evidence.verified(treasure, firstSeen, chest),
            Evidence.unavailable(), note, course.xp, Map.of(), treasure.isEmpty() ? Map.of() : Map.of(chest, treasure),
            treasure.isEmpty() ? Map.of() : Map.of(RaeunAdapter.SUNKEN_TREASURE, "Sunken treasure"), Map.of(), Map.of(),
            List.of(), courseTiming(course));
    }

    private static ArchiveRecord.CourseTiming courseTiming(RaeunSession course) {
        long laps = course.traversalStats.getOrDefault("timedLaps", 0L);
        long millis = course.traversalStats.getOrDefault("timedMillis", 0L);
        long fast = course.traversalStats.getOrDefault("fast", -1L);
        long slow = course.traversalStats.getOrDefault("slow", -1L);
        // A receipt-only, partial, mixed-style or legacy sample cannot qualify for a pace comparison.
        if (laps < 1 || laps != course.laps || millis < laps || course.unfinishedLaps != 0) return null;
        ArchiveRecord.CourseTiming.Style style;
        if (fast >= laps && slow == 0) style = ArchiveRecord.CourseTiming.Style.FAST;
        else if (slow >= laps && fast == 0) style = ArchiveRecord.CourseTiming.Style.SLOW;
        else return null;
        return new ArchiveRecord.CourseTiming(style, laps, millis);
    }

    /**
     * The existing Chronicle route reads the encounter's exact units and the entire record loot ledger.
     * Mixed-login evidence remains available through the typed boss and source maps.
     */
    private String chronicleEncounter(java.util.Set<String> bosses, Map<String, Long> kills,
            Map<String, Map<Integer, Long>> sources) {
        if (bosses.size() != 1) return null;
        String boss = bosses.iterator().next();
        if (!kills.containsKey(boss)) return null;
        for (String source : sources.keySet()) {
            int split = source.indexOf(" / ");
            if (split < 0 || !boss.equals(encounters.get(normalize(source.substring(split + 3))))) return null;
        }
        return boss;
    }

    private void note(String operation, Exception failure) {
        diagnostics.accept("sessions", operation + " failed (" + failure.getClass().getSimpleName() + ")");
    }

    private static String normalize(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private static final class Login {
        final String id = UUID.randomUUID().toString();
        final String account;
        final long started;
        final Map<String, Long> xp = new LinkedHashMap<>(), encounters = new LinkedHashMap<>();
        final Map<String, Long> verifiedKills = new LinkedHashMap<>(), countBaselines = new LinkedHashMap<>();
        final Map<String, Long> activities = new LinkedHashMap<>();
        final Map<String, Long> courseFirstSeen = new LinkedHashMap<>();
        final List<RaeunSession> raeunSessions = new ArrayList<>();
        final Map<String, Drop> drops = new LinkedHashMap<>(), supplies = new LinkedHashMap<>();
        long ticks, lastObserved;
        final Map<String, Instant> goalTimes = new LinkedHashMap<>();
        final Map<String, long[]> courseGoalCounters = new LinkedHashMap<>();
        long goalLaps, goalTreasure;
        volatile ActivityTotals totals;
        String queuedSession;
        LocalDate terminalDate;
        List<CurrentActivitySnapshot> terminalActivities = List.of();
        String activity;
        boolean goalCountersChanged;
        boolean loading;
        volatile ArchiveRecord current;
        volatile List<ArchiveRecord> records;
        volatile List<ImportedLoot> imported = List.of();
        volatile Instant lootUpdated;

        Login(String account, long started) {
            this.account = account;
            this.started = started;
            this.lastObserved = started;
        }
    }
}
