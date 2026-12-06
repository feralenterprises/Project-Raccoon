package com.feralenterprises.raccoon.playtest.r02.combat;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.ArchiveRecord;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import com.feralenterprises.raccoon.playtest.r02.host.AccountStore;
import com.feralenterprises.raccoon.playtest.r02.objective.Objective;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveBook;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveBookFile;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveEvaluator;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveLedger;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveTemplates;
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
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;

/**
 * OBJ-001 consumer compatibility with the ACT-02 schema 3 session archive across rollback (PR #96 / PR #99).
 *
 * The rollback version of {@link CompletedSessionHistory} is compiled from the byte-pinned source resource (Git blob
 * {@value #ROLLBACK_READER_BLOB}, the canonical reader) and run in a separate JVM ahead of the candidate on the
 * classpath. The candidate side uses the real archive reader and writer, the real {@link SessionRecorder} projection on
 * the account worker, and the real objective ledger, book and book file. Course ids are producer-shaped
 * ({@code prison_of_raeun-<n>-<hex8>}): distinct courses carry distinct ids, a replay carries the exact id.
 *
 * Agility XP per course is a distinct power of two times ten, so any missing or repeated credit is visible in the total.
 */
public final class ObjectiveArchiveCompatibilityTest {
    static final String ROLLBACK_READER_BLOB = "9cea3ecd66fa034ad0e85891c2eccc2a9b5a3185";
    static final String A = "live-00000000000a", B = "live-00000000000b";
    static final long T0 = 1_764_000_000_000L, MIN = 60_000L;
    static final String OBJECTIVE = "obj-00000000000a6181";

    // Account A courses (start minute, XP). Login aggregates carry the course XP plus 5 non-course Agility XP.
    static final String C1 = "prison_of_raeun-1-3fa85f64", C2 = "prison_of_raeun-2-9b2c11d0";   // candidate, before reopen
    static final String C3 = "prison_of_raeun-1-7d1e0a42";                                      // rollback, client restarted
    static final String C4 = "prison_of_raeun-3-0c4a7b19", C6 = "prison_of_raeun-4-61f0e2aa",
        C7 = "prison_of_raeun-5-a83d55c1";                                                       // rollback, around pause 1
    static final String C10 = "prison_of_raeun-1-5be9d6f3", C11 = "prison_of_raeun-2-e4407c2d",
        C12 = "prison_of_raeun-3-19aa0b7e";                                                      // candidate, around pause 2
    static final String C13 = "prison_of_raeun-1-d2b6f084";                                     // rollback after pause 2
    // Account B; its first course deliberately repeats A's C1 id: ledgers are per account.
    static final String B1 = C1, B2 = "prison_of_raeun-2-b0b0b0b0";

    static final long P1 = T0 + 60 * MIN, R1 = T0 + 90 * MIN, P2 = T0 + 110 * MIN, R2 = T0 + 115 * MIN;

