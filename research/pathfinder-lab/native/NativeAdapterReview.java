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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import javax.swing.SwingUtilities;
import pf.Json;

public final class NativeAdapterReview {
    private static final String A = "live-00000000001a";
    private static final String B = "live-00000000001b";
    private static final String SOURCE = "PF-L10 synthetic";
    private static final String AUTHORITY = "pf-l10-lab";
    private static final Instant NOW = Instant.parse("2026-12-05T12:00:00Z");
    private static final Instant READ = NOW.minusSeconds(1);
    private static final Instant CAPTURE = Instant.parse("2026-12-04T09:00:00.123456789Z");
    private static final Instant EXPIRY = NOW.plusSeconds(20);
    private static final int NORMAL = 1511, OAK = 1521, TOOL = 590, NOTE = 100_009;
    private static final long MAX = 1_000_000_000_000L;
    private static final Goal XP_160 = new Goal(GoalKind.CLIENT_XP, 160);
    private static final Goal XP_ZERO = new Goal(GoalKind.CLIENT_XP, 0);
    private static final Forms BASE = new Forms(Map.of(), Set.of());
    private static final Forms NOTED = new Forms(Map.of(NOTE, NORMAL), Set.of());
    private static final SkillObservation ZERO = new SkillObservation(
            Evidence.verified(1, READ, SOURCE), Evidence.quantity(0, READ, SOURCE));
    private static final ContainerObservation CURRENT = box(Container.INVENTORY, ContainerState.CURRENT, READ,
            Map.of(TOOL, 1L, NORMAL, 2L));
    private static final ContainerObservation BANK = box(Container.BANK, ContainerState.HISTORICAL, CAPTURE,
            Map.of(NORMAL, 4L));

    private final Path jar;
    private final List<Object> traces = new ArrayList<>();
    private final Map<String, Integer> totals = new TreeMap<>();
    private final Map<String, Integer> passes = new TreeMap<>();
    private int engineCalls;

    private NativeAdapterReview(Path jar) {
        this.jar = jar;
    }

    public static void main(String[] args) throws Exception {
        NativeAdapterReview review = new NativeAdapterReview(Path.of(args[0]));
        review.oracleCases();
        review.admission();
        review.stock();
        review.fences();
        review.orderingAndClock();
        SwingUtilities.invokeAndWait(review::dispatcher);
        Files.writeString(Path.of(args[1]), Json.write(review.traces), StandardCharsets.UTF_8);
        review.totals.forEach((group, count) -> System.out.printf("%s %d/%d%n", group,
                review.passes.getOrDefault(group, 0), count));
        System.out.printf("Engine calls: %d%n", review.engineCalls);
        if (!review.passes.equals(review.totals)) System.exit(1);
    }

    private void oracleCases() throws Exception {
        FixtureSnapshot standard = sample(1, ZERO, CURRENT, BANK);
        oracle("max-overlap", plan(standard, inventory(CURRENT, BASE), bank(BANK), XP_160));

        ContainerObservation mixed = box(Container.INVENTORY, ContainerState.CURRENT, READ,
                Map.of(TOOL, 1L, NORMAL, 2L, NOTE, 1L));
        oracle("known-mixed", plan(sample(2, ZERO, mixed, BANK), inventory(mixed, NOTED), bank(BANK), XP_160));

        ContainerObservation currentPartial = box(Container.INVENTORY, ContainerState.INCOMPLETE, READ, CURRENT.items());
        ContainerObservation partial = box(Container.BANK, ContainerState.INCOMPLETE, READ, Map.of(NORMAL, 1L))
                .withRetained(BANK);
        FixtureSnapshot retained = sample(3, ZERO, currentPartial, partial);
        oracle("partial-selected", plan(retained, inventory(currentPartial, BASE), bank(partial), XP_160));
        BankWitness restore = new BankWitness(BANK, A, Origin.SAME_ACCOUNT_STORE_RESTORE, true, true, true, BASE);
        oracle("retained-selected", plan(retained, inventory(currentPartial, BASE), restore, XP_160));

        oracle("zero-complete", plan(sample(4, ZERO, null, null), null, null, XP_ZERO));
        SkillObservation level = new SkillObservation(ZERO.level(), Evidence.unavailable());
        oracle("level-only-xp", plan(sample(5, level, null, null), null, null, XP_ZERO));
        SkillObservation contradiction = new SkillObservation(Evidence.verified(15, READ, SOURCE), ZERO.exactXp());
        oracle("contradictory-skill", plan(sample(6, contradiction, null, null), null, null, XP_ZERO));
        oracle("unknown-preserved", plan(sample(7, SkillObservation.unobserved(), null, null), null, null, XP_160));
    }

