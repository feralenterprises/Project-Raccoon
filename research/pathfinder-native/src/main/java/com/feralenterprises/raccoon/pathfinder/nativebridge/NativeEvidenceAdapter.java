package com.feralenterprises.raccoon.pathfinder.nativebridge;

import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.SkillObservation;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/** Read-only, thread-confined consumer. A future host must supply qualified witnesses and drive invalidation. */
final class NativeEvidenceAdapter {
    private static final String SCHEMA = "pathfinder.numeric/2";
    private static final String ACCOUNT_SCHEMA = "pathfinder.engine.account/3";
    private static final String SKILL = "firemaking";
    private static final long WIRE_MAX_QUANTITY = 1_000_000_000_000L;
    // Exact unnoted item IDs from PF-K03, including the reusable tinderbox.
    private static final Set<Integer> UNNOTED = Set.of(1511, 1517, 1519, 1521, 590);

    enum GoalKind {
        BASE_LEVEL("baseLevel"), CLIENT_XP("xpClientAtLeast");
        final String field;
        GoalKind(String field) { this.field = field; }
    }

    enum Origin { ACCEPTED_HOST_CAPTURE, SAME_ACCOUNT_STORE_RESTORE }

    static final class Goal {
        final GoalKind kind;
        final long target;
        Goal(GoalKind kind, long target) {
            this.kind = Objects.requireNonNull(kind);
            if (kind == GoalKind.BASE_LEVEL ? target < 1 || target > 99 : target < 0 || target > 200_000_000)
                throw new IllegalArgumentException("Firemaking target outside the admitted range");
            this.target = target;
        }
    }

    /** Classifications must come from a trusted item-form witness for this exact observed container. */
    static final class Forms {
        final Map<Integer, Integer> notedToUnnoted;
        final Set<Integer> unrelated;
        Forms(Map<Integer, Integer> notedToUnnoted, Set<Integer> unrelated) {
            this.notedToUnnoted = Map.copyOf(notedToUnnoted);
            this.unrelated = Set.copyOf(unrelated);
            this.notedToUnnoted.forEach((id, base) -> {
                if (id <= 0 || UNNOTED.contains(id) || !UNNOTED.contains(base) || this.unrelated.contains(id))
                    throw new IllegalArgumentException("inconsistent noted-item classification");
            });
            if (this.unrelated.stream().anyMatch(id -> id <= 0 || UNNOTED.contains(id)))
                throw new IllegalArgumentException("inconsistent unrelated-item classification");
        }
    }

    static final class InventoryWitness {
        final ContainerObservation observation;
        final boolean complete;
        final Forms forms;
        InventoryWitness(ContainerObservation observation, boolean complete, Forms forms) {
            this.observation = Objects.requireNonNull(observation);
            this.complete = complete;
            this.forms = Objects.requireNonNull(forms);
        }
    }

    static final class BankWitness {
        final ContainerObservation observation;
        final String owner;
        final Origin origin;
        final boolean custodyVerified;
        final boolean captureWorldAndModeEligible;
        final boolean clockAndHistoricalFreshnessVerified;
        final Forms forms;

        BankWitness(ContainerObservation observation, String owner, Origin origin, boolean custodyVerified,
                boolean captureWorldAndModeEligible, boolean clockAndHistoricalFreshnessVerified, Forms forms) {
            this.observation = Objects.requireNonNull(observation);
            this.owner = Objects.requireNonNull(owner);
            this.origin = origin;
            this.custodyVerified = custodyVerified;
            this.captureWorldAndModeEligible = captureWorldAndModeEligible;
            this.clockAndHistoricalFreshnessVerified = clockAndHistoricalFreshnessVerified;
            this.forms = Objects.requireNonNull(forms);
        }
    }

    /**
     * Issued only by an admitted observation consumer, for the exact immutable publication it evaluated.
     * The caller establishes live world/mode eligibility, per-skill freshness, and the validity window.
     * Snapshot shape and descriptive source labels alone cannot issue this witness.
     */
    static final class Admission {
        final FixtureSnapshot snapshot;
        final Instant evaluatedAt;
        final Instant expiresAt;
        final boolean ordinaryWorldVerified;
        final FixtureSnapshot.AccountType eligibleAccountType;
        final boolean xpFresh;
        final boolean baseLevelFresh;
        final InventoryWitness inventory;
        final BankWitness bank;

        Admission(FixtureSnapshot snapshot, Instant evaluatedAt, Instant expiresAt, boolean ordinaryWorldVerified,
                FixtureSnapshot.AccountType eligibleAccountType, boolean xpFresh, boolean baseLevelFresh,
                InventoryWitness inventory, BankWitness bank) {
            this.snapshot = Objects.requireNonNull(snapshot);
            this.evaluatedAt = Objects.requireNonNull(evaluatedAt);
            this.expiresAt = Objects.requireNonNull(expiresAt);
            this.ordinaryWorldVerified = ordinaryWorldVerified;
            this.eligibleAccountType = eligibleAccountType;
            this.xpFresh = xpFresh;
            this.baseLevelFresh = baseLevelFresh;
            this.inventory = inventory;
            this.bank = bank;
        }

