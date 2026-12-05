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
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.SkillObservation;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import pf.Json;

public final class NativeEvidenceAdapterTests {
    private static final String A = "live-00000000000a";
    private static final String B = "live-00000000000b";
    private static final Instant NOW = Instant.parse("2026-12-05T12:00:00Z");
    private static final Instant CAPTURE = Instant.parse("2026-12-04T09:00:00.123456789Z");
    private static final Instant READ = NOW.minusSeconds(1);
    private static final FixtureSnapshot.AccountType IRON = FixtureSnapshot.AccountType.IRONMAN;
    private static final String WITNESS = "synthetic fixture evidence";
    private static final Goal XP_3200 = new Goal(GoalKind.CLIENT_XP, 3200);
    private static final Forms BASE_FORMS = new Forms(Map.of(), Set.of());
    // This is a synthetic form witness, not an OSRS note/ID assertion.
    private static final int TEST_NOTED_LOG = 100_001;
    private static final Forms NOTED_LOG = new Forms(Map.of(TEST_NOTED_LOG, 1511), Set.of());
    private static final SkillObservation LEVEL_ONE = new SkillObservation(
        Evidence.verified(1, READ, WITNESS), Evidence.quantity(0L, READ, WITNESS));
    private final Path artifact;
    private int checks;
    private int executions;

    private NativeEvidenceAdapterTests(Path artifact) { this.artifact = artifact; }

    public static void main(String[] args) throws Exception {
        NativeEvidenceAdapterTests tests = new NativeEvidenceAdapterTests(Path.of(args[0]));
        tests.timedBankAndOverlap();
        tests.mixedForms();
        tests.missingTrust();
        tests.selectedPartialAndRetained();
        tests.skillAndCompletion();
        tests.lifecycle();
        System.out.printf("PF-N01-A: %d assertions passed across %d isolated planner requests%n", tests.checks, tests.executions);
    }

    private void timedBankAndOverlap() throws Exception {
        ContainerObservation inventory = inventory(Map.of(1511, 30L, 590, 1L));
        ContainerObservation bank = bank(ContainerState.HISTORICAL, CAPTURE, Map.of(1511, 80L, 590, 1L));
        FixtureSnapshot s = snapshot(A, 1, 1, 2, LEVEL_ONE, inventory, bank);
        NativeEvidenceAdapter adapter = new NativeEvidenceAdapter("synthetic-host-a");
        Request ticket = request(adapter, s, admission(s, verified(inventory), bankWitness(bank, A, Origin.ACCEPTED_HOST_CAPTURE)), XP_3200);
        Map<String, Object> reply = run(ticket);
        check(adapter.accept(ticket, reply, NOW), "matching reply");
        check(!adapter.accept(ticket, reply, NOW), "duplicate reply");
        check("NOT_COMPLETE".equals(at(reply, "observed", "status")), "forecast is not completion");
        check("CONDITIONAL_REACHABLE".equals(reply.get("reachability")), "timed stock is conditional");
        check(Long.valueOf(30).equals(at(reply, "projection", "confirmed", "burns")), "confirmed inventory burns");
        check(Long.valueOf(80).equals(at(reply, "projection", "conditional", "burns")), "max-not-sum");
        check(Long.valueOf(50).equals(at(reply, "projection", "conditional", "historicalUnitsRelied", "item:1511")), "historical excess");
        check("ACCEPTED_HOST_CAPTURE".equals(at(reply, "stock", "historicalSource", "origin")), "origin round-trip");
        check(CAPTURE.toString().equals(at(reply, "stock", "historicalSource", "capturedAtUtc")), "nanosecond capture time round-trip");
        check(at(ticket.message, "account", "containers", "bank", "capturedRevision") == null, "no invented revision");
        check(Long.valueOf(2).equals(at(reply, "fence", "revision")), "request revision is the publication revision");

        Request lower = adapter.request(new Goal(GoalKind.CLIENT_XP, 1200), NOW).orElseThrow();
        Map<String, Object> confirmed = run(lower);
        check("CONFIRMED_REACHABLE".equals(confirmed.get("reachability")), "inventory alone can be confirmed");

        ContainerObservation bankOnlyTool = inventory(Map.of(1511, 30L));
        FixtureSnapshot t = snapshot(A, 1, 1, 3, LEVEL_ONE, bankOnlyTool, bank);
        Request lackingTool = request(adapter, t, admission(t, verified(bankOnlyTool),
            bankWitness(bank, A, Origin.SAME_ACCOUNT_STORE_RESTORE)), new Goal(GoalKind.CLIENT_XP, 1200));
        Map<String, Object> toolReply = run(lackingTool);
        check("CONDITIONAL_REACHABLE".equals(toolReply.get("reachability")), "historical tinderbox stays conditional");
        check("SAME_ACCOUNT_STORE_RESTORE".equals(at(toolReply, "stock", "historicalSource", "origin")), "restore origin round-trip");
    }