    private void admission() throws Exception {
        FixtureSnapshot baseline = sample(10, ZERO, CURRENT, BANK);
        NativeEvidenceAdapter adapter = new NativeEvidenceAdapter(AUTHORITY);
        adapter.publish(baseline, null);
        equal("semantic", "bare-publication", false, adapter.request(XP_160, NOW).isPresent());
        adapter.publish(baseline, witness(sample(10, ZERO, CURRENT, BANK), null, null, NOW, EXPIRY));
        equal("semantic", "equal-looking-publication", false, adapter.request(XP_160, NOW).isPresent());
        adapter.publish(baseline, new Admission(baseline, NOW, EXPIRY, false, AccountType.IRONMAN,
                true, true, null, null));
        equal("semantic", "ordinary-world-unverified", false, adapter.request(XP_160, NOW).isPresent());

        Evidence<AccountType> iron = Evidence.verified(AccountType.IRONMAN, READ, SOURCE);
        Evidence<Boolean> f2p = Evidence.verified(false, READ, SOURCE);
        Object[][] invalid = {
            {"unknown-world", snapshot(AccountScope.of(A, 1), 1, 11, ZERO, null, null, Evidence.unknown(), iron)},
            {"future-world", snapshot(AccountScope.of(A, 1), 1, 11, ZERO, null, null,
                    Evidence.verified(false, NOW.plusSeconds(1), SOURCE), iron)},
            {"stale-mode", snapshot(AccountScope.of(A, 1), 1, 11, ZERO, null, null, f2p,
                    Evidence.stale(AccountType.IRONMAN, READ, SOURCE))},
            {"demo", snapshot(AccountScope.of("A", 1), 1, 11, ZERO, null, null, f2p, iron)},
            {"live-shape", snapshot(AccountScope.of("live-invalid", 1), 1, 11, ZERO, null, null, f2p, iron)},
            {"revision-too-large", snapshot(AccountScope.of(A, 1), 1, MAX + 1, ZERO, null, null, f2p, iron)}
        };
        for (Object[] row : invalid) {
            FixtureSnapshot bad = (FixtureSnapshot) row[1];
            adapter.publish(bad, witness(bad, null, null, NOW, EXPIRY));
            equal("semantic", (String) row[0], false, adapter.request(XP_160, NOW).isPresent());
        }
        FixtureSnapshot members = snapshot(AccountScope.of(A, 1), 1, 12, ZERO, null, null,
                Evidence.verified(true, READ, SOURCE), Evidence.verified(AccountType.REGULAR, READ, SOURCE));
        adapter.publish(members, new Admission(members, NOW, EXPIRY, true, AccountType.REGULAR, true, true, null, null));
        equal("semantic", "qualified-members-regular", true, adapter.request(XP_160, NOW).isPresent());
        adapter.publish(members, witness(members, null, null, NOW, EXPIRY));
        equal("semantic", "mode-mismatch", false, adapter.request(XP_160, NOW).isPresent());

        SkillObservation stale = new SkillObservation(Evidence.stale(15, READ, SOURCE),
                Evidence.quantity(0, NOW.plusSeconds(1), SOURCE));
        Request staleTicket = plan(sample(13, stale, null, null), null, null, XP_ZERO);
        equal("semantic", "nonconfirming-skills", List.of("STALE", "UNKNOWN", "UNKNOWN_PROGRESS"), List.of(
                at(staleTicket.message, "account", "skills", "firemaking", "level", "status"),
                at(staleTicket.message, "account", "skills", "firemaking", "xpObserved", "status"),
                run(staleTicket).get("reachability")));
        adapter.publish(baseline, new Admission(baseline, NOW, EXPIRY, true, AccountType.IRONMAN,
                false, true, null, null));
        Request noFreshness = adapter.request(XP_ZERO, NOW).orElseThrow();
        equal("semantic", "xp-without-freshness", "INDETERMINATE", at(run(noFreshness), "observed", "status"));
        SkillObservation negative = new SkillObservation(ZERO.level(), Evidence.verified(-1L, READ, SOURCE));
        Request invalidXp = plan(sample(14, negative, null, null), null, null, XP_ZERO);
        Map<String, Object> negativeReply = run(invalidXp);
        detail("semantic", "negative-xp-wire", true, !"ERROR".equals(negativeReply.get("type")),
                Map.of("request", invalidXp.message, "reply", negativeReply));
    }

