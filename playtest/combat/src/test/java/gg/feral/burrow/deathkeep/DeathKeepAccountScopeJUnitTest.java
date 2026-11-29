package gg.feral.burrow.deathkeep;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Synthetic account boundaries, including misplaced restores. No owner capture contents. */
class DeathKeepAccountScopeJUnitTest {
    @TempDir Path root;
    private static final String CURRENT = "0000000000000001", OTHER = "0000000000000002";
    private static String capture(String account) {
        return String.format("{\"kind\":\"TPT_NATIVE_DEATHKEEP_CAPTURE\",\"state\":\"COMPLETE\",\n"
            + " \"context\":{\"accountKey\":%s,\"ironmanVarbit\":4},\n"
            + " \"toggles\":{\"source\":\"SCRIPT_972_ARGS\",\"skullValue\":1,\"protectItem\":false,\"pvp\":true,\n"
            + "            \"wildernessLevel\":0,\"protectedIds\":[]},\n"
            + " \"equipment\":[],\"inventory\":[{\"itemId\":987654,\"quantity\":1}],\n"
            + " \"entries\":[{\"itemId\":987654,\"quantity\":1,\"category\":\"LOST_OR_DROPPED\",\"perUnitValue\":null}],\n"
            + " \"feeHeader\":{\"mode\":\"ABSENT\",\"fee\":null},\"guideRisk\":100}\n", account == null ? "null" : "\"" + account + "\"");
    }
    private void write(String file, String data) throws Exception {
        Path dir = root.resolve(CURRENT); Files.createDirectories(dir); Files.writeString(dir.resolve(file), data);
    }

    @Test void acceptsMatchingAccountAndDoesNotMutateCapture() throws Exception {
        String json = capture(CURRENT); write("matching.json", json);
        var store = new DeathKeepCaptureStore(root);
        assertEquals(1, store.loadObservations(CURRENT).size());
        assertEquals(List.of(), store.lastLoadIssues());
        assertEquals(json, Files.readString(root.resolve(CURRENT).resolve("matching.json")));
    }

    @Test void rejectsForeignAccountAndRetainsADiagnostic() throws Exception {
        write("foreign.json", capture(OTHER));
        var store = new DeathKeepCaptureStore(root);
        assertTrue(store.loadObservations(CURRENT).isEmpty());
        assertEquals(List.of(new DeathKeepCaptureStore.LoadIssue("foreign.json", "CAPTURE_ACCOUNT_MISMATCH")), store.lastLoadIssues());
    }

    @Test void rejectsMissingAccountKeyAndClearsPreviousLoadDiagnostics() throws Exception {
        write("missing.json", capture(null));
        var store = new DeathKeepCaptureStore(root);
        assertTrue(store.loadObservations(CURRENT).isEmpty());
        assertEquals("CAPTURE_ACCOUNT_MISMATCH", store.lastLoadIssues().get(0).reason());
        assertTrue(store.loadObservations(OTHER).isEmpty());
        assertEquals(List.of(), store.lastLoadIssues());
    }

    @Test void damagedOrForeignFilesCannotPoisonValidSameAccountEvidence() throws Exception {
        write("valid.json", capture(CURRENT)); write("foreign.json", capture(OTHER)); write("broken.json", "{");
        Path diagnostic = root.resolve(CURRENT).resolve("diagnostic"); Files.createDirectories(diagnostic);
        Files.writeString(diagnostic.resolve("ignored.json"), capture(CURRENT));
        var store = new DeathKeepCaptureStore(root);
        var observations = store.loadObservations(CURRENT);
        assertEquals(1, observations.size()); assertEquals("valid.json", observations.get(0).id());
        assertEquals(2, store.lastLoadIssues().size());
        assertEquals(List.of("CAPTURE_UNREADABLE", "CAPTURE_ACCOUNT_MISMATCH"), store.lastLoadIssues().stream().map(DeathKeepCaptureStore.LoadIssue::reason).collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList)));
    }
}
