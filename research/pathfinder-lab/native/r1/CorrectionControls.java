package com.feralenterprises.raccoon.pathfinder.nativebridge;

import com.feralenterprises.raccoon.pathfinder.nativebridge.NativeEvidenceAdapter.Admission;
import com.feralenterprises.raccoon.pathfinder.nativebridge.NativeEvidenceAdapter.BankWitness;
import com.feralenterprises.raccoon.pathfinder.nativebridge.NativeEvidenceAdapter.Forms;
import com.feralenterprises.raccoon.pathfinder.nativebridge.NativeEvidenceAdapter.Goal;
import com.feralenterprises.raccoon.pathfinder.nativebridge.NativeEvidenceAdapter.GoalKind;
import com.feralenterprises.raccoon.pathfinder.nativebridge.NativeEvidenceAdapter.InventoryWitness;
import com.feralenterprises.raccoon.pathfinder.nativebridge.NativeEvidenceAdapter.Origin;
import com.feralenterprises.raccoon.pathfinder.nativebridge.NativeEvidenceAdapter.Request;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureClock;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.AccountType;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import com.feralenterprises.raccoon.playtest.r02.fixture.SkillObservation;
import com.feralenterprises.raccoon.playtest.r02.host.ClientPhase;
import com.feralenterprises.raccoon.playtest.r02.host.LiveDispatch;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import javax.swing.SwingUtilities;
import pf.Json;

public final class CorrectionControls {
    private static final String A = "live-00000000001c", SOURCE = "PF-L10-R1 synthetic";
    private static final Instant START = Instant.parse("2026-12-05T10:00:00Z");
    private static final Instant OLD = START.minusSeconds(1);
    private static final Instant BANK_AT = Instant.parse("2026-12-04T09:00:00.123456789Z");
    private static final int NOTE = 100_019, NORMAL = 1511, OAK = 1521, MAPLE = 1517, TOOL = 590;
    private static final Goal XP = new Goal(GoalKind.CLIENT_XP, 160);
    private static final Goal LEVEL = new Goal(GoalKind.BASE_LEVEL, 2);
    private static final Forms BASE = new Forms(Map.of(), Set.of());
    private final List<Map<String, Object>> checks = new ArrayList<>();
    private final Path jar;
    private int requests;

    private CorrectionControls(Path jar) {
        this.jar = jar;
    }

    public static void main(String[] args) throws Exception {
        CorrectionControls tests = new CorrectionControls(Path.of(args[0]));
        tests.formsAndWireAdmission();
        tests.sourceDeadlines();
        tests.replyMetadata();
        SwingUtilities.invokeAndWait(tests::acceptedRecoveryThroughDispatcher);
        Files.writeString(Path.of(args[1]), Json.write(canonical(tests.checks)), StandardCharsets.UTF_8);
        long passes = tests.checks.stream().filter(row -> Boolean.TRUE.equals(row.get("pass"))).count();
        System.out.printf("Independent R1 controls: %d/%d, %d additional planner requests%n",
                passes, tests.checks.size(), tests.requests);
        if (passes != tests.checks.size()) System.exit(1);
    }