    private void stock() throws Exception {
        FixtureSnapshot standard = sample(20, ZERO, CURRENT, BANK);
        checkBox("inventory-mismatched-identity", standard,
                inventory(box(Container.INVENTORY, ContainerState.CURRENT, READ, CURRENT.items()), BASE), bank(BANK),
                "inventory", null);
        checkBox("inventory-absent-witness", standard, null, bank(BANK), "inventory", null);

        ContainerObservation empty = box(Container.INVENTORY, ContainerState.CURRENT, READ, Map.of());
        checkBox("inventory-witnessed-empty", sample(21, ZERO, empty, null), inventory(empty, BASE), null,
                "inventory", "COMPLETE");
        ContainerObservation unavailable = ContainerObservation.unavailable(Container.INVENTORY);
        checkBox("inventory-unavailable", sample(22, ZERO, unavailable, null), inventory(unavailable, BASE), null,
                "inventory", null);

        Map<String, BankWitness> rejected = Map.of(
                "wrong-owner", new BankWitness(BANK, B, Origin.ACCEPTED_HOST_CAPTURE, true, true, true, BASE),
                "missing-origin", new BankWitness(BANK, A, null, true, true, true, BASE),
                "missing-custody", new BankWitness(BANK, A, Origin.ACCEPTED_HOST_CAPTURE, false, true, true, BASE),
                "capture-mode-world", new BankWitness(BANK, A, Origin.ACCEPTED_HOST_CAPTURE, true, false, true, BASE),
                "unqualified-capture-clock", new BankWitness(BANK, A, Origin.ACCEPTED_HOST_CAPTURE, true, true, false, BASE),
                "bank-mismatched-identity", bank(box(Container.BANK, ContainerState.HISTORICAL, CAPTURE, BANK.items())));
        for (Map.Entry<String, BankWitness> entry : new TreeMap<>(rejected).entrySet())
            checkBox(entry.getKey(), standard, inventory(CURRENT, BASE), entry.getValue(), "bank", null);
        ContainerObservation future = box(Container.BANK, ContainerState.HISTORICAL, NOW.plusSeconds(1), BANK.items());
        checkBox("future-capture", sample(23, ZERO, CURRENT, future), inventory(CURRENT, BASE), bank(future), "bank", null);

        ContainerObservation unknownCarried = box(Container.INVENTORY, ContainerState.CURRENT, READ, Map.of(TOOL, 1L, NOTE, 1L));
        checkBox("unresolved-inventory-form", sample(24, ZERO, unknownCarried, BANK), inventory(unknownCarried, BASE),
                bank(BANK), "bank", null);
        ContainerObservation unknownBank = box(Container.BANK, ContainerState.HISTORICAL, CAPTURE,
                Map.of(NORMAL, 4L, OAK, 8L, NOTE, 1L));
        Request disjoint = plan(sample(25, ZERO, CURRENT, unknownBank), inventory(CURRENT, BASE), bank(unknownBank), XP_160);
        equal("semantic", "unknown-form-keeps-disjoint-positive", Map.of("item:1521", Map.of("unnoted", 8L)),
                at(disjoint.message, "account", "containers", "bank", "items"));
        equal("semantic", "unknown-form-partial-coverage", "HISTORICAL_PARTIAL",
                at(run(disjoint), "stock", "coverage", "bank"));

        Forms unrelated = new Forms(Map.of(), Set.of(NOTE));
        BankWitness knownNote = new BankWitness(unknownBank, A, Origin.ACCEPTED_HOST_CAPTURE, true, true, true, NOTED);
        Request conflict = plan(sample(26, ZERO, unknownCarried, unknownBank), inventory(unknownCarried, unrelated),
                knownNote, XP_160);
        Map<String, Object> conflictReply = run(conflict);
        detail("semantic", "contradictory-form-witnesses", true,
                !"CONDITIONAL_REACHABLE".equals(conflictReply.get("reachability")),
                Map.of("request", conflict.message, "reply", conflictReply));

        ContainerObservation exactLimit = box(Container.INVENTORY, ContainerState.CURRENT, READ, Map.of(NORMAL, MAX, TOOL, 1L));
        Request large = plan(sample(27, ZERO, exactLimit, null), inventory(exactLimit, BASE), null, XP_160);
        equal("semantic", "quantity-at-wire-limit", MAX, at(run(large), "stock", "usableCurrent", "item:1511"));
        ContainerObservation oversize = box(Container.INVENTORY, ContainerState.CURRENT, READ, Map.of(NORMAL, MAX + 1));
        checkBox("quantity-over-limit", sample(28, ZERO, oversize, BANK), inventory(oversize, BASE), bank(BANK), "inventory", null);
        ContainerObservation sum = box(Container.BANK, ContainerState.HISTORICAL, CAPTURE, Map.of(NOTE, MAX, NOTE + 1, 1L));
        BankWitness aliases = new BankWitness(sum, A, Origin.ACCEPTED_HOST_CAPTURE, true, true, true,
                new Forms(Map.of(NOTE, NORMAL, NOTE + 1, NORMAL), Set.of()));
        checkBox("noted-quantity-sum-over-limit", sample(29, ZERO, null, sum), null, aliases, "bank", null);

        ContainerObservation unrepresentable = box(Container.BANK, ContainerState.HISTORICAL,
                Instant.parse("-0001-01-01T00:00:00Z"), BANK.items());
        Request date = plan(sample(30, ZERO, CURRENT, unrepresentable), inventory(CURRENT, BASE), bank(unrepresentable), XP_160);
        Map<String, Object> dateReply = run(date);
        detail("semantic", "capture-outside-wire-calendar", true, !"ERROR".equals(dateReply.get("type")),
                Map.of("request", date.message, "reply", dateReply));
    }