    @Test
    public void rollbackExtendedHistoryCreditsEachEligibleCourseOnce() throws Exception {
        Path root = Files.createTempDirectory("obj-act02-compat");
        try {
            Path store = root.resolve("store");
            Path sessions = store.resolve("sessions");
            String previous = compilePreviousReader(root);

            // 1. Candidate writer: account A login with two courses (elapsed time recorded), account B one course.
            commit(sessions, A, login("a-login-1", 1, 30, List.of(
                course(C1, 2, 600, 10, 700), course(C2, 15, 300, 20, 360))));
            commit(sessions, B, login("b-login-1", 1, 30, List.of(course(B1, 3, 300, 1000, 400))));
            ObjectiveBook a = create(store, A), b = create(store, B);

            Observed o1 = reopen(store, A, T0 + 31 * MIN);
            a = observe(store, a, o1, T0 + 31 * MIN);
            assertCredited(a, 30, C1, C2);
            check(o1.record(C1).elapsedTime().status() == EvidenceStatus.VERIFIED
                && o1.record(C1).elapsedTime().value().equals(Duration.ofSeconds(700)), "candidate elapsed projected");
            b = observe(store, b, reopen(store, B, T0 + 31 * MIN), T0 + 31 * MIN);
            assertCreditedB(b, 1000, B1);

            // 2. Rollback: the previous writer appends a new course (counter restarted, new hex) and replays of C1
            //    (identical) and C2 (conflicting values), for A; and a course for B.
            rollback(previous, root, "append-1", sessions);
            Observed o2 = reopen(store, A, T0 + 46 * MIN);
            check(o2.count(C1) == 2 && o2.count(C2) == 2, "replayed course records reach the consumer");
            check(o2.original(C1).elapsedTime().status() == EvidenceStatus.VERIFIED
                && o2.original(C1).elapsedTime().value().equals(Duration.ofSeconds(700)), "C1 elapsed survives rollback append");
            check(o2.record(C1).elapsedTime().status() != EvidenceStatus.VERIFIED, "rollback replay of C1 carries no elapsed time");
            ObjectiveBook before = a;
            a = observe(store, a, o2, T0 + 46 * MIN);
            assertCredited(a, 70, C1, C2, C3);
            check(a.ledger(OBJECTIVE).contributions.get(C2).xp.equals(Map.of("agility", 20L)), "first credit kept, replay ignored");
            check(a != before && a.observe(o2.snapshot, Instant.ofEpochMilli(T0 + 47 * MIN)) == a, "re-observing is a no-op");
            b = observe(store, b, reopen(store, B, T0 + 46 * MIN), T0 + 46 * MIN);
            assertCreditedB(b, 4000, B1, B2);
            // A book that first sees this history with the replays already present still credits each id once.
            ObjectiveBook fresh = ObjectiveBook.empty(A).add(a.find(OBJECTIVE).withState(Objective.State.ACTIVE, Instant.ofEpochMilli(T0)))
                .observe(o2.snapshot, Instant.ofEpochMilli(T0 + 46 * MIN));
            check(fresh.ledger(OBJECTIVE).contributions.keySet().equals(Set.of(C1, C2, C3)), "fresh book ids " + fresh.ledger(OBJECTIVE).contributions.keySet());

            // 3. Pause 1, then the previous writer archives a login spanning it (no elapsed time available).
            a = persist(store, a.setState(OBJECTIVE, Objective.State.PAUSED, Instant.ofEpochMilli(P1)));
            check(a.observe(reopen(store, A, P1 + MIN).snapshot, Instant.ofEpochMilli(P1 + MIN)) == a, "paused objective is not credited");
            a = persist(store, a.setState(OBJECTIVE, Objective.State.ACTIVE, Instant.ofEpochMilli(R1)));
            rollback(previous, root, "append-2", sessions);
            a = observe(store, a, reopen(store, A, T0 + 100 * MIN), T0 + 100 * MIN);
            assertCredited(a, 390, C1, C2, C3, C7);

            // 4. Pause 2 inside a candidate-written login whose courses carry elapsed time; then the previous writer
            //    appends once more before the candidate reopens. C10 is creditable only if its elapsed time survived.
            a = persist(store, a.setState(OBJECTIVE, Objective.State.PAUSED, Instant.ofEpochMilli(P2)));
            a = persist(store, a.setState(OBJECTIVE, Objective.State.ACTIVE, Instant.ofEpochMilli(R2)));
            commit(sessions, A, login("a-login-5", 101, 130, List.of(
                course(C10, 102, 240, 640, 360), course(C11, 105, 300, 1280, 900), course(C12, 116, 600, 2560, 700))));
            rollback(previous, root, "append-3", sessions);
            Observed o4 = reopen(store, A, T0 + 140 * MIN);
            check(o4.record(C10).elapsedTime().status() == EvidenceStatus.VERIFIED
                && o4.record(C10).elapsedTime().value().equals(Duration.ofSeconds(360)), "C10 elapsed survives rollback append");
            check(o4.record(C13).elapsedTime().status() != EvidenceStatus.VERIFIED, "rollback-written course has no elapsed time");
            a = observe(store, a, o4, T0 + 140 * MIN);
            assertCredited(a, 8710, C1, C2, C3, C7, C10, C12, C13);

            // Login aggregates: present in the archive, carry Agility XP, never credited.
            List<ArchiveRecord> logins = o4.snapshot.archive().stream().filter(r -> r.activityKey() == null).collect(Collectors.toList());
            check(logins.size() == 6 && logins.stream().allMatch(r -> r.xpBySkill().getOrDefault("agility", 0L) > 0),
                "login aggregates carry Agility XP: " + logins.size());
            for (ArchiveRecord login : logins) check(!a.ledger(OBJECTIVE).credited(login.id()), "login aggregate credited: " + login.id());
            check(ObjectiveEvaluator.evaluate(a.find(OBJECTIVE), a.ledger(OBJECTIVE), o4.snapshot, null).cumulative.agilityXp == 8710,
                "evaluator cumulative equals credited course XP");

            // 5. A -> B -> A in one client, then restart: each account sees its own records and its own book.
            AccountStore one = new AccountStore(store, (event, detail) -> { });
            try {
                AtomicLong clock = new AtomicLong(T0 + 150 * MIN);
                SessionRecorder recorder = recorder(one, clock);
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
                Instant now = Instant.ofEpochMilli(T0 + 151 * MIN);
                check(a.observe(sb, now) == a && b.observe(sa, now) == b, "cross-account snapshot ignored");
                check(a.observe(sa, now) == a && a.observe(sa2, now) == a && b.observe(sb, now) == b, "A->B->A credits nothing new");
                check(ids(sa).equals(ids(sa2)), "A archive identical after A->B->A");
                check(ids(sb).equals(Set.of("b-login-1", "b-login-2", B1, B2)), "B archive has only B records: " + ids(sb));
            } finally { one.close(); }
            ObjectiveBook ra = ObjectiveBookFile.read(store, A).book, rb = ObjectiveBookFile.read(store, B).book;
            check(ra.equals(a) && rb.equals(b), "books restored exactly after restart");
            Observed restartA = reopen(store, A, T0 + 160 * MIN), restartB = reopen(store, B, T0 + 160 * MIN);
            Instant later = Instant.ofEpochMilli(T0 + 161 * MIN);
            check(ra.observe(restartA.snapshot, later) == ra && rb.observe(restartB.snapshot, later) == rb, "restart credits nothing new");
            assertCredited(ra, 8710, C1, C2, C3, C7, C10, C12, C13);
            assertCreditedB(rb, 4000, B1, B2);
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
                    check(loginIds(a).equals(List.of("a-login-1")), "previous reader identities " + loginIds(a));
                    check(a.newestFirst().get(0).activity().raeunSessions().size() == 2, "previous reader sees both courses");
                    check(a.commit(login("a-login-2", 32, 45, List.of(course(C3, 40, 400, 40)))), "rollback append C3");
                    check(a.commit(login("a-login-3", 33, 45, List.of(course(C1, 2, 600, 10), course(C2, 15, 999, 200)))),
                        "rollback replay C1/C2");
                    CompletedSessionHistory b = CompletedSessionHistory.open(sessions, B);
                    check(b.loadState() == LoadState.LOADED && loginIds(b).equals(List.of("b-login-1")), "B under previous reader");
                    check(b.commit(login("b-login-2", 34, 45, List.of(course(B2, 35, 300, 3000)))), "rollback append B2");
                    break;
                }
                case "append-2":
                    check(a.commit(login("a-login-4", 48, 100, List.of(
                        course(C4, 50, 120, 80), course(C6, 70, 120, 160), course(C7, 92, 300, 320)))), "rollback append around pause 1");
                    break;
                case "append-3":
                    check(loginIds(a).get(0).equals("a-login-5"), "previous reader sees candidate login 5");
                    check(a.commit(login("a-login-6", 131, 135, List.of(course(C13, 131, 200, 5120)))), "rollback append C13");
                    break;
                default: throw new IllegalArgumentException(args[0]);
            }
        }

        private static List<String> loginIds(CompletedSessionHistory h) {
            return h.newestFirst().stream().map(Summary::loginId).collect(Collectors.toList());
        }

        /** Previous-format course: no traversal stats, so no elapsed time. */
        private static RaeunSession course(String id, int minute, long active, long xp) {
            return new RaeunSession(id, T0 + minute * MIN, active, -1, 3, 0, 1, Map.of("agility", xp), 0);
        }
    }

    // --- candidate side -------------------------------------------------------------------------------------------

    static final class Observed {
        final FixtureSnapshot snapshot;
        Observed(FixtureSnapshot snapshot) { this.snapshot = snapshot; }
        ArchiveRecord record(String id) {
            return snapshot.archive().stream().filter(r -> r.id().equals(id)).findFirst().orElseThrow(() -> new AssertionError("missing " + id));
        }
        /** The oldest record with this id (the archive is newest first). */
        ArchiveRecord original(String id) {
            List<ArchiveRecord> all = snapshot.archive().stream().filter(r -> r.id().equals(id)).collect(Collectors.toList());
            if (all.isEmpty()) throw new AssertionError("missing " + id);
            return all.get(all.size() - 1);
        }
        long count(String id) { return snapshot.archive().stream().filter(r -> r.id().equals(id)).count(); }
    }

    /** Restart: a fresh account store and recorder load the archive on the account worker and project it. */
    private static Observed reopen(Path store, String account, long at) throws Exception {
        AccountStore s = new AccountStore(store, (event, detail) -> { });
        try {
            SessionRecorder recorder = recorder(s, new AtomicLong(at));
            recorder.login(account);
            s.flush();
            FixtureSnapshot snapshot = snapshot(recorder, account);
            check(snapshot.archiveAvailable().hasValue() && snapshot.archiveAvailable().value(), "archive loaded for " + account);
            return new Observed(snapshot);
        } finally { s.close(); }
    }

    private static ObjectiveBook create(Path store, String account) throws Exception {
        ObjectiveBook book = ObjectiveBookFile.read(store, account).book.add(ObjectiveTemplates.create(OBJECTIVE,
            ObjectiveTemplates.SKILL_LEVEL, Map.of("skill", "agility", "level", "81"), Instant.ofEpochMilli(T0), Map.of()));
        return persist(store, book);
    }

    /** Observe, persist, and continue from the book as read back (each step survives restart). */
    private static ObjectiveBook observe(Path store, ObjectiveBook book, Observed observed, long at) throws Exception {
        return persist(store, book.observe(observed.snapshot, Instant.ofEpochMilli(at)));
    }

    private static ObjectiveBook persist(Path store, ObjectiveBook book) throws Exception {
        ObjectiveBookFile.write(store, book);
        ObjectiveBookFile.Loaded loaded = ObjectiveBookFile.read(store, book.account);
        check(loaded.state == ObjectiveBookFile.LoadState.LOADED && loaded.book.equals(book), "book round trip " + book.account);
        return loaded.book;
    }

    private static void assertCredited(ObjectiveBook book, long agility, String... ids) {
        ObjectiveLedger ledger = book.ledger(OBJECTIVE);
        check(ledger.contributions.keySet().equals(new LinkedHashSet<>(List.of(ids))),
            book.account + " credited " + ledger.contributions.keySet() + " expected " + List.of(ids));
        check(ledger.total("xp", "agility") == agility, book.account + " Agility XP " + ledger.total("xp", "agility") + " expected " + agility);
    }

    private static void assertCreditedB(ObjectiveBook book, long agility, String... ids) { assertCredited(book, agility, ids); }

    private static void commit(Path sessions, String account, Summary summary) throws Exception {
        CompletedSessionHistory history = CompletedSessionHistory.open(sessions, account);
        check(history.loadState() != LoadState.RECOVERED_EMPTY || history.newestFirst().isEmpty(), "candidate open " + history.loadState());
        check(history.commit(summary), "candidate commit " + summary.loginId());
    }

    /** Candidate-format course: elapsed wall time in the traversal stats, as {@link SessionRecorder#activities} writes. */
    private static RaeunSession course(String id, int minute, long active, long xp, long elapsedSeconds) {
        return new RaeunSession(id, T0 + minute * MIN, active, -1, 3, 0, 1, Map.of("agility", xp), 0,
            Map.of("clicks", 30L, "completed", 27L, "fast", 3L, "slow", 7L, "timedLaps", 0L, "timedMillis", 0L,
                "elapsedSeconds", elapsedSeconds));
    }

    static Summary login(String id, int startMinute, int endMinute, List<RaeunSession> courses) {
        long agility = 5;
        for (RaeunSession c : courses) agility += c.xp.getOrDefault("agility", 0L);
        return new Summary(3, id, T0 + startMinute * MIN, T0 + endMinute * MIN, CompletedSessionHistory.CONFIRMED_LOGOUT,
            FeedState.OBSERVED, Map.of("agility", agility), FeedState.UNAVAILABLE, Map.of(), Map.of(), List.of(),
            FeedState.UNAVAILABLE, List.of(), List.of(),
            new Activity(true, 100, Map.of(), Map.of(), List.of(), List.of(), Map.of("Prison of Ræun", 600L), courses));
    }

    private static Set<String> ids(FixtureSnapshot s) { return s.archive().stream().map(ArchiveRecord::id).collect(Collectors.toSet()); }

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
        try (InputStream input = ObjectiveArchiveCompatibilityTest.class.getResourceAsStream("/archive-rollback/CompletedSessionHistory.java")) {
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
            List<Path> all = files.sorted(Comparator.reverseOrder()).collect(Collectors.toList());
            for (Path p : all) Files.deleteIfExists(p);
        }
    }

    static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }
}
