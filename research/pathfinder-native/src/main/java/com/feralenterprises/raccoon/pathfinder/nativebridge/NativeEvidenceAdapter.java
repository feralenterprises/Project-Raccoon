package com.feralenterprises.raccoon.pathfinder.nativebridge;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.SkillObservation;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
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
    private static final Set<String> REACHABILITY = Set.of("CONFLICT", "OBSERVED_COMPLETE", "UNKNOWN_PROGRESS",
        "CONFIRMED_REACHABLE", "CONDITIONAL_REACHABLE", "UNKNOWN_COVERAGE");
    private static final Set<String> OBSERVED = Set.of("CONFLICT", "COMPLETE", "NOT_COMPLETE", "INDETERMINATE", "UNKNOWN");
    private static final long XP_CAP = 200_000_000L;
    // Metadata from the accepted numeric/2 artifact at 96f3919. Version changes require explicit review.
    private static final Map<String, String> KNOWLEDGE = Map.of("engine", "pf-e05", "methodsVersion", "pf-e03.1",
        "methodsSha256", "a62d511d8b5d0186e2ba968faf5920799755b2e044adaf45105bc2faf56b58dd");
    // Base levels 1-99, exported from that artifact's XpTable. The harness compares every entry with the engine.
    private static final long[] LEVEL_XP = {
        0, 83, 174, 276, 388, 512, 650, 801,
        969, 1154, 1358, 1584, 1833, 2107, 2411, 2746,
        3115, 3523, 3973, 4470, 5018, 5624, 6291, 7028,
        7842, 8740, 9730, 10824, 12031, 13363, 14833, 16456,
        18247, 20224, 22406, 24815, 27473, 30408, 33648, 37224,
        41171, 45529, 50339, 55649, 61512, 67983, 75127, 83014,
        91721, 101333, 111945, 123660, 136594, 150872, 166636, 184040,
        203254, 224466, 247886, 273742, 302288, 333804, 368599, 407015,
        449428, 496254, 547953, 605032, 668051, 737627, 814445, 899257,
        992895, 1096278, 1210421, 1336443, 1475581, 1629200, 1798808, 1986068,
        2192818, 2421087, 2673114, 2951373, 3258594, 3597792, 3972294, 4385776,
        4842295, 5346332, 5902831, 6517253, 7195629, 7944614, 8771558, 9684577,
        10692629, 11805606, 13034431
    };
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
            if (kind == GoalKind.BASE_LEVEL ? target < 1 || target > LEVEL_XP.length : target < 0 || target > XP_CAP)
                throw new IllegalArgumentException("Firemaking target outside the admitted range");
            this.target = target;
        }

        long thresholdXp() {
            return kind == GoalKind.CLIENT_XP ? target : LEVEL_XP[(int) target - 1];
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
                    || !"UNKNOWN".equals(reply.get("xpPrecision")) || !KNOWLEDGE.equals(reply.get("knowledge")))
                return false;
            Map<String, Object> expectedGoal = Map.of("skill", SKILL, goal.kind.field, goal.target,
                "thresholdXp", goal.thresholdXp());
            Object reachability = reply.get("reachability");
            if (!(reachability instanceof String) || !REACHABILITY.contains(reachability)
                    || !(reply.get("observed") instanceof Map)) return false;
            Object status = ((Map<?, ?>) reply.get("observed")).get("status");
            return expectedGoal.equals(reply.get("goal")) && status instanceof String && OBSERVED.contains(status)
                && reply.get("remaining") instanceof Map
                && reply.get("projection") instanceof Map && reply.get("stock") instanceof Map
                && reply.get("prerequisites") instanceof List && reply.get("alternatives") instanceof List
                && reply.get("observe") instanceof List;
        }
    }

    private final String authority;
    private long requestSequence;
    private Admission publication;
    private Request pending;
    private AccountScope lastScope;
    private int lastGeneration = -1;
    private int retiredGeneration = -1;
    private long lastRevision;
    private Instant lastClockSample;
    private Instant recoveryAfter;
    private Instant effectiveExpiry;
    private final SourceWindow worldWindow = new SourceWindow();
    private final SourceWindow modeWindow = new SourceWindow();
    private final SourceWindow xpWindow = new SourceWindow();
    private final SourceWindow levelWindow = new SourceWindow();
    private final SourceWindow inventoryWindow = new SourceWindow();

    NativeEvidenceAdapter(String authority) {
        this.authority = Objects.requireNonNull(authority);
        if (!authority.matches("[a-z][a-z0-9:_-]{0,127}")) throw new IllegalArgumentException("invalid publisher authority");
    }

    /**
     * Call only for an accepted dispatcher delivery on its consumer thread. The local monotonic guard is a
     * replay defense, not proof of publisher authority. Raw retirement is separate from revision ordering.
     */
    void publish(FixtureSnapshot snapshot, Admission witness) {
        if (!newerDelivery(snapshot)) return;
        boolean newScope = !snapshot.scope().equals(lastScope);
        lastScope = snapshot.scope();
        lastGeneration = snapshot.generation();
        lastRevision = snapshot.revision();
        pending = null;

        publication = null;
        if (newScope) {
            worldWindow.clear();
            modeWindow.clear();
            xpWindow.clear();
            levelWindow.clear();
            inventoryWindow.clear();
        }
        if (witness == null || witness.snapshot != snapshot) return;
        if (lastClockSample != null && witness.evaluatedAt.isBefore(lastClockSample)) {
            retireEvidence(lastClockSample);
            return;
        }
        if (effectiveExpiry != null && !witness.evaluatedAt.isBefore(effectiveExpiry))
            retireEvidence(effectiveExpiry);
        lastClockSample = witness.evaluatedAt;

        if (!witness.admits(witness.evaluatedAt)
                || !freshAfterRecovery(snapshot.membersWorld().observedAt())
                || !freshAfterRecovery(snapshot.accountType().observedAt()))
            return;
        Instant worldExpiry = worldWindow.qualify(snapshot.membersWorld().observedAt(), witness);
        Instant modeExpiry = modeWindow.qualify(snapshot.accountType().observedAt(), witness);
        if (worldExpiry == null || modeExpiry == null) return;

        effectiveExpiry = earlier(worldExpiry, modeExpiry);
        SkillObservation skill = snapshot.skill(SKILL);
        qualifySkill(skill.exactXp(), witness.xpFresh, xpWindow, witness);
        qualifySkill(skill.level(), witness.baseLevelFresh, levelWindow, witness);
        InventoryWitness inventory = qualifiedInventory(witness);
        if (inventory != null)
            effectiveExpiry = earlier(effectiveExpiry, inventoryWindow.qualify(inventory.observation.observedAt(), witness));
        publication = witness;
    }

    private void qualifySkill(Evidence<?> evidence, boolean fresh, SourceWindow window, Admission witness) {
        if (fresh && verifiedAt(evidence, witness.evaluatedAt) && freshAfterRecovery(evidence.observedAt()))
            effectiveExpiry = earlier(effectiveExpiry, window.qualify(evidence.observedAt(), witness));
    }

    private static Instant earlier(Instant first, Instant second) {
        return second != null && second.isBefore(first) ? second : first;
    }

    /** A newer publication carrying the same source timestamp inherits its original validity limit. */
    private static final class SourceWindow {
        private Instant observedAt;
        private Instant expiresAt;

        Instant qualify(Instant time, Admission witness) {
            if (observedAt == null || time.isAfter(observedAt)) {
                observedAt = time;
                expiresAt = witness.expiresAt;
            } else if (time.equals(observedAt)) {
                expiresAt = earlier(expiresAt, witness.expiresAt);
            }
            return admits(time, witness.evaluatedAt) ? expiresAt : null;
        }

        boolean admits(Instant time, Instant sample) {
            return observedAt != null && observedAt.equals(time) && sample.isBefore(expiresAt);
        }

        void clear() {
            observedAt = null;
            expiresAt = null;
        }
    }

    private boolean newerDelivery(FixtureSnapshot snapshot) {
        if (snapshot.generation() <= retiredGeneration || snapshot.generation() < lastGeneration
                || snapshot.scope().epoch() < 0 || snapshot.revision() < 0 || snapshot.revision() > WIRE_MAX_QUANTITY)
            return false;
        if (lastScope == null) return true;
        if (snapshot.scope().epoch() != lastScope.epoch())
            return snapshot.scope().epoch() > lastScope.epoch() && snapshot.generation() > lastGeneration;
        return snapshot.scope().equals(lastScope)
            && (snapshot.generation() > lastGeneration || snapshot.revision() > lastRevision);
    }

    /** Raw sign-out, loading/hop or authority retirement. The retired binding cannot publish again. */
    void invalidate() {
        retiredGeneration = lastGeneration;
        retireEvidence(lastClockSample);
    }

    private void retireEvidence(Instant after) {
        publication = null;
        pending = null;
        effectiveExpiry = null;
        if (after != null && (recoveryAfter == null || after.isAfter(recoveryAfter))) recoveryAfter = after;
    }

    private boolean freshAfterRecovery(Instant observedAt) {
        return recoveryAfter == null || (observedAt != null && observedAt.isAfter(recoveryAfter));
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
                "xpObserved", cell(skill.exactXp(), publication.xpFresh, xpWindow, 0, XP_CAP),
                "level", cell(skill.level(), publication.baseLevelFresh, levelWindow, 1, LEVEL_XP.length))),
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
        if (now == null || (lastClockSample != null && now.isBefore(lastClockSample))) {
            retireEvidence(lastClockSample);
            return false;
        }
        lastClockSample = now;
        if (publication == null) return false;
        if (!now.isBefore(effectiveExpiry) || !publication.admits(now)) {
            retireEvidence(now);
            return false;
        }
        return true;
    }

    private Map<String, Object> cell(Evidence<? extends Number> evidence, boolean fresh, SourceWindow window, long min, long max) {
        if (evidence.hasValue()) {
            long value = evidence.value().longValue();
            if (value < min || value > max) return Map.of("status", "UNKNOWN");
            if (verifiedAt(evidence, publication.evaluatedAt))
                return fresh && freshAfterRecovery(evidence.observedAt()) && window.admits(evidence.observedAt(), lastClockSample)
                    ? Map.of("status", "VERIFIED", "value", value) : Map.of("status", "STALE");
            if (evidence.status() == EvidenceStatus.STALE) return Map.of("status", "STALE");
        }
        return Map.of("status", "UNKNOWN");
    }

    private static boolean verifiedAt(Evidence<?> evidence, Instant at) {
        EvidenceStatus status = evidence.status();
        return (status == EvidenceStatus.VERIFIED || status == EvidenceStatus.VERIFIED_ZERO)
            && evidence.observedAt() != null && !evidence.observedAt().isAfter(at);
    }

    private Map<String, Object> containers(Admission admission) {
        Map<String, Object> containers = new TreeMap<>();
        InventoryWitness inventory = qualifiedInventory(admission);
        if (inventory != null && !inventoryWindow.admits(inventory.observation.observedAt(), lastClockSample)) inventory = null;
        BankWitness bank = admission.bank != null && bankAdmitted(admission, admission.bank) ? admission.bank : null;
        Set<Integer> disputedIds = new HashSet<>();
        Set<String> disputedGroups = new HashSet<>();
        if (inventory != null && bank != null) findFormConflicts(inventory, bank, disputedIds, disputedGroups);

        Stock current = null;
        if (inventory != null) {
            current = stock(inventory.observation, inventory.forms,
                inventory.complete && inventory.observation.state() == ContainerState.CURRENT && disputedIds.isEmpty(),
                disputedIds);
            if (current != null) containers.put("inventory", current.wire("CURRENT", null));
        }
        if (bank != null && (current == null || !current.unresolvedForm)) {
            Stock historical = stock(bank.observation, bank.forms,
                bank.observation.state() == ContainerState.HISTORICAL && disputedGroups.isEmpty(), Set.of());
            if (historical != null) {
                historical.items.keySet().removeAll(disputedGroups);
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

    private InventoryWitness qualifiedInventory(Admission admission) {
        InventoryWitness inventory = admission.inventory;
        if (inventory == null || inventory.observation != admission.snapshot.container(Container.INVENTORY)
                || !timedAt(inventory.observation, admission.evaluatedAt)
                || !freshAfterRecovery(inventory.observation.observedAt()))
            return null;
        ContainerState state = inventory.observation.state();
        return state == ContainerState.CURRENT || state == ContainerState.INCOMPLETE ? inventory : null;
    }

    private static void findFormConflicts(InventoryWitness inventory, BankWitness bank,
            Set<Integer> disputedIds, Set<String> disputedGroups) {
        for (int id : inventory.observation.items().keySet()) {
            if (!bank.observation.items().containsKey(id)) continue;
            Integer currentBase = inventory.forms.notedToUnnoted.get(id);
            Integer bankBase = bank.forms.notedToUnnoted.get(id);
            if (Objects.equals(currentBase, bankBase)) continue;
            // A missing classification is not a contradiction. An explicit unrelated classification can be.
            if ((currentBase == null && !inventory.forms.unrelated.contains(id))
                    || (bankBase == null && !bank.forms.unrelated.contains(id))) continue;
            disputedIds.add(id);
            if (currentBase != null) disputedGroups.add("item:" + currentBase);
            if (bankBase != null) disputedGroups.add("item:" + bankBase);
        }
    }

    private static boolean bankAdmitted(Admission admission, BankWitness bank) {
        ContainerObservation published = admission.snapshot.container(Container.BANK);
        ContainerState state = bank.observation.state();
        return (bank.observation == published || published != null && bank.observation == published.retained())
            && (state == ContainerState.HISTORICAL || state == ContainerState.INCOMPLETE)
            && admission.snapshot.scope().account().equals(bank.owner)
            && bank.origin != null && bank.custodyVerified && bank.captureWorldAndModeEligible
            && bank.clockAndHistoricalFreshnessVerified && timedAt(bank.observation, admission.evaluatedAt)
            && bank.observation.observedAt().toString().matches("[0-9]{4}-.*Z");
    }

    private static boolean timedAt(ContainerObservation observation, Instant at) {
        return observation.observedAt() != null && !observation.observedAt().isAfter(at);
    }

    private static Stock stock(ContainerObservation observed, Forms forms, boolean complete, Set<Integer> withheldIds) {
        Stock stock = new Stock(complete);
        for (Map.Entry<Integer, Long> entry : observed.items().entrySet()) {
            int observedId = entry.getKey();
            long quantity = entry.getValue();
            Integer notedBase = forms.notedToUnnoted.get(observedId);
            if (quantity > WIRE_MAX_QUANTITY) return null;
            if (withheldIds.contains(observedId)) continue;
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