    private void fences() throws Exception {
        FixtureSnapshot s = sample(40, ZERO, null, null);
        NativeEvidenceAdapter adapter = new NativeEvidenceAdapter(AUTHORITY);
        Request ticket = publish(adapter, s, NOW, EXPIRY);
        Map<String, Object> reply = run(ticket);
        Map<String, Object> expectedFence = Map.of("authority", AUTHORITY, "account", A, "epoch", 1L, "revision", 40L);
        Map<String, Object> changes = new TreeMap<>(Map.of("authority", "other-host", "account", B, "epoch", 99L, "revision", 99L));
        for (Map.Entry<String, Object> entry : changes.entrySet()) {
            Map<String, Object> bad = new TreeMap<>(expectedFence);
            bad.put(entry.getKey(), entry.getValue());
            equal("fence", "wrong-" + entry.getKey(), false, adapter.accept(ticket, altered(reply, "fence", bad), NOW));
        }
        equal("fence", "wrong-request", false, adapter.accept(ticket, altered(reply, "requestId", "other"), NOW));
        equal("fence", "wrong-schema", false, adapter.accept(ticket, altered(reply, "schema", "pathfinder.numeric/1"), NOW));
        equal("fence", "other-goal-kind", false, adapter.accept(ticket,
                altered(reply, "goal", Map.of("skill", "firemaking", "baseLevel", 2L, "thresholdXp", 83L)), NOW));
        equal("fence", "wrong-goal-amount", false, adapter.accept(ticket,
                altered(reply, "goal", Map.of("skill", "firemaking", "xpClientAtLeast", 83L, "thresholdXp", 83L)), NOW));
        equal("fence", "valid-after-bad-responses", true, adapter.accept(ticket, reply, NOW));
        equal("fence", "ticket-replay", false, adapter.accept(ticket, reply, NOW));

        Request newerGoal = adapter.request(new Goal(GoalKind.BASE_LEVEL, 2), NOW).orElseThrow();
        equal("fence", "old-reply-new-goal", false, adapter.accept(newerGoal, reply, NOW));
        Map<String, Object> levelReply = run(newerGoal);
        Map<String, Object> badThreshold = altered(levelReply, "goal", Map.of("skill", "firemaking",
                "baseLevel", 2L, "thresholdXp", 999L));
        detail("defense", "inconsistent-derived-threshold", false, adapter.accept(newerGoal, badThreshold, NOW), badThreshold.get("goal"));

        Request a = publish(adapter, s, NOW, EXPIRY);
        Map<String, Object> aReply = run(a);
        adapter.invalidate();
        equal("fence", "hop-invalidation", false, adapter.accept(a, aReply, NOW));
        FixtureSnapshot b = snapshot(AccountScope.of(B, 2), 2, 1, ZERO, null, null,
                Evidence.verified(false, READ, SOURCE), Evidence.verified(AccountType.IRONMAN, READ, SOURCE));
        publish(adapter, b, NOW, EXPIRY);
        FixtureSnapshot aAgain = snapshot(AccountScope.of(A, 3), 3, 1, ZERO, null, null,
                Evidence.verified(false, READ, SOURCE), Evidence.verified(AccountType.IRONMAN, READ, SOURCE));
        Request returned = publish(adapter, aAgain, NOW, EXPIRY);
        equal("fence", "a-b-a-old-output", false, adapter.accept(returned, aReply, NOW));
        Map<String, Object> returnedReply = run(returned);
        FixtureSnapshot rebound = snapshot(AccountScope.of(A, 3), 4, 1, ZERO, null, null,
                Evidence.verified(false, READ, SOURCE), Evidence.verified(AccountType.IRONMAN, READ, SOURCE));
        publish(adapter, rebound, NOW, EXPIRY);
        equal("fence", "same-wire-fence-new-generation", false, adapter.accept(returned, returnedReply, NOW));
        FixtureSnapshot signedOut = FixtureSnapshot.builder(AccountScope.signedOut(5)).build();
        adapter.publish(signedOut, witness(signedOut, null, null, NOW, EXPIRY));
        equal("fence", "signout-request", false, adapter.request(XP_160, NOW).isPresent());
    }