    private void mixedForms() throws Exception {
        ContainerObservation inventory = inventory(Map.of(1511, 30L, 590, 1L, TEST_NOTED_LOG, 20L));
        ContainerObservation bank = bank(ContainerState.HISTORICAL, CAPTURE, Map.of(1511, 80L, TEST_NOTED_LOG, 10L));
        FixtureSnapshot s = snapshot(A, 1, 1, 4, LEVEL_ONE, inventory, bank);
        NativeEvidenceAdapter adapter = new NativeEvidenceAdapter("synthetic-host-a");
        Request ticket = request(adapter, s, admission(s, new InventoryWitness(inventory, true, NOTED_LOG),
            new BankWitness(bank, A, Origin.SAME_ACCOUNT_STORE_RESTORE, true, true, true, NOTED_LOG)), XP_3200);
        Map<String, Object> reply = run(ticket);
        check(adapter.accept(ticket, reply, NOW), "mixed-form reply admitted");
        check(Long.valueOf(30).equals(at(reply, "projection", "conditional", "burns")), "mixed-form historical group excluded");
        check(Long.valueOf(20).equals(at(reply, "stock", "notedOwned", "item:1511")), "only current notes count as current ownership");
        check(Map.of().equals(at(reply, "stock", "historicalNoted")), "no duplicate noted historic lot");
        check(List.of(Map.of("item", "item:1511", "reason", "MIXED_FORM_OVERLAP"))
            .equals(at(reply, "stock", "historicalExcluded")), "mixed form reason");
        check("UNKNOWN_COVERAGE".equals(reply.get("reachability")), "historical stock cannot prove shortage");

        Request unknownForm = request(adapter, s, admission(s, verified(inventory),
            bankWitness(bank, A, Origin.ACCEPTED_HOST_CAPTURE)), XP_3200);
        check("PARTIAL".equals(at(unknownForm.message, "account", "containers", "inventory", "coverage")), "unknown form downgrades coverage");
        check(at(unknownForm.message, "account", "containers", "inventory", "items", "item:1511", "noted") == null, "unknown form omitted");
        check("UNKNOWN".equals(at(run(unknownForm), "stock", "coverage", "bank")), "unresolved current form withholds ambiguous history");

        Request unknownHistoricalForm = request(adapter, s, admission(s, new InventoryWitness(inventory, true, NOTED_LOG),
            bankWitness(bank, A, Origin.ACCEPTED_HOST_CAPTURE)), XP_3200);
        Map<String, Object> partial = run(unknownHistoricalForm);
        check("HISTORICAL_PARTIAL".equals(at(partial, "stock", "coverage", "bank")), "unresolved historic form is partial");
        check(Long.valueOf(30).equals(at(partial, "projection", "conditional", "burns")), "ambiguous historic overlap withheld");
    }

