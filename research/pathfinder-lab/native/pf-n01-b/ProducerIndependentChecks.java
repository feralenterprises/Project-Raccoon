package com.feralenterprises.raccoon.pathfinder.nativebridge;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureClock;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import com.feralenterprises.raccoon.playtest.r02.host.AccountStore;
import com.feralenterprises.raccoon.playtest.r02.host.BankCapture;
import com.feralenterprises.raccoon.playtest.r02.host.ClientPhase;
import com.feralenterprises.raccoon.playtest.r02.host.LiveDispatch;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.host.LiveSnapshots;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import javax.swing.SwingUtilities;
import net.runelite.api.WorldType;

/** Lab controls over frozen producer objects. All accounts, clocks and reads are synthetic. */
public final class ProducerIndependentChecks {
    private static final long HASH_A = 7L;
    private static final String A = LiveObservation.accountKey(HASH_A);
    private static final String B = LiveObservation.accountKey(8L);
    private static final Instant AT = Instant.parse("2026-12-05T20:00:00Z");
    private static final Map<Integer, Long> BANK = Map.of(1511, 5L, 590, 1L);
    private static int passed;

    public static void main(String[] args) throws Exception {
        chronologyAndLineage();
        restore(Path.of(args[0]));
        sourceAndDelivery();
        modeProjection();
        System.out.println("Independent PF-N01-B controls: " + passed + "/" + passed + " passed");
    }

    private static void chronologyAndLineage() throws Exception {
        var gate = new BankCapture();
        var raw = new BankCapture.Raw(true, true, true, false, HASH_A, HASH_A,
            List.of(new BankCapture.Slot(1511, 5, true), new BankCapture.Slot(590, 1, true)), 2);
        gate.offer(raw, 10, AT);
        check(gate.offer(raw, 9, AT.minusSeconds(1)) == BankCapture.Outcome.ACCEPTED,
            "B1 legacy gate accepts distinct descending ticks in a direct synthetic call");
        var accepted = gate.accepted();
        check(accepted.at.equals(AT.minusSeconds(1)), "B2 legacy gate preserves caller wall time across rollback");
        var reading = LiveObservation.builder(A, AT).bank(accepted.items, accepted.at).build();
        var same = LiveSnapshots.build(reading, AccountScope.of(A, 1), 1, 1);
        SwingUtilities.invokeAndWait(() -> {
            var d = dispatcher();
            check(d.publish(same), "B3 authentic dispatcher accepts a correctly scoped producer-shaped snapshot");
            var result = audit(d, same, accepted, null, AT.minusSeconds(2));
            check(result.bankLineage == ProducerBoundaryAudit.BankLineage.ACCEPTED_CAPTURE_VALUES_MATCH
                && result.bankCapturedAt.isAfter(AT.minusSeconds(2))
                && result.gaps.contains(ProducerBoundaryAudit.Gap.HISTORICAL_CLOCK_POLICY_NOT_QUALIFIED)
                && !result.mayIssueAdmission(), "B4 matching lineage with a future timestamp remains blocked");
            var lookalike = FixtureSnapshot.builder(AccountScope.of(A, 1)).generation(1).revision(2)
                .container(new ContainerObservation(Container.BANK, ContainerState.INCOMPLETE, accepted.at,
                    "synthetic partial input", accepted.items)).build();
            check(d.publish(lookalike), "B5 dispatcher accepts scoped partial model state for display");
            var partial = audit(d, lookalike, accepted, null, AT);
            check(partial.bankLineage == ProducerBoundaryAudit.BankLineage.ACCEPTED_CAPTURE_VALUES_MATCH
                && !partial.mayIssueAdmission(), "B6 equal values on a partial lookalike prove no capture provenance");
        });
    }

    private static void restore(Path output) throws Exception {
        Path dir = Files.createTempDirectory(output, "independent-legacy-bank-");
        Path own = dir.resolve(A + ".properties");
        Path other = dir.resolve(B + ".properties");
        try {
            var writer = new AccountStore(dir, (k, v) -> { });
            try {
                load(writer, A);
                writer.update(A, LiveObservation.builder(A, AT).bank(BANK, AT).build());
                writer.flush();
            } finally {
                writer.close();
            }
            var normalRead = new AccountStore(dir, (k, v) -> { });
            try {
                load(normalRead, B);
                check(normalRead.cached(B).bank == null, "B7 ordinary account separation holds across reopen");
            } finally {
                normalRead.close();
            }
            Files.copy(own, other);
            var rebound = new AccountStore(dir, (k, v) -> { });
            try {
                load(rebound, B);
                var restored = rebound.cached(B);
                check(BANK.equals(restored.bank) && AT.equals(restored.bankAt),
                    "B8 legacy file lookup alone cannot detect a synthetic file bound to the wrong key");
                var b = LiveSnapshots.build(LiveObservation.builder(B, AT).build(), restored, AccountScope.of(B, 2), 1, 1);
                SwingUtilities.invokeAndWait(() -> {
                    var d = dispatcher();
                    check(d.publish(b), "B9 legacy restore remains displayable");
                    var r = audit(d, b, null, rebound, AT);
                    check(r.bankLineage == ProducerBoundaryAudit.BankLineage.SAME_ACCOUNT_CACHE_VALUES_MATCH
                        && !r.mayIssueAdmission(), "B10 store value match never qualifies custody");
                });
            } finally {
                rebound.close();
            }
        } finally {
            Files.deleteIfExists(other);
            Files.deleteIfExists(own);
            Files.delete(dir);
        }
    }

