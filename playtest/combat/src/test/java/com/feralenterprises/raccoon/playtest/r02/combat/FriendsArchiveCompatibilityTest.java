package com.feralenterprises.raccoon.playtest.r02.combat;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.ArchiveRecord;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import com.feralenterprises.raccoon.playtest.r02.host.AccountStore;
import com.feralenterprises.raccoon.playtest.r02.panel.friends.FriendsArchiveProbe;
import com.feralenterprises.raccoon.playtest.r02.panel.friends.FriendsArchiveProbe.Saved;
import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed;
import gg.feral.burrow.core.CompletedSessionHistory;
import gg.feral.burrow.core.CompletedSessionHistory.Activity;
import gg.feral.burrow.core.CompletedSessionHistory.FeedState;
import gg.feral.burrow.core.CompletedSessionHistory.LoadState;
import gg.feral.burrow.core.CompletedSessionHistory.RaeunSession;
import gg.feral.burrow.core.CompletedSessionHistory.Summary;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;

/**
 * Feral Friends (PR #93) consumer compatibility with the ACT-02 schema 3 session archive across rollback (PR #99).
 *
 * The rollback version of {@link CompletedSessionHistory} is compiled from the byte-pinned source resource (Git blob
 * {@value #ROLLBACK_READER_BLOB}, the canonical reader) and run in a separate JVM ahead of the candidate on the
 * classpath. The candidate side uses the real archive reader and writer, the real {@link SessionRecorder} projection on
 * the account worker, and the unchanged Friends read side ({@code PetHuntEvidence}) through a test-only probe.
 * Course ids are producer-shaped ({@code prison_of_raeun-<n>-<hex8>}): distinct courses carry distinct ids, a replay
 * carries the exact id. Laps per course are distinct powers of two, so a missed or repeated course changes the total.
 * The expected total is also recomputed from the repaired reader's own typed course records (distinct ids).
 */
public final class FriendsArchiveCompatibilityTest {
    static final String ROLLBACK_READER_BLOB = "9cea3ecd66fa034ad0e85891c2eccc2a9b5a3185";
    static final String A = "live-00000000000a", B = "live-00000000000b";
    static final long T0 = 1_764_000_000_000L, MIN = 60_000L;

    static final String C1 = "prison_of_raeun-1-3fa85f64", C2 = "prison_of_raeun-2-9b2c11d0";   // candidate
    static final String C3 = "prison_of_raeun-1-7d1e0a42";                                      // rollback, counter restarted
    static final String C4 = "prison_of_raeun-1-5be9d6f3", C5 = "prison_of_raeun-2-e4407c2d";   // candidate after reopen
    static final String C6 = "prison_of_raeun-1-d2b6f084";                                      // rollback again
    // Account B's first course deliberately repeats A's C1 id with different laps: archives are per account.
    static final String B1 = C1, B2 = "prison_of_raeun-2-b0b0b0b0";