    private void missingTrust() throws Exception {
        ContainerObservation inventory = inventory(Map.of(1511, 30L, 590, 1L));
        ContainerObservation bank = bank(ContainerState.HISTORICAL, CAPTURE, Map.of(1511, 80L));
        FixtureSnapshot s = snapshot(A, 1, 1, 5, LEVEL_ONE, inventory, bank);
        NativeEvidenceAdapter adapter = new NativeEvidenceAdapter("synthetic-host-a");

        for (BankWitness witness : List.of(
                bankWitness(bank, B, Origin.ACCEPTED_HOST_CAPTURE),
                bankWitness(bank, A, null),
                new BankWitness(bank, A, Origin.SAME_ACCOUNT_STORE_RESTORE, false, true, true, BASE_FORMS),
                new BankWitness(bank, A, Origin.ACCEPTED_HOST_CAPTURE, true, false, true, BASE_FORMS),
                new BankWitness(bank, A, Origin.SAME_ACCOUNT_STORE_RESTORE, true, true, false, BASE_FORMS),
                bankWitness(bank(ContainerState.HISTORICAL, CAPTURE, bank.items()), A, Origin.ACCEPTED_HOST_CAPTURE))) {
            Request ticket = request(adapter, s, admission(s, verified(inventory), witness), XP_3200);
            check(at(ticket.message, "account", "containers", "bank") == null, "unqualified bank omitted");
            Map<String, Object> reply = run(ticket);
            check("UNKNOWN".equals(at(reply, "stock", "coverage", "bank")), "omitted bank is unknown");
            check("UNKNOWN_COVERAGE".equals(reply.get("reachability")), "omitted bank is no shortage claim");
        }

        for (ContainerObservation invalid : List.of(
                bank(ContainerState.HISTORICAL, NOW.plusSeconds(1), bank.items()),
                bank(ContainerState.CURRENT, CAPTURE, bank.items()),
                ContainerObservation.unavailable(Container.BANK))) {
            FixtureSnapshot reading = snapshot(A, 1, 1, 6, LEVEL_ONE, inventory, invalid);
            Request ticket = request(adapter, reading, admission(reading, verified(inventory),
                bankWitness(invalid, A, Origin.ACCEPTED_HOST_CAPTURE)), XP_3200);
            check(at(ticket.message, "account", "containers", "bank") == null, "future/current/unseen bank omitted");
        }

        adapter.publish(s, new Admission(s, NOW, NOW.plusSeconds(30), false, IRON, true, true, verified(inventory), null));
        check(adapter.request(XP_3200, NOW).isEmpty(), "membership bit does not qualify world");
        adapter.publish(s, new Admission(s, NOW, NOW.plusSeconds(30), true, null, true, true, verified(inventory), null));
        check(adapter.request(XP_3200, NOW).isEmpty(), "unknown mode refuses a request");
        adapter.publish(s, new Admission(s, NOW, NOW.plusSeconds(30), true, FixtureSnapshot.AccountType.REGULAR,
            true, true, verified(inventory), null));
        check(adapter.request(XP_3200, NOW).isEmpty(), "mode witness must match snapshot account mode");
        adapter.publish(s, null);
        check(adapter.request(XP_3200, NOW).isEmpty(), "bare published snapshot is not qualified");
        Request withoutInventory = request(adapter, s, admission(s, null, null), XP_3200);
        check("UNKNOWN".equals(at(run(withoutInventory), "stock", "coverage", "inventory")), "unqualified inventory omitted");
    }

    private void selectedPartialAndRetained() throws Exception {
        ContainerObservation inventory = new ContainerObservation(Container.INVENTORY, ContainerState.INCOMPLETE,
            READ, WITNESS, Map.of(590, 1L));
        ContainerObservation retained = bank(ContainerState.HISTORICAL, CAPTURE, Map.of(1511, 80L));
        ContainerObservation partial = bank(ContainerState.INCOMPLETE, READ, Map.of(1511, 20L)).withRetained(retained);
        FixtureSnapshot s = snapshot(A, 1, 1, 7, LEVEL_ONE, inventory, partial);
        NativeEvidenceAdapter adapter = new NativeEvidenceAdapter("synthetic-host-a");
        Request kept = request(adapter, s, admission(s, verified(inventory), bankWitness(retained, A, Origin.SAME_ACCOUNT_STORE_RESTORE)), XP_3200);
        Map<String, Object> keptReply = run(kept);
        check(Long.valueOf(80).equals(at(keptReply, "projection", "conditional", "burns")), "only retained capture used");
        check(CAPTURE.toString().equals(at(keptReply, "stock", "historicalSource", "capturedAtUtc")), "retained original time");
        check("CURRENT_PARTIAL".equals(at(keptReply, "stock", "coverage", "inventory")), "partial inventory cannot be upgraded");
        Request partialOnly = request(adapter, s, admission(s, verified(inventory),
            bankWitness(partial, A, Origin.ACCEPTED_HOST_CAPTURE)), XP_3200);
        Map<String, Object> partialReply = run(partialOnly);
        check(Long.valueOf(20).equals(at(partialReply, "projection", "conditional", "burns")), "only qualified partial used");
        check("HISTORICAL_PARTIAL".equals(at(partialReply, "stock", "coverage", "bank")), "partial kept distinct");
        Request failedRead = request(adapter, s, admission(s, verified(inventory), null), XP_3200);
        check("UNKNOWN".equals(at(run(failedRead), "stock", "coverage", "bank")), "failed read doesn't silently admit retained capture");
    }

