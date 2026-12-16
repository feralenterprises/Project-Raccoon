package gg.feral.burrow.core;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.host.LiveSnapshots;
import com.feralenterprises.raccoon.playtest.r02.pathfinder.goals.Knowledge;
import com.feralenterprises.raccoon.playtest.r02.pathfinder.goals.SnapshotAccount;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class RunePouchCustodyTest {
    public static void main(String[] args) throws Exception {
        var scope = AccountScope.of("live-sim-pouch", 1);
        var time = Instant.EPOCH;
        var live = LiveObservation.builder(scope.account(), time).inventory(Map.of()).equipment(Map.of());
        var knowledge = Knowledge.bundled();
        var banked = live.bank(Map.of(27509, 1L, 565, 93L), time).bankCurrent(true).build();
        var account = SnapshotAccount.of(LiveSnapshots.build(banked, scope, 1, 1), knowledge, time);
        require(account.hasUnreadRuneStorage(List.of(565)), "banked pouch contents are unknown");
        require(!account.hasUnreadRuneStorage(List.of(6332)), "pouch cannot contain logs");
        require(account.ownedNow(List.of(565)) == 93, "only loose runes count as physical bank stock");
        var pouch = RunePouchEvidence.read(Map.of(27509, 1L), slot -> 0, slot -> 0, rune -> 0);
        require(pouch.itemId() == 27509 && pouch.runes().isEmpty(), "verified carried empty survives as a witness");
        require(!pouch.contentsUnread(Map.of(27509, 1L), true), "empty read resolves carried custody");
        require(pouch.contentsUnread(Map.of(27509, 1L), false), "carried witness cannot resolve a banked pouch");
        require(pouch.contentsUnread(Map.of(27281, 1L), true), "witness cannot cross variants");
        System.out.println("RunePouchCustodyTest passed");
    }

    private static void require(boolean result, String detail) {
        if (!result) throw new AssertionError(detail);
    }
}
