package com.feralenterprises.raccoon.pathfinder.nativebridge;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.AccountType;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.ModeWitness;
import com.feralenterprises.raccoon.playtest.r02.host.AccountStore;
import com.feralenterprises.raccoon.playtest.r02.host.BankCapture;
import com.feralenterprises.raccoon.playtest.r02.host.ClientPhase;
import com.feralenterprises.raccoon.playtest.r02.host.LiveDispatch;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation.FiremakingEvidence;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation.InventoryEvidence;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation.InventoryOrigin;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation.SourceStamp;
import com.feralenterprises.raccoon.playtest.r02.host.LiveSnapshots;
import com.feralenterprises.raccoon.playtest.r02.host.PlannerQualification;
import com.feralenterprises.raccoon.playtest.r02.host.PlannerQualification.Bank;
import com.feralenterprises.raccoon.playtest.r02.host.PlannerQualification.Envelope;
import com.feralenterprises.raccoon.playtest.r02.host.PlannerQualification.Inventory;
import com.feralenterprises.raccoon.playtest.r02.host.PlaytestSession;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;
import pf.PinnedNumericReply;

public final class L11BoundaryChecks {
    private static final Instant T = Instant.parse("2026-12-06T12:00:00Z");
    private static final String A = LiveObservation.accountKey(42);
    private static final String B = LiveObservation.accountKey(81);
    private static final UUID RUN = new UUID(0, 473);
    private static final String MODE_SOURCE = "Game account-type varbit";
    private static final Set<Integer> BASE_IDS = Set.of(590, 1511, 1517, 1519, 1521);
    private static final Map<Integer, Long> STOCK = Map.of(1511, 90L, 590, 1L);
    private static final Map<Integer, Integer> FORMS = Map.of(1511, 1511, 590, 590);
    private static final Duration SOURCE = Duration.ofSeconds(6);
    private static final Duration BANK = Duration.ofMinutes(2);
    private static final NativeEvidenceAdapter.Goal GOAL = new NativeEvidenceAdapter.Goal(
        NativeEvidenceAdapter.GoalKind.CLIENT_XP, 101453);
    private static int checks;
    private static int findings;