    private void skillAndCompletion() throws Exception {
        NativeEvidenceAdapter adapter = new NativeEvidenceAdapter("synthetic-host-a");
        SkillObservation levelOnly = new SkillObservation(Evidence.verified(15, READ, WITNESS), Evidence.unavailable());
        FixtureSnapshot s = snapshot(A, 1, 1, 8, levelOnly, null, null);
        Request levelRequest = request(adapter, s, admission(s, null, null), new Goal(GoalKind.BASE_LEVEL, 15));
        Map<String, Object> levelResult = run(levelRequest);
        check(adapter.accept(levelRequest, levelResult, NOW), "base-level goal echo matches");
        check("OBSERVED_COMPLETE".equals(levelResult.get("reachability")), "verified base level completes same-kind goal");
        Map<String, Object> xpResult = run(adapter.request(new Goal(GoalKind.CLIENT_XP, 2411), NOW).orElseThrow());
        check("INDETERMINATE".equals(at(xpResult, "observed", "status")), "cross-kind evidence cannot complete XP target");

        SkillObservation xpOnly = new SkillObservation(Evidence.unknown(), Evidence.quantity(0L, READ, WITNESS));
        FixtureSnapshot x = snapshot(A, 1, 1, 9, xpOnly, null, null);
        Request zeroXp = request(adapter, x, admission(x, null, null), new Goal(GoalKind.CLIENT_XP, 0));
        check("VERIFIED".equals(at(zeroXp.message, "account", "skills", "firemaking", "xpObserved", "status")), "verified zero becomes verified XP");
        check("OBSERVED_COMPLETE".equals(run(zeroXp).get("reachability")), "verified zero can satisfy zero XP target");

        SkillObservation inconsistent = new SkillObservation(Evidence.verified(1, READ, WITNESS), Evidence.quantity(4000L, READ, WITNESS));
        FixtureSnapshot y = snapshot(A, 1, 1, 10, inconsistent, null, null);
        check("CONFLICT".equals(run(request(adapter, y, admission(y, null, null), XP_3200)).get("reachability")), "conflict blocks completion");
        Request stale = request(adapter, y, new Admission(y, NOW, NOW.plusSeconds(30), true, IRON, false, false, null, null), XP_3200);
        check("STALE".equals(at(stale.message, "account", "skills", "firemaking", "xpObserved", "status")), "no XP freshness proof");
        check("UNKNOWN_PROGRESS".equals(run(stale).get("reachability")), "unqualified skill is unknown for planning");
    }

    private void lifecycle() throws Exception {
        NativeEvidenceAdapter adapter = new NativeEvidenceAdapter("synthetic-host-a");
        FixtureSnapshot a1 = snapshot(A, 1, 1, 1, LEVEL_ONE, null, null);
        Request old = request(adapter, a1, admission(a1, null, null), XP_3200);
        Map<String, Object> oldReply = run(old);
        adapter.invalidate();
        check(!adapter.accept(old, oldReply, NOW), "raw hop invalidation before publication");
        check(adapter.request(XP_3200, NOW).isEmpty(), "no plan while in raw transition");

        FixtureSnapshot b = snapshot(B, 2, 2, 1, LEVEL_ONE, null, null);
        request(adapter, b, admission(b, null, null), XP_3200);
        FixtureSnapshot a2 = snapshot(A, 3, 3, 1, LEVEL_ONE, null, null);
        Request afterReturn = request(adapter, a2, admission(a2, null, null), XP_3200);
        check(!adapter.accept(afterReturn, oldReply, NOW), "A to B to A reply rejected");
        check(!adapter.accept(old, oldReply, NOW), "retired request object rejected");

        Map<String, Object> returnReply = run(afterReturn);
        FixtureSnapshot rebound = snapshot(A, 3, 4, 1, LEVEL_ONE, null, null);
        Request current = request(adapter, rebound, admission(rebound, null, null), XP_3200);
        check(!adapter.accept(afterReturn, returnReply, NOW), "new binding invalidates old result despite same account/epoch/revision");
        Map<String, Object> currentReply = run(current);
        FixtureSnapshot nextRevision = snapshot(A, 3, 4, 2, LEVEL_ONE, null, null);
        Request revisionTicket = request(adapter, nextRevision, admission(nextRevision, null, null), XP_3200);
        check(!adapter.accept(current, currentReply, NOW), "new publication revision invalidates old results");
        check(!adapter.accept(revisionTicket, currentReply, NOW), "stale wire reply can't use new ticket");
        Map<String, Object> revisionReply = run(revisionTicket);

        Request newGoal = adapter.request(new Goal(GoalKind.CLIENT_XP, 5), NOW).orElseThrow();
        check(!adapter.accept(newGoal, revisionReply, NOW), "new goal invalidates previous request");
        Map<String, Object> reply = run(newGoal);
        Map<String, Object> wrongGoal = new HashMap<>(reply);
        wrongGoal.put("goal", Map.of("skill", "firemaking", "xpClientAtLeast", 3200L));
        check(!adapter.accept(newGoal, wrongGoal, NOW), "reject misattributed goal");
        Map<String, Object> wrongAuthority = new HashMap<>(reply);
        wrongAuthority.put("fence", Map.of("authority", "other-host", "account", A, "epoch", 3L, "revision", 2L));
        check(!adapter.accept(newGoal, wrongAuthority, NOW), "reject misattributed authority");
        check(!adapter.accept(newGoal, Map.of("type", "ERROR"), NOW), "reject unusable reply");
        check(!adapter.accept(newGoal, reply, NOW.plusSeconds(30)), "expired evidence can't publish");
        check(!adapter.accept(newGoal, reply, NOW), "a retired publication cannot reactivate after a clock rollback");

        Request beforeJump = request(adapter, nextRevision, admission(nextRevision, null, null), XP_3200);
        check(!adapter.accept(beforeJump, run(beforeJump), NOW.minusSeconds(1)), "backward clock invalidates publication");
        check(adapter.request(XP_3200, NOW).isEmpty(), "clock jump requires a new qualified publication");

        FixtureSnapshot signedOut = FixtureSnapshot.builder(AccountScope.signedOut(4)).build();
        adapter.publish(signedOut, admission(signedOut, null, null));
        check(adapter.request(XP_3200, NOW).isEmpty(), "signed-out no plan");
        adapter.publish(a2, admission(a1, null, null));
        check(adapter.request(XP_3200, NOW).isEmpty(), "mismatched publication witness");
    }