    @Test
    public void rollbackExtendedHistoryKeepsAccurateSavedLaps() throws Exception {
        Path root = Files.createTempDirectory("friends-act02-compat");
        try {
            Path store = root.resolve("store"), sessions = store.resolve("sessions");
            String previous = compilePreviousReader(root);

            // 1. Candidate writer: A has two courses, B one course whose id matches A's C1.
            commit(sessions, A, login("a-login-1", 1, 30, List.of(course(C1, 2, 1), course(C2, 15, 2))));
            commit(sessions, B, login("b-login-1", 1, 30, List.of(course(B1, 3, 64))));
            assertSaved(sessions, store, A, 3, 2);
            assertSaved(sessions, store, B, 64, 1);

            // 2. Rollback writer appends a new course and identical replays of C1 and C2 for A, and a course for B.
            rollback(previous, root, "append-1", sessions);
            FixtureSnapshot a2 = reopen(store, A, T0 + 46 * MIN);
            check(count(a2, C1) == 2 && count(a2, C2) == 2, "replayed course records reach the consumer");
            assertSaved(sessions, store, A, 7, 3);
            Saved again = FriendsArchiveProbe.squirrel(a2), twice = FriendsArchiveProbe.squirrel(a2);
            check(again.recorded == 7 && twice.recorded == 7, "repeating the same archive snapshot does not double count");
            assertSaved(sessions, store, B, 192, 2);

            // 3. Candidate writes after reopen, then the rollback writer appends again before the next reopen.
            commit(sessions, A, login("a-login-4", 50, 70, List.of(course(C4, 52, 8), course(C5, 60, 16))));
            rollback(previous, root, "append-2", sessions);
            FixtureSnapshot a3 = reopen(store, A, T0 + 90 * MIN);
            check(laps(a3, C4) == 8 && laps(a3, C5) == 16 && laps(a3, C6) == 32, "typed course laps survive the second rollback append");
            assertSaved(sessions, store, A, 63, 6);

            // 4. A -> B -> A in one client: each account sees only its own saved laps; live laps never add to saved.
            AccountStore one = new AccountStore(store, (event, detail) -> { });
            try {
                SessionRecorder recorder = recorder(one, new AtomicLong(T0 + 100 * MIN));
                recorder.login(A);
                one.flush();
                FixtureSnapshot sa = snapshot(recorder, A);
                recorder.login(B);
                one.flush();
                FixtureSnapshot sb = snapshot(recorder, B);
                check(snapshot(recorder, A).archive().isEmpty(), "A history hidden while B is signed in");
                recorder.login(A);
                one.flush();
                FixtureSnapshot sa2 = snapshot(recorder, A);
                check(FriendsArchiveProbe.squirrel(sa).recorded == 63 && FriendsArchiveProbe.squirrel(sb).recorded == 192
                    && FriendsArchiveProbe.squirrel(sa2).recorded == 63, "A->B->A saved laps 63 / 192 / 63");
                ActivityFeed.View liveA = live(A, 5), liveB = live(B, 9);
                check(FriendsArchiveProbe.liveLaps(sa2.scope(), liveA).getAsLong() == 5, "live laps are the live course only");
                check(FriendsArchiveProbe.liveLaps(sa2.scope(), liveB).isEmpty(), "another account's live course is not shown");
                check(FriendsArchiveProbe.squirrel(sa2).recorded == 63, "saved laps stay 63 with a live course present (no live+saved sum)");
            } finally { one.close(); }

            // 5. Restart.
            assertSaved(sessions, store, A, 63, 6);
            assertSaved(sessions, store, B, 192, 2);
        } finally { deleteTree(root); }
    }

    /** A same-id copy with different laps is never summed or doubled: Friends withholds the saved count. */
    @Test
    public void conflictingReplayWithholdsRatherThanAdds() throws Exception {
        Path root = Files.createTempDirectory("friends-act02-conflict");
        try {
            Path store = root.resolve("store"), sessions = store.resolve("sessions");
            String previous = compilePreviousReader(root);
            commit(sessions, A, login("a-login-1", 1, 30, List.of(course(C1, 2, 1), course(C2, 15, 2))));
            rollback(previous, root, "conflict", sessions);
            FixtureSnapshot s = reopen(store, A, T0 + 46 * MIN);
            check(count(s, C1) == 2, "conflicting replay reaches the consumer");
            Saved saved = FriendsArchiveProbe.squirrel(s);
            check(!saved.observed && saved.recorded == 0 && saved.chance.isEmpty(), "conflict withholds saved laps: " + saved.recorded);
            commit(sessions, B, login("b-login-1", 1, 30, List.of(course(B2, 3, 64))));
            check(FriendsArchiveProbe.squirrel(reopen(store, B, T0 + 47 * MIN)).recorded == 64, "A's conflict does not affect B");
        } finally { deleteTree(root); }
    }

    /** Runs in the rollback JVM with the byte-pinned previous reader first on the classpath. */
    public static final class PreviousWriter {
        public static void main(String[] args) throws Exception {
            try {
                RaeunSession.class.getField("traversalStats");
                throw new AssertionError("candidate loaded in rollback JVM");
            } catch (NoSuchFieldException expected) {
                // The previous version has no typed traversal stats.
            }
            Path sessions = Path.of(args[1]);
            CompletedSessionHistory a = CompletedSessionHistory.open(sessions, A);
            check(a.loadState() == LoadState.LOADED, "previous reader accepts candidate primary: " + a.loadState());
            switch (args[0]) {
                case "append-1": {
                    check(a.newestFirst().get(0).activity().raeunSessions().stream().mapToInt(c -> c.laps).sum() == 3,
                        "previous reader sees the candidate's base lap counts");
                    check(a.commit(login("a-login-2", 32, 45, List.of(old(C3, 40, 4)))), "rollback append C3");
                    check(a.commit(login("a-login-3", 33, 45, List.of(old(C1, 2, 1), old(C2, 15, 2)))), "rollback identical replay");
                    CompletedSessionHistory b = CompletedSessionHistory.open(sessions, B);
                    check(b.loadState() == LoadState.LOADED, "B under previous reader");
                    check(b.commit(login("b-login-2", 34, 45, List.of(old(B2, 35, 128)))), "rollback append B2");
                    break;
                }
                case "append-2":
                    check(a.newestFirst().get(0).loginId().equals("a-login-4"), "previous reader sees candidate login 4");
                    check(a.commit(login("a-login-5", 71, 80, List.of(old(C6, 72, 32)))), "rollback append C6");
                    break;
                case "conflict":
                    check(a.commit(login("a-login-2", 32, 45, List.of(old(C1, 2, 9)))), "rollback conflicting replay");
                    break;
                default: throw new IllegalArgumentException(args[0]);
            }
        }