    private void formsAndWireAdmission() throws Exception {
        ContainerObservation i = inventory(OLD, Map.of(NOTE, 1L, TOOL, 1L, NORMAL, 1L));
        Map<Integer, Long> historical = Map.of(NOTE, 2L, NORMAL, 4L, OAK, 7L, MAPLE, 9L);
        ContainerObservation b = history(BANK_AT, historical);
        FixtureSnapshot s = snapshot(1, 1, 1, OLD, OLD, skills(0, OLD, OLD), i, b);
        Forms historicalForms = new Forms(Map.of(NOTE, OAK), Set.of());
        for (Map.Entry<String, Forms> entry : new TreeMap<>(Map.of(
                "contradictory-alias", new Forms(Map.of(NOTE, NORMAL), Set.of()),
                "unrelated-vs-note", new Forms(Map.of(), Set.of(NOTE)))).entrySet()) {
            String label = entry.getKey();
            NativeEvidenceAdapter adapter = adapter();
            deliver(adapter, s, START, START.plusSeconds(20), new InventoryWitness(i, true, entry.getValue()),
                    bank(b, true, historicalForms));
            Map<String, Object> response = run(adapter.request(XP, START).orElseThrow());
            Map<String, Long> expectedHistory = label.equals("contradictory-alias")
                    ? Map.of("item:1517", 9L) : Map.of("item:1511", 4L, "item:1517", 9L);
            check(label + "-historic-disjoint", expectedHistory, at(response, "stock", "usableHistorical"));
            check(label + "-current-retained", Map.of("item:590", 1L, "item:1511", 1L),
                    at(response, "stock", "usableCurrent"));
            check(label + "-history-partial", "HISTORICAL_PARTIAL", at(response, "stock", "coverage", "bank"));
        }

        for (long invalid : List.of(-1L, 200_000_001L)) {
            FixtureSnapshot bad = snapshot(1, 1, 1, OLD, OLD, skills(invalid, OLD, OLD), i, null);
            NativeEvidenceAdapter adapter = adapter();
            deliver(adapter, bad, START, START.plusSeconds(20), null, null);
            Request request = adapter.request(XP, START).orElseThrow();
            check("invalid-xp-" + invalid, Map.of("status", "UNKNOWN"),
                    at(request.message, "account", "skills", "firemaking", "xpObserved"));
            check("invalid-xp-plan-" + invalid, "NUMERIC_PLAN_RESPONSE", run(request).get("type"));
        }
        ContainerObservation invalidBank = history(Instant.parse("-0001-01-01T00:00:00Z"), historical);
        FixtureSnapshot badTime = snapshot(1, 1, 1, OLD, OLD, skills(0, OLD, OLD), i, invalidBank);
        NativeEvidenceAdapter adapter = adapter();
        deliver(adapter, badTime, START, START.plusSeconds(20),
                new InventoryWitness(i, true, new Forms(Map.of(NOTE, NORMAL), Set.of())), bank(invalidBank, true, historicalForms));
        Map<String, Object> response = run(adapter.request(XP, START).orElseThrow());
        check("invalid-time-omitted", "UNKNOWN", at(response, "stock", "coverage", "bank"));
        check("invalid-time-current-kept", Map.of("item:590", 1L, "item:1511", 1L),
                at(response, "stock", "usableCurrent"));
    }

    private void sourceDeadlines() {
        Instant expiry = START.plusSeconds(5);
        Instant refresh = START.plusSeconds(2);
        for (String retained : List.of("world", "mode", "xp", "level", "inventory", "none")) {
            NativeEvidenceAdapter adapter = adapter();
            ContainerObservation i = inventory(OLD, Map.of(TOOL, 1L));
            FixtureSnapshot initial = snapshot(1, 1, 1, OLD, OLD, skills(0, OLD, OLD), i, null);
            deliver(adapter, initial, START, expiry, new InventoryWitness(i, true, BASE), null);
            Instant observed = START.plusSeconds(1);
            ContainerObservation nextInventory = retained.equals("inventory") ? i : inventory(observed, i.items());
            FixtureSnapshot next = snapshot(1, 1, 2, retained.equals("world") ? OLD : observed,
                    retained.equals("mode") ? OLD : observed,
                    skills(0, retained.equals("xp") ? OLD : observed, retained.equals("level") ? OLD : observed),
                    nextInventory, null);
            deliver(adapter, next, refresh, START.plusSeconds(30), new InventoryWitness(nextInventory, true, BASE), null);
            check("refresh-admits-before-cutoff-" + retained, true, adapter.request(XP, refresh).isPresent());
            check("cutoff-" + retained, retained.equals("none"), adapter.request(XP, expiry).isPresent());
        }
    }

    private void replyMetadata() throws Exception {
        NativeEvidenceAdapter adapter = adapter();
        FixtureSnapshot initial = snapshot(1, 1, 1, OLD, OLD, skills(0, OLD, OLD), null, null);
        deliver(adapter, initial, START, START.plusSeconds(20), null, null);
        Request ticket = adapter.request(LEVEL, START).orElseThrow();
        Map<String, Object> good = run(ticket);
        Map<String, Object> bad = new TreeMap<>(good);
        bad.put("goal", Map.of("skill", "firemaking", "baseLevel", 2L, "thresholdXp", 84L));
        check("wrong-threshold-refused", false, adapter.accept(ticket, bad, START));
        bad.put("goal", good.get("goal"));
        bad.put("knowledge", Map.of("engine", "other"));
        check("wrong-knowledge-refused", false, adapter.accept(ticket, bad, START));
        bad.put("knowledge", good.get("knowledge"));
        bad.put("prerequisites", Map.of());
        check("malformed-prerequisites-refused", false, adapter.accept(ticket, bad, START));
        check("genuine-pending-ticket-preserved", true, adapter.accept(ticket, good, START));
        check("genuine-reply-used-once", false, adapter.accept(ticket, good, START));
    }