    public static void main(String[] args) {
        try {
            PlaytestSession.Package pkg = PlaytestSession.Package.load(Path.of(args[0]));
            Path data = Files.createTempDirectory("pf-l11-synthetic-store-");
            AccountStore.Saved saved = persistAndReload(data);
            SwingUtilities.invokeAndWait(() -> {
                try {
                    inventoryMapping(pkg);
                    transport(pkg);
                    bankAndRecovery(pkg, saved);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
            System.out.printf("PF-L11 boundary: %d assertions, %d reproduced limitations%n", checks, findings);
            System.exit(0);
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.exit(1);
        }
    }

    private static void inventoryMapping(PlaytestSession.Package pkg) throws Exception {
        for (InventoryOrigin origin : List.of(InventoryOrigin.DIRECT, InventoryOrigin.SETTLED_EMPTY, InventoryOrigin.EVENT)) {
            Rig rig = new Rig(pkg);
            Map<Integer, Long> stock = origin == InventoryOrigin.SETTLED_EMPTY ? Map.of() : STOCK;
            Map<Integer, Integer> forms = stock.isEmpty() ? Map.of() : FORMS;
            ModeWitness mode = mode(A, 10, 1, T.minusSeconds(2), AccountType.IRONMAN);
            LiveObservation o = reading(mode, T, 2, origin, stock, forms, null, false);
            Envelope e = rig.deliver(o, mode, null, T);
            boolean eligible = origin != InventoryOrigin.EVENT;
            check(e.qualified() && e.origin == o && e.snapshot == rig.dispatcher.current() && e.inventory == null,
                "exact accepted host publication and INV-4 for " + origin);
            check(e.inventoryDecision == (eligible ? Inventory.ELIGIBLE : Inventory.EVENT_ORIGIN),
                "inventory decision " + origin);
            NativeEvidenceAdapter adapter = new NativeEvidenceAdapter("pf-l11");
            adapter.publish(e.snapshot, admission(e, false, e.snapshot.container(Container.INVENTORY)));
            check(!containers(adapter.request(GOAL, T).orElseThrow()).containsKey("inventory"),
                "shipping INV-4 omits inventory " + origin);
            ContainerObservation c = e.snapshot.container(Container.INVENTORY);
            check(c.observedAt().equals(e.source.at), "display time matches parent source " + origin);
            adapter = new NativeEvidenceAdapter("pf-l11");
            adapter.publish(e.snapshot, admission(e, true, c));
            NativeEvidenceAdapter.Request r = adapter.request(GOAL, T).orElseThrow();
            if (!eligible) {
                check(o.firemaking().inventory.source.at.isBefore(c.observedAt()) && !containers(r).containsKey("inventory"),
                    "EVENT source time would be overstated by display object");
                continue;
            }
            check(o.firemaking().inventory.source.at.equals(c.observedAt()) && containers(r).containsKey("inventory"),
                "eligible exact object reaches numeric request " + origin);
            check(containers(r).get("inventory").toString().contains("coverage=COMPLETE"), "complete current " + origin);
            check(adapter.accept(r, PinnedNumericReply.reply(r.message), T), "frozen numeric reply accepted " + origin);
            ContainerObservation clone = new ContainerObservation(c.container(), c.state(), c.observedAt(), c.source(), c.items());
            check(clone != c && clone.items().equals(c.items()), "clone control has identical contents");
            adapter = new NativeEvidenceAdapter("pf-l11");
            adapter.publish(e.snapshot, admission(e, true, clone));
            check(!containers(adapter.request(GOAL, T).orElseThrow()).containsKey("inventory"), "frozen adapter rejects clone");

            NativeEvidenceAdapter wrongSnapshot = new NativeEvidenceAdapter("pf-l11");
            FixtureSnapshot lookalike = LiveSnapshots.build(o, e.snapshot.scope(), e.snapshot.generation(), e.snapshot.revision());
            wrongSnapshot.publish(lookalike, admission(e, true, c));
            check(wrongSnapshot.request(GOAL, T).isEmpty(), "clone snapshot cannot borrow admission");
        }
        Rig rig = new Rig(pkg);
        ModeWitness mode = mode(A, 10, 1, T.minusSeconds(1), AccountType.IRONMAN);
        LiveObservation missing = reading(mode, T, 1, InventoryOrigin.DIRECT, STOCK, Map.of(590, 590), null, false);
        Envelope unknown = rig.deliver(missing, mode, null, T);
        check(unknown.inventoryDecision == Inventory.UNRESOLVED_FORM, "unverified supported base ID withheld");
        NativeEvidenceAdapter adapter = new NativeEvidenceAdapter("pf-l11");
        adapter.publish(unknown.snapshot, admission(unknown, true, unknown.snapshot.container(Container.INVENTORY)));
        check(!containers(adapter.request(GOAL, T).orElseThrow()).containsKey("inventory"), "no inferred shortage from unverified base ID");

        BankCapture.Accepted bank = capture(T.minusSeconds(2), AccountType.IRONMAN, Map.of(1512, 1511));
        LiveObservation conflict = reading(mode, T.plusNanos(1), 2, InventoryOrigin.DIRECT,
            Map.of(1512, 1L), Map.of(1512, 1517), bank, false);
        Envelope disputed = rig.deliver(conflict, mode, null, T.plusNanos(1));
        check(disputed.inventoryDecision == Inventory.DISPUTED_FORM && disputed.bank.decision == Bank.DISPUTED_FORM,
            "cross-container noted target disagreement withholds both");
    }

    private static void transport(PlaytestSession.Package pkg) throws Exception {
        for (String transition : List.of("HOPPING", "LOADING", "LOGIN_SCREEN")) {
            Rig rig = new Rig(pkg);
            ModeWitness mode = mode(A, 10, 1, T.minusSeconds(1), AccountType.IRONMAN);
            LiveObservation first = reading(mode, T, 1, InventoryOrigin.DIRECT, STOCK, FORMS, null, false);
            Envelope previous = rig.deliver(first, mode, null, T);
            NativeEvidenceAdapter adapter = new NativeEvidenceAdapter("pf-l11");
            adapter.publish(previous.snapshot, admission(previous, false, null));
            NativeEvidenceAdapter.Request old = adapter.request(GOAL, T).orElseThrow();
            Map<String, Object> response = PinnedNumericReply.reply(old.message);
            Queue<Runnable> edtQueue = new ArrayDeque<>();
            LiveObservation queued = reading(mode, T.plusMillis(500), 2, InventoryOrigin.DIRECT, STOCK, FORMS, null, false);
            LiveDispatch dispatch = new LiveDispatch(new LiveDispatch.Target() {
                @Override public void phase(ClientPhase phase) { }
                @Override public void live(LiveObservation o) { rig.deliver(o, mode, null, T.plusSeconds(2)); }
            }, edtQueue::add);
            dispatch.gameState("LOGGED_IN");
            dispatch.live(queued);
            rig.now.set(T.plusSeconds(1));
            Thread client = new Thread(rig.gate::retire);
            client.start();
            client.join();
            dispatch.gameState(transition);
            check(!previous.current(T.plusSeconds(1)), transition + " retires before held EDT drains");
            adapter.invalidate();
            check(!adapter.accept(old, response, T.plusSeconds(1)), transition + " old numeric reply refused");
            while (!edtQueue.isEmpty()) edtQueue.remove().run();
            check(rig.last().refusals.contains("source-before-retirement"), transition + " queued publication denied");
            boolean sameScope = !transition.equals("LOGIN_SCREEN");
            ModeWitness next = mode(A, sameScope ? 10 : 11, 2, T.plusMillis(1500), AccountType.IRONMAN);
            Envelope recovered = rig.deliver(reading(next, T.plusSeconds(2), 3, InventoryOrigin.DIRECT, STOCK, FORMS, null, false),
                next, null, T.plusSeconds(2));
            check(recovered.qualified(), transition + " producer accepts fresh matching source");
            adapter.publish(recovered.snapshot, admission(recovered, false, null));
            boolean ready = adapter.request(GOAL, T.plusSeconds(2)).isPresent();
            if (sameScope) finding(!ready, transition + " recovery stays in a scope generation invalidated by frozen adapter");
            else check(ready, transition + " frozen adapter recovers with a new generation");
        }

        Rig rig = new Rig(pkg);
        ModeWitness firstA = mode(A, 10, 1, T.minusSeconds(1), AccountType.IRONMAN);
        Envelope a = rig.deliver(reading(firstA, T, 1, null, Map.of(), Map.of(), null, false), firstA, null, T);
        ModeWitness b = mode(B, 11, 2, T, AccountType.IRONMAN);
        Envelope swapped = rig.deliver(reading(b, T.plusSeconds(1), 2, null, Map.of(), Map.of(), null, false),
            b, null, T.plusSeconds(1));
        check(!a.current(T.plusSeconds(1)) && swapped.refusals.contains("account-replaced"), "A to B retires A");
        ModeWitness secondA = mode(A, 12, 3, T.plusSeconds(1), AccountType.IRONMAN);
        Envelope returned = rig.deliver(reading(secondA, T.plusSeconds(2), 3, null, Map.of(), Map.of(), null, false),
            secondA, null, T.plusSeconds(2));
        check(returned.refusals.contains("account-replaced") && !a.current(T.plusSeconds(2)), "B to A does not revive A");
        Envelope replay = rig.deliver(reading(firstA, T, 1, null, Map.of(), Map.of(), null, false),
            secondA, null, T.plusSeconds(3));
        check(replay.refusals.containsAll(List.of("witness-mismatch", "source-before-retirement")), "old A source against new A refused");
        check(rig.deliver(reading(secondA, T.plusSeconds(3), 4, null, Map.of(), Map.of(), null, false),
            secondA, null, T.plusSeconds(3)).qualified(), "A recovers with post-return read");
    }

    private static void bankAndRecovery(PlaytestSession.Package pkg, AccountStore.Saved saved) {
        Rig rig = new Rig(pkg);
        ModeWitness w = mode(A, 10, 2, T.minusSeconds(2), AccountType.IRONMAN);
        Envelope restored = rig.deliver(reading(w, T, 1, null, Map.of(), Map.of(), null, false), w, saved, T);
        check(restored.qualified() && restored.bank.admitted() && restored.bank.container == restored.snapshot.container(Container.BANK)
            && restored.bank.origin == PlannerQualification.BankOrigin.RESTORE && restored.bank.capturedAt.equals(T.minus(BANK))
            && restored.bank.custody.source.modeObservedAt.equals(T.minus(BANK).minusSeconds(10)),
            "inclusive age endpoint, original same-account disk custody and exact bank object");
        NativeEvidenceAdapter adapter = new NativeEvidenceAdapter("pf-l11");
        adapter.publish(restored.snapshot, admission(restored, false, null));
        NativeEvidenceAdapter.Request atEdge = adapter.request(GOAL, T).orElseThrow();
        check(containers(atEdge).get("bank").toString().contains("SAME_ACCOUNT_STORE_RESTORE"), "historical restore origin on wire");
        try {
            check(adapter.accept(atEdge, PinnedNumericReply.reply(atEdge.message), T.plusNanos(1)),
                "age leak exists on reply acceptance as well as new request");
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        finding(restored.current(T.plusNanos(1)) && containers(adapter.request(GOAL, T.plusNanos(1)).orElseThrow()).containsKey("bank"),
            "bank age is checked only at publication; request-time cap required");
        Envelope tooOld = rig.deliver(reading(w, T, 1, null, Map.of(), Map.of(), null, false), w, saved, T.plusNanos(1));
        check(tooOld.bank.decision == Bank.TOO_OLD, "bank age endpoint +1 ns excludes stock upon reevaluation");
        rig.now.set(T.plusMillis(500));
        rig.gate.retire();
        Envelope staleRestore = rig.deliver(reading(w, T, 1, null, Map.of(), Map.of(), null, false), w, saved, T.plusSeconds(1));
        check(!staleRestore.qualified() && staleRestore.refusals.contains("source-before-retirement"), "restore completion cannot revive retired source");
        check(!restored.current(T.plusSeconds(1)), "restore callback does not renew envelope");
        ModeWitness otherMode = mode(A, 10, 2, T.plusSeconds(1), AccountType.REGULAR);
        Envelope changed = rig.deliver(reading(otherMode, T.plusSeconds(2), 2, null, Map.of(), Map.of(), null, false),
            otherMode, saved, T.plusSeconds(2));
        check(changed.qualified() && changed.bank.decision == Bank.MODE_INELIGIBLE, "later different mode cannot reclassify original bank");
        Envelope legacy = rig.deliver(reading(otherMode, T.plusSeconds(3), 3, null, Map.of(), Map.of(), null, true),
            otherMode, null, T.plusSeconds(3));
        check(legacy.bank.decision == Bank.DISPLAY_ONLY, "later current mode cannot mint custody for old display bank");

        Rig clock = new Rig(pkg);
        Envelope first = clock.deliver(reading(w, T, 1, null, Map.of(), Map.of(), null, false), w, null, T);
        adapter = new NativeEvidenceAdapter("pf-l11");
        adapter.publish(first.snapshot, admission(first, false, null));
        check(adapter.request(GOAL, T.plus(SOURCE).minusNanos(1)).isPresent(), "source deadline -1 ns");
        check(adapter.request(GOAL, T.plus(SOURCE)).isEmpty(), "source deadline is exclusive");
        Instant t2 = T.plus(SOURCE).plusSeconds(1);
        Envelope stableMode = clock.deliver(reading(w, t2, 2, null, Map.of(), Map.of(), null, false), w, null, t2);
        adapter.publish(stableMode.snapshot, admission(stableMode, false, null));
        finding(stableMode.qualified() && adapter.request(GOAL, t2).isEmpty(),
            "fresh XP/world after expiry cannot recover adapter with a cached mode row");
        ModeWitness refreshed = mode(A, 10, 2, t2.plusNanos(1), AccountType.IRONMAN);
        Instant t3 = t2.plusSeconds(1);
        Envelope recovered = clock.deliver(reading(refreshed, t3, 3, null, Map.of(), Map.of(), null, false), refreshed, null, t3);
        adapter.publish(recovered.snapshot, admission(recovered, false, null));
        check(adapter.request(GOAL, t3).isPresent(), "actual newer mode row recovers frozen adapter");
        Envelope rollback = clock.deliver(reading(refreshed, t2.plusMillis(1), 4, null, Map.of(), Map.of(), null, false),
            refreshed, null, t2.plusMillis(1));
        check(rollback.refusals.contains("clock-regressed") && !recovered.current(t3), "backward clock retires holder");
        adapter.publish(rollback.snapshot, null);
        check(adapter.request(GOAL, t3).isEmpty(), "null admission for refused publication clears prior request");
        Envelope inGap = clock.deliver(reading(refreshed, t3.minusMillis(100), 5, null, Map.of(), Map.of(), null, false),
            refreshed, null, t3.plusMillis(100));
        Instant inGapDelivery = t3.plusMillis(100);
        adapter.publish(inGap.snapshot, admission(inGap, false, null));
        finding(inGap.qualified(), "producer allows sample below pre-regression clock high-water");
        check(adapter.request(GOAL, inGapDelivery).isEmpty(), "frozen adapter rejects the sampled older world time");
    }

    private static NativeEvidenceAdapter.Admission admission(Envelope e, boolean testInv1, ContainerObservation candidate) {
        if (!e.current(e.evaluatedAt)) return null;
        NativeEvidenceAdapter.InventoryWitness inventory = null;
        InventoryEvidence receipt = e.origin.firemaking().inventory;
        if (testInv1 && e.inventoryDecision == Inventory.ELIGIBLE) {
            inventory = new NativeEvidenceAdapter.InventoryWitness(candidate, true, forms(receipt.forms));
        }
        NativeEvidenceAdapter.BankWitness bank = null;
        if (e.bank.admitted()) {
            NativeEvidenceAdapter.Origin origin = e.bank.origin == PlannerQualification.BankOrigin.CAPTURE
                ? NativeEvidenceAdapter.Origin.ACCEPTED_HOST_CAPTURE : NativeEvidenceAdapter.Origin.SAME_ACCOUNT_STORE_RESTORE;
            bank = new NativeEvidenceAdapter.BankWitness(e.bank.container, e.bank.custody.account, origin,
                true, true, true, forms(e.bank.custody.source.forms));
        }
        return new NativeEvidenceAdapter.Admission(e.snapshot, e.evaluatedAt, e.expiresAt, e.ordinaryWorldVerified,
            e.eligibleAccountType, e.xpFresh, e.baseLevelFresh, inventory, bank);
    }

    private static NativeEvidenceAdapter.Forms forms(Map<Integer, Integer> forms) {
        Map<Integer, Integer> notes = new HashMap<>();
        Set<Integer> unrelated = new HashSet<>();
        forms.forEach((id, target) -> {
            if (target == 0) unrelated.add(id);
            else if (!id.equals(target)) notes.put(id, target);
            else if (!BASE_IDS.contains(id)) throw new AssertionError("unexpected base ID");
        });
        return new NativeEvidenceAdapter.Forms(notes, unrelated);
    }

    private static Map<?, ?> containers(NativeEvidenceAdapter.Request req) {
        return (Map<?, ?>) ((Map<?, ?>) req.message.get("account")).get("containers");
    }

    private static ModeWitness mode(String key, int scope, long binding, Instant at, AccountType type) {
        return new ModeWitness(RUN, binding, AccountScope.of(key, scope), type, at, MODE_SOURCE);
    }

    private static LiveObservation reading(ModeWitness w, Instant at, long seq, InventoryOrigin origin,
            Map<Integer, Long> stock, Map<Integer, Integer> forms, BankCapture.Accepted bank, boolean legacy) {
        String key = w.scope().account();
        SourceStamp stamp = stamp(w, seq, at);
        SourceStamp invStamp = origin == InventoryOrigin.EVENT ? stamp(w, seq - 1, at.minusSeconds(1)) : stamp;
        InventoryEvidence inv = origin == null ? null : new InventoryEvidence(invStamp, origin, stock, forms);
        LiveObservation.Builder b = LiveObservation.builder(key, at).skill("FIREMAKING", 50, 101333)
            .membersWorld(true).firemaking(new FiremakingEvidence(stamp, 101333, 50, inv));
        if (origin != null) b.inventory(stock);
        if (bank != null) b.bank(bank);
        if (legacy) b.bank(STOCK, T.minusSeconds(30));
        return b.build();
    }

    private static SourceStamp stamp(ModeWitness w, long seq, Instant at) {
        return SourceStamp.match(w.scope().account(), w, w, BankCapture.World.MEMBERS,
            BankCapture.World.MEMBERS, seq, at, at);
    }

    private static BankCapture.Accepted capture(Instant at, AccountType mode, Map<Integer, Integer> forms) {
        ModeWitness original = mode(A, 3, 1, at.minusSeconds(10), mode);
        BankCapture.Source source = stamp(original, 1, at.minusMillis(600)).bankSource(forms);
        List<BankCapture.Slot> slots = new ArrayList<>();
        forms.keySet().forEach(id -> slots.add(new BankCapture.Slot(id, 90, true)));
        BankCapture.Raw raw = new BankCapture.Raw(true, true, true, false, 42, 42, slots, slots.size());
        BankCapture gate = new BankCapture();
        gate.offer(raw, 1, at.minusMillis(600), at.minusMillis(600), source);
        gate.offer(raw, 2, at, at, source);
        return gate.accepted();
    }

    private static AccountStore.Saved persistAndReload(Path base) throws Exception {
        CountDownLatch ready = new CountDownLatch(1);
        AccountStore first = new AccountStore(base, (k, v) -> {});
        try {
            first.request(A, ready::countDown);
            check(ready.await(10, TimeUnit.SECONDS), "synthetic store ready");
            first.update(A, LiveObservation.builder(A, T).bank(capture(T.minus(BANK), AccountType.IRONMAN, FORMS)).build());
            first.flush();
        } finally {
            first.close();
        }
        AccountStore second = new AccountStore(base, (k, v) -> {});
        try {
            CountDownLatch loaded = new CountDownLatch(1);
            second.request(A, loaded::countDown);
            check(loaded.await(10, TimeUnit.SECONDS), "same account restore loaded from disk");
            return second.cached(A);
        } finally {
            second.close();
        }
    }

    private static final class Rig {
        final FixtureDispatcher dispatcher;
        final AtomicReference<Instant> now = new AtomicReference<>(T);
        final PlannerQualification gate = new PlannerQualification(now::get);
        final List<Envelope> output = new ArrayList<>();
        AccountScope scope;
        int generation;
        long revision;

        Rig(PlaytestSession.Package pkg) {
            dispatcher = PlaytestSession.newDispatcher(pkg);
            gate.enable(new PlannerQualification.Policy(SOURCE, BANK), output::add);
        }

        Envelope deliver(LiveObservation o, ModeWitness w, AccountStore.Saved saved, Instant time) {
            now.set(time);
            if (!w.scope().equals(scope)) {
                scope = w.scope();
                generation = dispatcher.bind();
                revision = 0;
            }
            FixtureSnapshot snapshot = LiveSnapshots.build(o, saved, scope, generation, ++revision,
                (b, g) -> {
                    b.accountType(Evidence.verified(w.mode(), w.observedAt(), w.source())).modeWitness(w);
                    return true;
                });
            check(dispatcher.publish(snapshot), "dispatcher accepted the exact snapshot");
            gate.accepted(snapshot, o, saved);
            return last();
        }

        Envelope last() { return output.get(output.size() - 1); }
    }

    private static void check(boolean result, String label) {
        if (!result) throw new AssertionError(label);
        checks++;
        System.out.println("PASS " + label);
    }

    private static void finding(boolean reproduced, String label) {
        check(reproduced, "reproduced: " + label);
        findings++;
    }
}