        /** Previous-format course: no traversal stats. */
        private static RaeunSession old(String id, int minute, int laps) {
            return new RaeunSession(id, T0 + minute * MIN, 60L * laps, -1, laps, 0, 1, Map.of("agility", 100L * laps), 0);
        }
    }

    // --- candidate side -------------------------------------------------------------------------------------------

    /** Friends' saved count equals the producer's own typed laps over distinct course ids, and nothing is rated. */
    private static void assertSaved(Path sessions, Path store, String account, long laps, int courses) throws Exception {
        CompletedSessionHistory typed = CompletedSessionHistory.open(sessions, account);
        Map<String, Integer> distinct = new LinkedHashMap<>();
        for (Summary s : typed.newestFirst()) for (RaeunSession c : s.activity().raeunSessions()) distinct.putIfAbsent(c.id, c.laps);
        long oracle = distinct.values().stream().mapToLong(Integer::longValue).sum();
        FixtureSnapshot snapshot = reopen(store, account, T0 + 200 * MIN);
        Saved saved = FriendsArchiveProbe.squirrel(snapshot);
        check(distinct.size() == courses && oracle == laps, account + " producer oracle " + distinct + " expected " + laps);
        check(saved.observed && saved.recorded == laps, account + " Friends saved laps " + saved.recorded + " expected " + laps);
        check(saved.rated == 0 && saved.chance.isEmpty(), account + " no invented Ræun pet odds");
        for (String option : List.of("", "Prison of Ræun", "Ræun course", "Agility"))
            check("Unknown".equals(FriendsArchiveProbe.nextRate(snapshot, option)), "no invented Ræun next-roll rate for '" + option + "'");
        check(snapshot.archive().stream().filter(r -> r.activityKey() == null).allMatch(r -> !"Laps".equals(r.unitLabel())),
            "login aggregates never carry course laps");
    }

    private static FixtureSnapshot reopen(Path store, String account, long at) throws Exception {
        AccountStore s = new AccountStore(store, (event, detail) -> { });
        try {
            SessionRecorder recorder = recorder(s, new AtomicLong(at));
            recorder.login(account);
            s.flush();
            FixtureSnapshot snapshot = snapshot(recorder, account);
            check(snapshot.archiveAvailable().hasValue() && snapshot.archiveAvailable().value(), "archive loaded for " + account);
            return snapshot;
        } finally { s.close(); }
    }

    private static long count(FixtureSnapshot s, String id) { return s.archive().stream().filter(r -> r.id().equals(id)).count(); }

    private static int laps(FixtureSnapshot s, String id) {
        List<ArchiveRecord> rows = s.archive().stream().filter(r -> r.id().equals(id)).collect(Collectors.toList());
        check(rows.size() == 1 && rows.get(0).count().hasValue(), "one typed row for " + id);
        return rows.get(0).count().value();
    }

    private static ActivityFeed.View live(String account, int laps) {
        ActivityFeed.Course c = new ActivityFeed.Course(laps, 0, 0, 0, 0, 0, -1, 0, 0, 100, 0, 0, 0, 0, 0, false, List.of(), List.of());
        return new ActivityFeed.View(account, "Prison of Ræun", "Active", true, List.of(), List.of(), 0, "prison_of_raeun", c);
    }