    private void acceptedRecoveryThroughDispatcher() {
        NativeEvidenceAdapter adapter = adapter();
        FixtureDispatcher dispatcher = new FixtureDispatcher(new Registry(List.of(), List.of()), new FixtureClock(START));
        int generation = dispatcher.bind();
        FixtureSnapshot initial = snapshot(1, generation, 1, OLD, OLD, skills(0, OLD, OLD), null, null);
        dispatcher.publish(initial);
        deliver(adapter, initial, START, START.plusSeconds(30), null, null);
        adapter.request(XP, START.plusSeconds(10)).orElseThrow();

        Instant rolled = START.plusSeconds(9);
        FixtureSnapshot successor = snapshot(1, generation, 2, rolled, rolled, skills(0, rolled, rolled), null, null);
        check("dispatcher-accepts-ordered-successor", true, dispatcher.publish(successor));
        deliver(adapter, successor, rolled, START.plusSeconds(30), null, null);
        check("ordered-successor-keeps-high-water", false, adapter.request(XP, rolled).isPresent());

        Instant staleRecovery = START.plusSeconds(11);
        FixtureSnapshot unchanged = snapshot(1, generation, 3, rolled, rolled, skills(0, rolled, rolled), null, null);
        dispatcher.publish(unchanged);
        deliver(adapter, unchanged, staleRecovery, START.plusSeconds(30), null, null);
        check("higher-revision-alone-cannot-recover", false, adapter.request(XP, staleRecovery).isPresent());

        Instant freshAt = START.plusSeconds(12);
        FixtureSnapshot fresh = snapshot(1, generation, 4, freshAt, freshAt, skills(0, freshAt, freshAt), null, null);
        check("dispatcher-accepts-qualified-recovery", true, dispatcher.publish(fresh));
        deliver(adapter, fresh, freshAt, START.plusSeconds(30), null, null);
        check("genuinely-fresh-publication-recovers", true, adapter.request(XP, freshAt).isPresent());

        ArrayDeque<Runnable> held = new ArrayDeque<>();
        List<String> applied = new ArrayList<>();
        LiveDispatch dispatch = new LiveDispatch(new LiveDispatch.Target() {
            @Override public void phase(ClientPhase phase) {
                applied.add(phase.name());
                adapter.invalidate();
            }

            @Override public void live(LiveObservation reading) {
                applied.add(reading.observedAt().toString());
            }
        }, held::addLast);
        dispatch.live(LiveObservation.builder(A, freshAt).build());
        dispatch.gameState("HOPPING");
        dispatch.live(LiveObservation.builder(A, freshAt.plusSeconds(1)).build());
        dispatch.gameState("LOADING");
        dispatch.live(LiveObservation.builder(A, freshAt.plusSeconds(2)).build());
        while (!held.isEmpty()) held.removeFirst().run();
        check("raw-dispatch-separates-same-phase-states", List.of(freshAt.toString(), "SUSPENDED",
                freshAt.plusSeconds(1).toString(), "SUSPENDED", freshAt.plusSeconds(2).toString()), applied);
        deliver(adapter, fresh, freshAt, START.plusSeconds(30), null, null);
        check("raw-dispatch-retires-old-binding", false, adapter.request(XP, freshAt).isPresent());

        int rebound = dispatcher.bind();
        Instant reboundAt = freshAt.plusSeconds(3);
        ContainerObservation past = history(BANK_AT, Map.of(NORMAL, 4L));
        FixtureSnapshot restored = snapshot(2, rebound, 1, reboundAt, reboundAt, skills(0, reboundAt, reboundAt), null, past);
        check("dispatcher-accepts-new-binding", true, dispatcher.publish(restored));
        deliver(adapter, restored, reboundAt, START.plusSeconds(30), null, bank(past, true, BASE));
        Request request = adapter.request(XP, reboundAt).orElseThrow();
        check("separately-qualified-history-keeps-original-time", BANK_AT.toString(),
                at(request.message, "account", "containers", "bank", "provenance", "capturedAtUtc"));

        FixtureSnapshot unqualified = snapshot(2, rebound, 2, reboundAt, reboundAt, skills(0, reboundAt, reboundAt), null, past);
        dispatcher.publish(unqualified);
        deliver(adapter, unqualified, reboundAt, START.plusSeconds(30), null, bank(past, false, BASE));
        check("republished-unqualified-bank-omitted", null,
                at(adapter.request(XP, reboundAt).orElseThrow().message, "account", "containers", "bank"));

        int signedOutGeneration = dispatcher.bind();
        FixtureSnapshot signedOut = FixtureSnapshot.builder(AccountScope.signedOut(3))
                .generation(signedOutGeneration).revision(1).build();
        check("dispatcher-accepts-current-signout", true, dispatcher.publish(signedOut));
        adapter.publish(signedOut, null);
        check("accepted-signout-clears-plan", false, adapter.request(XP, reboundAt).isPresent());
    }

