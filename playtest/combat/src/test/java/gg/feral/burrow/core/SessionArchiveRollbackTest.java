package gg.feral.burrow.core;

import gg.feral.burrow.core.CompletedSessionHistory.Activity;
import gg.feral.burrow.core.CompletedSessionHistory.FeedState;
import gg.feral.burrow.core.CompletedSessionHistory.LoadState;
import gg.feral.burrow.core.CompletedSessionHistory.RaeunSession;
import gg.feral.burrow.core.CompletedSessionHistory.Summary;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public final class SessionArchiveRollbackTest {
    private static final String ACCOUNT = "synthetic-archive-owner";
    private static final long T = 1_760_000_000_000L;
    private static final String ROLLBACK_READER_BLOB = "9cea3ecd66fa034ad0e85891c2eccc2a9b5a3185";
    private static final String RESOURCE = "/archive-rollback/";
    private static final String NOTE = "Synthetic evidence remains uncertain.";
    private static final String COURSE = "prison_of_raeun-1-00000001";
    private static final String OTHER_COURSE = "prison_of_raeun-2-00000002";
    private static final Map<String, Long> STATS = Map.of("fast traversals", 3L, "slow traversals", 7L);

    @Test
    void previousWriterAndReaderRoundTripWithAdditionalRollbackSessions(@TempDir Path dir) throws Exception {
        String previous = compilePreviousReader(dir);
        Path archive = dir.resolve("archive");
        rollback(previous, dir, "seed", archive);
        CompletedSessionHistory upgraded = CompletedSessionHistory.open(archive, ACCOUNT);
        assertIds(upgraded, "old-1");
        check(upgraded.newestFirst().get(0).activity().raeunSessions().get(0).traversalStats.isEmpty(), "old coverage");
        check(upgraded.commit(withTraversals()), "candidate write");
        rollback(previous, dir, "append", archive);
        CompletedSessionHistory restored = CompletedSessionHistory.open(archive, ACCOUNT);
        assertIds(restored, "old-4", "old-3", "new-2", "old-1");
        assertCandidateRecord(restored);
        check(CompletedSessionHistory.open(archive, "different-account").newestFirst().isEmpty(), "account isolation");
        assertNoQuarantine(archive);
    }

    @Test
    void originalCandidateIsRejectedAndVerifiedPrimaryAndBackupMigrate(@TempDir Path dir) throws Exception {
        String previous = compilePreviousReader(dir);
        Path red = dir.resolve("red");
        Path migrated = dir.resolve("migrated");
        installOriginalArchive(red);
        installOriginalArchive(migrated);
        Path damaged = dir.resolve("damaged-inline");
        installOriginalArchive(damaged);
        alterTraversalStats(archiveFile(damaged));
        check(CompletedSessionHistory.open(damaged, ACCOUNT).loadState() == LoadState.RECOVERED_EMPTY,
            "migration does not accept tampered inline data");
        rollback(previous, dir, "rejected", red);
        Path f = archiveFile(migrated);
        Files.copy(f, f.resolveSibling(f.getFileName() + ".bak"));
        CompletedSessionHistory fixed = CompletedSessionHistory.open(migrated, ACCOUNT);
        assertIds(fixed, "new-2");
        assertCandidateRecord(fixed);
        rollback(previous, dir, "migrated", migrated);
        assertNoQuarantine(migrated);
        Files.delete(f);
        rollback(previous, dir, "recover", migrated);
        CompletedSessionHistory recovered = CompletedSessionHistory.open(migrated, ACCOUNT);
        check(recovered.loadState() == LoadState.RECOVERED_FROM_BACKUP, "candidate restored migrated backup");
        assertCandidateRecord(recovered);
    }

    @Test
    void rollbackValidatesTraversalChecksumAndRecoversPreviousGoodArchive(@TempDir Path dir) throws Exception {
        String previous = compilePreviousReader(dir);
        Path archive = dir.resolve("archive");
        CompletedSessionHistory candidate = CompletedSessionHistory.open(archive, ACCOUNT);
        check(candidate.commit(withTraversals()), "first candidate write");
        check(candidate.commit(summary("new-3", 3, List.of())), "backup creation");
        Path primary = archiveFile(archive);
        alterTraversalStats(primary);
        rollback(previous, dir, "recover", archive);
        check(Files.exists(primary.resolveSibling(primary.getFileName() + ".corrupt-1")), "corruption quarantined");
        CompletedSessionHistory reopened = CompletedSessionHistory.open(archive, ACCOUNT);
        assertIds(reopened, "new-2");
        assertCandidateRecord(reopened);
    }

    @Test
    void normalizedPrimaryRetriesLegacyBackupMigration(@TempDir Path dir) throws Exception {
        String previous = compilePreviousReader(dir);
        Path archive = dir.resolve("mixed");
        Path legacy = dir.resolve("legacy");
        installOriginalArchive(legacy);
        CompletedSessionHistory primary = CompletedSessionHistory.open(archive, ACCOUNT);
        check(primary.commit(summary("new-3", 3, List.of())), "write distinct normalized primary");
        Path file = archiveFile(archive);
        byte[] originalPrimary = Files.readAllBytes(file);
        Path backup = file.resolveSibling(file.getFileName() + ".bak");
        Files.copy(archiveFile(legacy), backup);

        CompletedSessionHistory retried = CompletedSessionHistory.open(archive, ACCOUNT);
        check(retried.loadState() == LoadState.LOADED && retried.lastError() == null, "mixed archive opens cleanly");
        assertIds(retried, "new-3");
        check(java.util.Arrays.equals(originalPrimary, Files.readAllBytes(file)), "retry leaves primary bytes intact");
        check(CompletedSessionHistory.open(archive, "different-account").loadState() == LoadState.EMPTY_NEW,
            "mixed archive remains account-scoped");

        Files.delete(file); // Simulate loss of primary after retry, then launch the actual rollback reader.
        rollback(previous, dir, "recover", archive);
        CompletedSessionHistory recovered = CompletedSessionHistory.open(archive, ACCOUNT);
        check(recovered.loadState() == LoadState.RECOVERED_FROM_BACKUP, "normalized backup recovers cleanly");
        assertIds(recovered, "new-2");
        assertCandidateRecord(recovered);
        assertNoQuarantine(archive);
    }

    /** This entry point is run with the byte-pinned reader ahead of the candidate on the classpath. */
    public static void main(String[] args) throws Exception {
        try {
            RaeunSession.class.getField("traversalStats");
            throw new AssertionError("candidate loaded in rollback JVM");
        } catch (NoSuchFieldException expected) {
            // The actual rollback version has no typed traversal stats.
        }
        Path dir = Path.of(args[1]);
        CompletedSessionHistory archived = CompletedSessionHistory.open(dir, ACCOUNT);
        switch (args[0]) {
            case "seed":
                check(archived.commit(oldRecord("old-1", 1)), "previous writer");
                break;
            case "append":
                check(archived.loadState() == LoadState.LOADED, "previous reader accepts candidate primary");
                assertIds(archived, "new-2", "old-1");
                check(archived.newestFirst().get(0).activity().raeunSessions().get(0).laps == 4, "base course visible to prior consumers");
                check(archived.commit(oldRecord("old-3", 3)) && archived.commit(oldRecord("old-4", 4)), "rollback appends");
                break;
            case "rejected":
                check(archived.loadState() == LoadState.RECOVERED_EMPTY && "IOException".equals(archived.lastError()),
                    "original writer trips previous checksum");
                try (var files = Files.list(dir)) {
                    check(files.anyMatch(path -> path.toString().endsWith(".corrupt-1")), "original valid candidate was quarantined");
                }
                break;
            case "migrated":
                check(archived.loadState() == LoadState.LOADED, "previous reader accepts migrated primary");
                assertIds(archived, "new-2");
                break;
            case "recover":
                check(archived.loadState() == LoadState.RECOVERED_FROM_BACKUP, "previous reader accepts backup");
                assertIds(archived, "new-2");
                break;
            default: throw new IllegalArgumentException(args[0]);
        }
    }

    // Used to generate the committed former-writer fixture with the original PR #99 class on the classpath.
    static Summary withTraversals() {
        return summary("new-2", 2, List.of(
            new RaeunSession(COURSE, T + 2, 60, 12_000, 4, 1, 2, Map.of("agility", 800L), 13, STATS),
            new RaeunSession(OTHER_COURSE, T + 3, 28, 10_000, 2, 0, 0, Map.of("agility", 400L), 0, Map.of("fast traversals", 1L))));
    }

    private static Summary oldRecord(String login, int offset) {
        return summary(login, offset, List.of(new RaeunSession(COURSE, T + offset, 20, -1, 1, 0, 0, Map.of("agility", 200L), 0)));
    }

    private static Summary summary(String login, int offset, List<RaeunSession> courses) {
        return new Summary(3, login, T + offset, T + 1_000 + offset, CompletedSessionHistory.CLIENT_CLOSED,
            FeedState.OBSERVED, Map.of("agility", 1_200L), FeedState.UNAVAILABLE, Map.of(), Map.of(), List.of(),
            FeedState.UNAVAILABLE, List.of(), List.of(NOTE),
            new Activity(true, 0, Map.of(), Map.of(), List.of(), List.of(), Map.of(), courses));
    }

    private static void alterTraversalStats(Path file) throws IOException {
        String original = Files.readString(file);
        String altered = original.replace("fast traversals\\\":3", "fast traversals\\\":8");
        check(!original.equals(altered), "traversal checksum probe changed the archive");
        Files.writeString(file, altered);
    }

    private static void assertCandidateRecord(CompletedSessionHistory history) {
        Summary record = history.newestFirst().stream().filter(s -> s.loginId().equals("new-2")).findFirst().orElseThrow();
        check(record.activity().raeunSessions().equals(withTraversals().activity().raeunSessions()), "all per-course evidence round trips");
        check(record.xpBySkill().equals(Map.of("agility", 1_200L)) && record.uncertainty().equals(List.of(NOTE)), "XP and genuine uncertainty unchanged");
    }

    private static void assertIds(CompletedSessionHistory history, String... ids) {
        check(history.newestFirst().stream().map(Summary::loginId).collect(Collectors.toList()).equals(List.of(ids)),
            "archive session order and identities: " + history.loadState());
    }

    private static void assertNoQuarantine(Path dir) throws IOException {
        try (var files = Files.list(dir)) {
            check(files.noneMatch(path -> path.toString().contains(".corrupt-")), "valid archive was quarantined");
        }
    }

    private static Path archiveFile(Path dir) throws IOException {
        return dir.resolve(CompletedSessionHistory.pseudonym(CompletedSessionHistory.installSaltFor(dir), ACCOUNT) + ".json");
    }

    private static void installOriginalArchive(Path dir) throws IOException {
        Files.createDirectories(dir);
        try (InputStream fixture = resource("a2a920d-inline.json")) {
            Files.copy(fixture, archiveFile(dir));
        }
    }

    private static InputStream resource(String name) throws IOException {
        InputStream source = SessionArchiveRollbackTest.class.getResourceAsStream(RESOURCE + name);
        if (source == null) throw new IOException("missing test resource " + name);
        return source;
    }

    private static String compilePreviousReader(Path dir) throws Exception {
        Path source = dir.resolve("CompletedSessionHistory.java");
        byte[] bytes;
        try (InputStream input = resource(source.getFileName().toString())) {
            bytes = new String(input.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n").getBytes(StandardCharsets.UTF_8);
        }
        MessageDigest git = MessageDigest.getInstance("SHA-1");
        git.update(("blob " + bytes.length + "\0").getBytes(StandardCharsets.UTF_8));
        StringBuilder digest = new StringBuilder();
        for (byte part : git.digest(bytes)) digest.append(String.format("%02x", part));
        check(ROLLBACK_READER_BLOB.contentEquals(digest), "rollback reader source pin");
        Files.write(source, bytes);
        String candidate = System.getProperty("java.class.path");
        int result = ToolProvider.getSystemJavaCompiler().run(null, null, null,
            "--release", "11", "-encoding", "UTF-8", "-classpath", candidate, "-d", dir.toString(), source.toString());
        check(result == 0, "compile pinned previous reader");
        return dir + File.pathSeparator + candidate;
    }

    private static void rollback(String cp, Path work, String step, Path archive) throws Exception {
        Path output = Files.createTempFile(work, "rollback-" + step, ".log");
        String java = Path.of(System.getProperty("java.home"), "bin", File.separatorChar == '\\' ? "java.exe" : "java").toString();
        Process reader = new ProcessBuilder(java, "-cp", cp, SessionArchiveRollbackTest.class.getName(), step, archive.toString())
            .redirectErrorStream(true).redirectOutput(output.toFile()).start();
        if (!reader.waitFor(30, TimeUnit.SECONDS)) {
            reader.destroyForcibly();
            throw new AssertionError("rollback " + step + " timed out");
        }
        check(reader.exitValue() == 0, "rollback " + step + ": " + Files.readString(output));
    }

    private static void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }
}