        boolean validAt(Instant now) {
            return !now.isBefore(evaluatedAt) && now.isBefore(expiresAt);
        }

        boolean admits(Instant now) {
            return validAt(now) && snapshot.scope().live() && snapshot.scope().account().matches("live-[0-9a-f]{12}")
                && snapshot.scope().epoch() >= 0 && snapshot.generation() >= 0
                && snapshot.revision() >= 0 && snapshot.revision() <= WIRE_MAX_QUANTITY && ordinaryWorldVerified
                && eligibleAccountType != null && verifiedAt(snapshot.membersWorld(), evaluatedAt)
                && verifiedAt(snapshot.accountType(), evaluatedAt) && snapshot.accountType().value() == eligibleAccountType;
        }
    }

    static final class Request {
        final Map<String, Object> message;
        private final Map<String, Object> fence;
        private final Goal goal;

        private Request(Map<String, Object> message, Map<String, Object> fence, Goal goal) {
            this.message = message;
            this.fence = fence;
            this.goal = goal;
        }

        private boolean matches(Map<String, ?> reply) {
            if (!SCHEMA.equals(reply.get("schema")) || !"NUMERIC_PLAN_RESPONSE".equals(reply.get("type"))
                    || !message.get("requestId").equals(reply.get("requestId")) || !fence.equals(reply.get("fence"))
                    || !"UNKNOWN".equals(reply.get("xpPrecision")) || !(reply.get("goal") instanceof Map))
                return false;
            Map<?, ?> returnedGoal = (Map<?, ?>) reply.get("goal");
            String otherGoal = goal.kind == GoalKind.BASE_LEVEL ? GoalKind.CLIENT_XP.field : GoalKind.BASE_LEVEL.field;
            return SKILL.equals(returnedGoal.get("skill")) && Long.valueOf(goal.target).equals(returnedGoal.get(goal.kind.field))
                && !returnedGoal.containsKey(otherGoal);
        }
    }

    private final String authority;
    private long requestSequence;
    private Admission publication;
    private Instant lastClockSample;
    private Request pending;

    NativeEvidenceAdapter(String authority) {
        this.authority = Objects.requireNonNull(authority);
        if (!authority.matches("[a-z][a-z0-9:_-]{0,127}")) throw new IllegalArgumentException("invalid publisher authority");
    }

    /** The host calls this only for an accepted publication on its consumer thread. */
    void publish(FixtureSnapshot snapshot, Admission witness) {
        pending = null;
        publication = witness != null && witness.snapshot == snapshot ? witness : null;
        lastClockSample = publication == null ? null : publication.evaluatedAt;
    }

    /** Call on a raw lifecycle transition or authority retirement, even if the scope has not yet changed. */
    void invalidate() {
        publication = null;
        lastClockSample = null;
        pending = null;
    }

    Optional<Request> request(Goal goal, Instant now) {
        pending = null;
        if (!currentAt(now)) return Optional.empty();

        FixtureSnapshot snapshot = publication.snapshot;
        Map<String, Object> fence = Map.of("authority", authority, "account", snapshot.scope().account(),
            "epoch", (long) snapshot.scope().epoch(), "revision", snapshot.revision());
        SkillObservation skill = snapshot.skill(SKILL);
        Map<String, Object> account = Map.of("schema", ACCOUNT_SCHEMA,
            "authority", authority, "account", snapshot.scope().account(),
            "epoch", (long) snapshot.scope().epoch(), "revision", snapshot.revision(),
            "skills", Map.of(SKILL, Map.of(
                "xpObserved", cell(skill.exactXp(), publication.xpFresh, publication.evaluatedAt),
                "level", cell(skill.level(), publication.baseLevelFresh, publication.evaluatedAt))),
            "containers", containers(publication));

        requestSequence = Math.incrementExact(requestSequence);
        Map<String, Object> message = Map.of("schema", SCHEMA, "type", "NUMERIC_PLAN_REQUEST",
            "requestId", "native-" + requestSequence, "xpPrecision", "UNKNOWN",
            "goal", Map.of("skill", SKILL, goal.kind.field, goal.target), "account", account);
        pending = new Request(message, fence, goal);
        return Optional.of(pending);
    }

    /**
     * Pair transport output with its ticket and the exact current publication. Binding generation is fenced
     * locally by publication identity and retirement, because it has no field in numeric/2.
     */
    boolean accept(Request ticket, Map<String, ?> reply, Instant now) {
        if (!currentAt(now) || ticket == null || pending != ticket || reply == null || !ticket.matches(reply))
            return false;
        pending = null;
        return true;
    }

    private boolean currentAt(Instant now) {
        if (publication == null) return false;
        if (now == null || now.isBefore(lastClockSample) || !publication.admits(now)) {
            invalidate();
            return false;
        }
        lastClockSample = now;
        return true;
    }

