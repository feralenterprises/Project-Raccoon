package com.feralenterprises.raccoon.playtest.r02.intelligence;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import java.time.Instant;
import java.util.Map;
import java.util.Set;

public final class HiscoreActivityIngestTest {
    public static void main(String[] args) {
        long hash = 17;
        var now = Instant.EPOCH;
        var scope = AccountScope.of(LiveObservation.accountKey(hash), 1);
        var ledger = new AccountObservationLedger(scope, hash);
        Map<String, Evidence<?>> scores = Map.of(
            "chest:barrows chests", Evidence.quantity(18, now, "fixture Hiscores"),
            "chest:lunar chests", Evidence.quantity(12, now, "fixture Hiscores"),
            "completion:the corrupted gauntlet", Evidence.quantity(3, now, "fixture Hiscores"),
            "rift:guardians of the rift", Evidence.quantity(40, now, "fixture Hiscores"));
        ledger.apply(new AccountObservation(scope, hash, AccountObservation.Source.HISCORE_KC,
            AccountObservation.State.INCOMPLETE, 1, now, scores, Set.of()));
        var builder = FixtureSnapshot.builder(scope);
        LogProjection.project(ledger, builder, Map.of("chest:barrows chests", "barrows"), Map.of());
        FixtureSnapshot snapshot = builder.build();
        if (!Integer.valueOf(18).equals(snapshot.officialKc("barrows").value())
            || snapshot.officialKc("blood-moon").hasValue()
            || snapshot.nativeCounts().get("hiscore:chest:lunar chests").value() != 12
            || snapshot.nativeCounts().get("hiscore:completion:the corrupted gauntlet").value() != 3
            || snapshot.nativeCounts().get("hiscore:rift:guardians of the rift").value() != 40)
            throw new AssertionError("Chests, clears and rifts must retain their actual units");
        System.out.println("HiscoreActivityIngestTest passed");
    }
}