    private static NativeEvidenceAdapter adapter() {
        return new NativeEvidenceAdapter("pf-l10-r1-lab");
    }

    private static FixtureSnapshot snapshot(int epoch, int generation, long rev, Instant world, Instant mode,
            SkillObservation skill, ContainerObservation inv, ContainerObservation bank) {
        FixtureSnapshot.Builder builder = FixtureSnapshot.builder(AccountScope.of(A, epoch)).generation(generation)
                .revision(rev).membersWorld(Evidence.verified(false, world, SOURCE))
                .accountType(Evidence.verified(AccountType.IRONMAN, mode, SOURCE)).skill("firemaking", skill);
        if (inv != null) builder.container(inv);
        if (bank != null) builder.container(bank);
        return builder.build();
    }

    private static SkillObservation skills(long xp, Instant xpTime, Instant levelTime) {
        return new SkillObservation(Evidence.verified(1, levelTime, SOURCE), Evidence.verified(xp, xpTime, SOURCE));
    }

    private static ContainerObservation inventory(Instant at, Map<Integer, Long> items) {
        return new ContainerObservation(Container.INVENTORY, ContainerState.CURRENT, at, SOURCE, items);
    }

    private static ContainerObservation history(Instant at, Map<Integer, Long> items) {
        return new ContainerObservation(Container.BANK, ContainerState.HISTORICAL, at, SOURCE, items);
    }

    private static BankWitness bank(ContainerObservation box, boolean qualified, Forms forms) {
        return new BankWitness(box, A, Origin.SAME_ACCOUNT_STORE_RESTORE, true, true, qualified, forms);
    }

    private static void deliver(NativeEvidenceAdapter adapter, FixtureSnapshot s, Instant now, Instant expiry,
            InventoryWitness inventory, BankWitness bank) {
        adapter.publish(s, new Admission(s, now, expiry, true, AccountType.IRONMAN, true, true, inventory, bank));
    }

    private Map<String, Object> run(Request request) throws Exception {
        Path output = Files.createTempFile("pf-l10-r1-reply-", ".json");
        try {
            Process process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                    "-jar", jar.toString()).redirectOutput(output.toFile()).redirectError(ProcessBuilder.Redirect.INHERIT).start();
            try (java.io.OutputStream input = process.getOutputStream()) {
                input.write(Json.write(request.message).getBytes(StandardCharsets.UTF_8));
            }
            if (!process.waitFor(15, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new IllegalStateException("Pinned numeric subprocess timed out");
            }
            if (process.exitValue() != 0) throw new IllegalStateException("Pinned numeric subprocess failed");
            requests++;
            return Json.parseObject(Files.readString(output));
        } finally {
            Files.deleteIfExists(output);
        }
    }

    private void check(String name, Object expected, Object actual) {
        Map<String, Object> row = new TreeMap<>();
        boolean pass = java.util.Objects.equals(expected, actual);
        row.put("case", name);
        row.put("expected", expected);
        row.put("actual", actual);
        row.put("pass", pass);
        checks.add(row);
        if (!pass) System.out.printf("FAIL %s expected %s, observed %s%n", name, expected, actual);
    }

    private static Object at(Map<String, ?> map, String... path) {
        Object node = map;
        for (String key : path) {
            if (!(node instanceof Map)) return null;
            node = ((Map<?, ?>) node).get(key);
        }
        return node;
    }

    private static Object canonical(Object value) {
        if (value instanceof Map) {
            Map<String, Object> sorted = new TreeMap<>();
            ((Map<?, ?>) value).forEach((key, field) -> sorted.put((String) key, canonical(field)));
            return sorted;
        }
        if (value instanceof List) {
            List<Object> sorted = new ArrayList<>();
            ((List<?>) value).forEach(row -> sorted.add(canonical(row)));
            return sorted;
        }
        return value;
    }
}