    private Map<String, Object> run(Request request) throws IOException, InterruptedException {
        Path response = Files.createTempFile("pf-n01-synthetic-", ".json");
        Process process = null;
        try {
            process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-jar", artifact.toString()).redirectOutput(response.toFile())
                    .redirectError(ProcessBuilder.Redirect.INHERIT).start();
            try (var stdin = process.getOutputStream()) {
                stdin.write(Json.write(request.message).getBytes(StandardCharsets.UTF_8));
            }
            if (!process.waitFor(15, TimeUnit.SECONDS) || process.exitValue() != 0)
                throw new AssertionError("isolated numeric process failed");
            executions++;
            Map<String, Object> parsed = Json.parseObject(Files.readString(response, StandardCharsets.UTF_8));
            if (!"NUMERIC_PLAN_RESPONSE".equals(parsed.get("type"))) throw new AssertionError(parsed);
            return parsed;
        } finally {
            if (process != null && process.isAlive()) process.destroyForcibly();
            Files.deleteIfExists(response);
        }
    }

    private static Request request(NativeEvidenceAdapter adapter, FixtureSnapshot snapshot, Admission witness, Goal goal) {
        adapter.publish(snapshot, witness);
        return adapter.request(goal, NOW).orElseThrow();
    }

    private static Admission admission(FixtureSnapshot s, InventoryWitness inventory, BankWitness bank) {
        return new Admission(s, NOW, NOW.plusSeconds(30), true, IRON, true, true, inventory, bank);
    }

    private static InventoryWitness verified(ContainerObservation observation) {
        return new InventoryWitness(observation, true, BASE_FORMS);
    }

    private static BankWitness bankWitness(ContainerObservation observation, String owner, Origin origin) {
        return new BankWitness(observation, owner, origin, true, true, true, BASE_FORMS);
    }

    private static FixtureSnapshot snapshot(String account, int epoch, int generation, long revision,
            SkillObservation skill, ContainerObservation inventory, ContainerObservation bank) {
        FixtureSnapshot.Builder builder = FixtureSnapshot.builder(AccountScope.of(account, epoch))
            .generation(generation).revision(revision).skill("firemaking", skill)
            .accountType(Evidence.verified(IRON, READ, WITNESS)).membersWorld(Evidence.verified(false, READ, WITNESS));
        if (inventory != null) builder.container(inventory);
        if (bank != null) builder.container(bank);
        return builder.build();
    }

    private static ContainerObservation inventory(Map<Integer, Long> items) {
        return new ContainerObservation(Container.INVENTORY, ContainerState.CURRENT, READ, WITNESS, items);
    }

    private static ContainerObservation bank(ContainerState state, Instant time, Map<Integer, Long> items) {
        return new ContainerObservation(Container.BANK, state, time, WITNESS, items);
    }

    private static Object at(Map<String, ?> map, String... keys) {
        Object node = map;
        for (String key : keys) {
            if (!(node instanceof Map)) return null;
            node = ((Map<?, ?>) node).get(key);
        }
        return node;
    }

    private void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
        checks++;
    }
}