    private static Map<String, Object> cell(Evidence<? extends Number> evidence, boolean fresh, Instant evaluatedAt) {
        if (fresh && verifiedAt(evidence, evaluatedAt))
            return Map.of("status", "VERIFIED", "value", evidence.value().longValue());
        if (evidence.status() == EvidenceStatus.STALE || verifiedAt(evidence, evaluatedAt))
            return Map.of("status", "STALE");
        return Map.of("status", "UNKNOWN");
    }

    private static boolean verifiedAt(Evidence<?> evidence, Instant at) {
        EvidenceStatus status = evidence.status();
        return (status == EvidenceStatus.VERIFIED || status == EvidenceStatus.VERIFIED_ZERO)
            && evidence.observedAt() != null && !evidence.observedAt().isAfter(at);
    }

    private static Map<String, Object> containers(Admission admission) {
        Map<String, Object> containers = new TreeMap<>();
        Stock current = null;
        InventoryWitness inventory = admission.inventory;
        if (inventory != null && inventory.observation == admission.snapshot.container(Container.INVENTORY)
                && timedAt(inventory.observation, admission.evaluatedAt)) {
            ContainerState state = inventory.observation.state();
            if (state == ContainerState.CURRENT || state == ContainerState.INCOMPLETE) {
                current = stock(inventory.observation, inventory.forms, inventory.complete && state == ContainerState.CURRENT);
                if (current != null) containers.put("inventory", current.wire("CURRENT", null));
            }
        }

        BankWitness bank = admission.bank;
        if (bank != null && bankAdmitted(admission, bank) && (current == null || !current.unresolvedForm)) {
            Stock historical = stock(bank.observation, bank.forms, bank.observation.state() == ContainerState.HISTORICAL);
            if (historical != null) {
                // An unclassified historical item could be the noted counterpart of a known carried item.
                if (current != null && historical.unresolvedForm)
                    historical.items.keySet().removeAll(current.items.keySet());
                Map<String, Object> provenance = Map.of("kind", "TIMED_BANK_CAPTURE",
                    "capturedAtUtc", bank.observation.observedAt().toString(), "origin", bank.origin.name());
                containers.put("bank", historical.wire("HISTORICAL", provenance));
            }
        }
        return Map.copyOf(containers);
    }

    private static boolean bankAdmitted(Admission admission, BankWitness bank) {
        ContainerObservation published = admission.snapshot.container(Container.BANK);
        ContainerState state = bank.observation.state();
        return (bank.observation == published || published != null && bank.observation == published.retained())
            && (state == ContainerState.HISTORICAL || state == ContainerState.INCOMPLETE)
            && admission.snapshot.scope().account().equals(bank.owner)
            && bank.origin != null && bank.custodyVerified && bank.captureWorldAndModeEligible
            && bank.clockAndHistoricalFreshnessVerified && timedAt(bank.observation, admission.evaluatedAt);
    }

    private static boolean timedAt(ContainerObservation observation, Instant at) {
        return observation.observedAt() != null && !observation.observedAt().isAfter(at);
    }

    private static Stock stock(ContainerObservation observed, Forms forms, boolean complete) {
        Stock stock = new Stock(complete);
        for (Map.Entry<Integer, Long> entry : observed.items().entrySet()) {
            int observedId = entry.getKey();
            long quantity = entry.getValue();
            Integer notedBase = forms.notedToUnnoted.get(observedId);
            if (quantity > WIRE_MAX_QUANTITY) return null;
            if (UNNOTED.contains(observedId)) {
                stock.items.computeIfAbsent("item:" + observedId, key -> new TreeMap<>()).put("unnoted", quantity);
            } else if (notedBase != null) {
                Map<String, Long> counts = stock.items.computeIfAbsent("item:" + notedBase, key -> new TreeMap<>());
                long total = counts.getOrDefault("noted", 0L) + quantity;
                if (total > WIRE_MAX_QUANTITY) return null;
                counts.put("noted", total);
            } else if (!forms.unrelated.contains(observedId)) {
                stock.unresolvedForm = true;
            }
        }
        return stock;
    }

    private static final class Stock {
        final Map<String, Map<String, Long>> items = new TreeMap<>();
        final boolean complete;
        boolean unresolvedForm;

        Stock(boolean complete) { this.complete = complete; }

        Map<String, Object> wire(String scope, Map<String, Object> provenance) {
            Map<String, Object> frozen = new TreeMap<>();
            items.forEach((item, counts) -> frozen.put(item, Map.copyOf(counts)));
            String coverage = complete && !unresolvedForm ? "COMPLETE" : "PARTIAL";
            if (provenance == null)
                return Map.of("scope", scope, "coverage", coverage, "items", Map.copyOf(frozen));
            return Map.of("scope", scope, "coverage", coverage, "items", Map.copyOf(frozen), "provenance", provenance);
        }
    }
}