    private void orderingAndClock() throws Exception {
        FixtureSnapshot old = sample(50, ZERO, null, null);
        FixtureSnapshot next = sample(51, ZERO, null, null);
        NativeEvidenceAdapter adapter = new NativeEvidenceAdapter(AUTHORITY);

        Request pending = publish(adapter, old, NOW, EXPIRY);
        Map<String, Object> delayed = run(pending);
        publish(adapter, next, NOW.plusSeconds(10), EXPIRY);
        equal("fence", "newer-revision-retires-ticket", false, adapter.accept(pending, delayed, NOW.plusSeconds(11)));
        adapter.publish(old, witness(old, null, null, NOW, EXPIRY));
        detail("boundary", "direct-late-revision", 51L,
                revision(adapter, NOW.plusSeconds(12)), Map.of("order", List.of(50, 51, 50)));

        pending = publish(adapter, next, NOW, EXPIRY);
        Map<String, Object> nextReply = run(pending);
        equal("fence", "inclusive-expiry", false, adapter.accept(pending, nextReply, EXPIRY));
        equal("fence", "rollback-after-expiry-without-publish", false, adapter.request(XP_160, NOW).isPresent());
        adapter.publish(next, witness(next, null, null, EXPIRY.plusSeconds(1), EXPIRY.plusSeconds(30)));
        detail("lifecycle", "renew-expired-same-publication", false,
                adapter.request(XP_160, EXPIRY.plusSeconds(1)).isPresent(), Map.of("revision", 51, "same-object", true));

        publish(adapter, old, NOW, EXPIRY);
        adapter.request(XP_160, NOW.plusSeconds(10)).orElseThrow();
        equal("fence", "backward-without-publish", false, adapter.request(XP_160, NOW.plusSeconds(9)).isPresent());

        publish(adapter, old, NOW, EXPIRY);
        adapter.request(XP_160, NOW.plusSeconds(10)).orElseThrow();
        adapter.publish(next, witness(next, null, null, NOW.plusSeconds(5), EXPIRY));
        detail("lifecycle", "successor-resets-observed-clock", false, adapter.request(XP_160, NOW.plusSeconds(9)).isPresent(),
                Map.of("last-clock", NOW.plusSeconds(10).toString(), "evaluated", NOW.plusSeconds(5).toString(),
                        "requested", NOW.plusSeconds(9).toString(), "revision", 51));

        publish(adapter, old, NOW, EXPIRY);
        adapter.invalidate();
        adapter.publish(old, witness(old, null, null, NOW, EXPIRY));
        detail("boundary", "direct-replay-after-raw-hop", false, adapter.request(XP_160, NOW).isPresent(),
                Map.of("revision", 50, "same-object", true));
    }