    private static void commit(Path sessions, String account, Summary summary) throws Exception {
        CompletedSessionHistory history = CompletedSessionHistory.open(sessions, account);
        check(history.loadState() != LoadState.RECOVERED_EMPTY || history.newestFirst().isEmpty(), "candidate open " + history.loadState());
        check(history.commit(summary), "candidate commit " + summary.loginId());
    }

    /** Candidate-format course, with traversal stats as {@link SessionRecorder#activities} writes them. */
    private static RaeunSession course(String id, int minute, int laps) {
        return new RaeunSession(id, T0 + minute * MIN, 60L * laps, -1, laps, 0, 1, Map.of("agility", 100L * laps), 0,
            Map.of("clicks", 30L, "completed", 27L, "fast", 3L, "slow", 7L, "timedLaps", 0L, "timedMillis", 0L,
                "elapsedSeconds", 70L * laps));
    }

    static Summary login(String id, int startMinute, int endMinute, List<RaeunSession> courses) {
        long agility = 5;
        for (RaeunSession c : courses) agility += c.xp.getOrDefault("agility", 0L);
        return new Summary(3, id, T0 + startMinute * MIN, T0 + endMinute * MIN, CompletedSessionHistory.CONFIRMED_LOGOUT,
            FeedState.OBSERVED, Map.of("agility", agility), FeedState.UNAVAILABLE, Map.of(), Map.of(), List.of(),
            FeedState.UNAVAILABLE, List.of(), List.of(),
            new Activity(true, 100, Map.of(), Map.of(), List.of(), List.of(), Map.of("Prison of Ræun", 600L), courses));
    }

    private static SessionRecorder recorder(AccountStore store, AtomicLong time) {
        return new SessionRecorder(store, new Registry(List.of(), List.of()), () -> { }, (event, detail) -> { }, time::get);
    }

    private static FixtureSnapshot snapshot(SessionRecorder recorder, String account) {
        FixtureSnapshot.Builder builder = FixtureSnapshot.builder(AccountScope.of(account, 1));
        recorder.project(account, builder);
        return builder.build();
    }

    // --- rollback JVM ---------------------------------------------------------------------------------------------

    private static String compilePreviousReader(Path dir) throws Exception {
        Path source = dir.resolve("CompletedSessionHistory.java");
        byte[] bytes;
        try (InputStream input = FriendsArchiveCompatibilityTest.class.getResourceAsStream("/archive-rollback/CompletedSessionHistory.java")) {
            check(input != null, "previous reader resource");
            bytes = new String(input.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n").getBytes(StandardCharsets.UTF_8);
        }
        MessageDigest git = MessageDigest.getInstance("SHA-1");
        git.update(("blob " + bytes.length + "\0").getBytes(StandardCharsets.UTF_8));
        StringBuilder digest = new StringBuilder();
        for (byte part : git.digest(bytes)) digest.append(String.format("%02x", part));
        check(ROLLBACK_READER_BLOB.contentEquals(digest), "rollback reader source pin " + digest);
        Files.write(source, bytes);
        Path out = Files.createDirectories(dir.resolve("previous-reader"));
        String candidate = System.getProperty("java.class.path");
        int result = ToolProvider.getSystemJavaCompiler().run(null, null, null,
            "--release", "11", "-encoding", "UTF-8", "-nowarn", "-classpath", candidate, "-d", out.toString(), source.toString());
        check(result == 0, "compile pinned previous reader");
        return out + File.pathSeparator + candidate;
    }

    private static void rollback(String cp, Path work, String step, Path sessions) throws Exception {
        Path output = Files.createTempFile(work, "rollback-" + step, ".log");
        String java = Path.of(System.getProperty("java.home"), "bin", File.separatorChar == '\\' ? "java.exe" : "java").toString();
        Process reader = new ProcessBuilder(java, "-cp", cp, PreviousWriter.class.getName(), step, sessions.toString())
            .redirectErrorStream(true).redirectOutput(output.toFile()).start();
        if (!reader.waitFor(60, TimeUnit.SECONDS)) {
            reader.destroyForcibly();
            throw new AssertionError("rollback " + step + " timed out");
        }
        check(reader.exitValue() == 0, "rollback " + step + ": " + Files.readString(output));
    }

    private static void deleteTree(Path root) throws Exception {
        if (!Files.exists(root)) return;
        try (var files = Files.walk(root)) {
            for (Path p : files.sorted(Comparator.reverseOrder()).collect(Collectors.toList())) Files.deleteIfExists(p);
        }
    }

    static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }
}
