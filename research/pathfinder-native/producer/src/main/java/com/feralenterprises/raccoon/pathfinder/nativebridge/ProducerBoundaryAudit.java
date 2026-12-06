package com.feralenterprises.raccoon.pathfinder.nativebridge;

import com.feralenterprises.raccoon.playtest.r02.fixture.*;
import com.feralenterprises.raccoon.playtest.r02.host.*;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

/**
 * PF-N01-B opt-in diagnostic over actual producer outputs, NOT an Admission issuer.
 * Source-shape/lineage checks cannot authenticate a caller, an ordinary world, or capture-time mode.
 * No storage, clock, game-client calls or planner calculation; production wiring remains blocked.
 */
public final class ProducerBoundaryAudit {
    private ProducerBoundaryAudit() { }

    public enum Gap {
        NOT_ACCEPTED_PUBLICATION, NO_LIVE_ACCOUNT, AUTHENTICATED_RUN_NOT_CARRIED,
        RAW_RETIREMENT_NOT_CONNECTED, ORDINARY_WORLD_NOT_CARRIED, ACCOUNT_MODE_UNQUALIFIED,
        SOURCE_READ_PATH_AND_TIME_NOT_CARRIED, SKILL_TIME_UNQUALIFIED, INVENTORY_TIME_UNQUALIFIED,
        EXACT_FORMS_UNQUALIFIED, BANK_LINEAGE_UNQUALIFIED, CAPTURE_WORLD_MODE_NOT_CARRIED,
        HISTORICAL_CLOCK_POLICY_NOT_QUALIFIED
    }
    public enum BankLineage { NONE, ACCEPTED_CAPTURE_VALUES_MATCH, SAME_ACCOUNT_CACHE_VALUES_MATCH, UNQUALIFIED }
    public static final class Result {
        public final Set<Gap> gaps;
        public final BankLineage bankLineage;
        public final Instant bankCapturedAt;
        public final boolean skillTimeWithinProbeHorizon, inventoryTimeWithinProbeHorizon;
        private Result(Set<Gap> gaps, BankLineage origin, Instant bankAt, boolean skill, boolean inventory) {
            this.gaps = Collections.unmodifiableSet(EnumSet.copyOf(gaps));
            bankLineage = origin; bankCapturedAt = bankAt;
            skillTimeWithinProbeHorizon = skill; inventoryTimeWithinProbeHorizon = inventory;
        }
        /** Always false for this legacy boundary: diagnostic positives never mint a trusted witness. */
        public boolean mayIssueAdmission() { return gaps.isEmpty(); }
    }

    /** Caller-selected horizon is a test parameter, not a newly approved production freshness policy. */
    public static Result inspect(FixtureDispatcher dispatcher, FixtureSnapshot publication,
            BankCapture.Accepted capture, AccountStore store, Instant now, Duration probeHorizon) {
        Objects.requireNonNull(dispatcher); Objects.requireNonNull(publication);
        Objects.requireNonNull(now); Objects.requireNonNull(probeHorizon);
        if (probeHorizon.isNegative() || probeHorizon.isZero()) throw new IllegalArgumentException("positive probe horizon");
        EnumSet<Gap> gaps = EnumSet.of(Gap.AUTHENTICATED_RUN_NOT_CARRIED, Gap.RAW_RETIREMENT_NOT_CONNECTED,
            Gap.ORDINARY_WORLD_NOT_CARRIED, Gap.SOURCE_READ_PATH_AND_TIME_NOT_CARRIED, Gap.EXACT_FORMS_UNQUALIFIED);
        if (dispatcher.retired() || dispatcher.current() != publication || publication.generation() != dispatcher.generation())
            gaps.add(Gap.NOT_ACCEPTED_PUBLICATION);
        if (!publication.scope().live()) gaps.add(Gap.NO_LIVE_ACCOUNT);
        if (!verified(publication.accountType()) || !timely(publication.accountType().observedAt(), now, probeHorizon))
            gaps.add(Gap.ACCOUNT_MODE_UNQUALIFIED);
        SkillObservation skill = publication.skill("firemaking");
        boolean skillTimely = verified(skill.level()) && verified(skill.exactXp())
            && timely(skill.level().observedAt(), now, probeHorizon) && timely(skill.exactXp().observedAt(), now, probeHorizon);
        if (!skillTimely) gaps.add(Gap.SKILL_TIME_UNQUALIFIED);
        ContainerObservation inv = publication.container(Container.INVENTORY);
        boolean invTimely = inv.state() == ContainerState.CURRENT && timely(inv.observedAt(), now, probeHorizon);
        if (!invTimely) gaps.add(Gap.INVENTORY_TIME_UNQUALIFIED);
        ContainerObservation bank = publication.container(Container.BANK);
        BankLineage lineage = BankLineage.NONE;
        if (bank.state() != ContainerState.UNAVAILABLE) {
            lineage = BankLineage.UNQUALIFIED;
            String owner = publication.scope().account();
            if (capture != null && LiveObservation.accountKey(capture.account).equals(owner)
                    && capture.items.equals(bank.items()) && capture.at.equals(bank.observedAt()))
                lineage = BankLineage.ACCEPTED_CAPTURE_VALUES_MATCH;
            else if (store != null && owner != null) {
                AccountStore.Saved saved = store.cached(owner);
                if (saved != null && saved.bank != null && saved.bank.equals(bank.items())
                        && Objects.equals(saved.bankAt, bank.observedAt()))
                    lineage = BankLineage.SAME_ACCOUNT_CACHE_VALUES_MATCH;
            }
            if (lineage == BankLineage.UNQUALIFIED) gaps.add(Gap.BANK_LINEAGE_UNQUALIFIED);
            // Even matching source objects/values omit capture-time world/mode and a historical clock policy.
            gaps.add(Gap.CAPTURE_WORLD_MODE_NOT_CARRIED);
            gaps.add(Gap.HISTORICAL_CLOCK_POLICY_NOT_QUALIFIED);
        }
        return new Result(gaps, lineage, bank.observedAt(), skillTimely, invTimely);
    }
    private static boolean verified(Evidence<?> e) {
        return e.status() == EvidenceStatus.VERIFIED || e.status() == EvidenceStatus.VERIFIED_ZERO;
    }
    private static boolean timely(Instant at, Instant now, Duration horizon) {
        return at != null && !at.isAfter(now) && now.isBefore(at.plus(horizon));
    }
}