    private void dispatcher() {
        FixtureDispatcher dispatcher = new FixtureDispatcher(new Registry(List.of(), List.of()), new FixtureClock(NOW));
        int generation = dispatcher.bind();
        FixtureSnapshot old = sample(50, ZERO, null, null);
        FixtureSnapshot next = sample(51, ZERO, null, null);
        equal("dispatcher", "fixture-generation", generation, old.generation());
        equal("dispatcher", "initial-publication", true, dispatcher.publish(old));
        equal("dispatcher", "successor-publication", true, dispatcher.publish(next));
        equal("dispatcher", "old-revision-dropped", false, dispatcher.publish(old));
        equal("dispatcher", "replay-dropped", false, dispatcher.publish(next));
        dispatcher.bind();
        equal("dispatcher", "retired-generation-dropped", false, dispatcher.publish(next));
        dispatcher.retire();
        equal("dispatcher", "retired-dispatcher-drops-publication", false, dispatcher.publish(next));
    }

    private static Object revision(NativeEvidenceAdapter adapter, Instant now) {
        return adapter.request(XP_160, now).map(r -> at(r.message, "account", "revision")).orElse(null);
    }

    private static FixtureSnapshot sample(long revision, SkillObservation skill, ContainerObservation inventory,
            ContainerObservation bank) {
        return snapshot(AccountScope.of(A, 1), 1, revision, skill, inventory, bank,
                Evidence.verified(false, READ, SOURCE), Evidence.verified(AccountType.IRONMAN, READ, SOURCE));
    }

    private static FixtureSnapshot snapshot(AccountScope scope, int generation, long revision, SkillObservation skill,
            ContainerObservation inventory, ContainerObservation bank, Evidence<Boolean> world, Evidence<AccountType> mode) {
        FixtureSnapshot.Builder builder = FixtureSnapshot.builder(scope).generation(generation).revision(revision)
                .skill("firemaking", skill).membersWorld(world).accountType(mode);
        if (inventory != null) builder.container(inventory);
        if (bank != null) builder.container(bank);
        return builder.build();
    }