    private static void sourceAndDelivery() throws Exception {
        var client = new ObserverDoubles.Client();
        var items = Map.of(1511, 5L);
        var first = PinnedObserver.observe(client, null, null, null, null, items, A, null, null, false, false, AT);
        var later = PinnedObserver.observe(client, null, null, null, null, items, A, null, null, false, false, AT.plusSeconds(60));
        check(first.inventory().equals(later.inventory()) && later.observedAt().equals(AT.plusSeconds(60)),
            "B11 unchanged event copy can receive a later publication time without a source read");
        client.world = EnumSet.of(WorldType.MEMBERS);
        var members = PinnedObserver.observe(client, null, null, null, null, items, A, null, null, false, false, AT);
        client.world.add(WorldType.PVP);
        var pvp = PinnedObserver.observe(client, null, null, null, null, items, A, null, null, false, false, AT);
        check(Boolean.TRUE.equals(members.membersWorld()) && Boolean.TRUE.equals(pvp.membersWorld()),
            "B12 ordinary and PvP member worlds collapse to the same flag");
        List<Runnable> queued = new ArrayList<>();
        List<String> events = new ArrayList<>();
        var raw = new LiveDispatch(new LiveDispatch.Target() {
            public void phase(ClientPhase phase) { events.add(phase.name()); }
            public void live(LiveObservation reading) { events.add(reading.accountKey()); }
        }, queued::add);
        raw.gameState("LOGGED_IN");
        raw.live(first);
        raw.gameState("HOPPING");
        raw.gameState("LOADING");
        raw.live(LiveObservation.builder(B, AT).build());
        raw.gameState("LOGGED_IN");
        raw.live(later);
        queued.forEach(Runnable::run);
        String suspended = ClientPhase.ofGameState("LOGGED_IN").name();
        check(events.equals(List.of(suspended, A, suspended, suspended, B, suspended, A)),
            "B13 raw slots are preserved while the Target receives indistinguishable phases");
    }

    private static void modeProjection() throws Exception {
        var reading = LiveObservation.builder(A, AT).bank(BANK, AT.minusSeconds(10)).build();
        var scope = AccountScope.of(A, 1);
        var current = LiveSnapshots.build(reading, null, scope, 1, 1, (b, g) -> {
            b.accountType(Evidence.verified(FixtureSnapshot.AccountType.REGULAR, AT, "synthetic current survey"));
            return true;
        });
        var stale = LiveSnapshots.build(reading, null, scope, 1, 2, (b, g) -> {
            b.accountType(Evidence.stale(FixtureSnapshot.AccountType.REGULAR, AT, "synthetic saved survey"));
            return true;
        });
        var refused = LiveSnapshots.build(reading, null, scope, 1, 3, (b, g) -> {
            b.accountType(Evidence.verified(FixtureSnapshot.AccountType.REGULAR, AT, "synthetic refused survey"));
            return false;
        });
        SwingUtilities.invokeAndWait(() -> {
            var d = dispatcher();
            var mode = ProducerBoundaryAudit.Gap.ACCOUNT_MODE_UNQUALIFIED;
            var bankMode = ProducerBoundaryAudit.Gap.CAPTURE_WORLD_MODE_NOT_CARRIED;
            check(d.publish(current) && !audit(d, current, null, null, AT).gaps.contains(mode)
                && audit(d, current, null, null, AT).gaps.contains(bankMode),
                "B14 current projected mode supplies no earlier bank-capture mode");
            check(d.publish(stale) && audit(d, stale, null, null, AT).gaps.contains(mode),
                "B15 recent but stale projected mode stays unqualified");
            check(d.publish(refused) && audit(d, refused, null, null, AT).gaps.contains(mode),
                "B16 refused intelligence projection cannot leak mode into the accepted snapshot");
        });
    }

    private static FixtureDispatcher dispatcher() {
        var d = new FixtureDispatcher(new Registry(List.of(), List.of()), new FixtureClock(AT));
        d.bind();
        return d;
    }

    private static ProducerBoundaryAudit.Result audit(FixtureDispatcher d, FixtureSnapshot snapshot,
            BankCapture.Accepted accepted, AccountStore store, Instant now) {
        return ProducerBoundaryAudit.inspect(d, snapshot, accepted, store, now, Duration.ofSeconds(30));
    }

    private static void load(AccountStore store, String key) throws Exception {
        store.request(key, null);
        store.flush();
        SwingUtilities.invokeAndWait(() -> { });
    }

    private static void check(boolean condition, String detail) {
        if (!condition) throw new AssertionError(detail);
        passed++;
        System.out.println("PASS " + detail);
    }
}