    private static ContainerObservation box(Container kind, ContainerState state, Instant time, Map<Integer, Long> items) {
        return new ContainerObservation(kind, state, time, SOURCE, items);
    }

    private static Admission witness(FixtureSnapshot s, InventoryWitness i, BankWitness b, Instant now, Instant expiry) {
        return new Admission(s, now, expiry, true, AccountType.IRONMAN, true, true, i, b);
    }

    private static InventoryWitness inventory(ContainerObservation box, Forms forms) {
        return new InventoryWitness(box, true, forms);
    }

    private static BankWitness bank(ContainerObservation box) {
        return new BankWitness(box, A, Origin.ACCEPTED_HOST_CAPTURE, true, true, true, BASE);
    }

    private static Request plan(FixtureSnapshot s, InventoryWitness i, BankWitness b, Goal goal) {
        NativeEvidenceAdapter adapter = new NativeEvidenceAdapter(AUTHORITY);
        adapter.publish(s, witness(s, i, b, NOW, EXPIRY));
        return adapter.request(goal, NOW).orElseThrow();
    }

    private static Request publish(NativeEvidenceAdapter adapter, FixtureSnapshot s, Instant now, Instant expiry) {
        adapter.publish(s, witness(s, null, null, now, expiry));
        return adapter.request(XP_160, now).orElseThrow();
    }

    private void checkBox(String label, FixtureSnapshot s, InventoryWitness i, BankWitness b, String box, String coverage) {
        Request request = plan(s, i, b, XP_160);
        detail("semantic", label, coverage, at(request.message, "account", "containers", box, "coverage"), request.message);
    }

    private Map<String, Object> run(Request ticket) throws Exception {
        Path output = Files.createTempFile("pf-l10-reply-", ".json");
        try {
            Process process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                    "-jar", jar.toString()).redirectOutput(output.toFile()).redirectError(ProcessBuilder.Redirect.INHERIT).start();
            try (java.io.OutputStream stdin = process.getOutputStream()) {
                stdin.write(Json.write(ticket.message).getBytes(StandardCharsets.UTF_8));
            }
            if (!process.waitFor(15, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new IllegalStateException("Pinned numeric subprocess timed out");
            }
            if (process.exitValue() != 0) throw new IllegalStateException("Pinned numeric subprocess failed");
            engineCalls++;
            return Json.parseObject(Files.readString(output));
        } finally {
            Files.deleteIfExists(output);
        }
    }

    private void oracle(String id, Request ticket) throws Exception {
        traces.add(Map.of("group", "oracle", "case", id, "request", ticket.message, "reply", run(ticket)));
    }

    private void equal(String group, String label, Object expected, Object actual) {
        detail(group, label, expected, actual, null);
    }

    private void detail(String group, String label, Object expected, Object actual, Object evidence) {
        Map<String, Object> row = new TreeMap<>();
        boolean pass = java.util.Objects.equals(expected, actual);
        row.put("group", group);
        row.put("case", label);
        row.put("expected", expected);
        row.put("actual", actual);
        row.put("pass", pass);
        if (evidence != null) row.put("evidence", evidence);
        traces.add(row);
        totals.merge(group, 1, Integer::sum);
        if (pass) passes.merge(group, 1, Integer::sum);
        else System.out.printf("FAIL %s/%s expected %s, observed %s%n", group, label, expected, actual);
    }

    private static Map<String, Object> altered(Map<String, Object> original, String key, Object value) {
        Map<String, Object> changed = new TreeMap<>(original);
        changed.put(key, value);
        return changed;
    }

    private static Object at(Map<String, ?> map, String... path) {
        Object node = map;
        for (String key : path) {
            if (!(node instanceof Map)) return null;
            node = ((Map<?, ?>) node).get(key);
        }
        return node;
    }
}
